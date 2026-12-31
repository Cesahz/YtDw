plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

fun computeVersionCode(versionName: String): Int {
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

android {
    namespace = "com.mediavault.app"
    compileSdk = 36

    val resolvedVersionName = System.getenv("APP_VERSION_NAME")?.takeIf { it.isNotBlank() } ?: "1.0.0-rc.2"

    flavorDimensions += "distribution"
    productFlavors {
        create("full") {
            dimension = "distribution"
            isDefault = true
            buildConfigField("Boolean", "IS_FOSS_FLAVOR", "false")
            buildConfigField("String", "DISTRIBUTION_FLAVOR", "\"full\"")
        }
        create("foss") {
            dimension = "distribution"
            buildConfigField("Boolean", "IS_FOSS_FLAVOR", "true")
            buildConfigField("String", "DISTRIBUTION_FLAVOR", "\"foss\"")
        }
    }

    defaultConfig {
        applicationId = "com.ytdw.app"
        minSdk = 26
        targetSdk = 36
        versionCode = System.getenv("APP_VERSION_CODE")?.toIntOrNull() ?: computeVersionCode(resolvedVersionName)
        versionName = resolvedVersionName

        val defaultGithubRepo = System.getenv("GITHUB_REPO")?.takeIf { it.isNotBlank() } ?: "Cesahz/YtDw"
        buildConfigField("String", "GITHUB_REPO", "\"$defaultGithubRepo\"")

        ndk {
            // Target 64-bit ARM Android devices (arm64-v8a)
            abiFilters += listOf("arm64-v8a")
        }
    }

    signingConfigs {
        create("release") {
            val keystorePath = System.getenv("KEYSTORE_PATH")
            if (!keystorePath.isNullOrBlank()) {
                storeFile = file(keystorePath)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }

    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            val releaseSigning = signingConfigs.getByName("release")
            if (releaseSigning.storeFile != null) {
                signingConfig = releaseSigning
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    composeCompiler {
        stabilityConfigurationFiles.add(
            rootProject.layout.projectDirectory.file("compose_compiler_config.conf")
        )
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all {
                it.maxHeapSize = "1536m"
                it.systemProperty(
                    "robolectric.dependency.repo.url",
                    "https://maven-central.storage-download.googleapis.com/maven2"
                )
            }
        }
    }

    sourceSets {
        getByName("main") {
            assets.srcDir(layout.buildDirectory.dir("generated/changelogs/assets"))
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        allWarningsAsErrors.set(true)
    }
}

val currentVersionName = android.defaultConfig.versionName.orEmpty()
val isCurrentVersionPrerelease = currentVersionName.contains("-alpha", ignoreCase = true) ||
    currentVersionName.contains("-beta", ignoreCase = true) ||
    currentVersionName.contains("-rc", ignoreCase = true)

val syncReleaseChangelogs by tasks.registering(Sync::class) {
    from(rootProject.file("docs/releases")) {
        include("*.md")
        if (!isCurrentVersionPrerelease) {
            exclude("*-alpha*.md", "*-beta*.md", "*-rc*.md")
        }
    }
    into(layout.buildDirectory.dir("generated/changelogs/assets/changelogs"))
}

tasks.named("preBuild") {
    dependsOn(syncReleaseChangelogs)
}

if (tasks.findByName("testDebugUnitTest") == null) {
    tasks.register("testDebugUnitTest") {
        dependsOn("testFullDebugUnitTest", "testFossDebugUnitTest")
    }
}
if (tasks.findByName("lintDebug") == null) {
    tasks.register("lintDebug") {
        dependsOn("lintFullDebug")
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(project(":core"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.youtubedl.library)
    implementation(libs.youtubedl.ffmpeg)
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.exoplayer.hls)
    implementation(libs.androidx.media3.exoplayer.dash)
    implementation(libs.androidx.media3.ui)
    implementation(libs.androidx.media3.session)
    "fullImplementation"(libs.play.services.auth)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.ui.test.junit4)
    debugImplementation(libs.androidx.ui.test.manifest)
}
