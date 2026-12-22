package com.mediavault.app.data

import android.content.Context

fun createCloudSyncProvider(
    context: Context,
    backupRepo: VaultBackupRepository,
    configRepo: ConfigRepository,
    diagnosticLogger: DiagnosticLogger?
): CloudSyncProvider = GoogleDriveSyncManager(context, backupRepo, configRepo, diagnosticLogger)
