package com.mediavault.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.mediavault.app.data.ThemeMode
import com.mediavault.app.engine.EnginePhase
import com.mediavault.app.engine.EngineState
import com.mediavault.app.ui.components.ChipRow
import com.mediavault.app.ui.components.ScreenTitle
import com.mediavault.app.ui.components.SectionCard
import com.mediavault.app.ui.components.StepSlider
import com.mediavault.app.ui.components.ToggleRow
import com.mediavault.core.model.DownloadConfig

@Composable
fun SettingsScreen(
    config: DownloadConfig,
    themeMode: ThemeMode,
    engineState: EngineState,
    vaultRootPath: String,
    freeStorageGb: Double,
    hasStoragePermission: Boolean,
    onUpdateConfig: ((DownloadConfig) -> DownloadConfig) -> Unit,
    onThemeChange: (ThemeMode) -> Unit,
    onUpdateYtDlp: (nightly: Boolean) -> Unit,
    onRepairSplitVideos: () -> Unit,
    onRequestStoragePermission: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        ScreenTitle(
            title = "Ajustes",
            subtitle = "Motor nativo, almacenamiento, red y apariencia OLED"
        )

        // Motor y Actualizaciones
        SectionCard(
            title = "Motor y actualizaciones",
            icon = Icons.Rounded.SystemUpdateAlt
        ) {
            Text(
                text = "Version yt-dlp: ${engineState.ytdlpVersion}",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "FFmpeg: ${if (engineState.ffmpegReady) "Activo" else "Pendiente"} • QuickJS: ${if (engineState.quickJsReady) "Detectado" else "Opcional"}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (!engineState.lastMessage.isNullOrBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = engineState.lastMessage!!,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            if (engineState.phase == EnginePhase.UPDATING) {
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { onUpdateYtDlp(false) },
                    enabled = engineState.phase != EnginePhase.UPDATING,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                ) {
                    Text("Actualizar Estable")
                }
                OutlinedButton(
                    onClick = { onUpdateYtDlp(true) },
                    enabled = engineState.phase != EnginePhase.UPDATING,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Nightly")
                }
            }
        }

        // Red y rendimiento movil
        SectionCard(
            title = "Red y rendimiento",
            icon = Icons.Rounded.Speed
        ) {
            StepSlider(
                title = "Descargas simultaneas",
                value = config.workers,
                valueRange = DownloadConfig.MIN_WORKERS..DownloadConfig.MAX_WORKERS,
                valueLabel = { w -> if (w == 1) "1 (Frio / Oppo A58)" else "2 (Rapido / Poco X6 Pro)" },
                onValueChangeFinished = { w -> onUpdateConfig { it.copy(workers = w) } }
            )
            Spacer(Modifier.height(6.dp))
            ToggleRow(
                title = "Descargar subtitulos (es/en)",
                subtitle = "Guarda archivos .srt junto a los videos",
                checked = config.downloadSubtitles,
                onCheckedChange = { enabled -> onUpdateConfig { it.copy(downloadSubtitles = enabled) } }
            )
            ToggleRow(
                title = "Generar playlist.m3u8 en audio",
                subtitle = "Permite que reproductores externos lean tus carpetas como playlists",
                checked = config.generateM3u8ForAudio,
                onCheckedChange = { enabled -> onUpdateConfig { it.copy(generateM3u8ForAudio = enabled) } }
            )
        }

        // Almacenamiento y reparacion
        SectionCard(
            title = "Almacenamiento y mantenimiento",
            icon = Icons.Rounded.Storage
        ) {
            Text(
                text = "Carpeta raiz: $vaultRootPath",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Espacio libre: %.1f GB • Permiso archivos: %s".format(
                    freeStorageGb,
                    if (hasStoragePermission) "Concedido" else "Pendiente"
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!hasStoragePermission) {
                    FilledTonalButton(
                        onClick = onRequestStoragePermission,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Dar permiso")
                    }
                }
                OutlinedButton(
                    onClick = onRepairSplitVideos,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Reparar .fxxx")
                }
            }
        }

        // Apariencia
        SectionCard(
            title = "Apariencia",
            icon = Icons.Rounded.Palette
        ) {
            ChipRow(
                items = ThemeMode.entries,
                selected = themeMode,
                labelOf = { it.label },
                onSelect = onThemeChange
            )
        }

        Spacer(Modifier.height(18.dp))
    }
}
