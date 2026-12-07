package net.sourceforge.opencamera.ui.camera

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.HdrOn
import androidx.compose.material.icons.rounded.HorizontalRule
import androidx.compose.material.icons.rounded.RawOn
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import net.sourceforge.opencamera.ui.theme.tabular

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun QuickSettingsSheetContent(
    state: CameraUiState,
    onSelectAspectRatio: (AspectRatioOption) -> Unit,
    onSelectTimer: (Long) -> Unit,
    onCycleRaw: () -> Unit,
    onToggleHdr: () -> Unit,
    onToggleGrid: (Boolean) -> Unit,
    onToggleHorizonLevel: (Boolean) -> Unit,
    onToggleHistogram: (Boolean) -> Unit,
    onToggleFocusPeaking: (Boolean) -> Unit,
    onToggleAutoLevel: (Boolean) -> Unit,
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
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            text = "Ajustes rapidos",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )

        if (state.selectedMode != CameraMode.VIDEO) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Relacion de aspecto",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    aspectOptions.forEachIndexed { index, option ->
                        SegmentedButton(
                            selected = state.selectedAspectRatio == option,
                            onClick = { onSelectAspectRatio(option) },
                            shape = SegmentedButtonDefaults.itemShape(index, aspectOptions.size),
                            label = {
                                Text(
                                    text = option.label,
                                    style = MaterialTheme.typography.labelMedium.tabular(),
                                )
                            },
                        )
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

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Asistentes de visor",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                FilterChip(
                    selected = state.isGridEnabled,
                    onClick = { onToggleGrid(!state.isGridEnabled) },
                    label = { Text("Cuadricula 3x3") },
                    leadingIcon = { Icon(Icons.Rounded.GridOn, contentDescription = null) },
                )
                FilterChip(
                    selected = state.isHorizonLevelEnabled,
                    onClick = { onToggleHorizonLevel(!state.isHorizonLevelEnabled) },
                    label = { Text("Nivel horizonte") },
                    leadingIcon = { Icon(Icons.Rounded.HorizontalRule, contentDescription = null) },
                )
                if (state.supportsHistogram) {
                    FilterChip(
                        selected = state.isHistogramEnabled,
                        onClick = { onToggleHistogram(!state.isHistogramEnabled) },
                        label = { Text("Histograma") },
                        leadingIcon = { Icon(Icons.Rounded.BarChart, contentDescription = null) },
                    )
                }
                if (state.supportsFocusPeaking) {
                    FilterChip(
                        selected = state.isFocusPeakingEnabled,
                        onClick = { onToggleFocusPeaking(!state.isFocusPeakingEnabled) },
                        label = { Text("Focus Peaking") },
                        leadingIcon = { Icon(Icons.Rounded.CenterFocusStrong, contentDescription = null) },
                    )
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        if (state.supportsHdr && state.selectedMode != CameraMode.VIDEO) {
            ListItem(
                headlineContent = { Text("HDR automatico") },
                supportingContent = { Text("Combina exposiciones para mayor rango dinamico") },
                leadingContent = { Icon(Icons.Rounded.HdrOn, contentDescription = null) },
                trailingContent = {
                    Switch(
                        checked = state.isHdrEnabled,
                        onCheckedChange = { onToggleHdr() },
                    )
                },
                colors = ListItemDefaults.colors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                ),
            )
        }

        if (state.supportsRaw && state.selectedMode != CameraMode.VIDEO) {
            ListItem(
                headlineContent = { Text("Formato de captura") },
                supportingContent = { Text("Actual: ${state.rawMode.label}") },
                leadingContent = { Icon(Icons.Rounded.RawOn, contentDescription = null) },
                trailingContent = {
                    AssistChip(
                        onClick = onCycleRaw,
                        label = { Text(state.rawMode.label) },
                    )
                },
                colors = ListItemDefaults.colors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                ),
            )
        }

        if (state.supportsAutoLevel) {
            ListItem(
                headlineContent = { Text("Nivelado automatico") },
                supportingContent = { Text("Corrige inclinacion al guardar la foto") },
                leadingContent = { Icon(Icons.Rounded.ScreenRotation, contentDescription = null) },
                trailingContent = {
                    Switch(
                        checked = state.isAutoLevelEnabled,
                        onCheckedChange = onToggleAutoLevel,
                    )
                },
                colors = ListItemDefaults.colors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                ),
            )
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        ListItem(
            headlineContent = { Text("Preferencias completas del sistema") },
            supportingContent = { Text("Video, audio, almacenamiento y Camera2") },
            leadingContent = { Icon(Icons.Rounded.Settings, contentDescription = null) },
            trailingContent = {
                FilledTonalIconButton(onClick = onOpenFullSettings) {
                    Icon(Icons.Rounded.Settings, contentDescription = "Abrir preferencias completas")
                }
            },
            colors = ListItemDefaults.colors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ),
        )
    }
}
