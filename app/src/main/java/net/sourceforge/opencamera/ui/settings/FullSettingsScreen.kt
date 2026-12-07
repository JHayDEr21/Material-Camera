package net.sourceforge.opencamera.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CameraEnhance
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.RawOn
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.SlowMotionVideo
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import net.sourceforge.opencamera.ui.camera.CameraUiBridge
import net.sourceforge.opencamera.ui.camera.CameraUiState
import net.sourceforge.opencamera.ui.camera.RawCaptureMode
import net.sourceforge.opencamera.ui.theme.tabular
import kotlin.math.roundToInt

private enum class SettingsDialogKind {
    JPEG_QUALITY,
    RAW_MODE,
    GRID_MODE,
    VIDEO_RESOLUTION,
    VIDEO_FPS,
    ABOUT,
}

/** Pantalla completa de configuracion Material Design 3 que reemplaza PreferenceActivity/XML. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FullSettingsScreen(
    state: CameraUiState,
    bridge: CameraUiBridge,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    var activeDialog by remember { mutableStateOf<SettingsDialogKind?>(null) }

    val gridOptions = remember {
        listOf(
            "preference_grid_none" to "Ninguna",
            "preference_grid_3x3" to "Regla de tercios (3x3)",
            "preference_grid_phi_3x3" to "Proporción áurea (Phi)",
            "preference_grid_4x2" to "4x2",
            "preference_grid_crosshair" to "Cruz central",
        )
    }

    val fpsOptions = remember {
        listOf(
            "default" to "Automático",
            "30" to "30 FPS",
            "60" to "60 FPS",
        )
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            LargeTopAppBar(
                title = { Text("Ajustes de cámara") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Volver",
                        )
                    }
                },
                colors = TopAppBarDefaults.largeTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
                scrollBehavior = scrollBehavior,
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            item { SettingsSectionHeader("Cámara y Motor") }

            if (state.supportsCamera2) {
                item {
                    ListItem(
                        headlineContent = { Text("Activar Camera2 API") },
                        supportingContent = { Text("Habilita controles manuales, RAW y enfoque preciso") },
                        leadingContent = { Icon(Icons.Rounded.CameraEnhance, contentDescription = null) },
                        trailingContent = {
                            Switch(
                                checked = state.useCamera2Api,
                                onCheckedChange = bridge::setUseCamera2,
                            )
                        },
                    )
                }
            }

            item {
                ListItem(
                    headlineContent = { Text("Modo Demo UI") },
                    supportingContent = { Text("Visor simulado para pruebas sin sensor físico (Waydroid)") },
                    leadingContent = { Icon(Icons.Rounded.Science, contentDescription = null) },
                    trailingContent = {
                        Switch(
                            checked = state.isDemoMode,
                            onCheckedChange = bridge::setDemoModeEnabled,
                        )
                    },
                )
            }

            item {
                ListItem(
                    headlineContent = { Text("Sonido de obturador") },
                    supportingContent = { Text("Reproduce un sonido al tomar fotografías") },
                    leadingContent = { Icon(Icons.Rounded.VolumeUp, contentDescription = null) },
                    trailingContent = {
                        Switch(
                            checked = state.shutterSoundEnabled,
                            onCheckedChange = bridge::setShutterSound,
                        )
                    },
                )
            }

            item { HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant) }
            item { SettingsSectionHeader("Fotografía") }

            item {
                ListItem(
                    headlineContent = { Text("Calidad JPEG") },
                    supportingContent = {
                        Text(
                            text = "${state.jpegQuality}%",
                            style = MaterialTheme.typography.bodyMedium.tabular(),
                        )
                    },
                    leadingContent = { Icon(Icons.Rounded.HighQuality, contentDescription = null) },
                    modifier = Modifier.clickable { activeDialog = SettingsDialogKind.JPEG_QUALITY },
                )
            }

            item {
                ListItem(
                    headlineContent = { Text("Guardar RAW (DNG)") },
                    supportingContent = { Text(state.rawMode.label) },
                    leadingContent = { Icon(Icons.Rounded.RawOn, contentDescription = null) },
                    modifier = Modifier.clickable { activeDialog = SettingsDialogKind.RAW_MODE },
                )
            }

            item {
                ListItem(
                    headlineContent = { Text("Estabilización / Auto-nivelado") },
                    supportingContent = { Text("Nivela automáticamente las imágenes al guardar") },
                    leadingContent = { Icon(Icons.Rounded.ScreenRotation, contentDescription = null) },
                    trailingContent = {
                        Switch(
                            checked = state.isAutoLevelEnabled,
                            onCheckedChange = bridge::onToggleAutoLevel,
                        )
                    },
                )
            }

            item {
                val gridLabel = gridOptions.firstOrNull { it.first == state.gridModeValue }?.second ?: "Ninguna"
                ListItem(
                    headlineContent = { Text("Cuadrícula del visor") },
                    supportingContent = { Text(gridLabel) },
                    leadingContent = { Icon(Icons.Rounded.GridOn, contentDescription = null) },
                    modifier = Modifier.clickable { activeDialog = SettingsDialogKind.GRID_MODE },
                )
            }

            item { HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant) }
            item { SettingsSectionHeader("Video") }

            if (state.videoQualityOptions.isNotEmpty()) {
                val qualityLabel = state.videoQualityOptions
                    .firstOrNull { it.first == state.videoQualityValue }
                    ?.second ?: state.videoQualityOptions.first().second
                item {
                    ListItem(
                        headlineContent = { Text("Resolución de video") },
                        supportingContent = { Text(qualityLabel) },
                        leadingContent = { Icon(Icons.Rounded.Videocam, contentDescription = null) },
                        modifier = Modifier.clickable { activeDialog = SettingsDialogKind.VIDEO_RESOLUTION },
                    )
                }
            }

            item {
                val fpsLabel = fpsOptions.firstOrNull { it.first == state.videoFpsValue }?.second ?: "Automático"
                ListItem(
                    headlineContent = { Text("Tasa de fotogramas") },
                    supportingContent = { Text(fpsLabel) },
                    leadingContent = { Icon(Icons.Rounded.SlowMotionVideo, contentDescription = null) },
                    modifier = Modifier.clickable { activeDialog = SettingsDialogKind.VIDEO_FPS },
                )
            }

            item {
                ListItem(
                    headlineContent = { Text("Grabar audio") },
                    supportingContent = { Text("Captura sonido con el micrófono durante el video") },
                    leadingContent = { Icon(Icons.Rounded.Mic, contentDescription = null) },
                    trailingContent = {
                        Switch(
                            checked = state.recordAudioEnabled,
                            onCheckedChange = bridge::setRecordAudio,
                        )
                    },
                )
            }

            item { HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant) }
            item { SettingsSectionHeader("Acerca de") }

            item {
                ListItem(
                    headlineContent = { Text("Cámara M3 · Pre 2 (Pixel UI)") },
                    supportingContent = { Text("Basado en Open Camera (Mark Harman) · Licencia GPL-3.0") },
                    leadingContent = { Icon(Icons.Rounded.Info, contentDescription = null) },
                    modifier = Modifier.clickable { activeDialog = SettingsDialogKind.ABOUT },
                )
            }
        }
    }

    when (activeDialog) {
        SettingsDialogKind.JPEG_QUALITY -> {
            var tempQuality by remember(state.jpegQuality) { mutableIntStateOf(state.jpegQuality) }
            AlertDialog(
                onDismissRequest = { activeDialog = null },
                title = { Text("Calidad JPEG") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "$tempQuality%",
                            style = MaterialTheme.typography.titleMedium.tabular(),
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Slider(
                            value = tempQuality.toFloat(),
                            onValueChange = { tempQuality = it.roundToInt() },
                            valueRange = 50f..100f,
                        )
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            bridge.setJpegQuality(tempQuality)
                            activeDialog = null
                        },
                    ) { Text("Guardar") }
                },
                dismissButton = {
                    TextButton(onClick = { activeDialog = null }) { Text("Cancelar") }
                },
            )
        }
        SettingsDialogKind.RAW_MODE -> {
            SingleChoiceSettingsDialog(
                title = "Guardar RAW (DNG)",
                options = RawCaptureMode.entries.map { it to it.label },
                selected = state.rawMode,
                onSelect = {
                    bridge.setRawMode(it)
                    activeDialog = null
                },
                onDismiss = { activeDialog = null },
            )
        }
        SettingsDialogKind.GRID_MODE -> {
            SingleChoiceSettingsDialog(
                title = "Cuadrícula del visor",
                options = gridOptions,
                selected = state.gridModeValue,
                onSelect = {
                    bridge.setGridMode(it)
                    activeDialog = null
                },
                onDismiss = { activeDialog = null },
            )
        }
        SettingsDialogKind.VIDEO_RESOLUTION -> {
            SingleChoiceSettingsDialog(
                title = "Resolución de video",
                options = state.videoQualityOptions,
                selected = state.videoQualityValue,
                onSelect = {
                    bridge.setVideoQuality(it)
                    activeDialog = null
                },
                onDismiss = { activeDialog = null },
            )
        }
        SettingsDialogKind.VIDEO_FPS -> {
            SingleChoiceSettingsDialog(
                title = "Tasa de fotogramas",
                options = fpsOptions,
                selected = state.videoFpsValue,
                onSelect = {
                    bridge.setVideoFps(it)
                    activeDialog = null
                },
                onDismiss = { activeDialog = null },
            )
        }
        SettingsDialogKind.ABOUT -> {
            AlertDialog(
                onDismissRequest = { activeDialog = null },
                title = { Text("Cámara M3") },
                text = {
                    Text(
                        "Fork moderno de Open Camera rediseñado 100% bajo Material Design 3 en Jetpack Compose, " +
                            "conservando el motor nativo Camera2 API y soporte RAW/DNG.\n\n" +
                            "Créditos originales: Mark Harman (Open Camera, GPL-3.0).",
                    )
                },
                confirmButton = {
                    TextButton(onClick = { activeDialog = null }) { Text("Cerrar") }
                },
            )
        }
        null -> Unit
    }
}

@Composable
private fun SettingsSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
    )
}

@Composable
private fun <T> SingleChoiceSettingsDialog(
    title: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                options.forEach { (value, label) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(value) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        RadioButton(
                            selected = value == selected,
                            onClick = { onSelect(value) },
                        )
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Cerrar") }
        },
    )
}
