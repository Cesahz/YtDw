package com.mediavault.app.data

import android.content.Context
import android.content.Intent
import android.content.IntentSender
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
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
import kotlin.coroutines.resume

sealed interface DriveAuthOutcome {
    data class Authorized(val accessToken: String) : DriveAuthOutcome
    data class NeedsConsent(val intentSender: IntentSender) : DriveAuthOutcome
    data class Failed(val message: String) : DriveAuthOutcome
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

    suspend fun authorizeDriveAppData(): DriveAuthOutcome = withContext(Dispatchers.IO) {
        suspendCancellableCoroutine { cont ->
            try {
                val request = AuthorizationRequest.builder()
                    .setRequestedScopes(listOf(Scope(DRIVE_APPDATA_SCOPE)))
                    .build()
                Identity.getAuthorizationClient(context)
                    .authorize(request)
                    .addOnSuccessListener { result ->
                        if (!cont.isActive) return@addOnSuccessListener
                        val pending = result.pendingIntent
                        val token = result.accessToken
                        when {
                            result.hasResolution() && pending != null ->
                                cont.resume(DriveAuthOutcome.NeedsConsent(pending.intentSender))
                            !token.isNullOrBlank() ->
                                cont.resume(DriveAuthOutcome.Authorized(token))
                            else ->
                                cont.resume(DriveAuthOutcome.Failed("Google no devolvió un token de acceso válido."))
                        }
                    }
                    .addOnFailureListener { err ->
                        if (!cont.isActive) return@addOnFailureListener
                        val msg = mapAuthError(err)
                        diagnosticLogger?.log("CLOUD_SYNC", "Error autorizando Google Drive: ${err.message}", err)
                        cont.resume(DriveAuthOutcome.Failed(msg))
                    }
            } catch (ex: Throwable) {
                if (cont.isActive) {
                    diagnosticLogger?.log("CLOUD_SYNC", "Excepción iniciando autorización Drive: ${ex.message}", ex)
                    cont.resume(DriveAuthOutcome.Failed(mapAuthError(ex)))
                }
            }
        }
    }

    fun extractTokenFromConsentResult(data: Intent?): Result<String> = runCatching {
        if (data == null) throw IllegalStateException("Autorización cancelada por el usuario.")
        val result = Identity.getAuthorizationClient(context).getAuthorizationResultFromIntent(data)
        val token = result.accessToken
        if (token.isNullOrBlank()) {
            throw IllegalStateException("No se recibió permiso de acceso para Google Drive.")
        }
        token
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
                    if (remotePayload != null) {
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
            connectTimeout = 12_000
            readTimeout = 15_000
            setRequestProperty("Authorization", "Bearer $accessToken")
            setRequestProperty("Accept", "application/json")
        }
        return try {
            val code = conn.responseCode
            val body = readResponseBody(conn, code)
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
        val url = URL("https://www.googleapis.com/drive/v3/files/$fileId?alt=media")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 12_000
            readTimeout = 20_000
            setRequestProperty("Authorization", "Bearer $accessToken")
        }
        return try {
            val code = conn.responseCode
            if (code in 200..299) {
                conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } else {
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
                throw IllegalStateException("No se pudo crear el respaldo en Google Drive (HTTP $code): ${errBody.take(120)}")
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun updateAppDataFile(accessToken: String, fileId: String, jsonContent: String) {
        val bytes = jsonContent.toByteArray(Charsets.UTF_8)
        val url = URL("https://www.googleapis.com/upload/drive/v3/files/$fileId?uploadType=media")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "PATCH"
            doOutput = true
            connectTimeout = 15_000
            readTimeout = 25_000
            setRequestProperty("Authorization", "Bearer $accessToken")
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setFixedLengthStreamingMode(bytes.size)
        }
        try {
            conn.outputStream.use { it.write(bytes) }
            val code = conn.responseCode
            if (code !in 200..299) {
                val errBody = readResponseBody(conn, code)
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

    private fun mapAuthError(err: Throwable): String {
        val statusCode = (err as? ApiException)?.statusCode
        return when (statusCode) {
            10 -> "Falta registrar el cliente OAuth Android (SHA-1 y paquete com.ytdw.app) en Google Cloud Console."
            16 -> "Inicio de sesión cancelado."
            7 -> "Sin conexión a internet para conectar con Google Drive."
            else -> err.message?.takeIf { it.isNotBlank() }
                ?: "No se pudo conectar con Google Drive. Verifica Google Play Services y tu conexión."
        }
    }

    companion object {
        const val DRIVE_APPDATA_SCOPE = "https://www.googleapis.com/auth/drive.appdata"
        const val SYNC_FILE_NAME = "ytdw_cloud_sync.json"
    }
}
