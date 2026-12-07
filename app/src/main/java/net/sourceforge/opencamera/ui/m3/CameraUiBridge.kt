package net.sourceforge.opencamera.ui.m3

import android.graphics.Bitmap
import android.os.SystemClock
import android.preference.PreferenceManager
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import net.sourceforge.opencamera.MainActivity
import net.sourceforge.opencamera.PreferenceKeys
import net.sourceforge.opencamera.cameracontroller.CameraController
import net.sourceforge.opencamera.preview.ApplicationInterface
import kotlin.math.exp
import kotlin.math.ln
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
        val timerSec = (appInterface.getTimerPref() / 1000L).coerceAtLeast(0L)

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

    fun onCycleRaw() {
        activity.clickedCycleRaw(null)
        syncFromCamera()
    }

    fun onSelectMode(mode: CameraMode) {
        val preview = activity.preview ?: return
        val currentlyVideo = preview.isVideo
        if (preview.isVideoRecording) return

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

    fun onZoomIndexChange(newIndex: Int) {
        val preview = activity.preview ?: return
        if (!preview.supportsZoom() || preview.cameraController == null) return
        val clamped = newIndex.coerceIn(0, preview.maxZoom.coerceAtLeast(0))
        preview.zoomTo(clamped, false, false)
        _uiState.update {
            it.copy(
                zoomIndex = clamped,
                zoomRatio = preview.getZoomRatio(clamped),
            )
        }
    }

    fun onToggleManualIso(manual: Boolean) {
        val preview = activity.preview ?: return
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        val editor = prefs.edit()
        val controller = preview.cameraController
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
            }.coerceIn(preview.minimumISO, preview.maximumISO.coerceAtLeast(preview.minimumISO))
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
        activity.preview?.setISO(iso)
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
        activity.preview?.setExposureTime(expNs)
        _uiState.update { it.copy(isManualIso = true, manualExposureTimeNs = expNs) }
    }

    fun onToggleManualFocus(manual: Boolean) {
        val preview = activity.preview ?: return
        val targetMode = if (manual) {
            "focus_mode_manual2"
        } else if (preview.isVideo) {
            "focus_mode_continuous_video"
        } else {
            "focus_mode_continuous_picture"
        }
        preview.updateFocus(targetMode, true, false)
        syncFromCamera()
    }

    fun onFocusDistanceFractionChange(fraction: Float) {
        val state = _uiState.value
        val preview = activity.preview ?: return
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
        activity.preview?.setExposure(clamped)
        _uiState.update { it.copy(exposureComp = clamped) }
    }

    fun onToggleManualWb(manual: Boolean) {
        val preview = activity.preview ?: return
        val controller = preview.cameraController ?: return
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
        activity.preview?.setWhiteBalanceTemperature(clamped)
        _uiState.update { it.copy(isManualWb = true, wbTemperature = clamped) }
    }

    fun onSelectTimerSeconds(seconds: Long) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        prefs.edit().putString(PreferenceKeys.TimerPreferenceKey, seconds.toString()).apply()
        _uiState.update { it.copy(timerPrefSeconds = seconds) }
    }

    fun onToggleGrid(enabled: Boolean) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        val value = if (enabled) "preference_grid_3x3" else "preference_grid_none"
        prefs.edit().putString(PreferenceKeys.ShowGridPreferenceKey, value).apply()
        activity.applicationInterface?.drawPreview?.updateSettings()
        _uiState.update { it.copy(isGridEnabled = enabled) }
    }

    fun onToggleFocusPeaking(enabled: Boolean) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        val value = if (enabled) "preference_focus_peaking_on" else "preference_focus_peaking_off"
        prefs.edit().putString(PreferenceKeys.FocusPeakingPreferenceKey, value).apply()
        activity.applicationInterface?.drawPreview?.updateSettings()
        _uiState.update { it.copy(isFocusPeakingEnabled = enabled) }
    }

    fun onToggleAutoLevel(enabled: Boolean) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        prefs.edit().putBoolean(PreferenceKeys.AutoStabilisePreferenceKey, enabled).apply()
        activity.applicationInterface?.drawPreview?.updateSettings()
        _uiState.update { it.copy(isAutoLevelEnabled = enabled) }
    }

    private fun computeRemainingTimerSec(isOnTimer: Boolean, timerEndTimeMs: Long): Long {
        if (!isOnTimer) return 0L
        val remainingMs = timerEndTimeMs - System.currentTimeMillis()
        return ((remainingMs + 999L) / 1000L).coerceAtLeast(0L)
    }
}
