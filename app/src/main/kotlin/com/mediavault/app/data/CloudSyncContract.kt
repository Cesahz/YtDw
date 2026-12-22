package com.mediavault.app.data

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.content.pm.PackageManager
import android.os.Build
import java.security.MessageDigest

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
 * Calcula en tiempo real la huella SHA-1 del certificado con el que esta firmado este APK,
 * sin depender de Google Play Services.
 */
fun computeInstalledSigningSha1(context: Context): String? = runCatching {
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

interface CloudSyncProvider {
    val isSupported: Boolean
    fun getInstalledSigningSha1(): String?
    suspend fun authorizeDriveAppData(activity: Activity? = null): DriveAuthOutcome
    fun extractTokenFromConsentResult(activity: Activity?, resultCode: Int, data: Intent?): Result<String>
    suspend fun syncWithToken(accessToken: String, appVersion: String): Result<CloudSyncSummary>
    suspend fun disconnectLocalCloudState()
}
