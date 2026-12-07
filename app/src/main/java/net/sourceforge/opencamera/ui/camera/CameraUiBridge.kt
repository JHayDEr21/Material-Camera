package net.sourceforge.opencamera.ui.camera

import android.graphics.Bitmap
import android.os.SystemClock
import android.preference.PreferenceManager
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import net.sourceforge.opencamera.MainActivity
import net.sourceforge.opencamera.MyApplicationInterface
import net.sourceforge.opencamera.PreferenceKeys
import net.sourceforge.opencamera.cameracontroller.CameraController
import net.sourceforge.opencamera.preview.ApplicationInterface
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Puente desacoplado entre el motor nativo de Open Camera (MainActivity / Preview / CameraController2)
 * y la capa de interfaz Material Design 3 en Jetpack Compose.
 */
class CameraUiBridge(
    private val activity: MainActivity,
) {
    private val _uiState = MutableStateFlow(CameraUiState())
    val uiState: StateFlow<CameraUiState> = _uiState.asStateFlow()

    private var lastTelemetryUptimeMs: Long = 0L

    fun syncFromCamera() {
        val preview = activity.getPreview() ?: return
        val appInterface = activity.getApplicationInterface() ?: return
        val controller = preview.getCameraController()
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)

        val isVideo = preview.isVideo()
        val currentMode = when {
            isVideo -> CameraMode.VIDEO
            _uiState.value.selectedMode == CameraMode.PRO -> CameraMode.PRO
            else -> CameraMode.PHOTO
        }

        val numCameras = preview.getCameraControllerManager()?.getNumberOfCameras() ?: 0
        val isFront = controller?.getFacing() == CameraController.Facing.FACING_FRONT

        val rawPref = appInterface.getRawPref()
        val rawMode = when {
            rawPref == ApplicationInterface.RawPref.RAWPREF_JPEG_DNG && appInterface.isRawOnly() ->
                RawCaptureMode.DNG_ONLY
            rawPref == ApplicationInterface.RawPref.RAWPREF_JPEG_DNG ->
                RawCaptureMode.JPEG_AND_DNG
            else -> RawCaptureMode.OFF
        }

        val isHdrEnabled = appInterface.getPhotoMode() == MyApplicationInterface.PhotoMode.HDR
        val supportsHdr = activity.supportsHDR()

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

        val gridPref = prefs.getString(PreferenceKeys.ShowGridPreferenceKey, "preference_grid_none")
        val isGridEnabled = gridPref != null && gridPref != "preference_grid_none"
        val isHorizonEnabled = prefs.getBoolean(PreferenceKeys.ShowAngleLinePreferenceKey, false)
        val histogramPref = prefs.getString(PreferenceKeys.HistogramPreferenceKey, "preference_histogram_off")
        val isHistogramEnabled = histogramPref != null && histogramPref != "preference_histogram_off"
        val timerSec = (appInterface.getTimerPref() / 1000L).coerceAtLeast(0L)
        val aspectRatio = detectCurrentAspectRatio(preview.getCurrentPictureSize())

        _uiState.update { state ->
            state.copy(
                cameraReady = controller != null,
                selectedMode = currentMode,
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
                isGridEnabled = isGridEnabled,
                isHorizonLevelEnabled = isHorizonEnabled,
                isHistogramEnabled = isHistogramEnabled,
                supportsHistogram = activity.supportsPreviewBitmaps(),
                isFocusPeakingEnabled = appInterface.getFocusPeakingPref(),
                supportsFocusPeaking = activity.supportsPreviewBitmaps(),
                isAutoLevelEnabled = appInterface.getAutoStabilisePref(),
                supportsAutoLevel = activity.supportsAutoStabilise(),
            )
        }
    }

    /**
     * Actualizacion ligera llamada desde el bucle de DrawPreview (~10 Hz) para telemetria en vivo,
     * contador de grabacion y cuenta regresiva sin sobrecargar el hilo principal.
     */
    fun onPreviewFrameTelemetry() {
        val now = SystemClock.uptimeMillis()
        if (now - lastTelemetryUptimeMs < 100L) return
        lastTelemetryUptimeMs = now

        val preview = activity.getPreview() ?: return
        val controller = preview.getCameraController()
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

    fun onQueueChanged(queueFull: Boolean) {
        _uiState.update { it.copy(isQueueFull = queueFull) }
    }

    fun onShutterClick() {
        activity.clickedTakePhoto(null)
        syncFromCamera()
    }

    fun onPauseVideoClick() {
        activity.clickedPauseVideo(null)
        syncFromCamera()
    }

    fun onSwitchCamera() {
        activity.clickedSwitchCamera(null)
    }

    fun onOpenGallery() {
        activity.clickedGallery(null)
    }

    fun onOpenSettings() {
        activity.clickedSettings(null)
    }

    fun onCycleFlash() {
        activity.clickedCycleFlash(null)
        syncFromCamera()
    }

    fun onCycleTimer() {
        val current = _uiState.value.timerPrefSeconds
        val next = when (current) {
            0L -> 3L
            3L -> 5L
            5L -> 10L
            else -> 0L
        }
        onSelectTimerSeconds(next)
    }

    fun onCycleRaw() {
        activity.clickedCycleRaw(null)
        syncFromCamera()
    }

    fun onToggleHdr() {
        if (!_uiState.value.supportsHdr) return
        val enable = !_uiState.value.isHdrEnabled
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        val value = if (enable) "preference_photo_mode_hdr" else "preference_photo_mode_std"
        prefs.edit().putString(PreferenceKeys.PhotoModePreferenceKey, value).apply()
        activity.updateForSettings(true, "")
        syncFromCamera()
    }

    fun onSelectMode(mode: CameraMode) {
        val preview = activity.getPreview() ?: return
        val currentlyVideo = preview.isVideo()
        if (preview.isVideoRecording()) return

        when (mode) {
            CameraMode.VIDEO -> {
                _uiState.update { it.copy(selectedMode = CameraMode.VIDEO) }
                if (!currentlyVideo) {
                    activity.clickedSwitchVideo(null)
                }
            }
            CameraMode.PHOTO -> {
                _uiState.update { it.copy(selectedMode = CameraMode.PHOTO) }
                if (currentlyVideo) {
                    activity.clickedSwitchVideo(null)
                }
            }
            CameraMode.PRO -> {
                _uiState.update { it.copy(selectedMode = CameraMode.PRO) }
                if (currentlyVideo) {
                    activity.clickedSwitchVideo(null)
                }
            }
        }
        syncFromCamera()
    }

    fun onSelectProParameter(parameter: ProParameter) {
        _uiState.update { it.copy(activeProParameter = parameter) }
    }

    fun onToggleQuickSettings(open: Boolean) {
        _uiState.update { it.copy(isQuickSettingsOpen = open) }
    }

    fun onToggleZoomExpanded() {
        _uiState.update { it.copy(isZoomExpanded = !it.isZoomExpanded) }
    }

    fun onZoomIndexChange(newIndex: Int) {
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

    fun onToggleManualIso(manual: Boolean) {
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
        if (!state.isManualIso) {
            onToggleManualIso(true)
        }
        val min = state.minIso.toDouble().coerceAtLeast(1.0)
        val max = state.maxIso.toDouble().coerceAtLeast(min + 1.0)
        val iso = exp(ln(min) + fraction.coerceIn(0f, 1f) * ln(max / min)).roundToInt()
            .coerceIn(state.minIso, state.maxIso)
        activity.getPreview()?.setISO(iso)
        _uiState.update { it.copy(isManualIso = true, manualIso = iso) }
    }

    fun onExposureTimeFractionChange(fraction: Float) {
        val state = _uiState.value
        if (!state.supportsExposureTime) return
        if (!state.isManualIso) {
            onToggleManualIso(true)
        }
        val min = state.minExposureTimeNs.toDouble().coerceAtLeast(1.0)
        val max = state.maxExposureTimeNs.toDouble().coerceAtLeast(min + 1.0)
        val expNs = exp(ln(min) + fraction.coerceIn(0f, 1f) * ln(max / min)).toLong()
            .coerceIn(state.minExposureTimeNs, state.maxExposureTimeNs)
        activity.getPreview()?.setExposureTime(expNs)
        _uiState.update { it.copy(isManualIso = true, manualExposureTimeNs = expNs) }
    }

    fun onToggleManualFocus(manual: Boolean) {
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
        val preview = activity.getPreview() ?: return
        if (!state.supportsManualFocus) return
        if (!state.isManualFocus) {
            preview.updateFocus("focus_mode_manual2", true, false)
        }
        val scaled = ((Math.pow(100.0, fraction.coerceIn(0f, 1f).toDouble()) - 1.0) / 99.0).toFloat()
        val distance = (scaled * state.minFocusDistance).coerceIn(0f, state.minFocusDistance)
        preview.setFocusDistance(distance, false, false)
        _uiState.update { it.copy(isManualFocus = true, focusDistance = distance) }
    }

    fun onExposureCompChange(newValue: Int) {
        val state = _uiState.value
        if (!state.supportsExposureComp) return
        val clamped = newValue.coerceIn(state.minExposureComp, state.maxExposureComp)
        activity.getPreview()?.setExposure(clamped)
        _uiState.update { it.copy(exposureComp = clamped) }
    }

    fun onToggleManualWb(manual: Boolean) {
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
        if (!state.isManualWb) {
            onToggleManualWb(true)
        }
        val clamped = tempKelvin.coerceIn(state.minWbTemp, state.maxWbTemp)
        activity.getPreview()?.setWhiteBalanceTemperature(clamped)
        _uiState.update { it.copy(isManualWb = true, wbTemperature = clamped) }
    }

    fun onSelectTimerSeconds(seconds: Long) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        prefs.edit().putString(PreferenceKeys.TimerPreferenceKey, seconds.toString()).apply()
        _uiState.update { it.copy(timerPrefSeconds = seconds) }
    }

    fun onSelectAspectRatio(option: AspectRatioOption) {
        val preview = activity.getPreview() ?: return
        val appInterface = activity.getApplicationInterface() ?: return
        val sizes = preview.getSupportedPictureSizes(true) ?: return
        if (sizes.isEmpty()) return

        val dm = activity.resources.displayMetrics
        val fullRatio = max(dm.widthPixels, dm.heightPixels).toFloat() /
            min(dm.widthPixels, dm.heightPixels).coerceAtLeast(1).toFloat()

        val targetRatio = when (option) {
            AspectRatioOption.RATIO_4_3 -> 4f / 3f
            AspectRatioOption.RATIO_16_9 -> 16f / 9f
            AspectRatioOption.RATIO_FULL -> fullRatio
        }

        // Elegir la resolucion de mayor megapixeles dentro de la tolerancia de relacion de aspecto
        val matching = sizes.filter { size ->
            val r = max(size.width, size.height).toFloat() / min(size.width, size.height).coerceAtLeast(1).toFloat()
            abs(r - targetRatio) <= 0.08f
        }
        val chosen = (matching.maxByOrNull { it.width.toLong() * it.height.toLong() }
            ?: sizes.minByOrNull { size ->
                val r = max(size.width, size.height).toFloat() / min(size.width, size.height).coerceAtLeast(1).toFloat()
                abs(r - targetRatio)
            }) ?: return

        appInterface.setCameraResolutionPref(chosen.width, chosen.height)
        activity.updateForSettings(true, "")
        _uiState.update { it.copy(selectedAspectRatio = option) }
        syncFromCamera()
    }

    fun onToggleGrid(enabled: Boolean) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        val value = if (enabled) "preference_grid_3x3" else "preference_grid_none"
        prefs.edit().putString(PreferenceKeys.ShowGridPreferenceKey, value).apply()
        activity.getApplicationInterface()?.getDrawPreview()?.updateSettings()
        _uiState.update { it.copy(isGridEnabled = enabled) }
    }

    fun onToggleHorizonLevel(enabled: Boolean) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        prefs.edit().putBoolean(PreferenceKeys.ShowAngleLinePreferenceKey, enabled).apply()
        activity.getApplicationInterface()?.getDrawPreview()?.updateSettings()
        _uiState.update { it.copy(isHorizonLevelEnabled = enabled) }
    }

    fun onToggleHistogram(enabled: Boolean) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        val value = if (enabled) "preference_histogram_rgb" else "preference_histogram_off"
        prefs.edit().putString(PreferenceKeys.HistogramPreferenceKey, value).apply()
        activity.getApplicationInterface()?.getDrawPreview()?.updateSettings()
        _uiState.update { it.copy(isHistogramEnabled = enabled) }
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

    private fun detectCurrentAspectRatio(size: CameraController.Size?): AspectRatioOption {
        if (size == null || size.width <= 0 || size.height <= 0) return AspectRatioOption.RATIO_4_3
        val ratio = max(size.width, size.height).toFloat() / min(size.width, size.height).toFloat()
        return when {
            abs(ratio - (4f / 3f)) <= 0.08f -> AspectRatioOption.RATIO_4_3
            abs(ratio - (16f / 9f)) <= 0.08f -> AspectRatioOption.RATIO_16_9
            else -> AspectRatioOption.RATIO_FULL
        }
    }

    private fun computeRemainingTimerSec(isOnTimer: Boolean, timerEndTimeMs: Long): Long {
        if (!isOnTimer) return 0L
        val remainingMs = timerEndTimeMs - System.currentTimeMillis()
        return ((remainingMs + 999L) / 1000L).coerceAtLeast(0L)
    }
}
