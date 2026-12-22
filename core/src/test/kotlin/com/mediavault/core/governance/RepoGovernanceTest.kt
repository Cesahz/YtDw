package com.mediavault.core.governance

import com.mediavault.core.update.ChangelogParser
import com.mediavault.core.update.SemanticVersion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class RepoGovernanceTest {

    private val repoRoot: File by lazy { resolveRepoRoot() }

    @Test
    fun canonicalRootLayoutContainsNoStrayFilesOrAgentArtifacts() {
        val allowedRootEntries = setOf(
            ".git",
            ".github",
            ".gradle",
            ".kotlin",
            "build",
            "app",
            "core",
            "docs",
            "fastlane",
            "gradle",
            "scripts",
            ".gitignore",
            "build.gradle.kts",
            "settings.gradle.kts",
            "gradle.properties",
            "gradlew",
            "gradlew.bat",
            "compose_compiler_config.conf",
            "LICENSE",
            "README.md",
            "README.es.md",
            "CHANGELOG.md",
            "CONTRIBUTING.md",
            "SECURITY.md",
            "CODE_OF_CONDUCT.md",
            "local.properties"
        )

        val rootEntries = checkNotNull(repoRoot.listFiles()) {
            "Unable to list repository root: ${repoRoot.absolutePath}"
        }.map { it.name }.sorted()

        val unexpectedRoot = rootEntries.filterNot { it in allowedRootEntries }
        assertTrue(
            "Unexpected entries found at repository root: $unexpectedRoot",
            unexpectedRoot.isEmpty()
        )

        val docsDir = File(repoRoot, "docs")
        assertTrue("Missing docs directory: ${docsDir.absolutePath}", docsDir.isDirectory)

        val allowedDocsEntries = setOf("assets", "releases", "PRIVACY_POLICY.md")
        val docsEntries = checkNotNull(docsDir.listFiles()) {
            "Unable to list docs directory: ${docsDir.absolutePath}"
        }.map { it.name }.sorted()

        val unexpectedDocs = docsEntries.filterNot { it in allowedDocsEntries }
        assertTrue(
            "Unexpected entries found under docs/: $unexpectedDocs",
            unexpectedDocs.isEmpty()
        )
    }

    @Test
    fun trackedSourcesAndDocsContainNoSecretsBinariesOrWorkstationPaths() {
        val scanDirs = listOf("app/src", "core/src", "docs", "scripts", ".github")
            .map { File(repoRoot, it) }
            .filter { it.isDirectory }

        val rootExtensions = setOf("md", "kts", "properties", "conf", "pro")
        val rootFiles = checkNotNull(repoRoot.listFiles()) {
            "Unable to list repository root: ${repoRoot.absolutePath}"
        }.filter { file ->
            file.isFile &&
                file.name != "local.properties" &&
                file.extension.lowercase() in rootExtensions
        }

        val forbiddenBinaryExts = setOf("jks", "keystore", "apk", "aab", "ydelta", "p12", "pem")
        val textExts = setOf("kt", "kts", "java", "xml", "md", "yml", "yaml", "py", "properties", "conf", "pro")
        val selfFile = File(
            repoRoot,
            "core/src/test/kotlin/com/mediavault/core/governance/RepoGovernanceTest.kt"
        ).canonicalFile

        val forbiddenNeedles = listOf(
            "C:" + "\\Users\\",
            "c:" + "/Users/",
            "OneDrive" + "\\Desktop",
            "-----" + "BEGIN ",
            "gh" + "p_",
            "github" + "_pat_",
            "AIza" + "Sy"
        )

        val binaryViolations = mutableListOf<String>()
        val textViolations = mutableListOf<String>()

        val dirFiles = scanDirs.flatMap { dir ->
            dir.walkTopDown().filter { it.isFile }.toList()
        }

        for (file in dirFiles) {
            if (file.extension.lowercase() in forbiddenBinaryExts) {
                binaryViolations += file.relativeTo(repoRoot).invariantSeparatorsPath
            }
        }

        for (file in (dirFiles + rootFiles)) {
            if (file.extension.lowercase() !in textExts) continue
            if (file.canonicalFile == selfFile) continue

            val content = file.readText(Charsets.UTF_8)
            val relPath = file.relativeTo(repoRoot).invariantSeparatorsPath
            for (needle in forbiddenNeedles) {
                if (content.contains(needle)) {
                    textViolations += "$relPath contains forbidden pattern '$needle'"
                }
            }
        }

        assertTrue(
            "Forbidden binary artifacts found: $binaryViolations",
            binaryViolations.isEmpty()
        )
        assertTrue(
            "Forbidden secrets or workstation paths found:\n${textViolations.joinToString("\n")}",
            textViolations.isEmpty()
        )
    }

    @Test
    fun publicMarkdownDocumentsContainZeroEmojis() {
        val markdownFiles = collectPublicMarkdownFiles()
        val violations = mutableListOf<String>()

        for (file in markdownFiles) {
            val relPath = file.relativeTo(repoRoot).invariantSeparatorsPath
            val lines = file.readLines(Charsets.UTF_8)
            lines.forEachIndexed { index, line ->
                val badPoints = mutableListOf<String>()
                line.codePoints().forEach { cp ->
                    if (isDisallowedEmojiOrDingbat(cp)) {
                        badPoints += "U+${cp.toString(16).uppercase()}"
                    }
                }
                if (badPoints.isNotEmpty()) {
                    violations += "$relPath:${index + 1} -> ${badPoints.joinToString(", ")}"
                }
            }
        }

        assertTrue(
            "Disallowed emojis or dingbats found in public Markdown:\n${violations.joinToString("\n")}",
            violations.isEmpty()
        )
    }

    @Test
    fun markdownRelativeLinksResolveToExistingRepoFiles() {
        val markdownFiles = collectPublicMarkdownFiles()
        val inlineCodeRegex = Regex("""`[^`]*`""")
        val linkRegex = Regex("""!?\[[^\]]*\]\(([^)]+)\)""")
        val brokenLinks = mutableListOf<String>()

        for (file in markdownFiles) {
            val relSource = file.relativeTo(repoRoot).invariantSeparatorsPath
            val parentPath = file.parentFile.toPath()
            val lines = file.readLines(Charsets.UTF_8)
            var inFence = false

            lines.forEachIndexed { index, rawLine ->
                if (rawLine.trimStart().startsWith("```")) {
                    inFence = !inFence
                    return@forEachIndexed
                }
                if (inFence) return@forEachIndexed

                val withoutInlineCode = inlineCodeRegex.replace(rawLine, "")
                for (match in linkRegex.findAll(withoutInlineCode)) {
                    val destination = extractLinkDestination(match.groupValues[1])
                    if (destination.isEmpty()) continue
                    val lowerDest = destination.lowercase()
                    if (
                        lowerDest.startsWith("http://") ||
                        lowerDest.startsWith("https://") ||
                        lowerDest.startsWith("mailto:") ||
                        lowerDest.startsWith("#")
                    ) {
                        continue
                    }

                    val relTarget = destination.substringBefore('#')
                    if (relTarget.isEmpty()) continue

                    val resolved = parentPath.resolve(relTarget).normalize().toFile()
                    if (!resolved.exists()) {
                        brokenLinks += "$relSource:${index + 1} -> $destination (resolved: ${resolved.path})"
                    }
                }
            }
        }

        assertTrue(
            "Broken relative Markdown links found:\n${brokenLinks.joinToString("\n")}",
            brokenLinks.isEmpty()
        )
    }

    @Test
    fun versionMetadataSynchronizedAcrossGradleChangelogReleaseNotesAndReadmes() {
        val appGradleFile = File(repoRoot, "app/build.gradle.kts")
        val appGradleText = appGradleFile.readText(Charsets.UTF_8)

        val defaultVersionMatch = Regex("""resolvedVersionName\s*=.*\?:\s*"([^"]+)"""")
            .find(appGradleText)
        assertNotNull("Could not locate resolvedVersionName fallback in app/build.gradle.kts", defaultVersionMatch)
        val defaultVersion = requireNotNull(defaultVersionMatch).groupValues[1].trim()
        assertTrue("Default version fallback must not be blank", defaultVersion.isNotEmpty())

        val defaultReleaseFile = File(repoRoot, "docs/releases/v$defaultVersion.md")
        assertTrue(
            "Missing release notes file for default version: ${defaultReleaseFile.path}",
            defaultReleaseFile.isFile
        )
        val defaultEntry = ChangelogParser.parseSingle(
            defaultReleaseFile.name,
            defaultReleaseFile.readText(Charsets.UTF_8)
        )
        assertNotNull("ChangelogParser failed on ${defaultReleaseFile.name}", defaultEntry)
        val parsedDefault = requireNotNull(defaultEntry)
        assertTrue("Release note title must not be blank for v$defaultVersion", parsedDefault.title.isNotBlank())
        assertTrue("Release note summary must not be blank for v$defaultVersion", parsedDefault.summary.isNotBlank())
        assertTrue("Release note sections must not be empty for v$defaultVersion", parsedDefault.sections.isNotEmpty())

        val releasesDir = File(repoRoot, "docs/releases")
        val releaseFiles = checkNotNull(releasesDir.listFiles { f -> f.isFile && f.extension == "md" }) {
            "Unable to list docs/releases"
        }.sortedBy { it.name }
        assertTrue("docs/releases must contain release notes", releaseFiles.isNotEmpty())

        val unparseable = mutableListOf<String>()
        val stableVersions = mutableListOf<Pair<String, SemanticVersion>>()

        for (file in releaseFiles) {
            val content = file.readText(Charsets.UTF_8)
            val parsed = ChangelogParser.parseSingle(file.name, content)
            if (parsed == null) {
                unparseable += file.name
                continue
            }
            val baseTag = file.name.removeSuffix(".md")
            if (baseTag.startsWith("v") && parsed.semVer.preRelease.isNullOrBlank()) {
                stableVersions += baseTag to parsed.semVer
            }
        }
        assertTrue("Unparseable release notes under docs/releases/: $unparseable", unparseable.isEmpty())

        val changelogText = File(repoRoot, "CHANGELOG.md").readText(Charsets.UTF_8)
        val firstHeadingMatch = Regex("""^## \[(v[^\]]+)\]""", RegexOption.MULTILINE).find(changelogText)
        assertNotNull("Could not find top ## [v...] heading in CHANGELOG.md", firstHeadingMatch)
        assertEquals(
            "Top CHANGELOG.md heading must match app/build.gradle.kts default version",
            "v$defaultVersion",
            requireNotNull(firstHeadingMatch).groupValues[1]
        )

        val latestStable = stableVersions.maxByOrNull { it.second }?.first
        assertNotNull("No stable release notes found in docs/releases/", latestStable)
        val latestStableRef = "docs/releases/${requireNotNull(latestStable)}.md"

        val requiredTableVersions = stableVersions
            .sortedByDescending { it.second }
            .map { it.first }

        for (readmeName in listOf("README.md", "README.es.md")) {
            val readmeFile = File(repoRoot, readmeName)
            assertTrue("Missing $readmeName at repository root", readmeFile.isFile)
            val readmeText = readmeFile.readText(Charsets.UTF_8)
            assertTrue(
                "$readmeName must reference latest stable release notes: $latestStableRef",
                readmeText.contains(latestStableRef)
            )
            for (tag in requiredTableVersions) {
                val rowRegex = Regex("""^\|\s*`?${Regex.escape(tag)}`?\s*\|""", RegexOption.MULTILINE)
                assertTrue(
                    "$readmeName release history table is missing $tag",
                    rowRegex.containsMatchIn(readmeText)
                )
            }
        }

        val expectedFormulaSnippets = listOf(
            "preSuffix.isEmpty() -> 99",
            "preSuffix.startsWith(\"rc.\") -> 50 +",
            "preSuffix.startsWith(\"beta.\") -> 25 +",
            "preSuffix.startsWith(\"alpha.\") ->",
            "else -> 10",
            "return 100_000 + major * 1_000_000 + minor * 10_000 + patch * 100 + preRank"
        )
        for (snippet in expectedFormulaSnippets) {
            assertTrue(
                "app/build.gradle.kts computeVersionCode is missing expected formula snippet: $snippet",
                appGradleText.contains(snippet)
            )
        }

        val orderedVersions = listOf(
            "0.1.0-alpha.1",
            "0.1.0-alpha.2",
            "0.1.0",
            "0.5.0",
            "0.5.1-rc.1",
            "0.5.1-rc.3",
            "0.5.1",
            "0.5.4-rc.1",
            "0.5.4-rc.2",
            "0.5.4",
            "0.5.5-rc.1",
            "0.5.5",
            "1.0.0-alpha.1",
            "1.0.0-beta.1",
            "1.0.0-rc.1",
            "1.0.0"
        )
        val versionCodes = orderedVersions.map { it to computeVersionCode(it) }
        for (i in 1 until versionCodes.size) {
            val (prevVer, prevCode) = versionCodes[i - 1]
            val (currVer, currCode) = versionCodes[i]
            assertTrue(
                "versionCode must strictly increase: $prevVer ($prevCode) -> $currVer ($currCode)",
                currCode > prevCode
            )
        }
    }

    @Test
    fun coreModuleRemainsPureJvmWithoutAndroidDependencies() {
        val coreBuildFile = File(repoRoot, "core/build.gradle.kts")
        val coreBuildText = coreBuildFile.readText(Charsets.UTF_8)
        assertFalse(
            "core/build.gradle.kts must not reference com.android",
            coreBuildText.contains("com.android")
        )
        assertFalse(
            "core/build.gradle.kts must not reference androidx.",
            coreBuildText.contains("androidx.")
        )

        val coreMainDir = File(repoRoot, "core/src/main")
        assertTrue("Missing core/src/main directory", coreMainDir.isDirectory)

        val androidImports = mutableListOf<String>()
        coreMainDir.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .forEach { file ->
                val relPath = file.relativeTo(repoRoot).invariantSeparatorsPath
                file.readLines(Charsets.UTF_8).forEachIndexed { index, line ->
                    if (line.startsWith("import android.") || line.startsWith("import androidx.")) {
                        androidImports += "$relPath:${index + 1} -> $line"
                    }
                }
            }

        assertTrue(
            "Android imports found in pure-JVM core module:\n${androidImports.joinToString("\n")}",
            androidImports.isEmpty()
        )
    }

    @Test
    fun roomDatabaseSchemaAndBuildHardeningInvariantsHold() {
        val dbFile = File(repoRoot, "app/src/main/kotlin/com/mediavault/app/data/VaultDatabase.kt")
        assertTrue("Missing VaultDatabase.kt", dbFile.isFile)
        val dbText = dbFile.readText(Charsets.UTF_8)

        val versionMatch = Regex("""version\s*=\s*(\d+)""").find(dbText)
        assertNotNull("Could not find Room database version in VaultDatabase.kt", versionMatch)
        val dbVersion = requireNotNull(versionMatch).groupValues[1].toInt()
        assertTrue("Expected Room database version >= 2, got $dbVersion", dbVersion >= 2)
        assertTrue(
            "VaultDatabase must keep exportSchema = true",
            Regex("""exportSchema\s*=\s*true""").containsMatchIn(dbText)
        )

        val schemaFile = File(repoRoot, "app/schemas/com.mediavault.app.data.VaultDatabase/$dbVersion.json")
        assertTrue("Missing exported Room schema: ${schemaFile.path}", schemaFile.isFile)
        assertTrue(
            "Exported Room schema appears unexpectedly small (${schemaFile.length()} bytes)",
            schemaFile.length() > 500L
        )

        for (fromVer in 1 until dbVersion) {
            val migrationName = "MIGRATION_${fromVer}_${fromVer + 1}"
            assertTrue(
                "VaultDatabase.kt is missing $migrationName",
                dbText.contains(migrationName)
            )
        }

        val appMainDir = File(repoRoot, "app/src/main")
        val destructiveCalls = mutableListOf<String>()
        appMainDir.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .forEach { file ->
                val relPath = file.relativeTo(repoRoot).invariantSeparatorsPath
                if (file.readText(Charsets.UTF_8).contains("fallbackToDestructiveMigration")) {
                    destructiveCalls += relPath
                }
            }
        assertTrue(
            "fallbackToDestructiveMigration must not be used: $destructiveCalls",
            destructiveCalls.isEmpty()
        )

        val coreGradleText = File(repoRoot, "core/build.gradle.kts").readText(Charsets.UTF_8)
        val appGradleText = File(repoRoot, "app/build.gradle.kts").readText(Charsets.UTF_8)
        assertTrue(
            "core/build.gradle.kts must enable allWarningsAsErrors",
            coreGradleText.contains("allWarningsAsErrors")
        )
        assertTrue(
            "app/build.gradle.kts must enable allWarningsAsErrors",
            appGradleText.contains("allWarningsAsErrors")
        )
        assertTrue(
            "app/build.gradle.kts must enable isMinifyEnabled = true",
            Regex("""isMinifyEnabled\s*=\s*true""").containsMatchIn(appGradleText)
        )
        assertTrue(
            "app/build.gradle.kts must enable isShrinkResources = true",
            Regex("""isShrinkResources\s*=\s*true""").containsMatchIn(appGradleText)
        )
    }

    @Test
    fun bilingualStringResourcesMaintainExactKeyAndPlaceholderParity() {
        val enDir = File(repoRoot, "app/src/main/res/values")
        val esDir = File(repoRoot, "app/src/main/res/values-es")
        assertTrue("Missing English values dir: ${enDir.path}", enDir.isDirectory)
        assertTrue("Missing Spanish values-es dir: ${esDir.path}", esDir.isDirectory)

        val enFiles = checkNotNull(enDir.listFiles { f -> f.isFile && f.name.startsWith("strings") && f.extension == "xml" }) {
            "Unable to list English string resource files"
        }.sortedBy { it.name }
        val esFiles = checkNotNull(esDir.listFiles { f -> f.isFile && f.name.startsWith("strings") && f.extension == "xml" }) {
            "Unable to list Spanish string resource files"
        }.sortedBy { it.name }

        assertEquals(
            "English and Spanish string XML file lists must match 1-to-1",
            enFiles.map { it.name },
            esFiles.map { it.name }
        )
        assertTrue("Expected at least one strings*.xml resource file", enFiles.isNotEmpty())

        val enStrings = parseLocaleStrings(enFiles, "values")
        val esStrings = parseLocaleStrings(esFiles, "values-es")

        val onlyInEn = (enStrings.keys - esStrings.keys).sorted()
        val onlyInEs = (esStrings.keys - enStrings.keys).sorted()
        assertTrue(
            "String key parity mismatch (only in values: $onlyInEn, only in values-es: $onlyInEs)",
            onlyInEn.isEmpty() && onlyInEs.isEmpty()
        )

        val placeholderRegex = Regex("""%\d+\$(?:[0-9.\-+ #]*)?[a-zA-Z]""")
        val placeholderMismatches = mutableListOf<String>()

        for (key in enStrings.keys.sorted()) {
            val (enValue, enFormatted) = enStrings.getValue(key)
            val (esValue, esFormatted) = esStrings.getValue(key)
            if (!enFormatted && !esFormatted) continue
            val enPlaceholders = placeholderRegex.findAll(enValue.replace("%%", ""))
                .map { it.value }
                .sorted()
                .toList()
            val esPlaceholders = placeholderRegex.findAll(esValue.replace("%%", ""))
                .map { it.value }
                .sorted()
                .toList()
            if (enPlaceholders != esPlaceholders) {
                placeholderMismatches += "$key -> en=$enPlaceholders, es=$esPlaceholders"
            }
        }

        assertTrue(
            "Positional placeholder mismatches between EN and ES:\n${placeholderMismatches.joinToString("\n")}",
            placeholderMismatches.isEmpty()
        )
    }

    @Test
    fun fastlaneMetadataRespectsStoreLimitsAndZeroEmojis() {
        val baseDir = File(repoRoot, "fastlane/metadata/android")
        assertTrue("Missing Fastlane metadata directory: ${baseDir.path}", baseDir.isDirectory)

        val emojiViolations = mutableListOf<String>()
        val locales = listOf("en-US", "es-ES")

        for (locale in locales) {
            val localeDir = File(baseDir, locale)
            assertTrue("Missing Fastlane locale directory: ${localeDir.path}", localeDir.isDirectory)

            val limits = listOf(
                "title.txt" to 30,
                "short_description.txt" to 80,
                "full_description.txt" to 4000
            )
            for ((fileName, maxLen) in limits) {
                val file = File(localeDir, fileName)
                assertTrue("Missing Fastlane file: ${file.path}", file.isFile)
                val text = file.readText(Charsets.UTF_8).trim()
                assertTrue("Fastlane file must not be blank: ${file.path}", text.isNotEmpty())
                assertTrue(
                    "Fastlane file exceeds $maxLen chars (${text.length}): ${file.path}",
                    text.length <= maxLen
                )
                collectEmojiViolations(file, emojiViolations)
            }

            val changelogsDir = File(localeDir, "changelogs")
            assertTrue("Missing Fastlane changelogs dir: ${changelogsDir.path}", changelogsDir.isDirectory)
            val changelogFiles = checkNotNull(changelogsDir.listFiles { f -> f.isFile && f.extension == "txt" }) {
                "Unable to list Fastlane changelogs dir: ${changelogsDir.path}"
            }.sortedBy { it.name }
            assertTrue("Expected at least one Fastlane changelog file in ${changelogsDir.path}", changelogFiles.isNotEmpty())

            for (file in changelogFiles) {
                val text = file.readText(Charsets.UTF_8).trim()
                assertTrue("Fastlane changelog must not be blank: ${file.path}", text.isNotEmpty())
                assertTrue(
                    "Fastlane changelog exceeds 500 chars (${text.length}): ${file.path}",
                    text.length <= 500
                )
                collectEmojiViolations(file, emojiViolations)
            }
        }

        assertTrue(
            "Disallowed emojis or dingbats found in Fastlane metadata:\n${emojiViolations.joinToString("\n")}",
            emojiViolations.isEmpty()
        )
    }

    private fun parseLocaleStrings(files: List<File>, localeLabel: String): Map<String, Pair<String, Boolean>> {
        val factory = DocumentBuilderFactory.newInstance()
        val builder = factory.newDocumentBuilder()
        val result = LinkedHashMap<String, Pair<String, Boolean>>()
        val duplicates = mutableListOf<String>()

        for (file in files) {
            val doc = builder.parse(file)
            val nodes = doc.getElementsByTagName("string")
            for (i in 0 until nodes.length) {
                val element = nodes.item(i) as? Element ?: continue
                val key = element.getAttribute("name").trim()
                assertTrue("Empty <string name> in ${file.path}", key.isNotEmpty())
                val formatted = element.getAttribute("formatted") != "false"
                val text = element.textContent.orEmpty()
                if (key in result) {
                    duplicates += "$localeLabel: $key (${file.name})"
                } else {
                    result[key] = text to formatted
                }
            }
        }

        assertTrue("Duplicate <string> keys found: $duplicates", duplicates.isEmpty())
        return result
    }

    private fun collectEmojiViolations(file: File, out: MutableList<String>) {
        val relPath = file.relativeTo(repoRoot).invariantSeparatorsPath
        file.readLines(Charsets.UTF_8).forEachIndexed { index, line ->
            val badPoints = mutableListOf<String>()
            line.codePoints().forEach { cp ->
                if (isDisallowedEmojiOrDingbat(cp)) {
                    badPoints += "U+${cp.toString(16).uppercase()}"
                }
            }
            if (badPoints.isNotEmpty()) {
                out += "$relPath:${index + 1} -> ${badPoints.joinToString(", ")}"
            }
        }
    }

    private fun resolveRepoRoot(): File {
        val startDir = System.getProperty("user.dir")
            ?: throw IllegalStateException("System property 'user.dir' is not set")
        var current: File? = File(startDir).canonicalFile
        while (current != null) {
            val hasSettings = File(current, "settings.gradle.kts").isFile
            val hasChangelog = File(current, "CHANGELOG.md").isFile
            if (hasSettings && hasChangelog) {
                return current
            }
            current = current.parentFile
        }
        throw IllegalStateException("Unable to locate repository root starting from: $startDir")
    }

    private fun collectPublicMarkdownFiles(): List<File> {
        val fixedPaths = listOf(
            "README.md",
            "README.es.md",
            "CHANGELOG.md",
            "CONTRIBUTING.md",
            "SECURITY.md",
            "CODE_OF_CONDUCT.md",
            "docs/PRIVACY_POLICY.md"
        ).map { File(repoRoot, it) }

        val missing = fixedPaths.filterNot { it.isFile }.map { it.relativeTo(repoRoot).invariantSeparatorsPath }
        assertTrue("Missing required public Markdown files: $missing", missing.isEmpty())

        val releasesDir = File(repoRoot, "docs/releases")
        val releaseFiles = checkNotNull(releasesDir.listFiles { f -> f.isFile && f.extension == "md" }) {
            "Unable to list docs/releases"
        }.sortedBy { it.name }

        return fixedPaths + releaseFiles
    }

    private fun isDisallowedEmojiOrDingbat(codePoint: Int): Boolean {
        return codePoint in 0x2600..0x27BF ||
            codePoint in 0x1F000..0x1FAFF ||
            codePoint == 0xFE0F
    }

    private fun extractLinkDestination(rawTarget: String): String {
        val trimmed = rawTarget.trim()
        if (trimmed.isEmpty()) return ""
        if (trimmed.startsWith("<")) {
            val closing = trimmed.indexOf('>')
            if (closing > 1) {
                return trimmed.substring(1, closing).trim()
            }
        }
        return trimmed.split(Regex("""\s+"""), limit = 2)[0]
    }

    private fun computeVersionCode(versionName: String): Int {
        val clean = versionName.trim().removePrefix("v").removePrefix("V")
        val coreAndPre = clean.split("-", limit = 2)
        val parts = coreAndPre[0].split(".").map { it.toIntOrNull() ?: 0 }
        val major = parts.getOrElse(0) { 0 }.coerceIn(0, 99)
        val minor = parts.getOrElse(1) { 0 }.coerceIn(0, 99)
        val patch = parts.getOrElse(2) { 0 }.coerceIn(0, 99)
        val preSuffix = coreAndPre.getOrNull(1)?.lowercase()?.trim().orEmpty()
        val preRank = when {
            preSuffix.isEmpty() -> 99
            preSuffix.startsWith("rc.") -> 50 + (preSuffix.removePrefix("rc.").substringBefore(".").toIntOrNull() ?: 0).coerceIn(0, 48)
            preSuffix.startsWith("beta.") -> 25 + (preSuffix.removePrefix("beta.").substringBefore(".").toIntOrNull() ?: 0).coerceIn(0, 24)
            preSuffix.startsWith("alpha.") -> (preSuffix.removePrefix("alpha.").substringBefore(".").toIntOrNull() ?: 0).coerceIn(0, 24)
            else -> 10
        }
        return 100_000 + major * 1_000_000 + minor * 10_000 + patch * 100 + preRank
    }
}
