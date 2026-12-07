package net.sourceforge.opencamera.ui.camera

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.FlashAuto
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.HdrOn
import androidx.compose.material.icons.rounded.HorizontalRule
import androidx.compose.material.icons.rounded.RawOn
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import net.sourceforge.opencamera.ui.theme.tabular

/** Hoja modal de Ajustes Rapidos estilo Pixel Camera (Mosaico + Segmentos M3). */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun QuickSettingsSheetContent(
    state: CameraUiState,
    onCycleFlash: () -> Unit,
    onToggleHdr: () -> Unit,
    onCycleRaw: () -> Unit,
    onToggleGrid: (Boolean) -> Unit,
    onToggleHorizonLevel: (Boolean) -> Unit,
    onToggleHistogram: (Boolean) -> Unit,
    onToggleFocusPeaking: (Boolean) -> Unit,
    onSelectAspectRatio: (AspectRatioOption) -> Unit,
    onSelectColorProfile: (ColorProfile) -> Unit,
    onSelectTimer: (Long) -> Unit,
    onOpenFullSettings: () -> Unit,
) {
    val aspectOptions = AspectRatioOption.entries
    val timerOptions = listOf(0L, 3L, 5L, 10L)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = if (state.isVideoMode) "Ajustes de video" else "Ajustes de foto",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )

        // Cuadricula superior de mosaicos tipo Pixel Camera
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            maxItemsInEachRow = 4,
        ) {
            if (state.supportsFlash) {
                val flashActive = state.currentFlashValue != "flash_off"
                val flashLabel = when (state.currentFlashValue) {
                    "flash_auto" -> "Auto"
                    "flash_on", "flash_frontscreen_on" -> "Activo"
                    "flash_torch", "flash_frontscreen_torch" -> "Linterna"
                    else -> "Flash"
                }
                val flashIcon = when (state.currentFlashValue) {
                    "flash_auto" -> Icons.Rounded.FlashAuto
                    "flash_on", "flash_frontscreen_on" -> Icons.Rounded.FlashOn
                    "flash_torch", "flash_frontscreen_torch" -> Icons.Rounded.FlashlightOn
                    else -> Icons.Rounded.FlashOff
                }
                QuickMosaicTile(
                    label = flashLabel,
                    icon = flashIcon,
                    selected = flashActive,
                    onClick = onCycleFlash,
                    modifier = Modifier.weight(1f),
                )
            }

            if (state.supportsHdr && !state.isVideoMode) {
                QuickMosaicTile(
                    label = "HDR",
                    icon = Icons.Rounded.HdrOn,
                    selected = state.isHdrEnabled,
                    onClick = onToggleHdr,
                    modifier = Modifier.weight(1f),
                )
            }

            if (state.supportsRaw && !state.isVideoMode) {
                QuickMosaicTile(
                    label = state.rawMode.label,
                    icon = Icons.Rounded.RawOn,
                    selected = state.rawMode != RawCaptureMode.OFF,
                    onClick = onCycleRaw,
                    modifier = Modifier.weight(1f),
                )
            }

            QuickMosaicTile(
                label = "Cuadrícula",
                icon = Icons.Rounded.GridOn,
                selected = state.isGridEnabled,
                onClick = { onToggleGrid(!state.isGridEnabled) },
                modifier = Modifier.weight(1f),
            )

            QuickMosaicTile(
                label = "Nivel",
                icon = Icons.Rounded.HorizontalRule,
                selected = state.isHorizonLevelEnabled,
                onClick = { onToggleHorizonLevel(!state.isHorizonLevelEnabled) },
                modifier = Modifier.weight(1f),
            )

            if (state.supportsHistogram) {
                QuickMosaicTile(
                    label = "Histograma",
                    icon = Icons.Rounded.BarChart,
                    selected = state.isHistogramEnabled,
                    onClick = { onToggleHistogram(!state.isHistogramEnabled) },
                    modifier = Modifier.weight(1f),
                )
            }

            if (state.supportsFocusPeaking) {
                QuickMosaicTile(
                    label = "Peaking",
                    icon = Icons.Rounded.CenterFocusStrong,
                    selected = state.isFocusPeakingEnabled,
                    onClick = { onToggleFocusPeaking(!state.isFocusPeakingEnabled) },
                    modifier = Modifier.weight(1f),
                )
            }
        }

        if (!state.isVideoMode) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Relación de aspecto",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    aspectOptions.forEach { option ->
                        FilterChip(
                            selected = state.selectedAspectRatio == option,
                            onClick = { onSelectAspectRatio(option) },
                            label = { Text(option.label, style = MaterialTheme.typography.labelMedium.tabular()) },
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Perfil de color",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            ColorProfile.entries.forEach { profile ->
                                FilterChip(
                                    selected = state.colorProfile == profile,
                                    onClick = { onSelectColorProfile(profile) },
                                    label = { Text(profile.label, style = MaterialTheme.typography.labelMedium) },
                                )
                            }
                        }
                    }
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Temporizador",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                timerOptions.forEachIndexed { index, sec ->
                    SegmentedButton(
                        selected = state.timerPrefSeconds == sec,
                        onClick = { onSelectTimer(sec) },
                        shape = SegmentedButtonDefaults.itemShape(index, timerOptions.size),
                        label = {
                            Text(
                                text = if (sec == 0L) "Off" else "${sec}s",
                                style = MaterialTheme.typography.labelMedium.tabular(),
                            )
                        },
                    )
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        FilledTonalButton(
            onClick = onOpenFullSettings,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(
                imageVector = Icons.Rounded.Settings,
                contentDescription = null,
                modifier = Modifier.padding(end = 8.dp),
            )
            Text(
                text = "Más ajustes de cámara",
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@Composable
private fun QuickMosaicTile(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        contentColor = if (selected) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                modifier = Modifier.size(22.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
