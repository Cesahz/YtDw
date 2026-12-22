package com.mediavault.app.data

import android.app.Activity
import android.content.Context
import android.content.Intent

private class NoOpCloudSyncProvider(
    private val context: Context,
    private val configRepo: ConfigRepository
) : CloudSyncProvider {

    override val isSupported: Boolean = false

    override fun getInstalledSigningSha1(): String? = computeInstalledSigningSha1(context)

    override suspend fun authorizeDriveAppData(activity: Activity?): DriveAuthOutcome =
        DriveAuthOutcome.Failed(
            "Google Drive sync is not included in the FOSS build. Use local .ytdw-backup export/import.",
            "FOSS_DISABLED"
        )

    override fun extractTokenFromConsentResult(
        activity: Activity?,
        resultCode: Int,
        data: Intent?
    ): Result<String> = Result.failure(UnsupportedOperationException("FOSS build"))

    override suspend fun syncWithToken(
        accessToken: String,
        appVersion: String
    ): Result<CloudSyncSummary> = Result.failure(UnsupportedOperationException("FOSS build"))

    override suspend fun disconnectLocalCloudState() {
        configRepo.saveCloudSyncState(enabled = false, lastSyncMillis = 0L)
    }
}

fun createCloudSyncProvider(
    context: Context,
    backupRepo: VaultBackupRepository,
    configRepo: ConfigRepository,
    diagnosticLogger: DiagnosticLogger?
): CloudSyncProvider = NoOpCloudSyncProvider(context, configRepo)
