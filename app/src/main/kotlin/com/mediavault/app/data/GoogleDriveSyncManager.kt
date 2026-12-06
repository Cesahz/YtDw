package com.mediavault.app.data

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.content.pm.PackageManager
import android.os.Build
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope
import com.mediavault.core.backup.CloudSyncMerger
import com.mediavault.core.backup.VaultBackupCodec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import kotlin.coroutines.resume

sealed interface DriveAuthOutcome {
    data class Authorized(val accessToken: String) : DriveAuthOutcome
    data class NeedsConsent(val intentSender: IntentSender) : DriveAuthOutcome
    data class Failed(val message: String, val diagnosticCode: String? = null) : DriveAuthOutcome
}

data class CloudSyncSummary(
    val playlistCount: Int,
    val listeningEventsCount: Int,
    val metadataCount: Int,
    val lyricsCount: Int,
    val syncedAtMillis: Long,
    val wasFirstUpload: Boolean
)

/**
 * Sincronización opcional en la nube privada del usuario mediante Google Drive `appDataFolder`
 * (scope `drive.appdata` no sensible, invisible en "Mi unidad", costo $0).
 *
 * Aislamiento estricto: el token OAuth vive solo en memoria durante la operación contra
 * `googleapis.com/drive/v3` y jamás se comparte con `yt-dlp` ni descargas de YouTube.
 */
class GoogleDriveSyncManager(
    private val context: Context,
    private val backupRepo: VaultBackupRepository,
    private val configRepo: ConfigRepository,
    private val diagnosticLogger: DiagnosticLogger? = null
) {

    /**
     * Calcula en tiempo real la huella SHA-1 del certificado con el que está firmado este APK,
     * útil para verificar coincidencia exacta con el cliente OAuth Android en Google Cloud Console.
     */
    fun getInstalledSigningSha1(): String? = runCatching {
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val pkgInfo = context.packageManager.getPackageInfo(
                context.packageName,
                PackageManager.GET_SIGNING_CERTIFICATES
            )
            pkgInfo.signingInfo?.apkContentsSigners
        } else {
            @Suppress("DEPRECATION")
            val pkgInfo = context.packageManager.getPackageInfo(
                context.packageName,
                PackageManager.GET_SIGNATURES
            )
            @Suppress("DEPRECATION")
            pkgInfo.signatures
        }
        val certBytes = signatures?.firstOrNull()?.toByteArray() ?: return@runCatching null
        val digest = MessageDigest.getInstance("SHA-1").digest(certBytes)
        digest.joinToString(":") { "%02X".format(it) }
    }.getOrNull()

    /**
     * Inicia la autorización OAuth usando el contexto de la [Activity] cuando está disponible
     * (recomendado por Google Identity Services, evita rechazos silenciosos en HyperOS/MIUI).
     */
    suspend fun authorizeDriveAppData(activity: Activity? = null): DriveAuthOutcome = withContext(Dispatchers.IO) {
        val gmsStatus = runCatching {
            GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context)
        }.getOrDefault(ConnectionResult.SERVICE_MISSING)
        if (gmsStatus != ConnectionResult.SUCCESS) {
            val msg = "Google Play Services no está disponible o necesita actualización en este dispositivo (código $gmsStatus)."
            diagnosticLogger?.log("CLOUD_SYNC", msg)
            return@withContext DriveAuthOutcome.Failed(msg, "GMS_$gmsStatus")
        }

        suspendCancellableCoroutine<DriveAuthOutcome> { cont ->
            try {
                val request = AuthorizationRequest.builder()
                    .setRequestedScopes(listOf(Scope(DRIVE_APPDATA_SCOPE)))
                    .build()
                val client = if (activity != null) {
                    Identity.getAuthorizationClient(activity)
                } else {
                    Identity.getAuthorizationClient(context)
                }
                client.authorize(request)
                    .addOnSuccessListener { result ->
                        if (!cont.isActive) return@addOnSuccessListener
                        val pending = result.pendingIntent
                        val token = result.accessToken
                        when {
                            result.hasResolution() && pending != null ->
                                cont.resume(DriveAuthOutcome.NeedsConsent(pending.intentSender))
                            !token.isNullOrBlank() ->
                                cont.resume(DriveAuthOutcome.Authorized(token))
                            else -> {
                                diagnosticLogger?.log("CLOUD_SYNC", "authorize() completó sin pendingIntent ni accessToken")
                                cont.resume(
                                    DriveAuthOutcome.Failed(
                                        "Google no devolvió permiso de acceso. Revisa el cliente OAuth Android y los usuarios de prueba en Google Cloud Console.",
                                        "EMPTY_TOKEN"
                                    )
                                )
                            }
                        }
                    }
                    .addOnFailureListener { err ->
                        if (!cont.isActive) return@addOnFailureListener
                        val (msg, codeLabel) = mapAuthError(err)
                        diagnosticLogger?.log("CLOUD_SYNC", "Error autorizando Google Drive ($codeLabel): ${err.message}", err)
                        cont.resume(DriveAuthOutcome.Failed(msg, codeLabel))
                    }
            } catch (ex: Throwable) {
                if (cont.isActive) {
                    val (msg, codeLabel) = mapAuthError(ex)
                    diagnosticLogger?.log("CLOUD_SYNC", "Excepción iniciando autorización Drive ($codeLabel): ${ex.message}", ex)
                    cont.resume(DriveAuthOutcome.Failed(msg, codeLabel))
                }
            }
        }
    }

    /**
     * Extrae el accessToken del resultado de consentimiento y, si Google rechazó la vinculación,
     * conserva y traduce el código real de error en lugar de descartar el Intent.
     */
    fun extractTokenFromConsentResult(
        activity: Activity?,
        resultCode: Int,
        data: Intent?
    ): Result<String> {
        val client = if (activity != null) {
            Identity.getAuthorizationClient(activity)
        } else {
            Identity.getAuthorizationClient(context)
        }

        if (data != null) {
            val parsed = runCatching { client.getAuthorizationResultFromIntent(data) }
            val authResult = parsed.getOrNull()
            val token = authResult?.accessToken
            if (resultCode == Activity.RESULT_OK && !token.isNullOrBlank()) {
                return Result.success(token)
            }
            val err = parsed.exceptionOrNull()
            if (err != null) {
                val (msg, codeLabel) = mapAuthError(err)
                diagnosticLogger?.log(
                    "CLOUD_SYNC",
                    "Consentimiento rechazado (resultCode=$resultCode, $codeLabel): ${err.message}",
                    err
                )
                return Result.failure(IllegalStateException(msg, err))
            }
        }

        if (resultCode == Activity.RESULT_CANCELED) {
            val sha1 = getInstalledSigningSha1() ?: "desconocido"
            val msg = "Google rechazó o canceló la vinculación. Si apareció 'Acceso bloqueado' o se cerró solo, verifica en Google Cloud Console: (1) cliente Android para ${context.packageName} con SHA-1 $sha1, (2) Google Drive API habilitada y (3) tu Gmail agregado en 'Usuarios de prueba'."
            diagnosticLogger?.log("CLOUD_SYNC", "Consentimiento RESULT_CANCELED (pkg=${context.packageName}, sha1=$sha1, hasData=${data != null})")
            return Result.failure(IllegalStateException(msg))
        }

        val fallbackMsg = "No se recibió el token de Google Drive (resultCode=$resultCode)."
        diagnosticLogger?.log("CLOUD_SYNC", fallbackMsg)
        return Result.failure(IllegalStateException(fallbackMsg))
    }

    /**
     * Sincronización bidireccional no destructiva:
     * 1. Busca `ytdw_cloud_sync.json` en `appDataFolder`.
     * 2. Si existe, descarga y fusiona (`CloudSyncMerger.merge`) con el estado local y restaura novedades.
     * 3. Sube el snapshot fusionado al mismo archivo oculto en `appDataFolder`.
     */
    suspend fun syncWithToken(accessToken: String, appVersion: String): Result<CloudSyncSummary> =
        withContext(Dispatchers.IO) {
            runCatching {
                val existingFileId = findAppDataFileId(accessToken)
                val localPayload = backupRepo.buildCurrentPayload(appVersion)

                val mergedPayload = if (existingFileId != null) {
                    val remoteRaw = downloadFileContent(accessToken, existingFileId)
                    val remotePayload = remoteRaw?.let { VaultBackupCodec.decode(it) }
                        ?: throw IllegalStateException(
                            "No se pudo leer o decodificar el respaldo remoto de Google Drive. Se abortó la sincronización para evitar sobrescribir tus datos en la nube."
                        )
                    val merged = CloudSyncMerger.merge(
                        local = localPayload,
                        remote = remotePayload,
                        mergedAtMillis = System.currentTimeMillis()
                    )
                    backupRepo.restorePayload(merged)
                    merged
                } else {
                    localPayload
                }

                val encoded = VaultBackupCodec.encode(mergedPayload)
                if (existingFileId != null) {
                    updateAppDataFile(accessToken, existingFileId, encoded)
                } else {
                    createAppDataFile(accessToken, encoded)
                }

                val now = System.currentTimeMillis()
                configRepo.saveCloudSyncState(enabled = true, lastSyncMillis = now)

                CloudSyncSummary(
                    playlistCount = mergedPayload.playlists.size,
                    listeningEventsCount = mergedPayload.listeningEvents.size,
                    metadataCount = mergedPayload.trackMetadata.size,
                    lyricsCount = mergedPayload.lyrics.size,
                    syncedAtMillis = now,
                    wasFirstUpload = existingFileId == null
                )
            }.onFailure { err ->
                diagnosticLogger?.log("CLOUD_SYNC", "Fallo sincronizando Drive appDataFolder: ${err.message}", err)
            }
        }

    suspend fun disconnectLocalCloudState() {
        configRepo.saveCloudSyncState(enabled = false, lastSyncMillis = 0L)
    }

    private fun findAppDataFileId(accessToken: String): String? {
        val query = URLEncoder.encode("name='$SYNC_FILE_NAME' and trashed=false", "UTF-8")
        val url = URL("https://www.googleapis.com/drive/v3/files?spaces=appDataFolder&q=$query&fields=files(id,name,modifiedTime)&pageSize=5")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            instanceFollowRedirects = false
            connectTimeout = 12_000
            readTimeout = 15_000
            setRequestProperty("Authorization", "Bearer $accessToken")
            setRequestProperty("Accept", "application/json")
        }
        return try {
            val code = conn.responseCode
            val body = readResponseBody(conn, code)
            if (code == 401) {
                throw IllegalStateException("La sesión de Google caducó. Vuelve a tocar Sincronizar ahora.")
            }
            if (code == 403 && body.contains("accessNotConfigured", ignoreCase = true)) {
                throw IllegalStateException("Google Drive API no está habilitada en tu proyecto de Google Cloud Console.")
            }
            if (code !in 200..299) {
                throw IllegalStateException("Google Drive respondió HTTP $code al consultar respaldo privado.")
            }
            val files = JSONObject(body).optJSONArray("files")
            if (files != null && files.length() > 0) {
                files.optJSONObject(0)?.optString("id")?.takeIf { it.isNotBlank() }
            } else {
                null
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun downloadFileContent(accessToken: String, fileId: String): String? {
        val encodedFileId = URLEncoder.encode(fileId, "UTF-8")
        val url = URL("https://www.googleapis.com/drive/v3/files/$encodedFileId?alt=media")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            instanceFollowRedirects = false
            connectTimeout = 12_000
            readTimeout = 20_000
            setRequestProperty("Authorization", "Bearer $accessToken")
        }
        return try {
            val code = conn.responseCode
            if (code in 200..299) {
                conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } else {
                conn.errorStream?.close()
                null
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun createAppDataFile(accessToken: String, jsonContent: String) {
        val boundary = "ytdw_sync_${System.currentTimeMillis()}"
        val metadataJson = """{"name":"$SYNC_FILE_NAME","parents":["appDataFolder"],"mimeType":"application/json"}"""
        val multipartBody = buildString {
            append("--").append(boundary).append("\r\n")
            append("Content-Type: application/json; charset=UTF-8\r\n\r\n")
            append(metadataJson).append("\r\n")
            append("--").append(boundary).append("\r\n")
            append("Content-Type: application/json; charset=UTF-8\r\n\r\n")
            append(jsonContent).append("\r\n")
            append("--").append(boundary).append("--\r\n")
        }.toByteArray(Charsets.UTF_8)

        val url = URL("https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            instanceFollowRedirects = false
            connectTimeout = 15_000
            readTimeout = 25_000
            setRequestProperty("Authorization", "Bearer $accessToken")
            setRequestProperty("Content-Type", "multipart/related; boundary=$boundary")
            setFixedLengthStreamingMode(multipartBody.size)
        }
        try {
            conn.outputStream.use { it.write(multipartBody) }
            val code = conn.responseCode
            if (code !in 200..299) {
                val errBody = readResponseBody(conn, code)
                if (code == 403 && errBody.contains("accessNotConfigured", ignoreCase = true)) {
                    throw IllegalStateException("Google Drive API no está habilitada en tu proyecto de Google Cloud Console.")
                }
                throw IllegalStateException("No se pudo crear el respaldo en Google Drive (HTTP $code): ${errBody.take(120)}")
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun updateAppDataFile(accessToken: String, fileId: String, jsonContent: String) {
        val bytes = jsonContent.toByteArray(Charsets.UTF_8)
        val encodedFileId = URLEncoder.encode(fileId, "UTF-8")
        val url = URL("https://www.googleapis.com/upload/drive/v3/files/$encodedFileId?uploadType=media")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            instanceFollowRedirects = false
            connectTimeout = 15_000
            readTimeout = 25_000
            setRequestProperty("X-HTTP-Method-Override", "PATCH")
            setRequestProperty("Authorization", "Bearer $accessToken")
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setFixedLengthStreamingMode(bytes.size)
        }
        try {
            conn.outputStream.use { it.write(bytes) }
            val code = conn.responseCode
            if (code !in 200..299) {
                val errBody = readResponseBody(conn, code)
                if (code == 403 && errBody.contains("accessNotConfigured", ignoreCase = true)) {
                    throw IllegalStateException("Google Drive API no está habilitada en tu proyecto de Google Cloud Console.")
                }
                throw IllegalStateException("No se pudo actualizar el respaldo en Google Drive (HTTP $code): ${errBody.take(120)}")
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun readResponseBody(conn: HttpURLConnection, statusCode: Int): String {
        val stream = if (statusCode in 200..299) conn.inputStream else conn.errorStream
        return stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
    }

    private fun mapAuthError(err: Throwable): Pair<String, String> {
        val statusCode = (err as? ApiException)?.statusCode
        val sha1 = getInstalledSigningSha1() ?: "desconocido"
        return when (statusCode) {
            CommonStatusCodes.DEVELOPER_ERROR, 28444, 28443 ->
                "Cliente OAuth no reconocido por Google (código $statusCode). Verifica en Google Cloud Console el cliente Android para ${context.packageName} con SHA-1 $sha1 y tu cuenta en Usuarios de prueba." to "API_$statusCode"
            CommonStatusCodes.CANCELED ->
                "Vinculación cancelada o bloqueada por Google (código 16). Si no cancelaste manualmente, agrega tu correo en 'Usuarios de prueba' en Google Cloud Console." to "API_16"
            CommonStatusCodes.NETWORK_ERROR ->
                "Sin conexión a internet para conectar con Google Drive (código 7)." to "API_7"
            CommonStatusCodes.SIGN_IN_REQUIRED ->
                "Inicia sesión con una cuenta de Google activa en este dispositivo (código 4)." to "API_4"
            else -> {
                val label = statusCode?.let { "API_$it" } ?: err::class.java.simpleName
                val detail = err.message?.takeIf { it.isNotBlank() }
                    ?: "No se pudo conectar con Google Drive. Verifica Google Play Services y tu conexión."
                "$detail ($label)" to label
            }
        }
    }

    companion object {
        const val DRIVE_APPDATA_SCOPE = "https://www.googleapis.com/auth/drive.appdata"
        const val SYNC_FILE_NAME = "ytdw_cloud_sync.json"
    }
}
