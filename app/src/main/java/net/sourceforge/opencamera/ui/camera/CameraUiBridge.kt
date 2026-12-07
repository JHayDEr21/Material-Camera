package net.sourceforge.opencamera.ui.camera

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ColorMatrix as AndroidColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect
import android.os.Build
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.preference.PreferenceManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.view.MotionEvent
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import net.sourceforge.opencamera.MainActivity
import net.sourceforge.opencamera.MyApplicationInterface
import net.sourceforge.opencamera.PreferenceKeys
import net.sourceforge.opencamera.R
import net.sourceforge.opencamera.ai.CloudAiEnhancer
import net.sourceforge.opencamera.ai.ReplicateModel
import net.sourceforge.opencamera.cameracontroller.CameraController
import net.sourceforge.opencamera.preview.ApplicationInterface
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Puente desacoplado entre el motor nativo de Open Camera y la UI Pixel Camera Material 3.
 */
class CameraUiBridge(
    private val activity: MainActivity,
) {
    private val _uiState = MutableStateFlow(CameraUiState())
    val uiState: StateFlow<CameraUiState> = _uiState.asStateFlow()

    private var lastTelemetryUptimeMs: Long = 0L
    private var demoTimerStartMs: Long = 0L
    private val demoHandler = Handler(Looper.getMainLooper())
    private var demoTimerRunnable: Runnable? = null
    private val aiScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var aiChipRunnable: Runnable? = null
    private var statusBannerJob: kotlinx.coroutines.Job? = null
    private val sensorManager = activity.getSystemService(SensorManager::class.java)
    private val accelerometer = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val gyroscope = sensorManager?.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
    private var accelerationStable = false
    private var rotationStable = false
    private var steadyMonitoring = false
    private val steadyListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            val values = event.values
            when (event.sensor.type) {
                Sensor.TYPE_ACCELEROMETER -> {
                    val magnitude = sqrt(values[0] * values[0] + values[1] * values[1] + values[2] * values[2])
                    accelerationStable = abs(magnitude - SensorManager.GRAVITY_EARTH) < 0.35f
                }
                Sensor.TYPE_GYROSCOPE -> {
                    val magnitude = sqrt(values[0] * values[0] + values[1] * values[1] + values[2] * values[2])
                    rotationStable = magnitude < 0.10f
                }
            }
            val hasSensor = accelerometer != null || gyroscope != null
            val steady = hasSensor &&
                (accelerometer == null || accelerationStable) &&
                (gyroscope == null || rotationStable)
            _uiState.update { it.copy(isDeviceSteady = steady) }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    fun startSteadyMonitoring() {
        if (steadyMonitoring || _uiState.value.selectedPixelMode != PixelCameraMode.NIGHT || _uiState.value.isVideoMode) return
        if (_uiState.value.isDemoMode) {
            _uiState.update { it.copy(isDeviceSteady = true) }
            return
        }
        val manager = sensorManager ?: return
        var registered = false
        accelerometer?.let {
            registered = manager.registerListener(steadyListener, it, SensorManager.SENSOR_DELAY_GAME) || registered
        }
        gyroscope?.let {
            registered = manager.registerListener(steadyListener, it, SensorManager.SENSOR_DELAY_GAME) || registered
        }
        steadyMonitoring = registered
        _uiState.update { it.copy(isDeviceSteady = false) }
    }

    fun stopSteadyMonitoring() {
        if (steadyMonitoring) {
            sensorManager?.unregisterListener(steadyListener)
            steadyMonitoring = false
        }
        _uiState.update { it.copy(isDeviceSteady = false) }
    }

    fun syncFromCamera() {
        val preview = activity.getPreview()
        val appInterface = activity.getApplicationInterface()
        val controller = preview?.getCameraController()
        val numCameras = preview?.getCameraControllerManager()?.getNumberOfCameras() ?: 0

        if (preview != null && (preview.openCameraFailed() || numCameras == 0) && controller == null) {
            enableDemoMode()
            return
        }
        if (_uiState.value.isDemoMode && controller == null) {
            syncSystemPreferencesOnly()
            return
        }
        if (preview == null || appInterface == null) return

        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        val isVideo = preview.isVideo()
        val isFront = controller?.getFacing() == CameraController.Facing.FACING_FRONT

        val rawPref = appInterface.getRawPref()
        val rawMode = when {
            rawPref == ApplicationInterface.RawPref.RAWPREF_JPEG_DNG && appInterface.isRawOnly() ->
                RawCaptureMode.DNG_ONLY
            rawPref == ApplicationInterface.RawPref.RAWPREF_JPEG_DNG ->
                RawCaptureMode.JPEG_AND_DNG
            else -> RawCaptureMode.OFF
        }

        val photoMode = appInterface.getPhotoMode()
        val isHdrEnabled = photoMode == MyApplicationInterface.PhotoMode.HDR
        val supportsHdr = activity.supportsHDR()

        val pixelMode = when {
            photoMode == MyApplicationInterface.PhotoMode.Panorama -> PixelCameraMode.PANORAMA
            photoMode == MyApplicationInterface.PhotoMode.NoiseReduction ||
                photoMode == MyApplicationInterface.PhotoMode.X_Night -> PixelCameraMode.NIGHT
            photoMode == MyApplicationInterface.PhotoMode.X_Bokeh -> PixelCameraMode.PORTRAIT
            _uiState.value.selectedPixelMode == PixelCameraMode.PRO -> PixelCameraMode.PRO
            _uiState.value.selectedPixelMode == PixelCameraMode.PORTRAIT -> PixelCameraMode.PORTRAIT
            else -> PixelCameraMode.PHOTO
        }

        val isoPref = appInterface.getISOPref() ?: CameraController.ISO_DEFAULT
        val isManualIso = preview.supportsISORange() && isoPref != CameraController.ISO_DEFAULT
        val minIso = if (preview.supportsISORange()) preview.getMinimumISO() else 100
        val maxIso = if (preview.supportsISORange()) preview.getMaximumISO().coerceAtLeast(minIso + 1) else 3200
        val currentIso = controller?.getISO()?.takeIf { it > 0 }
            ?: isoPref.toIntOrNull()
            ?: minIso

        val minExpNs = if (preview.supportsExposureTime()) preview.getMinimumExposureTime().coerceAtLeast(1L) else 100_000L
        val maxExpNs = if (preview.supportsExposureTime()) preview.getMaximumExposureTime().coerceAtLeast(minExpNs + 1L) else 1_000_000_000L
        val currentExpNs = controller?.getExposureTime()?.takeIf { it > 0L }
            ?: appInterface.getExposureTimePref().takeIf { it > 0L }
            ?: 10_000_000L

        val supportedFocus = preview.getSupportedFocusValues()
        val supportsManualFocus = preview.supportsFocus() &&
            preview.getMinimumFocusDistance() > 0f &&
            (supportedFocus?.contains("focus_mode_manual2") == true)
        val currentFocusValue = preview.getCurrentFocusValue()
        val isManualFocus = supportsManualFocus && currentFocusValue == "focus_mode_manual2"
        val currentFocusDist = controller?.getFocusDistance() ?: appInterface.getFocusDistancePref(false)

        val supportsManualWb = preview.supportsWhiteBalanceTemperature() &&
            (preview.getSupportedWhiteBalances()?.contains("manual") == true)
        val isManualWb = supportsManualWb && appInterface.getWhiteBalancePref() == "manual"
        val minWb = if (supportsManualWb) preview.getMinimumWhiteBalanceTemperature() else 2000
        val maxWb = if (supportsManualWb) preview.getMaximumWhiteBalanceTemperature().coerceAtLeast(minWb + 100) else 10000
        val currentWb = controller?.getWhiteBalanceTemperature()?.takeIf { it > 0 }
            ?: appInterface.getWhiteBalanceTemperaturePref().coerceIn(minWb, maxWb)

        val supportsZoom = preview.supportsZoom() && controller != null && preview.getMaxZoom() > 0
        val zoomIndex = if (supportsZoom) controller!!.getZoom() else 0
        val maxZoomIndex = if (supportsZoom) preview.getMaxZoom() else 0
        val zoomRatio = if (supportsZoom) preview.getZoomRatio() else 1.0f
        val minZoomRatio = if (supportsZoom) preview.getMinZoomRatio() else 1.0f
        val maxZoomRatio = if (supportsZoom) preview.getMaxZoomRatio() else 1.0f

        val gridMode = prefs.getString(PreferenceKeys.ShowGridPreferenceKey, "preference_grid_none") ?: "preference_grid_none"
        val histogramPref = prefs.getString(PreferenceKeys.HistogramPreferenceKey, "preference_histogram_off") ?: "preference_histogram_off"
        val timerSec = (appInterface.getTimerPref() / 1000L).coerceAtLeast(0L)
        val aspectRatio = AspectRatioOption.entries.firstOrNull {
            it.name == prefs.getString(PreferenceKeys.CameraAspectRatioPreferenceKey, null)
        } ?: detectCurrentAspectRatio(preview.getCurrentPictureSize())

        val cameraId = preview.getCameraId()
        val cameraIdPhys = appInterface.getCameraIdSPhysicalPref()
        val videoQualities = preview.getVideoQualityHander()?.getSupportedVideoQuality()
            ?.map { q -> q to (preview.getCamcorderProfileDescription(q) ?: q) }
            ?: emptyList()
        val videoQualityKey = PreferenceKeys.getVideoQualityPreferenceKey(cameraId, cameraIdPhys, false)
        val videoFpsKey = PreferenceKeys.getVideoFPSPreferenceKey(cameraId, cameraIdPhys)
        val saveFolderDisplay = activity.getSaveFolderDisplayName()
        val savedAiApiKey = readSavedAiApiKey()

        _uiState.update { state ->
            state.copy(
                cameraReady = controller != null,
                isDemoMode = if (controller != null) false else state.isDemoMode,
                isVideoMode = isVideo,
                selectedPixelMode = pixelMode,
                hasMultipleCameras = numCameras > 1,
                isFrontCamera = isFront,
                supportsFlash = preview.supportsFlash(),
                currentFlashValue = preview.getCurrentFlashValue() ?: "flash_off",
                supportedFlashValues = preview.getSupportedFlashValues() ?: emptyList(),
                supportsRaw = preview.supportsRaw(),
                rawMode = rawMode,
                supportsHdr = supportsHdr,
                isHdrEnabled = isHdrEnabled,
                selectedAspectRatio = aspectRatio,
                isRecording = preview.isVideoRecording(),
                isRecordingPaused = preview.isVideoRecordingPaused(),
                recordingDurationMs = if (preview.isVideoRecording()) preview.getVideoTime(false) else 0L,
                isTimerActive = preview.isOnTimer(),
                timerRemainingSeconds = computeRemainingTimerSec(preview.isOnTimer(), preview.getTimerEndTime()),
                timerPrefSeconds = timerSec,
                isQueueFull = !appInterface.canTakeNewPhoto(),
                supportsZoom = supportsZoom,
                zoomIndex = zoomIndex,
                maxZoomIndex = maxZoomIndex,
                zoomRatio = zoomRatio,
                minZoomRatio = minZoomRatio,
                maxZoomRatio = maxZoomRatio,
                liveIso = controller?.takeIf { it.captureResultHasIso() }?.captureResultIso(),
                liveExposureTimeNs = controller?.takeIf { it.captureResultHasExposureTime() }?.captureResultExposureTime(),
                supportsIsoRange = preview.supportsISORange(),
                isManualIso = isManualIso,
                manualIso = currentIso.coerceIn(minIso, maxIso),
                minIso = minIso,
                maxIso = maxIso,
                supportsExposureTime = preview.supportsExposureTime(),
                manualExposureTimeNs = currentExpNs.coerceIn(minExpNs, maxExpNs),
                minExposureTimeNs = minExpNs,
                maxExposureTimeNs = maxExpNs,
                supportsManualFocus = supportsManualFocus,
                isManualFocus = isManualFocus,
                focusDistance = currentFocusDist.coerceIn(0f, preview.getMinimumFocusDistance().coerceAtLeast(0f)),
                minFocusDistance = preview.getMinimumFocusDistance().coerceAtLeast(0f),
                supportsExposureComp = preview.supportsExposures() &&
                    (preview.getMinimumExposure() != 0 || preview.getMaximumExposure() != 0),
                exposureComp = preview.getCurrentExposure(),
                minExposureComp = preview.getMinimumExposure(),
                maxExposureComp = preview.getMaximumExposure(),
                exposureStep = preview.getExposureStep(),
                supportsManualWb = supportsManualWb,
                isManualWb = isManualWb,
                wbTemperature = currentWb.coerceIn(minWb, maxWb),
                minWbTemp = minWb,
                maxWbTemp = maxWb,
                isGridEnabled = gridMode != "preference_grid_none",
                isHorizonLevelEnabled = prefs.getBoolean(PreferenceKeys.ShowAngleLinePreferenceKey, false),
                isHistogramEnabled = histogramPref != "preference_histogram_off",
                supportsHistogram = activity.supportsPreviewBitmaps(),
                isFocusPeakingEnabled = appInterface.getFocusPeakingPref(),
                supportsFocusPeaking = activity.supportsPreviewBitmaps(),
                isAutoLevelEnabled = appInterface.getAutoStabilisePref(),
                supportsAutoLevel = activity.supportsAutoStabilise(),
                supportsCamera2 = activity.supportsCamera2(),
                useCamera2Api = prefs.getString(
                    PreferenceKeys.CameraAPIPreferenceKey,
                    PreferenceKeys.CameraAPIPreferenceDefault,
                ) == "preference_camera_api_camera2",
                faceDetectionEnabled = prefs.getBoolean(PreferenceKeys.FaceDetectionPreferenceKey, false),
                shutterSoundEnabled = prefs.getBoolean(PreferenceKeys.ShutterSoundPreferenceKey, true),
                volumeKeysMode = prefs.getString(PreferenceKeys.VolumeKeysPreferenceKey, "volume_take_photo") ?: "volume_take_photo",
                repeatMode = prefs.getString(PreferenceKeys.RepeatModePreferenceKey, "1") ?: "1",
                jpegQuality = prefs.getString(PreferenceKeys.QualityPreferenceKey, "90")?.toIntOrNull() ?: 90,
                naturalSharpnessEnabled = prefs.getBoolean(PreferenceKeys.NaturalSharpnessPreferenceKey, true),
                colorProfile = ColorProfile.entries.firstOrNull {
                    it.name == prefs.getString(PreferenceKeys.CameraColorProfilePreferenceKey, "NATURAL")
                } ?: ColorProfile.NATURAL,
                aiProvider = prefs.getString(PreferenceKeys.CloudAiProviderPreferenceKey, "disabled") ?: "disabled",
                aiApiKey = savedAiApiKey,
                aiAutoEnhanceWifiOnly = prefs.getBoolean(PreferenceKeys.CloudAiAutoWifiPreferenceKey, false),
                aiModel = prefs.getString(PreferenceKeys.CloudAiModelPreferenceKey, ReplicateModel.REAL_ESRGAN.name)
                    ?: ReplicateModel.REAL_ESRGAN.name,
                photoModeValue = prefs.getString(PreferenceKeys.PhotoModePreferenceKey, "preference_photo_mode_std") ?: "preference_photo_mode_std",
                stampEnabled = prefs.getString(PreferenceKeys.StampPreferenceKey, "preference_stamp_no") == "preference_stamp_yes",
                gridModeValue = gridMode,
                histogramModeValue = histogramPref,
                focusPeakingColorValue = prefs.getString(PreferenceKeys.FocusPeakingColorPreferenceKey, "#14e715") ?: "#14e715",
                zebraStripesValue = prefs.getString(PreferenceKeys.ZebraStripesPreferenceKey, "0") ?: "0",
                showBatteryEnabled = prefs.getBoolean(PreferenceKeys.ShowBatteryPreferenceKey, true),
                showFreeMemoryEnabled = prefs.getBoolean(PreferenceKeys.ShowFreeMemoryPreferenceKey, true),
                showAngleEnabled = prefs.getBoolean(PreferenceKeys.ShowAnglePreferenceKey, false),
                videoQualityValue = prefs.getString(videoQualityKey, "") ?: "",
                videoQualityOptions = videoQualities,
                videoFpsValue = prefs.getString(videoFpsKey, "default") ?: "default",
                videoBitrateValue = prefs.getString(PreferenceKeys.VideoBitratePreferenceKey, "default") ?: "default",
                videoFormatValue = prefs.getString(PreferenceKeys.VideoFormatPreferenceKey, "preference_video_output_format_default") ?: "preference_video_output_format_default",
                recordAudioEnabled = prefs.getBoolean(PreferenceKeys.RecordAudioPreferenceKey, true),
                recordAudioSourceValue = prefs.getString(PreferenceKeys.RecordAudioSourcePreferenceKey, "audio_src_camcorder") ?: "audio_src_camcorder",
                videoFlashEnabled = prefs.getBoolean(PreferenceKeys.VideoFlashPreferenceKey, false),
                geotaggingEnabled = prefs.getBoolean(PreferenceKeys.LocationPreferenceKey, false),
                savePhotoPrefix = prefs.getString(PreferenceKeys.SavePhotoPrefixPreferenceKey, "IMG_") ?: "IMG_",
                saveFolderDisplay = saveFolderDisplay,
            )
        }
        startSteadyMonitoring()
        applyColorProfileToPreview(_uiState.value.colorProfile)
    }

    private fun syncSystemPreferencesOnly() {
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        val appInterface = activity.getApplicationInterface()
        val gridMode = prefs.getString(PreferenceKeys.ShowGridPreferenceKey, "preference_grid_none") ?: "preference_grid_none"
        val histogramPref = prefs.getString(PreferenceKeys.HistogramPreferenceKey, "preference_histogram_off") ?: "preference_histogram_off"
        val rawPref = prefs.getString(PreferenceKeys.RawPreferenceKey, "preference_raw_no")
        val rawMode = RawCaptureMode.entries.firstOrNull { it.prefValue == rawPref } ?: RawCaptureMode.OFF
        val demoQualities = listOf(
            "1" to "4K UHD (3840x2160)",
            "6" to "1080p Full HD",
            "5" to "720p HD",
        )
        val saveFolderDisplay = activity.getSaveFolderDisplayName()
        val savedAiApiKey = readSavedAiApiKey()

        _uiState.update { state ->
            state.copy(
                supportsCamera2 = activity.supportsCamera2(),
                useCamera2Api = prefs.getString(
                    PreferenceKeys.CameraAPIPreferenceKey,
                    PreferenceKeys.CameraAPIPreferenceDefault,
                ) == "preference_camera_api_camera2",
                faceDetectionEnabled = prefs.getBoolean(PreferenceKeys.FaceDetectionPreferenceKey, false),
                shutterSoundEnabled = prefs.getBoolean(PreferenceKeys.ShutterSoundPreferenceKey, true),
                volumeKeysMode = prefs.getString(PreferenceKeys.VolumeKeysPreferenceKey, "volume_take_photo") ?: "volume_take_photo",
                repeatMode = prefs.getString(PreferenceKeys.RepeatModePreferenceKey, "1") ?: "1",
                jpegQuality = prefs.getString(PreferenceKeys.QualityPreferenceKey, "90")?.toIntOrNull() ?: 90,
                naturalSharpnessEnabled = prefs.getBoolean(PreferenceKeys.NaturalSharpnessPreferenceKey, true),
                colorProfile = ColorProfile.entries.firstOrNull {
                    it.name == prefs.getString(PreferenceKeys.CameraColorProfilePreferenceKey, "NATURAL")
                } ?: ColorProfile.NATURAL,
                aiProvider = prefs.getString(PreferenceKeys.CloudAiProviderPreferenceKey, "disabled") ?: "disabled",
                aiApiKey = savedAiApiKey,
                aiAutoEnhanceWifiOnly = prefs.getBoolean(PreferenceKeys.CloudAiAutoWifiPreferenceKey, false),
                aiModel = prefs.getString(PreferenceKeys.CloudAiModelPreferenceKey, ReplicateModel.REAL_ESRGAN.name)
                    ?: ReplicateModel.REAL_ESRGAN.name,
                rawMode = rawMode,
                photoModeValue = prefs.getString(PreferenceKeys.PhotoModePreferenceKey, "preference_photo_mode_std") ?: "preference_photo_mode_std",
                isHdrEnabled = prefs.getString(PreferenceKeys.PhotoModePreferenceKey, "preference_photo_mode_std") == "preference_photo_mode_hdr",
                stampEnabled = prefs.getString(PreferenceKeys.StampPreferenceKey, "preference_stamp_no") == "preference_stamp_yes",
                gridModeValue = gridMode,
                isGridEnabled = gridMode != "preference_grid_none",
                isHorizonLevelEnabled = prefs.getBoolean(PreferenceKeys.ShowAngleLinePreferenceKey, false),
                histogramModeValue = histogramPref,
                isHistogramEnabled = histogramPref != "preference_histogram_off",
                isFocusPeakingEnabled = prefs.getString(PreferenceKeys.FocusPeakingPreferenceKey, "preference_focus_peaking_off") != "preference_focus_peaking_off",
                focusPeakingColorValue = prefs.getString(PreferenceKeys.FocusPeakingColorPreferenceKey, "#14e715") ?: "#14e715",
                zebraStripesValue = prefs.getString(PreferenceKeys.ZebraStripesPreferenceKey, "0") ?: "0",
                showBatteryEnabled = prefs.getBoolean(PreferenceKeys.ShowBatteryPreferenceKey, true),
                showFreeMemoryEnabled = prefs.getBoolean(PreferenceKeys.ShowFreeMemoryPreferenceKey, true),
                showAngleEnabled = prefs.getBoolean(PreferenceKeys.ShowAnglePreferenceKey, false),
                isAutoLevelEnabled = prefs.getBoolean(PreferenceKeys.AutoStabilisePreferenceKey, false),
                videoQualityValue = prefs.getString(PreferenceKeys.getVideoQualityPreferenceKey(0, null, false), "6") ?: "6",
                videoQualityOptions = demoQualities,
                videoFpsValue = prefs.getString(PreferenceKeys.getVideoFPSPreferenceKey(0, null), "default") ?: "default",
                videoBitrateValue = prefs.getString(PreferenceKeys.VideoBitratePreferenceKey, "default") ?: "default",
                videoFormatValue = prefs.getString(PreferenceKeys.VideoFormatPreferenceKey, "preference_video_output_format_default") ?: "preference_video_output_format_default",
                recordAudioEnabled = prefs.getBoolean(PreferenceKeys.RecordAudioPreferenceKey, true),
                recordAudioSourceValue = prefs.getString(PreferenceKeys.RecordAudioSourcePreferenceKey, "audio_src_camcorder") ?: "audio_src_camcorder",
                videoFlashEnabled = prefs.getBoolean(PreferenceKeys.VideoFlashPreferenceKey, false),
                geotaggingEnabled = prefs.getBoolean(PreferenceKeys.LocationPreferenceKey, false),
                savePhotoPrefix = prefs.getString(PreferenceKeys.SavePhotoPrefixPreferenceKey, "IMG_") ?: "IMG_",
                saveFolderDisplay = saveFolderDisplay,
                timerPrefSeconds = (prefs.getString(PreferenceKeys.TimerPreferenceKey, "0")?.toLongOrNull() ?: 0L),
                selectedAspectRatio = AspectRatioOption.entries.firstOrNull {
                    it.name == prefs.getString(PreferenceKeys.CameraAspectRatioPreferenceKey, null)
                } ?: state.selectedAspectRatio,
            )
        }
    }

    fun enableDemoMode() {
        _uiState.update { state ->
            if (state.isDemoMode && state.cameraReady) return@update state
            state.copy(
                cameraReady = true,
                isDemoMode = true,
                hasMultipleCameras = true,
                supportsFlash = true,
                supportedFlashValues = listOf("flash_off", "flash_auto", "flash_on", "flash_torch"),
                supportsRaw = true,
                supportsHdr = true,
                supportsZoom = true,
                zoomIndex = 10,
                maxZoomIndex = 100,
                zoomRatio = state.demoZoom,
                minZoomRatio = 0.6f,
                maxZoomRatio = 10.0f,
                liveIso = if (state.isManualIso) state.manualIso else 200,
                liveExposureTimeNs = if (state.isManualIso) state.manualExposureTimeNs else 16_666_667L,
                supportsIsoRange = true,
                minIso = 50,
                maxIso = 6400,
                manualIso = state.manualIso.coerceIn(50, 6400),
                supportsExposureTime = true,
                minExposureTimeNs = 125_000L,
                maxExposureTimeNs = 1_000_000_000L,
                manualExposureTimeNs = state.manualExposureTimeNs.coerceIn(125_000L, 1_000_000_000L),
                supportsManualFocus = true,
                minFocusDistance = 10.0f,
                supportsExposureComp = true,
                minExposureComp = -6,
                maxExposureComp = 6,
                exposureStep = 0.33f,
                supportsManualWb = true,
                minWbTemp = 2000,
                maxWbTemp = 10000,
                wbTemperature = state.demoKelvin.coerceIn(2000, 10000),
                supportsHistogram = true,
                supportsFocusPeaking = true,
                supportsAutoLevel = true,
            )
        }
        syncSystemPreferencesOnly()
    }

    fun setDemoModeEnabled(enabled: Boolean) {
        if (enabled) {
            enableDemoMode()
        } else {
            _uiState.update { it.copy(isDemoMode = false) }
            syncFromCamera()
        }
    }

    fun onPreviewFrameTelemetry() {
        val now = SystemClock.uptimeMillis()
        if (now - lastTelemetryUptimeMs < 100L) return
        lastTelemetryUptimeMs = now

        val preview = activity.getPreview() ?: return
        val controller = preview.getCameraController()
        val numCameras = preview.getCameraControllerManager()?.getNumberOfCameras() ?: 0

        if (controller == null && (preview.openCameraFailed() || numCameras == 0)) {
            if (!_uiState.value.isDemoMode) {
                enableDemoMode()
            }
            return
        }
        if (_uiState.value.isDemoMode && controller == null) {
            return
        }

        val isTimer = preview.isOnTimer()
        val isRec = preview.isVideoRecording()
        val isRecPaused = preview.isVideoRecordingPaused()
        val recMs = if (isRec) preview.getVideoTime(false) else 0L
        val timerRem = computeRemainingTimerSec(isTimer, preview.getTimerEndTime())
        val liveIso = controller?.takeIf { it.captureResultHasIso() }?.captureResultIso()
        val liveExp = controller?.takeIf { it.captureResultHasExposureTime() }?.captureResultExposureTime()
        val zoomRatio = if (controller != null && preview.supportsZoom()) preview.getZoomRatio() else _uiState.value.zoomRatio
        val zoomIndex = if (controller != null && preview.supportsZoom()) controller.getZoom() else _uiState.value.zoomIndex

        _uiState.update { state ->
            if (
                state.isTimerActive == isTimer &&
                state.timerRemainingSeconds == timerRem &&
                state.isRecording == isRec &&
                state.isRecordingPaused == isRecPaused &&
                state.recordingDurationMs == recMs &&
                state.liveIso == liveIso &&
                state.liveExposureTimeNs == liveExp &&
                state.zoomRatio == zoomRatio &&
                state.zoomIndex == zoomIndex
            ) {
                state
            } else {
                state.copy(
                    isTimerActive = isTimer,
                    timerRemainingSeconds = timerRem,
                    isRecording = isRec,
                    isRecordingPaused = isRecPaused,
                    recordingDurationMs = recMs,
                    liveIso = liveIso,
                    liveExposureTimeNs = liveExp,
                    zoomRatio = zoomRatio,
                    zoomIndex = zoomIndex,
                )
            }
        }
    }

    fun onGalleryThumbnailUpdated(thumbnail: Bitmap?) {
        val imageBitmap = thumbnail?.let { bmp ->
            if (bmp.isRecycled) {
                null
            } else {
                val safeConfig = bmp.config ?: Bitmap.Config.ARGB_8888
                bmp.copy(safeConfig, false)?.asImageBitmap()
            }
        }
        _uiState.update { it.copy(galleryThumbnail = imageBitmap) }
    }

    fun onSavingImage(started: Boolean) {
        _uiState.update { it.copy(isSavingImage = started) }
    }

    fun setAiProvider(provider: String) {
        require(provider in setOf("disabled", "gemini", "replicate"))
        PreferenceManager.getDefaultSharedPreferences(activity).edit()
            .putString(PreferenceKeys.CloudAiProviderPreferenceKey, provider)
            .apply()
        _uiState.update { it.copy(aiProvider = provider) }
    }

    fun setAiApiKey(apiKey: String) {
        try {
            CloudAiEnhancer.storeApiKey(activity, apiKey)
            _uiState.update { it.copy(aiApiKey = apiKey) }
        } catch (error: Exception) {
            showStatusBanner("No se pudo guardar la API Key de forma segura.")
        }
    }

    private fun readSavedAiApiKey(): String =
        try {
            CloudAiEnhancer.readApiKey(activity)
        } catch (error: Exception) {
            showStatusBanner("No se pudo descifrar la API Key guardada.")
            ""
        }

    fun setAiAutoEnhanceWifiOnly(enabled: Boolean) {
        PreferenceManager.getDefaultSharedPreferences(activity).edit()
            .putBoolean(PreferenceKeys.CloudAiAutoWifiPreferenceKey, enabled)
            .apply()
        _uiState.update { it.copy(aiAutoEnhanceWifiOnly = enabled) }
    }

    fun setAiModel(modelName: String) {
        val model = ReplicateModel.entries.firstOrNull { it.name == modelName } ?: return
        PreferenceManager.getDefaultSharedPreferences(activity).edit()
            .putString(PreferenceKeys.CloudAiModelPreferenceKey, model.name)
            .apply()
        _uiState.update { it.copy(aiModel = model.name) }
    }

    fun onPhotoSaved(uri: Uri?) {
        if (uri == null) return
        val state = _uiState.value
        _uiState.update { it.copy(latestPhotoUri = uri.toString()) }
        if (state.aiProvider != "replicate" || state.aiApiKey.isBlank()) return
        if (state.aiAutoEnhanceWifiOnly) {
            if (isWifiConnected()) {
                startPhotoEnhancement(uri)
            } else {
                showStatusBanner("La mejora automática espera a una conexión Wi-Fi.")
            }
        } else {
            aiChipRunnable?.let(demoHandler::removeCallbacks)
            _uiState.update { it.copy(showAiEnhanceChip = true) }
            val runnable = Runnable { _uiState.update { it.copy(showAiEnhanceChip = false) } }
            aiChipRunnable = runnable
            demoHandler.postDelayed(runnable, 4000L)
        }
    }

    fun onEnhanceLatestPhoto() {
        val state = _uiState.value
        val uri = state.latestPhotoUri?.let(Uri::parse)
        if (uri == null || state.aiProvider != "replicate" || state.aiApiKey.isBlank()) {
            showStatusBanner("Configura Replicate y guarda una foto antes de mejorarla.")
            return
        }
        startPhotoEnhancement(uri)
    }

    private fun startPhotoEnhancement(uri: Uri) {
        if (_uiState.value.isAiProcessing) return
        val state = _uiState.value
        val apiKey = state.aiApiKey
        val model = ReplicateModel.entries.firstOrNull { it.name == state.aiModel }
            ?: ReplicateModel.REAL_ESRGAN
        aiScope.launch {
            _uiState.update { it.copy(isAiProcessing = true, showAiEnhanceChip = false) }
            try {
                CloudAiEnhancer.enhancePhoto(activity, uri, apiKey, model)
                showStatusBanner("Copia mejorada guardada en la galería.")
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                showStatusBanner("No se pudo mejorar la foto. Revisa conexión y API Key.")
            } finally {
                _uiState.update { it.copy(isAiProcessing = false) }
            }
        }
    }

    fun onAnalyzeScene() {
        val state = _uiState.value
        if (state.aiProvider != "gemini" || state.aiApiKey.isBlank()) {
            showStatusBanner("Configura Gemini y su API Key para usar IA Auto.")
            return
        }
        if (state.isAiAnalyzing) return
        val previewBitmap = if (state.isDemoMode) {
            val options = BitmapFactory.Options().apply { inSampleSize = 2 }
            BitmapFactory.decodeResource(activity.resources, R.drawable.demo_camera_feed, options)
        } else {
            activity.getPreview()?.previewBitmapForAi()
        }
        if (previewBitmap == null) {
            showStatusBanner("La vista previa de la cámara no está disponible.")
            return
        }
        aiScope.launch {
            _uiState.update { it.copy(isAiAnalyzing = true) }
            try {
                val recommendation = CloudAiEnhancer.analyzeSceneForPro(previewBitmap, state.aiApiKey)
                applySceneRecommendation(recommendation)
                showStatusBanner("Escena: ${recommendation.scene}")
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                showStatusBanner("No se pudo analizar la escena. Revisa conexión y API Key.")
            } finally {
                previewBitmap.recycle()
                _uiState.update { it.copy(isAiAnalyzing = false) }
            }
        }
    }

    private fun applySceneRecommendation(recommendation: net.sourceforge.opencamera.ai.SceneRecommendation) {
        val state = _uiState.value
        if (state.supportsIsoRange) {
            if (!state.isManualIso) onToggleManualIso(true)
            val isoRange = ln(state.maxIso.toDouble() / state.minIso.coerceAtLeast(1))
            onIsoFractionChange(
                (ln(recommendation.recommendedIso.toDouble() / state.minIso.coerceAtLeast(1)) / isoRange)
                    .toFloat()
                    .coerceIn(0f, 1f),
            )
        }
        if (state.supportsExposureTime) {
            val range = ln(state.maxExposureTimeNs.toDouble() / state.minExposureTimeNs.coerceAtLeast(1L))
            onExposureTimeFractionChange(
                (ln(recommendation.recommendedShutterNs.toDouble() / state.minExposureTimeNs.coerceAtLeast(1L)) / range)
                    .toFloat()
                    .coerceIn(0f, 1f),
            )
        }
        if (state.supportsManualWb) {
            if (!state.isManualWb) onToggleManualWb(true)
            onWbTempChange(recommendation.recommendedKelvin)
        }
        if (state.supportsExposureComp) {
            onExposureCompChange((recommendation.evOffset / state.exposureStep.coerceAtLeast(0.01f)).roundToInt())
        }
    }

    private fun isWifiConnected(): Boolean {
        val manager = activity.getSystemService(ConnectivityManager::class.java) ?: return false
        val network = manager.activeNetwork ?: return false
        return manager.getNetworkCapabilities(network)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
    }

    private fun showStatusBanner(message: String) {
        statusBannerJob?.cancel()
        _uiState.update { it.copy(statusBanner = message) }
        statusBannerJob = aiScope.launch {
            delay(4000L)
            _uiState.update { state ->
                if (state.statusBanner == message) state.copy(statusBanner = null) else state
            }
        }
    }

    fun cleanup() {
        stopSteadyMonitoring()
        aiChipRunnable?.let(demoHandler::removeCallbacks)
        aiScope.cancel()
    }

    fun onSelectColorProfile(profile: ColorProfile) {
        PreferenceManager.getDefaultSharedPreferences(activity).edit()
            .putString(PreferenceKeys.CameraColorProfilePreferenceKey, profile.name)
            .apply()
        _uiState.update { it.copy(colorProfile = profile) }
        applyColorProfileToPreview(profile)
    }

    private fun applyColorProfileToPreview(profile: ColorProfile) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val values = ColorProfileMatrices.valuesForName(profile.name) ?: return
        val colorFilter = ColorMatrixColorFilter(AndroidColorMatrix(values))
        val effect = RenderEffect.createColorFilterEffect(colorFilter)
        activity.getPreview()?.setPreviewRenderEffect(effect)
    }

    fun onQueueChanged(queueFull: Boolean) {
        _uiState.update { it.copy(isQueueFull = queueFull) }
    }

    fun onShutterClick() {
        val state = _uiState.value
        if (state.isDemoMode) {
            if (state.isVideoMode) {
                toggleDemoRecording()
            } else {
                triggerDemoCapture()
            }
            return
        }
        activity.clickedTakePhoto(null)
        syncFromCamera()
    }

    private fun triggerDemoCapture() {
        val timerSec = _uiState.value.timerPrefSeconds
        if (timerSec > 0L && !_uiState.value.isTimerActive) {
            startDemoCountdown(timerSec)
            return
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
        val demoBmp = BitmapFactory.decodeResource(activity.resources, R.drawable.demo_camera_feed, opts)
        val thumb = demoBmp?.asImageBitmap()
        _uiState.update {
            it.copy(
                demoFlashPulse = it.demoFlashPulse + 1,
                galleryThumbnail = thumb ?: it.galleryThumbnail,
            )
        }
    }

    private fun startDemoCountdown(seconds: Long) {
        demoTimerRunnable?.let { demoHandler.removeCallbacks(it) }
        _uiState.update { it.copy(isTimerActive = true, timerRemainingSeconds = seconds) }
        val runnable = object : Runnable {
            override fun run() {
                val rem = _uiState.value.timerRemainingSeconds - 1L
                if (rem <= 0L) {
                    _uiState.update { it.copy(isTimerActive = false, timerRemainingSeconds = 0L) }
                    triggerDemoCapture()
                } else {
                    _uiState.update { it.copy(timerRemainingSeconds = rem) }
                    demoHandler.postDelayed(this, 1000L)
                }
            }
        }
        demoTimerRunnable = runnable
        demoHandler.postDelayed(runnable, 1000L)
    }

    private fun toggleDemoRecording() {
        val currentlyRecording = _uiState.value.isRecording
        demoTimerRunnable?.let { demoHandler.removeCallbacks(it) }
        if (currentlyRecording) {
            val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
            val thumb = BitmapFactory.decodeResource(activity.resources, R.drawable.demo_camera_feed, opts)?.asImageBitmap()
            _uiState.update {
                it.copy(
                    isRecording = false,
                    isRecordingPaused = false,
                    recordingDurationMs = 0L,
                    galleryThumbnail = thumb ?: it.galleryThumbnail,
                )
            }
        } else {
            demoTimerStartMs = SystemClock.uptimeMillis()
            _uiState.update {
                it.copy(isRecording = true, isRecordingPaused = false, recordingDurationMs = 0L)
            }
            val runnable = object : Runnable {
                override fun run() {
                    if (!_uiState.value.isRecording) return
                    if (!_uiState.value.isRecordingPaused) {
                        val elapsed = SystemClock.uptimeMillis() - demoTimerStartMs
                        _uiState.update { it.copy(recordingDurationMs = elapsed) }
                    }
                    demoHandler.postDelayed(this, 250L)
                }
            }
            demoTimerRunnable = runnable
            demoHandler.postDelayed(runnable, 250L)
        }
    }

    fun onPauseVideoClick() {
        if (_uiState.value.isDemoMode) {
            _uiState.update { it.copy(isRecordingPaused = !it.isRecordingPaused) }
            return
        }
        activity.clickedPauseVideo(null)
        syncFromCamera()
    }

    fun onSwitchCamera() {
        _uiState.update {
            it.copy(
                cameraSwitchPulse = it.cameraSwitchPulse + 1,
                isFrontCamera = if (it.isDemoMode) !it.isFrontCamera else it.isFrontCamera,
            )
        }
        if (!_uiState.value.isDemoMode) {
            activity.clickedSwitchCamera(null)
        }
    }

    fun onViewfinderTap(xPx: Float, yPx: Float) {
        if (_uiState.value.isDemoMode) return
        val preview = activity.getPreview() ?: return
        val now = SystemClock.uptimeMillis()
        val down = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, xPx, yPx, 0)
        val up = MotionEvent.obtain(now, now + 20L, MotionEvent.ACTION_UP, xPx, yPx, 0)
        preview.touchEvent(down)
        preview.touchEvent(up)
        down.recycle()
        up.recycle()
    }

    fun onPinchZoomFactor(scaleMultiplier: Float) {
        if (_uiState.value.isDemoMode) {
            onDemoPinchZoom(_uiState.value.demoZoom * scaleMultiplier)
            return
        }
        val preview = activity.getPreview() ?: return
        if (!preview.supportsZoom() || preview.getCameraController() == null) return
        val targetRatio = (_uiState.value.zoomRatio * scaleMultiplier)
            .coerceIn(preview.getMinZoomRatio(), preview.getMaxZoomRatio())
        onZoomRatioStep(targetRatio)
    }

    fun onOpenGallery() {
        activity.clickedGallery(null)
    }

    fun onOpenFullSettings() {
        _uiState.update {
            it.copy(
                isQuickSettingsOpen = false,
                isFullSettingsOpen = true,
            )
        }
        if (_uiState.value.isDemoMode) {
            syncSystemPreferencesOnly()
            startSteadyMonitoring()
        } else {
            syncFromCamera()
        }
    }

    fun onCloseFullSettings() {
        _uiState.update { it.copy(isFullSettingsOpen = false) }
        if (!_uiState.value.isDemoMode) {
            activity.updateForSettings(true, "")
            syncFromCamera()
        } else {
            syncSystemPreferencesOnly()
        }
    }

    fun onOpenLegacyAdvancedSettings() {
        _uiState.update {
            it.copy(
                isQuickSettingsOpen = false,
                isFullSettingsOpen = false,
            )
        }
        activity.openLegacyAdvancedSettings()
    }

    fun onOpenSaveFolderChooser() {
        activity.openSaveFolderChooser()
    }

    fun onCycleFlash() {
        if (_uiState.value.isDemoMode) {
            val next = when (_uiState.value.currentFlashValue) {
                "flash_off" -> "flash_auto"
                "flash_auto" -> "flash_on"
                "flash_on" -> "flash_torch"
                else -> "flash_off"
            }
            _uiState.update { it.copy(currentFlashValue = next) }
            return
        }
        activity.clickedCycleFlash(null)
        syncFromCamera()
    }

    fun onCycleRaw() {
        if (_uiState.value.isDemoMode) {
            val next = when (_uiState.value.rawMode) {
                RawCaptureMode.OFF -> RawCaptureMode.JPEG_AND_DNG
                RawCaptureMode.JPEG_AND_DNG -> RawCaptureMode.DNG_ONLY
                RawCaptureMode.DNG_ONLY -> RawCaptureMode.OFF
            }
            setRawMode(next)
            return
        }
        activity.clickedCycleRaw(null)
        syncFromCamera()
    }

    fun onToggleHdr() {
        if (!_uiState.value.supportsHdr) return
        if (_uiState.value.isDemoMode) {
            _uiState.update {
                val next = !it.isHdrEnabled
                it.copy(
                    isHdrEnabled = next,
                    photoModeValue = if (next) "preference_photo_mode_hdr" else "preference_photo_mode_std",
                )
            }
            return
        }
        val enable = !_uiState.value.isHdrEnabled
        val value = if (enable) "preference_photo_mode_hdr" else "preference_photo_mode_std"
        setPhotoModeValue(value)
    }

    fun onSelectPixelMode(mode: PixelCameraMode) {
        if (_uiState.value.isRecording) return
        val shouldShowProTray = mode == PixelCameraMode.PRO
        _uiState.update {
            it.copy(
                selectedPixelMode = mode,
                isVideoMode = false,
                isProTrayVisible = shouldShowProTray,
            )
        }
        if (mode == PixelCameraMode.NIGHT) startSteadyMonitoring() else stopSteadyMonitoring()
        if (_uiState.value.isDemoMode) return

        val preview = activity.getPreview() ?: return
        if (preview.isVideo()) {
            activity.clickedSwitchVideo(null)
        }

        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        val targetPhotoModePref = when (mode) {
            PixelCameraMode.NIGHT -> if (activity.supportsNoiseReduction()) {
                "preference_photo_mode_noise_reduction"
            } else if (activity.supportsDRO()) {
                "preference_photo_mode_dro"
            } else {
                "preference_photo_mode_std"
            }
            PixelCameraMode.PANORAMA -> if (activity.supportsPanorama()) {
                "preference_photo_mode_panorama"
            } else {
                "preference_photo_mode_std"
            }
            PixelCameraMode.PHOTO, PixelCameraMode.PRO, PixelCameraMode.PORTRAIT -> "preference_photo_mode_std"
        }

        val currentPref = prefs.getString(PreferenceKeys.PhotoModePreferenceKey, "preference_photo_mode_std")
        if (currentPref != targetPhotoModePref) {
            prefs.edit().putString(PreferenceKeys.PhotoModePreferenceKey, targetPhotoModePref).apply()
            activity.updateForSettings(true, "")
        }
        syncFromCamera()
    }

    fun onStepModeSwipe(deltaDirection: Int) {
        if (_uiState.value.isRecording || _uiState.value.isVideoMode) return
        val modes = PixelCameraMode.entries
        val currentIdx = modes.indexOf(_uiState.value.selectedPixelMode)
        val nextIdx = (currentIdx + deltaDirection).coerceIn(0, modes.lastIndex)
        if (nextIdx != currentIdx) {
            onSelectPixelMode(modes[nextIdx])
        }
    }

    fun onToggleVideoMode(video: Boolean) {
        if (_uiState.value.isRecording) return
        _uiState.update {
            it.copy(
                isVideoMode = video,
                isProTrayVisible = if (video) false else it.isProTrayVisible,
            )
        }
        if (video) stopSteadyMonitoring() else startSteadyMonitoring()
        if (_uiState.value.isDemoMode) return
        val preview = activity.getPreview() ?: return
        if (preview.isVideo() != video) {
            activity.clickedSwitchVideo(null)
        }
        syncFromCamera()
    }

    fun onToggleProTray() {
        _uiState.update { it.copy(isProTrayVisible = !it.isProTrayVisible) }
    }

    fun onSelectProParameter(parameter: ProParameter) {
        _uiState.update { it.copy(activeProParameter = parameter) }
    }

    fun onToggleQuickSettings(open: Boolean) {
        _uiState.update { it.copy(isQuickSettingsOpen = open) }
    }

    fun onSetZoomRulerExpanded(expanded: Boolean) {
        _uiState.update { it.copy(isZoomRulerExpanded = expanded) }
    }

    fun onZoomFractionChange(fraction: Float) {
        val state = _uiState.value
        val f = fraction.coerceIn(0f, 1f)
        if (state.isDemoMode) {
            val minR = 0.6f
            val maxR = 10.0f
            val ratio = exp(ln(minR.toDouble()) + f * ln(maxR.toDouble() / minR.toDouble())).toFloat()
            onDemoPinchZoom(ratio)
            return
        }
        val maxIdx = state.maxZoomIndex.coerceAtLeast(1)
        val targetIdx = (f * maxIdx).roundToInt().coerceIn(0, maxIdx)
        onZoomIndexChange(targetIdx)
    }

    fun onZoomIndexChange(newIndex: Int) {
        if (_uiState.value.isDemoMode) {
            val maxIdx = _uiState.value.maxZoomIndex.coerceAtLeast(1)
            val clamped = newIndex.coerceIn(0, maxIdx)
            val frac = clamped.toFloat() / maxIdx.toFloat()
            val ratio = (0.6f + frac * (10.0f - 0.6f)).coerceIn(0.6f, 10.0f)
            _uiState.update {
                it.copy(zoomIndex = clamped, zoomRatio = ratio, demoZoom = ratio)
            }
            return
        }
        val preview = activity.getPreview() ?: return
        if (!preview.supportsZoom() || preview.getCameraController() == null) return
        val clamped = newIndex.coerceIn(0, preview.getMaxZoom().coerceAtLeast(0))
        preview.zoomTo(clamped, false, false)
        _uiState.update {
            it.copy(
                zoomIndex = clamped,
                zoomRatio = preview.getZoomRatio(clamped),
            )
        }
    }

    fun onZoomRatioStep(targetRatio: Float) {
        if (_uiState.value.isDemoMode) {
            onDemoPinchZoom(targetRatio)
            return
        }
        val preview = activity.getPreview() ?: return
        if (!preview.supportsZoom() || preview.getCameraController() == null) return
        val maxIdx = preview.getMaxZoom().coerceAtLeast(0)
        var bestIdx = 0
        var bestDiff = Float.MAX_VALUE
        for (i in 0..maxIdx) {
            val diff = abs(preview.getZoomRatio(i) - targetRatio)
            if (diff < bestDiff) {
                bestDiff = diff
                bestIdx = i
            }
        }
        onZoomIndexChange(bestIdx)
    }

    fun onDemoPinchZoom(newRatio: Float) {
        if (!_uiState.value.isDemoMode) return
        val clamped = newRatio.coerceIn(0.6f, 10.0f)
        val maxIdx = _uiState.value.maxZoomIndex.coerceAtLeast(1)
        val idx = (((clamped - 0.6f) / (10.0f - 0.6f)) * maxIdx).roundToInt().coerceIn(0, maxIdx)
        _uiState.update {
            it.copy(demoZoom = clamped, zoomRatio = clamped, zoomIndex = idx)
        }
    }

    fun onToggleManualIso(manual: Boolean) {
        if (_uiState.value.isDemoMode) {
            _uiState.update { state ->
                val newIso = if (manual) state.manualIso else 200
                val newExp = if (manual) state.manualExposureTimeNs else 16_666_667L
                state.copy(
                    isManualIso = manual,
                    liveIso = newIso,
                    liveExposureTimeNs = newExp,
                    demoExposureEv = computeDemoExposureEv(
                        isManualIso = manual,
                        iso = newIso,
                        expNs = newExp,
                        evSteps = state.exposureComp,
                        evStep = state.exposureStep,
                    ),
                )
            }
            return
        }
        val preview = activity.getPreview() ?: return
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        val editor = prefs.edit()
        val controller = preview.getCameraController()
        if (!manual) {
            editor.putString(PreferenceKeys.ISOPreferenceKey, CameraController.ISO_DEFAULT)
            editor.putLong(PreferenceKeys.ExposureTimePreferenceKey, CameraController.EXPOSURE_TIME_DEFAULT)
            editor.apply()
            activity.updateForSettings(true, "")
        } else {
            val targetIso = if (controller != null && controller.captureResultHasIso()) {
                controller.captureResultIso()
            } else {
                800
            }.coerceIn(preview.getMinimumISO(), preview.getMaximumISO().coerceAtLeast(preview.getMinimumISO()))
            editor.putString(PreferenceKeys.ISOPreferenceKey, targetIso.toString())
            if (controller != null && controller.captureResultHasExposureTime()) {
                editor.putLong(PreferenceKeys.ExposureTimePreferenceKey, controller.captureResultExposureTime())
            }
            editor.apply()
            activity.updateForSettings(true, "")
        }
        syncFromCamera()
    }

    fun onIsoFractionChange(fraction: Float) {
        val state = _uiState.value
        if (!state.supportsIsoRange) return
        val min = state.minIso.toDouble().coerceAtLeast(1.0)
        val max = state.maxIso.toDouble().coerceAtLeast(min + 1.0)
        val iso = exp(ln(min) + fraction.coerceIn(0f, 1f) * ln(max / min)).roundToInt()
            .coerceIn(state.minIso, state.maxIso)

        if (state.isDemoMode) {
            _uiState.update { s ->
                s.copy(
                    isManualIso = true,
                    manualIso = iso,
                    liveIso = iso,
                    demoExposureEv = computeDemoExposureEv(true, iso, s.manualExposureTimeNs, s.exposureComp, s.exposureStep),
                )
            }
            return
        }
        if (!state.isManualIso) {
            onToggleManualIso(true)
        }
        activity.getPreview()?.setISO(iso)
        _uiState.update { it.copy(isManualIso = true, manualIso = iso) }
    }

    fun onExposureTimeFractionChange(fraction: Float) {
        val state = _uiState.value
        if (!state.supportsExposureTime) return
        val min = state.minExposureTimeNs.toDouble().coerceAtLeast(1.0)
        val max = state.maxExposureTimeNs.toDouble().coerceAtLeast(min + 1.0)
        val expNs = exp(ln(min) + fraction.coerceIn(0f, 1f) * ln(max / min)).toLong()
            .coerceIn(state.minExposureTimeNs, state.maxExposureTimeNs)

        if (state.isDemoMode) {
            _uiState.update { s ->
                s.copy(
                    isManualIso = true,
                    manualExposureTimeNs = expNs,
                    liveExposureTimeNs = expNs,
                    demoExposureEv = computeDemoExposureEv(true, s.manualIso, expNs, s.exposureComp, s.exposureStep),
                )
            }
            return
        }
        if (!state.isManualIso) {
            onToggleManualIso(true)
        }
        activity.getPreview()?.setExposureTime(expNs)
        _uiState.update { it.copy(isManualIso = true, manualExposureTimeNs = expNs) }
    }

    fun onToggleManualFocus(manual: Boolean) {
        if (_uiState.value.isDemoMode) {
            _uiState.update { it.copy(isManualFocus = manual) }
            return
        }
        val preview = activity.getPreview() ?: return
        val targetMode = if (manual) {
            "focus_mode_manual2"
        } else if (preview.isVideo()) {
            "focus_mode_continuous_video"
        } else {
            "focus_mode_continuous_picture"
        }
        preview.updateFocus(targetMode, true, false)
        syncFromCamera()
    }

    fun onFocusDistanceFractionChange(fraction: Float) {
        val state = _uiState.value
        if (!state.supportsManualFocus) return
        val scaled = ((Math.pow(100.0, fraction.coerceIn(0f, 1f).toDouble()) - 1.0) / 99.0).toFloat()
        val distance = (scaled * state.minFocusDistance).coerceIn(0f, state.minFocusDistance)

        if (state.isDemoMode) {
            _uiState.update { it.copy(isManualFocus = true, focusDistance = distance) }
            return
        }
        val preview = activity.getPreview() ?: return
        if (!state.isManualFocus) {
            preview.updateFocus("focus_mode_manual2", true, false)
        }
        preview.setFocusDistance(distance, false, false)
        _uiState.update { it.copy(isManualFocus = true, focusDistance = distance) }
    }

    fun onExposureCompChange(newValue: Int) {
        val state = _uiState.value
        if (!state.supportsExposureComp) return
        val clamped = newValue.coerceIn(state.minExposureComp, state.maxExposureComp)
        if (state.isDemoMode) {
            _uiState.update { s ->
                s.copy(
                    exposureComp = clamped,
                    demoExposureEv = computeDemoExposureEv(s.isManualIso, s.manualIso, s.manualExposureTimeNs, clamped, s.exposureStep),
                )
            }
            return
        }
        activity.getPreview()?.setExposure(clamped)
        _uiState.update { it.copy(exposureComp = clamped) }
    }

    fun onExposureFractionChange(fraction: Float) {
        val state = _uiState.value
        if (!state.supportsExposureComp) return
        val minEv = state.minExposureComp.toFloat()
        val maxEv = state.maxExposureComp.coerceAtLeast(state.minExposureComp + 1).toFloat()
        val step = (minEv + fraction.coerceIn(0f, 1f) * (maxEv - minEv)).roundToInt()
        onExposureCompChange(step)
    }

    fun onToggleManualWb(manual: Boolean) {
        if (_uiState.value.isDemoMode) {
            _uiState.update { s ->
                val kelvin = if (manual) s.wbTemperature else 5500
                s.copy(isManualWb = manual, demoKelvin = kelvin)
            }
            return
        }
        val preview = activity.getPreview() ?: return
        val controller = preview.getCameraController() ?: return
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        val mode = if (manual) "manual" else CameraController.WHITE_BALANCE_DEFAULT
        prefs.edit().putString(PreferenceKeys.WhiteBalancePreferenceKey, mode).apply()
        controller.setWhiteBalance(mode)
        if (manual) {
            val temp = if (controller.captureResultHasWhiteBalanceTemperature()) {
                controller.captureResultWhiteBalanceTemperature()
            } else {
                _uiState.value.wbTemperature
            }.coerceIn(_uiState.value.minWbTemp, _uiState.value.maxWbTemp)
            prefs.edit().putInt(PreferenceKeys.WhiteBalanceTemperaturePreferenceKey, temp).apply()
            controller.setWhiteBalanceTemperature(temp)
        }
        syncFromCamera()
    }

    fun onWbTempChange(tempKelvin: Int) {
        val state = _uiState.value
        if (!state.supportsManualWb) return
        val clamped = tempKelvin.coerceIn(state.minWbTemp, state.maxWbTemp)
        if (state.isDemoMode) {
            _uiState.update { it.copy(isManualWb = true, wbTemperature = clamped, demoKelvin = clamped) }
            return
        }
        if (!state.isManualWb) {
            onToggleManualWb(true)
        }
        activity.getPreview()?.setWhiteBalanceTemperature(clamped)
        _uiState.update { it.copy(isManualWb = true, wbTemperature = clamped) }
    }

    fun onSelectTimerSeconds(seconds: Long) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        prefs.edit().putString(PreferenceKeys.TimerPreferenceKey, seconds.toString()).apply()
        _uiState.update { it.copy(timerPrefSeconds = seconds) }
    }

    fun onSelectAspectRatio(option: AspectRatioOption) {
        PreferenceManager.getDefaultSharedPreferences(activity).edit()
            .putString(PreferenceKeys.CameraAspectRatioPreferenceKey, option.name)
            .apply()
        _uiState.update { it.copy(selectedAspectRatio = option) }
        if (_uiState.value.isDemoMode) {
            return
        }
        val preview = activity.getPreview() ?: return
        val appInterface = activity.getApplicationInterface() ?: return
        val sizes = preview.getSupportedPictureSizes(true) ?: return
        if (sizes.isEmpty()) return

        val dm = activity.resources.displayMetrics
        val fullRatio = max(dm.widthPixels, dm.heightPixels).toFloat() /
            min(dm.widthPixels, dm.heightPixels).coerceAtLeast(1).toFloat()

        val targetRatio = when (option) {
            AspectRatioOption.RATIO_1_1 -> 1f
            AspectRatioOption.RATIO_4_3 -> 4f / 3f
            AspectRatioOption.RATIO_3_2 -> 3f / 2f
            AspectRatioOption.RATIO_16_9 -> 16f / 9f
            AspectRatioOption.RATIO_21_9 -> 21f / 9f
            AspectRatioOption.RATIO_FULL -> fullRatio
        }

        val matching = sizes.filter { size ->
            val r = max(size.width, size.height).toFloat() / min(size.width, size.height).coerceAtLeast(1).toFloat()
            abs(r - targetRatio) <= 0.08f
        }
        val chosen = (matching.maxByOrNull { it.width.toLong() * it.height.toLong() }
            ?: sizes.minWithOrNull(
                compareBy<CameraController.Size> {
                    val r = max(it.width, it.height).toFloat() /
                        min(it.width, it.height).coerceAtLeast(1).toFloat()
                    abs(r - targetRatio)
                }.thenByDescending { it.width.toLong() * it.height.toLong() },
            )) ?: return

        appInterface.setCameraResolutionPref(chosen.width, chosen.height)
        PreferenceManager.getDefaultSharedPreferences(activity).edit()
            .putString(PreferenceKeys.CameraAspectRatioPreferenceKey, option.name)
            .apply()
        activity.updateForSettings(true, "")
        syncFromCamera()
    }

    fun onToggleGrid(enabled: Boolean) {
        setGridMode(if (enabled) "preference_grid_3x3" else "preference_grid_none")
    }

    fun onToggleHorizonLevel(enabled: Boolean) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        prefs.edit().putBoolean(PreferenceKeys.ShowAngleLinePreferenceKey, enabled).apply()
        activity.getApplicationInterface()?.getDrawPreview()?.updateSettings()
        _uiState.update { it.copy(isHorizonLevelEnabled = enabled) }
    }

    fun onToggleHistogram(enabled: Boolean) {
        setHistogramMode(if (enabled) "preference_histogram_rgb" else "preference_histogram_off")
    }

    fun onToggleFocusPeaking(enabled: Boolean) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        val value = if (enabled) "preference_focus_peaking_on" else "preference_focus_peaking_off"
        prefs.edit().putString(PreferenceKeys.FocusPeakingPreferenceKey, value).apply()
        activity.getApplicationInterface()?.getDrawPreview()?.updateSettings()
        _uiState.update { it.copy(isFocusPeakingEnabled = enabled) }
    }

    fun onToggleAutoLevel(enabled: Boolean) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        prefs.edit().putBoolean(PreferenceKeys.AutoStabilisePreferenceKey, enabled).apply()
        activity.getApplicationInterface()?.getDrawPreview()?.updateSettings()
        _uiState.update { it.copy(isAutoLevelEnabled = enabled) }
    }

    // --- Setters completos para FullSettingsScreen ---
    fun setUseCamera2(enabled: Boolean) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        val value = if (enabled) "preference_camera_api_camera2" else "preference_camera_api_old"
        prefs.edit().putString(PreferenceKeys.CameraAPIPreferenceKey, value).apply()
        _uiState.update { it.copy(useCamera2Api = enabled) }
    }

    fun setFaceDetection(enabled: Boolean) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        prefs.edit().putBoolean(PreferenceKeys.FaceDetectionPreferenceKey, enabled).apply()
        _uiState.update { it.copy(faceDetectionEnabled = enabled) }
    }

    fun setShutterSound(enabled: Boolean) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        prefs.edit().putBoolean(PreferenceKeys.ShutterSoundPreferenceKey, enabled).apply()
        _uiState.update { it.copy(shutterSoundEnabled = enabled) }
    }

    fun setVolumeKeysMode(mode: String) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        prefs.edit().putString(PreferenceKeys.VolumeKeysPreferenceKey, mode).apply()
        _uiState.update { it.copy(volumeKeysMode = mode) }
    }

    fun setRepeatMode(mode: String) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        prefs.edit().putString(PreferenceKeys.RepeatModePreferenceKey, mode).apply()
        _uiState.update { it.copy(repeatMode = mode) }
    }

    fun setJpegQuality(quality: Int) {
        val clamped = quality.coerceIn(1, 100)
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        prefs.edit().putString(PreferenceKeys.QualityPreferenceKey, clamped.toString()).apply()
        _uiState.update { it.copy(jpegQuality = clamped) }
    }

    fun setNaturalSharpness(enabled: Boolean) {
        PreferenceManager.getDefaultSharedPreferences(activity).edit()
            .putBoolean(PreferenceKeys.NaturalSharpnessPreferenceKey, enabled)
            .apply()
        activity.updateForSettings(true, "")
        _uiState.update { it.copy(naturalSharpnessEnabled = enabled) }
    }

    fun setRawMode(mode: RawCaptureMode) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        prefs.edit().putString(PreferenceKeys.RawPreferenceKey, mode.prefValue).apply()
        _uiState.update { it.copy(rawMode = mode) }
    }

    fun setPhotoModeValue(value: String) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        prefs.edit().putString(PreferenceKeys.PhotoModePreferenceKey, value).apply()
        _uiState.update {
            it.copy(
                photoModeValue = value,
                isHdrEnabled = value == "preference_photo_mode_hdr",
            )
        }
    }

    fun setStampEnabled(enabled: Boolean) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        val value = if (enabled) "preference_stamp_yes" else "preference_stamp_no"
        prefs.edit().putString(PreferenceKeys.StampPreferenceKey, value).apply()
        _uiState.update { it.copy(stampEnabled = enabled) }
    }

    fun setGridMode(gridValue: String) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        prefs.edit().putString(PreferenceKeys.ShowGridPreferenceKey, gridValue).apply()
        activity.getApplicationInterface()?.getDrawPreview()?.updateSettings()
        _uiState.update {
            it.copy(
                gridModeValue = gridValue,
                isGridEnabled = gridValue != "preference_grid_none",
            )
        }
    }

    fun setHistogramMode(histogramValue: String) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        prefs.edit().putString(PreferenceKeys.HistogramPreferenceKey, histogramValue).apply()
        activity.getApplicationInterface()?.getDrawPreview()?.updateSettings()
        _uiState.update {
            it.copy(
                histogramModeValue = histogramValue,
                isHistogramEnabled = histogramValue != "preference_histogram_off",
            )
        }
    }

    fun setFocusPeakingColor(colorHex: String) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        prefs.edit().putString(PreferenceKeys.FocusPeakingColorPreferenceKey, colorHex).apply()
        activity.getApplicationInterface()?.getDrawPreview()?.updateSettings()
        _uiState.update { it.copy(focusPeakingColorValue = colorHex) }
    }

    fun setZebraStripes(value: String) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        prefs.edit().putString(PreferenceKeys.ZebraStripesPreferenceKey, value).apply()
        activity.getApplicationInterface()?.getDrawPreview()?.updateSettings()
        _uiState.update { it.copy(zebraStripesValue = value) }
    }

    fun setShowBattery(enabled: Boolean) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        prefs.edit().putBoolean(PreferenceKeys.ShowBatteryPreferenceKey, enabled).apply()
        activity.getApplicationInterface()?.getDrawPreview()?.updateSettings()
        _uiState.update { it.copy(showBatteryEnabled = enabled) }
    }

    fun setShowFreeMemory(enabled: Boolean) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        prefs.edit().putBoolean(PreferenceKeys.ShowFreeMemoryPreferenceKey, enabled).apply()
        activity.getApplicationInterface()?.getDrawPreview()?.updateSettings()
        _uiState.update { it.copy(showFreeMemoryEnabled = enabled) }
    }

    fun setShowAngle(enabled: Boolean) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        prefs.edit().putBoolean(PreferenceKeys.ShowAnglePreferenceKey, enabled).apply()
        activity.getApplicationInterface()?.getDrawPreview()?.updateSettings()
        _uiState.update { it.copy(showAngleEnabled = enabled) }
    }

    fun setVideoQuality(qualityValue: String) {
        val preview = activity.getPreview()
        val appInterface = activity.getApplicationInterface()
        val cameraId = preview?.getCameraId() ?: 0
        val physId = appInterface?.getCameraIdSPhysicalPref()
        val key = PreferenceKeys.getVideoQualityPreferenceKey(cameraId, physId, false)
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        prefs.edit().putString(key, qualityValue).apply()
        _uiState.update { it.copy(videoQualityValue = qualityValue) }
    }

    fun setVideoFps(fpsValue: String) {
        val preview = activity.getPreview()
        val appInterface = activity.getApplicationInterface()
        val cameraId = preview?.getCameraId() ?: 0
        val physId = appInterface?.getCameraIdSPhysicalPref()
        val key = PreferenceKeys.getVideoFPSPreferenceKey(cameraId, physId)
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        prefs.edit().putString(key, fpsValue).apply()
        _uiState.update { it.copy(videoFpsValue = fpsValue) }
    }

    fun setVideoBitrate(bitrateValue: String) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        prefs.edit().putString(PreferenceKeys.VideoBitratePreferenceKey, bitrateValue).apply()
        _uiState.update { it.copy(videoBitrateValue = bitrateValue) }
    }

    fun setVideoFormat(formatValue: String) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        prefs.edit().putString(PreferenceKeys.VideoFormatPreferenceKey, formatValue).apply()
        _uiState.update { it.copy(videoFormatValue = formatValue) }
    }

    fun setRecordAudio(enabled: Boolean) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        prefs.edit().putBoolean(PreferenceKeys.RecordAudioPreferenceKey, enabled).apply()
        _uiState.update { it.copy(recordAudioEnabled = enabled) }
    }

    fun setRecordAudioSource(sourceValue: String) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        prefs.edit().putString(PreferenceKeys.RecordAudioSourcePreferenceKey, sourceValue).apply()
        _uiState.update { it.copy(recordAudioSourceValue = sourceValue) }
    }

    fun setVideoFlash(enabled: Boolean) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        prefs.edit().putBoolean(PreferenceKeys.VideoFlashPreferenceKey, enabled).apply()
        _uiState.update { it.copy(videoFlashEnabled = enabled) }
    }

    fun setGeotagging(enabled: Boolean) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        prefs.edit().putBoolean(PreferenceKeys.LocationPreferenceKey, enabled).apply()
        _uiState.update { it.copy(geotaggingEnabled = enabled) }
    }

    fun setSavePhotoPrefix(prefix: String) {
        val sanitized = prefix.trim().ifEmpty { "IMG_" }
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        prefs.edit().putString(PreferenceKeys.SavePhotoPrefixPreferenceKey, sanitized).apply()
        _uiState.update { it.copy(savePhotoPrefix = sanitized) }
    }

    private fun computeDemoExposureEv(
        isManualIso: Boolean,
        iso: Int,
        expNs: Long,
        evSteps: Int,
        evStep: Float,
    ): Float {
        val baseEv = evSteps * evStep
        if (!isManualIso) return baseEv.coerceIn(-3f, 3f)
        val isoOffset = log2(iso.toFloat().coerceAtLeast(50f) / 200f) * 0.4f
        val shutterOffset = log2(expNs.toFloat().coerceAtLeast(125_000f) / 16_666_667f) * 0.4f
        return (baseEv + isoOffset + shutterOffset).coerceIn(-3f, 3f)
    }

    private fun detectCurrentAspectRatio(size: CameraController.Size?): AspectRatioOption {
        if (size == null || size.width <= 0 || size.height <= 0) return AspectRatioOption.RATIO_4_3
        val ratio = max(size.width, size.height).toFloat() / min(size.width, size.height).toFloat()
        return when {
            abs(ratio - 1f) <= 0.04f -> AspectRatioOption.RATIO_1_1
            abs(ratio - (4f / 3f)) <= 0.08f -> AspectRatioOption.RATIO_4_3
            abs(ratio - (3f / 2f)) <= 0.08f -> AspectRatioOption.RATIO_3_2
            abs(ratio - (16f / 9f)) <= 0.08f -> AspectRatioOption.RATIO_16_9
            abs(ratio - (21f / 9f)) <= 0.08f -> AspectRatioOption.RATIO_21_9
            else -> AspectRatioOption.RATIO_FULL
        }
    }

    private fun computeRemainingTimerSec(isOnTimer: Boolean, timerEndTimeMs: Long): Long {
        if (!isOnTimer) return 0L
        val remainingMs = timerEndTimeMs - System.currentTimeMillis()
        return ((remainingMs + 999L) / 1000L).coerceAtLeast(0L)
    }
}
