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
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.CameraEnhance
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.Exposure
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.HorizontalRule
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PhotoSizeSelectLarge
import androidx.compose.material.icons.rounded.RawOn
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.SettingsApplications
import androidx.compose.material.icons.rounded.SlowMotionVideo
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import net.sourceforge.opencamera.ui.camera.CameraUiBridge
import net.sourceforge.opencamera.ui.camera.CameraUiState
import net.sourceforge.opencamera.ui.camera.RawCaptureMode
import net.sourceforge.opencamera.ai.ReplicateModel
import net.sourceforge.opencamera.ui.theme.tabular
import kotlin.math.roundToInt

private enum class SettingsDialogKind {
    VOLUME_KEYS,
    TIMER,
    REPEAT_MODE,
    JPEG_QUALITY,
    RAW_MODE,
    PHOTO_MODE,
    VIDEO_RESOLUTION,
    VIDEO_FPS,
    VIDEO_BITRATE,
    VIDEO_FORMAT,
    AUDIO_SOURCE,
    GRID_MODE,
    HISTOGRAM_MODE,
    PEAKING_COLOR,
    ZEBRA_STRIPES,
    FILE_PREFIX,
    ABOUT,
    AI_PROVIDER,
    AI_MODEL,
}

/** Pantalla completa de configuracion Material Design 3 con todas las categorias de Open Camera. */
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

    val volumeOptions = remember {
        listOf(
            "volume_take_photo" to "Disparar foto / grabar video",
            "volume_focus" to "Enfocar",
            "volume_zoom" to "Zoom (+/-)",
            "volume_exposure" to "Compensación de exposición",
            "volume_auto_stabilise" to "Alternar auto-nivelado",
            "volume_nothing" to "Volumen del sistema",
        )
    }

    val timerOptions = remember {
        listOf(0L to "Desactivado", 3L to "3 segundos", 5L to "5 segundos", 10L to "10 segundos")
    }

    val repeatOptions = remember {
        listOf(
            "1" to "Desactivado (1 foto)",
            "2" to "2x",
            "3" to "3x",
            "5" to "5x",
            "10" to "10x",
            "20" to "20x",
            "unlimited" to "Ilimitado",
        )
    }

    val photoModeOptions = remember {
        listOf(
            "preference_photo_mode_std" to "Estándar",
            "preference_photo_mode_dro" to "DRO (Optimización de rango dinámico)",
            "preference_photo_mode_hdr" to "HDR",
            "preference_photo_mode_expo_bracketing" to "Bracketing de exposición",
        )
    }

    val fpsOptions = remember {
        listOf("default" to "Automático", "30" to "30 FPS", "60" to "60 FPS")
    }

    val bitrateOptions = remember {
        listOf(
            "default" to "Automático",
            "5000000" to "5 Mbps",
            "10000000" to "10 Mbps",
            "20000000" to "20 Mbps",
            "50000000" to "50 Mbps",
            "100000000" to "100 Mbps",
        )
    }

    val formatOptions = remember {
        listOf(
            "preference_video_output_format_default" to "Automático (MP4 H.264)",
            "preference_video_output_format_mpeg4_h264" to "MPEG-4 H.264",
            "preference_video_output_format_mpeg4_hevc" to "MPEG-4 H.265 (HEVC)",
        )
    }

    val audioSourceOptions = remember {
        listOf(
            "audio_src_camcorder" to "Micrófono de videocámara",
            "audio_src_mic" to "Micrófono estándar",
            "audio_src_default" to "Predeterminado del sistema",
            "audio_src_unprocessed" to "Sin procesar",
        )
    }

    val gridOptions = remember {
        listOf(
            "preference_grid_none" to "Ninguna",
            "preference_grid_3x3" to "Regla de tercios (3x3)",
            "preference_grid_4x2" to "4x2",
            "preference_grid_phi_3x3" to "Áurea (Phi 3x3)",
            "preference_grid_crosshair" to "Cruz central",
        )
    }

    val histogramOptions = remember {
        listOf(
            "preference_histogram_off" to "Apagado",
            "preference_histogram_rgb" to "RGB en vivo",
            "preference_histogram_luminance" to "Luminancia",
        )
    }

    val peakingColorOptions = remember {
        listOf(
            "#f44336" to "Rojo",
            "#14e715" to "Verde",
            "#2196f3" to "Azul",
            "#ffeb3b" to "Amarillo",
            "#9c27b0" to "Morado",
            "#ffffff" to "Blanco",
        )
    }

    val zebraOptions = remember {
        listOf(
            "0" to "Apagado",
            "179" to "70%",
            "204" to "80%",
            "230" to "90%",
            "242" to "95%",
            "255" to "100%",
        )
    }

    val aiProviderOptions = remember {
        listOf(
            "disabled" to "Desactivado",
            "gemini" to "Google Gemini",
            "replicate" to "Replicate",
        )
    }

    val aiModelOptions = remember {
        ReplicateModel.entries.map { it.name to it.label }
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
            // --- CONTROLES DE CAMARA ---
            item { SettingsSectionHeader("Controles de cámara") }

            if (state.supportsCamera2) {
                item {
                    ListItem(
                        headlineContent = { Text("Activar Camera2 API") },
                        supportingContent = { Text("Habilita controles manuales, RAW y enfoque preciso") },
                        leadingContent = { Icon(Icons.Rounded.CameraEnhance, contentDescription = null) },
                        trailingContent = {
                            Switch(checked = state.useCamera2Api, onCheckedChange = bridge::setUseCamera2)
                        },
                    )
                }
            }

            item {
                ListItem(
                    headlineContent = { Text("Detección de rostros") },
                    supportingContent = { Text("Prioriza enfoque y exposición en rostros") },
                    leadingContent = { Icon(Icons.Rounded.Face, contentDescription = null) },
                    trailingContent = {
                        Switch(checked = state.faceDetectionEnabled, onCheckedChange = bridge::setFaceDetection)
                    },
                )
            }

            item {
                ListItem(
                    headlineContent = { Text("Sonido de obturador") },
                    supportingContent = { Text("Reproduce un sonido al tomar fotografías") },
                    leadingContent = { Icon(Icons.Rounded.VolumeUp, contentDescription = null) },
                    trailingContent = {
                        Switch(checked = state.shutterSoundEnabled, onCheckedChange = bridge::setShutterSound)
                    },
                )
            }

            item {
                val volLabel = volumeOptions.firstOrNull { it.first == state.volumeKeysMode }?.second ?: "Disparar foto"
                ListItem(
                    headlineContent = { Text("Botones de volumen") },
                    supportingContent = { Text(volLabel) },
                    leadingContent = { Icon(Icons.Rounded.Tune, contentDescription = null) },
                    modifier = Modifier.clickable { activeDialog = SettingsDialogKind.VOLUME_KEYS },
                )
            }

            item {
                val timerLabel = timerOptions.firstOrNull { it.first == state.timerPrefSeconds }?.second
                    ?: "${state.timerPrefSeconds}s"
                ListItem(
                    headlineContent = { Text("Temporizador") },
                    supportingContent = { Text(timerLabel, style = MaterialTheme.typography.bodyMedium.tabular()) },
                    leadingContent = { Icon(Icons.Rounded.Timer, contentDescription = null) },
                    modifier = Modifier.clickable { activeDialog = SettingsDialogKind.TIMER },
                )
            }

            item {
                val repeatLabel = repeatOptions.firstOrNull { it.first == state.repeatMode }?.second ?: state.repeatMode
                ListItem(
                    headlineContent = { Text("Modo ráfaga / repetición") },
                    supportingContent = { Text(repeatLabel) },
                    leadingContent = { Icon(Icons.Rounded.Repeat, contentDescription = null) },
                    modifier = Modifier.clickable { activeDialog = SettingsDialogKind.REPEAT_MODE },
                )
            }

            item {
                ListItem(
                    headlineContent = { Text("Modo Demo UI") },
                    supportingContent = { Text("Visor simulado para pruebas sin sensor físico (Waydroid)") },
                    leadingContent = { Icon(Icons.Rounded.Science, contentDescription = null) },
                    trailingContent = {
                        Switch(checked = state.isDemoMode, onCheckedChange = bridge::setDemoModeEnabled)
                    },
                )
            }

            // --- FOTOGRAFIA ---
            item { HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant) }
            item { SettingsSectionHeader("Fotografía") }

            item {
                ListItem(
                    headlineContent = { Text("Calidad JPEG") },
                    supportingContent = {
                        Text("${state.jpegQuality}%", style = MaterialTheme.typography.bodyMedium.tabular())
                    },
                    leadingContent = { Icon(Icons.Rounded.HighQuality, contentDescription = null) },
                    modifier = Modifier.clickable { activeDialog = SettingsDialogKind.JPEG_QUALITY },
                )
            }

            item {
                ListItem(
                    headlineContent = { Text("Nitidez natural") },
                    supportingContent = { Text("Reduce el sobreenfoque artificial si la cámara lo admite") },
                    leadingContent = { Icon(Icons.Rounded.CameraEnhance, contentDescription = null) },
                    trailingContent = {
                        Switch(
                            checked = state.naturalSharpnessEnabled,
                            onCheckedChange = bridge::setNaturalSharpness,
                        )
                    },
                )
            }

            item {
                ListItem(
                    headlineContent = { Text("Formato de imagen") },
                    supportingContent = { Text(state.rawMode.label) },
                    leadingContent = { Icon(Icons.Rounded.RawOn, contentDescription = null) },
                    modifier = Modifier.clickable { activeDialog = SettingsDialogKind.RAW_MODE },
                )
            }

            item {
                val modeLabel = photoModeOptions.firstOrNull { it.first == state.photoModeValue }?.second ?: "Estándar"
                ListItem(
                    headlineContent = { Text("Modo de procesamiento") },
                    supportingContent = { Text(modeLabel) },
                    leadingContent = { Icon(Icons.Rounded.AutoAwesome, contentDescription = null) },
                    modifier = Modifier.clickable { activeDialog = SettingsDialogKind.PHOTO_MODE },
                )
            }

            item {
                ListItem(
                    headlineContent = { Text("Estabilización / Auto-nivelado") },
                    supportingContent = { Text("Nivela automáticamente las imágenes al guardar") },
                    leadingContent = { Icon(Icons.Rounded.ScreenRotation, contentDescription = null) },
                    trailingContent = {
                        Switch(checked = state.isAutoLevelEnabled, onCheckedChange = bridge::onToggleAutoLevel)
                    },
                )
            }

            item {
                ListItem(
                    headlineContent = { Text("Estampado de fecha y hora") },
                    supportingContent = { Text("Graba fecha y hora sobre las fotografías") },
                    leadingContent = { Icon(Icons.Rounded.TextFields, contentDescription = null) },
                    trailingContent = {
                        Switch(checked = state.stampEnabled, onCheckedChange = bridge::setStampEnabled)
                    },
                )
            }

            // --- VIDEO ---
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
                val bitrateLabel = bitrateOptions.firstOrNull { it.first == state.videoBitrateValue }?.second
                    ?: "${state.videoBitrateValue} bps"
                ListItem(
                    headlineContent = { Text("Bitrate de video") },
                    supportingContent = { Text(bitrateLabel, style = MaterialTheme.typography.bodyMedium.tabular()) },
                    leadingContent = { Icon(Icons.Rounded.Speed, contentDescription = null) },
                    modifier = Modifier.clickable { activeDialog = SettingsDialogKind.VIDEO_BITRATE },
                )
            }

            item {
                val fmtLabel = formatOptions.firstOrNull { it.first == state.videoFormatValue }?.second ?: "Automático"
                ListItem(
                    headlineContent = { Text("Códec de video") },
                    supportingContent = { Text(fmtLabel) },
                    leadingContent = { Icon(Icons.Rounded.PhotoSizeSelectLarge, contentDescription = null) },
                    modifier = Modifier.clickable { activeDialog = SettingsDialogKind.VIDEO_FORMAT },
                )
            }

            item {
                ListItem(
                    headlineContent = { Text("Grabar audio") },
                    supportingContent = { Text("Captura sonido con el micrófono durante el video") },
                    leadingContent = { Icon(Icons.Rounded.Mic, contentDescription = null) },
                    trailingContent = {
                        Switch(checked = state.recordAudioEnabled, onCheckedChange = bridge::setRecordAudio)
                    },
                )
            }

            if (state.recordAudioEnabled) {
                val srcLabel = audioSourceOptions.firstOrNull { it.first == state.recordAudioSourceValue }?.second
                    ?: "Micrófono de videocámara"
                item {
                    ListItem(
                        headlineContent = { Text("Fuente de micrófono") },
                        supportingContent = { Text(srcLabel) },
                        leadingContent = { Icon(Icons.Rounded.Mic, contentDescription = null) },
                        modifier = Modifier.clickable { activeDialog = SettingsDialogKind.AUDIO_SOURCE },
                    )
                }
            }

            item {
                ListItem(
                    headlineContent = { Text("Flash continuo en video") },
                    supportingContent = { Text("Permite mantener la linterna encendida al grabar") },
                    leadingContent = { Icon(Icons.Rounded.FlashlightOn, contentDescription = null) },
                    trailingContent = {
                        Switch(checked = state.videoFlashEnabled, onCheckedChange = bridge::setVideoFlash)
                    },
                )
            }

            // --- VISOR Y ASISTENTES GUI ---
            item { HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant) }
            item { SettingsSectionHeader("Visor y Asistentes GUI") }

            item {
                val gridLabel = gridOptions.firstOrNull { it.first == state.gridModeValue }?.second ?: "Ninguna"
                ListItem(
                    headlineContent = { Text("Cuadrícula") },
                    supportingContent = { Text(gridLabel) },
                    leadingContent = { Icon(Icons.Rounded.GridOn, contentDescription = null) },
                    modifier = Modifier.clickable { activeDialog = SettingsDialogKind.GRID_MODE },
                )
            }

            item {
                ListItem(
                    headlineContent = { Text("Nivel de horizonte") },
                    supportingContent = { Text("Muestra línea guía de inclinación") },
                    leadingContent = { Icon(Icons.Rounded.HorizontalRule, contentDescription = null) },
                    trailingContent = {
                        Switch(checked = state.isHorizonLevelEnabled, onCheckedChange = bridge::onToggleHorizonLevel)
                    },
                )
            }

            item {
                val histLabel = histogramOptions.firstOrNull { it.first == state.histogramModeValue }?.second ?: "Apagado"
                ListItem(
                    headlineContent = { Text("Histograma en vivo") },
                    supportingContent = { Text(histLabel) },
                    leadingContent = { Icon(Icons.Rounded.BarChart, contentDescription = null) },
                    modifier = Modifier.clickable { activeDialog = SettingsDialogKind.HISTOGRAM_MODE },
                )
            }

            item {
                ListItem(
                    headlineContent = { Text("Focus Peaking") },
                    supportingContent = { Text("Resalta los bordes enfocados en tiempo real") },
                    leadingContent = { Icon(Icons.Rounded.CenterFocusStrong, contentDescription = null) },
                    trailingContent = {
                        Switch(checked = state.isFocusPeakingEnabled, onCheckedChange = bridge::onToggleFocusPeaking)
                    },
                )
            }

            if (state.isFocusPeakingEnabled) {
                val colorLabel = peakingColorOptions.firstOrNull { it.first == state.focusPeakingColorValue }?.second
                    ?: state.focusPeakingColorValue
                item {
                    ListItem(
                        headlineContent = { Text("Color de Focus Peaking") },
                        supportingContent = { Text(colorLabel) },
                        leadingContent = { Icon(Icons.Rounded.ColorLens, contentDescription = null) },
                        modifier = Modifier.clickable { activeDialog = SettingsDialogKind.PEAKING_COLOR },
                    )
                }
            }

            item {
                val zebraLabel = zebraOptions.firstOrNull { it.first == state.zebraStripesValue }?.second ?: "Apagado"
                ListItem(
                    headlineContent = { Text("Cebras de sobreexposición") },
                    supportingContent = { Text(zebraLabel, style = MaterialTheme.typography.bodyMedium.tabular()) },
                    leadingContent = { Icon(Icons.Rounded.Exposure, contentDescription = null) },
                    modifier = Modifier.clickable { activeDialog = SettingsDialogKind.ZEBRA_STRIPES },
                )
            }

            item {
                ListItem(
                    headlineContent = { Text("Mostrar batería") },
                    leadingContent = { Icon(Icons.Rounded.BatteryStd, contentDescription = null) },
                    trailingContent = {
                        Switch(checked = state.showBatteryEnabled, onCheckedChange = bridge::setShowBattery)
                    },
                )
            }

            item {
                ListItem(
                    headlineContent = { Text("Mostrar memoria libre") },
                    leadingContent = { Icon(Icons.Rounded.Storage, contentDescription = null) },
                    trailingContent = {
                        Switch(checked = state.showFreeMemoryEnabled, onCheckedChange = bridge::setShowFreeMemory)
                    },
                )
            }

            item {
                ListItem(
                    headlineContent = { Text("Mostrar ángulo en vivo") },
                    leadingContent = { Icon(Icons.Rounded.ScreenRotation, contentDescription = null) },
                    trailingContent = {
                        Switch(checked = state.showAngleEnabled, onCheckedChange = bridge::setShowAngle)
                    },
                )
            }

            // --- ALMACENAMIENTO Y UBICACION ---
            item { HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant) }
            item { SettingsSectionHeader("Almacenamiento y Ubicación") }

            item {
                ListItem(
                    headlineContent = { Text("Guardar ubicación GPS (Geotagging)") },
                    supportingContent = { Text("Incrusta coordenadas en los metadatos EXIF") },
                    leadingContent = { Icon(Icons.Rounded.LocationOn, contentDescription = null) },
                    trailingContent = {
                        Switch(checked = state.geotaggingEnabled, onCheckedChange = bridge::setGeotagging)
                    },
                )
            }

            item {
                ListItem(
                    headlineContent = { Text("Prefijo de nombre de archivo") },
                    supportingContent = { Text(state.savePhotoPrefix) },
                    leadingContent = { Icon(Icons.Rounded.TextFields, contentDescription = null) },
                    modifier = Modifier.clickable { activeDialog = SettingsDialogKind.FILE_PREFIX },
                )
            }

            item {
                ListItem(
                    headlineContent = { Text("Carpeta de guardado") },
                    supportingContent = { Text(state.saveFolderDisplay) },
                    leadingContent = { Icon(Icons.Rounded.Folder, contentDescription = null) },
                    modifier = Modifier.clickable { bridge.onOpenSaveFolderChooser() },
                )
            }

            item { HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant) }
            item { SettingsSectionHeader("IA y Nube") }

            item {
                val providerLabel = aiProviderOptions.firstOrNull { it.first == state.aiProvider }?.second
                    ?: "Desactivado"
                ListItem(
                    headlineContent = { Text("Proveedor de IA") },
                    supportingContent = { Text(providerLabel) },
                    leadingContent = { Icon(Icons.Rounded.AutoAwesome, contentDescription = null) },
                    modifier = Modifier.clickable { activeDialog = SettingsDialogKind.AI_PROVIDER },
                )
            }

            item {
                OutlinedTextField(
                    value = state.aiApiKey,
                    onValueChange = bridge::setAiApiKey,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    label = { Text("API Key") },
                    supportingText = { Text("Se cifra con Android Keystore y no se guarda en texto plano.") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                )
            }

            item {
                ListItem(
                    headlineContent = { Text("Mejora automática solo por Wi-Fi") },
                    supportingContent = { Text("Envía la foto a Replicate únicamente con Wi-Fi activo") },
                    leadingContent = { Icon(Icons.Rounded.AutoAwesome, contentDescription = null) },
                    trailingContent = {
                        Switch(
                            checked = state.aiAutoEnhanceWifiOnly,
                            onCheckedChange = bridge::setAiAutoEnhanceWifiOnly,
                        )
                    },
                )
            }

            item {
                val modelLabel = aiModelOptions.firstOrNull { it.first == state.aiModel }?.second
                    ?: aiModelOptions.first().second
                ListItem(
                    headlineContent = { Text("Modelo Replicate") },
                    supportingContent = { Text(modelLabel) },
                    leadingContent = { Icon(Icons.Rounded.Science, contentDescription = null) },
                    modifier = Modifier.clickable { activeDialog = SettingsDialogKind.AI_MODEL },
                )
            }

            // --- PUENTE DIRECTO A AJUSTES COMPLETOS DE SISTEMA (MyPreferenceFragment) ---
            item { HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant) }
            item {
                Surface(
                    onClick = bridge::onOpenLegacyAdvancedSettings,
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                ) {
                    ListItem(
                        headlineContent = {
                            Text(
                                text = "Todos los ajustes avanzados (Open Camera)",
                                style = MaterialTheme.typography.titleSmall,
                            )
                        },
                        supportingContent = {
                            Text("Abre el árbol completo de preferencias nativas de Open Camera")
                        },
                        leadingContent = {
                            Icon(Icons.Rounded.SettingsApplications, contentDescription = null)
                        },
                        trailingContent = {
                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null)
                        },
                        colors = ListItemDefaults.colors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            headlineColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            supportingColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                            leadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            trailingIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        ),
                    )
                }
            }

            // --- ACERCA DE ---
            item {
                ListItem(
                    headlineContent = { Text("Cámara M3 · Beta 1.4") },
                    supportingContent = { Text("Basado en Open Camera (Mark Harman) · Licencia GPL-3.0") },
                    leadingContent = { Icon(Icons.Rounded.Info, contentDescription = null) },
                    modifier = Modifier
                        .clickable { activeDialog = SettingsDialogKind.ABOUT }
                        .padding(bottom = 16.dp),
                )
            }
        }
    }

    when (activeDialog) {
        SettingsDialogKind.VOLUME_KEYS -> SingleChoiceSettingsDialog(
            title = "Botones de volumen",
            options = volumeOptions,
            selected = state.volumeKeysMode,
            onSelect = { bridge.setVolumeKeysMode(it); activeDialog = null },
            onDismiss = { activeDialog = null },
        )
        SettingsDialogKind.TIMER -> SingleChoiceSettingsDialog(
            title = "Temporizador",
            options = timerOptions,
            selected = state.timerPrefSeconds,
            onSelect = { bridge.onSelectTimerSeconds(it); activeDialog = null },
            onDismiss = { activeDialog = null },
        )
        SettingsDialogKind.REPEAT_MODE -> SingleChoiceSettingsDialog(
            title = "Modo ráfaga / repetición",
            options = repeatOptions,
            selected = state.repeatMode,
            onSelect = { bridge.setRepeatMode(it); activeDialog = null },
            onDismiss = { activeDialog = null },
        )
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
                            valueRange = 1f..100f,
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = { bridge.setJpegQuality(tempQuality); activeDialog = null }) {
                        Text("Guardar")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { activeDialog = null }) { Text("Cancelar") }
                },
            )
        }
        SettingsDialogKind.RAW_MODE -> SingleChoiceSettingsDialog(
            title = "Formato de imagen",
            options = RawCaptureMode.entries.map { it to it.label },
            selected = state.rawMode,
            onSelect = { bridge.setRawMode(it); activeDialog = null },
            onDismiss = { activeDialog = null },
        )
        SettingsDialogKind.PHOTO_MODE -> SingleChoiceSettingsDialog(
            title = "Modo de procesamiento",
            options = photoModeOptions,
            selected = state.photoModeValue,
            onSelect = { bridge.setPhotoModeValue(it); activeDialog = null },
            onDismiss = { activeDialog = null },
        )
        SettingsDialogKind.VIDEO_RESOLUTION -> SingleChoiceSettingsDialog(
            title = "Resolución de video",
            options = state.videoQualityOptions,
            selected = state.videoQualityValue,
            onSelect = { bridge.setVideoQuality(it); activeDialog = null },
            onDismiss = { activeDialog = null },
        )
        SettingsDialogKind.VIDEO_FPS -> SingleChoiceSettingsDialog(
            title = "Tasa de fotogramas",
            options = fpsOptions,
            selected = state.videoFpsValue,
            onSelect = { bridge.setVideoFps(it); activeDialog = null },
            onDismiss = { activeDialog = null },
        )
        SettingsDialogKind.VIDEO_BITRATE -> SingleChoiceSettingsDialog(
            title = "Bitrate de video",
            options = bitrateOptions,
            selected = state.videoBitrateValue,
            onSelect = { bridge.setVideoBitrate(it); activeDialog = null },
            onDismiss = { activeDialog = null },
        )
        SettingsDialogKind.VIDEO_FORMAT -> SingleChoiceSettingsDialog(
            title = "Códec de video",
            options = formatOptions,
            selected = state.videoFormatValue,
            onSelect = { bridge.setVideoFormat(it); activeDialog = null },
            onDismiss = { activeDialog = null },
        )
        SettingsDialogKind.AUDIO_SOURCE -> SingleChoiceSettingsDialog(
            title = "Fuente de micrófono",
            options = audioSourceOptions,
            selected = state.recordAudioSourceValue,
            onSelect = { bridge.setRecordAudioSource(it); activeDialog = null },
            onDismiss = { activeDialog = null },
        )
        SettingsDialogKind.GRID_MODE -> SingleChoiceSettingsDialog(
            title = "Cuadrícula del visor",
            options = gridOptions,
            selected = state.gridModeValue,
            onSelect = { bridge.setGridMode(it); activeDialog = null },
            onDismiss = { activeDialog = null },
        )
        SettingsDialogKind.HISTOGRAM_MODE -> SingleChoiceSettingsDialog(
            title = "Histograma en vivo",
            options = histogramOptions,
            selected = state.histogramModeValue,
            onSelect = { bridge.setHistogramMode(it); activeDialog = null },
            onDismiss = { activeDialog = null },
        )
        SettingsDialogKind.PEAKING_COLOR -> SingleChoiceSettingsDialog(
            title = "Color de Focus Peaking",
            options = peakingColorOptions,
            selected = state.focusPeakingColorValue,
            onSelect = { bridge.setFocusPeakingColor(it); activeDialog = null },
            onDismiss = { activeDialog = null },
        )
        SettingsDialogKind.ZEBRA_STRIPES -> SingleChoiceSettingsDialog(
            title = "Cebras de sobreexposición",
            options = zebraOptions,
            selected = state.zebraStripesValue,
            onSelect = { bridge.setZebraStripes(it); activeDialog = null },
            onDismiss = { activeDialog = null },
        )
        SettingsDialogKind.FILE_PREFIX -> {
            var tempPrefix by remember(state.savePhotoPrefix) { mutableStateOf(state.savePhotoPrefix) }
            AlertDialog(
                onDismissRequest = { activeDialog = null },
                title = { Text("Prefijo de archivo") },
                text = {
                    OutlinedTextField(
                        value = tempPrefix,
                        onValueChange = { tempPrefix = it },
                        singleLine = true,
                        label = { Text("Prefijo") },
                    )
                },
                confirmButton = {
                    TextButton(onClick = { bridge.setSavePhotoPrefix(tempPrefix); activeDialog = null }) {
                        Text("Guardar")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { activeDialog = null }) { Text("Cancelar") }
                },
            )
        }
        SettingsDialogKind.ABOUT -> AlertDialog(
            onDismissRequest = { activeDialog = null },
            title = { Text("Cámara M3") },
            text = {
                Text(
                    "Fork moderno de Open Camera rediseñado 100% bajo Material Design 3 en Jetpack Compose, " +
                        "conservando el motor nativo Camera2 API, soporte RAW/DNG y todas las preferencias originales.\n\n" +
                        "Créditos originales: Mark Harman (Open Camera, GPL-3.0).",
                )
                SettingsDialogKind.AI_PROVIDER -> SingleChoiceSettingsDialog(
                    title = "Proveedor de IA",
                    options = aiProviderOptions,
                    selected = state.aiProvider,
                    onSelect = { bridge.setAiProvider(it); activeDialog = null },
                    onDismiss = { activeDialog = null },
                )
                SettingsDialogKind.AI_MODEL -> SingleChoiceSettingsDialog(
                    title = "Modelo de restauración",
                    options = aiModelOptions,
                    selected = state.aiModel,
                    onSelect = { bridge.setAiModel(it); activeDialog = null },
                    onDismiss = { activeDialog = null },
                )
            },
            confirmButton = {
                TextButton(onClick = { activeDialog = null }) { Text("Cerrar") }
            },
        )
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
            LazyColumn {
                items(options.size) { index ->
                    val (value, label) = options[index]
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
