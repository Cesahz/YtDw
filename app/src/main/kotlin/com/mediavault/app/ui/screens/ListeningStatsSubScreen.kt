package com.mediavault.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mediavault.app.ui.components.EmptyState
import com.mediavault.app.ui.components.SectionCard
import com.mediavault.app.ui.components.SubScreenHeader
import com.mediavault.core.stats.ListeningStatsSummary
import com.mediavault.core.stats.StatsTimeWindow

/**
 * Pantalla OLED de estadísticas personales de escucha de por vida (100 % local en Room).
 * Permite consultar cualquier ventana temporal (7 días, 30 días, este año o de por vida)
 * sin límites artificiales ni dependencia de la nube.
 */
@Composable
internal fun ListeningStatsSubScreen(
    summary: ListeningStatsSummary,
    selectedWindow: StatsTimeWindow,
    onSelectWindow: (StatsTimeWindow) -> Unit,
    onBack: () -> Unit
) {
    SubScreenHeader(title = "Estadísticas de escucha", onBack = onBack)

    // Selector de ventana temporal
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        StatsTimeWindow.entries.forEach { window ->
            val selected = window == selectedWindow
            Surface(
                modifier = Modifier.clickable { onSelectWindow(window) },
                shape = CircleShape,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                )
            ) {
                Text(
                    text = window.label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                )
            }
        }
    }

    Text(
        text = "Solo registra música reproducida 30 s o más (o ≥ 70 % en pistas de 25–60 s), incluyendo repeticiones en bucle. Videos, clips cortos y archivos externos sin guardar no se cuentan.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )

    if (summary.totalPlays == 0) {
        Spacer(Modifier.height(12.dp))
        EmptyState(
            icon = Icons.Rounded.BarChart,
            title = "Sin escuchas registradas en este periodo",
            text = "Reproduce tus canciones al menos 30 segundos para construir tu historial personal de por vida directamente en el dispositivo."
        )
        return
    }

    // 4 tarjetas de resumen rápido (2x2)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        StatKpiCard(
            label = "Tiempo escuchado",
            value = formatListeningDuration(summary.totalListenedMs),
            modifier = Modifier.weight(1f)
        )
        StatKpiCard(
            label = "Reproducciones",
            value = summary.totalPlays.toString(),
            modifier = Modifier.weight(1f)
        )
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        StatKpiCard(
            label = "Canciones distintas",
            value = summary.uniqueTracks.toString(),
            modifier = Modifier.weight(1f)
        )
        StatKpiCard(
            label = "Artistas distintos",
            value = summary.uniqueArtists.toString(),
            modifier = Modifier.weight(1f)
        )
    }

    // Top canciones
    if (summary.topTracks.isNotEmpty()) {
        val maxPlays = summary.topTracks.maxOf { it.playCount }.coerceAtLeast(1)
        SectionCard(
            title = "Canciones más escuchadas",
            icon = Icons.Rounded.MusicNote
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                summary.topTracks.forEachIndexed { idx, stat ->
                    RankedStatBarRow(
                        rank = idx + 1,
                        title = stat.title,
                        subtitle = stat.artist.ifBlank { "Sin artista" },
                        trailing = "${stat.playCount} • ${formatListeningDuration(stat.totalListenedMs)}",
                        fraction = (stat.playCount.toFloat() / maxPlays.toFloat()).coerceIn(0.08f, 1f)
                    )
                }
            }
        }
    }

    // Top artistas
    if (summary.topArtists.isNotEmpty()) {
        val maxPlays = summary.topArtists.maxOf { it.playCount }.coerceAtLeast(1)
        SectionCard(
            title = "Artistas principales",
            icon = Icons.Rounded.Person
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                summary.topArtists.forEachIndexed { idx, stat ->
                    RankedStatBarRow(
                        rank = idx + 1,
                        title = stat.artist,
                        subtitle = formatListeningDuration(stat.totalListenedMs),
                        trailing = "${stat.playCount} rep.",
                        fraction = (stat.playCount.toFloat() / maxPlays.toFloat()).coerceIn(0.08f, 1f)
                    )
                }
            }
        }
    }

    // Histórico por año (diseñado para décadas de uso)
    if (summary.yearlyBreakdown.isNotEmpty()) {
        val maxYearMs = summary.yearlyBreakdown.maxOf { it.totalListenedMs }.coerceAtLeast(1L)
        SectionCard(
            title = "Evolución anual",
            icon = Icons.Rounded.CalendarMonth
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                summary.yearlyBreakdown.forEach { yearStat ->
                    RankedStatBarRow(
                        rank = null,
                        title = yearStat.year.toString(),
                        subtitle = "${yearStat.playCount} reproducciones",
                        trailing = formatListeningDuration(yearStat.totalListenedMs),
                        fraction = (yearStat.totalListenedMs.toFloat() / maxYearMs.toFloat()).coerceIn(0.08f, 1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun StatKpiCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun RankedStatBarRow(
    rank: Int?,
    title: String,
    subtitle: String,
    trailing: String,
    fraction: Float
) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (rank != null) {
                Text(
                    text = "$rank.",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = trailing,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .height(6.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(MaterialTheme.colorScheme.primary)
            )
        }
    }
}

private fun formatListeningDuration(totalMs: Long): String {
    val totalMinutes = (totalMs / 60_000L).coerceAtLeast(0L)
    val hours = totalMinutes / 60L
    val mins = totalMinutes % 60L
    return when {
        hours > 0L -> "${hours} h ${mins} min"
        totalMinutes > 0L -> "${totalMinutes} min"
        else -> "${(totalMs / 1000L).coerceAtLeast(0L)} s"
    }
}
