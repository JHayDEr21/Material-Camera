package net.sourceforge.opencamera.ui.camera

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap

enum class PixelCameraMode(val label: String) {
    PORTRAIT("Retrato"),
    PHOTO("Foto"),
    PRO("Pro"),
    NIGHT("Noche"),
    PANORAMA("Panorámica"),
}

enum class ProParameter(val shortLabel: String) {
    EV("Brillo"),
    ISO("ISO"),
    SHUTTER("Obturación"),
    FOCUS("Enfoque"),
    WB("WB"),
}

enum class RawCaptureMode(val label: String, val prefValue: String) {
    OFF("JPG", "preference_raw_no"),
    JPEG_AND_DNG("RAW+JPG", "preference_raw_yes"),
    DNG_ONLY("RAW", "preference_raw_only"),
}

enum class AspectRatioOption(val label: String) {
    RATIO_1_1("1:1"),
    RATIO_4_3("4:3"),
    RATIO_3_2("3:2"),
    RATIO_16_9("16:9"),
    RATIO_21_9("21:9"),
    RATIO_FULL("Full"),
}

@Immutable
data class CameraUiState(
    val cameraReady: Boolean = false,
    val isDemoMode: Boolean = false,
    val demoExposureEv: Float = 0f,
    val demoZoom: Float = 1f,
    val demoKelvin: Int = 5500,
    val demoFlashPulse: Int = 0,
    val cameraSwitchPulse: Int = 0,

    // Modos y bandejas Pixel Camera 9
    val isVideoMode: Boolean = false,
    val selectedPixelMode: PixelCameraMode = PixelCameraMode.PHOTO,
    val isProTrayVisible: Boolean = false,
    val activeProParameter: ProParameter = ProParameter.EV,
    val isQuickSettingsOpen: Boolean = false,
    val isFullSettingsOpen: Boolean = false,
    val isZoomRulerExpanded: Boolean = false,
    val isDeviceSteady: Boolean = false,

    // Hardware y capacidades
    val hasMultipleCameras: Boolean = false,
    val isFrontCamera: Boolean = false,
    val supportsFlash: Boolean = false,
    val currentFlashValue: String = "flash_off",
    val supportedFlashValues: List<String> = emptyList(),
    val supportsRaw: Boolean = false,
    val rawMode: RawCaptureMode = RawCaptureMode.OFF,
    val supportsHdr: Boolean = false,
    val isHdrEnabled: Boolean = false,
    val selectedAspectRatio: AspectRatioOption = AspectRatioOption.RATIO_4_3,
    val colorProfile: ColorProfile = ColorProfile.NATURAL,

    // Captura / video / temporizador
    val isRecording: Boolean = false,
    val isRecordingPaused: Boolean = false,
    val recordingDurationMs: Long = 0L,
    val isTimerActive: Boolean = false,
    val timerRemainingSeconds: Long = 0L,
    val timerPrefSeconds: Long = 0L,
    val isQueueFull: Boolean = false,
    val isSavingImage: Boolean = false,

    // Zoom
    val supportsZoom: Boolean = false,
    val zoomIndex: Int = 0,
    val maxZoomIndex: Int = 0,
    val zoomRatio: Float = 1.0f,
    val minZoomRatio: Float = 1.0f,
    val maxZoomRatio: Float = 1.0f,

    // Telemetria en vivo
    val liveIso: Int? = null,
    val liveExposureTimeNs: Long? = null,

    // Controles manuales Pro
    val supportsIsoRange: Boolean = false,
    val isManualIso: Boolean = false,
    val manualIso: Int = 100,
    val minIso: Int = 100,
    val maxIso: Int = 3200,

    val supportsExposureTime: Boolean = false,
    val manualExposureTimeNs: Long = 10_000_000L,
    val minExposureTimeNs: Long = 100_000L,
    val maxExposureTimeNs: Long = 1_000_000_000L,

    val supportsManualFocus: Boolean = false,
    val isManualFocus: Boolean = false,
    val focusDistance: Float = 0f,
    val minFocusDistance: Float = 0f,

    val supportsExposureComp: Boolean = false,
    val exposureComp: Int = 0,
    val minExposureComp: Int = 0,
    val maxExposureComp: Int = 0,
    val exposureStep: Float = 0.33f,

    val supportsManualWb: Boolean = false,
    val isManualWb: Boolean = false,
    val wbTemperature: Int = 5500,
    val minWbTemp: Int = 2000,
    val maxWbTemp: Int = 10000,

    // Ajustes rapidos (ModalBottomSheet)
    val isGridEnabled: Boolean = false,
    val isHorizonLevelEnabled: Boolean = false,
    val isHistogramEnabled: Boolean = false,
    val supportsHistogram: Boolean = false,
    val isFocusPeakingEnabled: Boolean = false,
    val supportsFocusPeaking: Boolean = false,
    val isAutoLevelEnabled: Boolean = false,
    val supportsAutoLevel: Boolean = false,

    // Ajustes completos (FullSettingsScreen - todas las categorias Open Camera)
    val supportsCamera2: Boolean = true,
    val useCamera2Api: Boolean = true,
    val faceDetectionEnabled: Boolean = false,
    val shutterSoundEnabled: Boolean = true,
    val volumeKeysMode: String = "volume_take_photo",
    val repeatMode: String = "1",
    val jpegQuality: Int = 90,
    val naturalSharpnessEnabled: Boolean = true,
    val photoModeValue: String = "preference_photo_mode_std",
    val stampEnabled: Boolean = false,
    val gridModeValue: String = "preference_grid_none",
    val histogramModeValue: String = "preference_histogram_off",
    val focusPeakingColorValue: String = "#14e715",
    val zebraStripesValue: String = "0",
    val showBatteryEnabled: Boolean = true,
    val showFreeMemoryEnabled: Boolean = true,
    val showAngleEnabled: Boolean = false,
    val videoQualityValue: String = "",
    val videoQualityOptions: List<Pair<String, String>> = emptyList(),
    val videoFpsValue: String = "default",
    val videoBitrateValue: String = "default",
    val videoFormatValue: String = "preference_video_output_format_default",
    val recordAudioEnabled: Boolean = true,
    val recordAudioSourceValue: String = "audio_src_camcorder",
    val videoFlashEnabled: Boolean = false,
    val geotaggingEnabled: Boolean = false,
    val savePhotoPrefix: String = "IMG_",
    val saveFolderDisplay: String = "OpenCamera",

    // Miniatura de galeria
    val galleryThumbnail: ImageBitmap? = null,
    val aiProvider: String = "disabled",
    val aiApiKey: String = "",
    val aiAutoEnhanceWifiOnly: Boolean = false,
    val aiModel: String = "REAL_ESRGAN",
    val isAiProcessing: Boolean = false,
    val isAiAnalyzing: Boolean = false,
    val latestPhotoUri: String? = null,
    val showAiEnhanceChip: Boolean = false,
    val statusBanner: String? = null,
)
