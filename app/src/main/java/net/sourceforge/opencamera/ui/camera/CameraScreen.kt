package net.sourceforge.opencamera.ui.camera

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import net.sourceforge.opencamera.ui.theme.tabular

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CameraScreen(
    bridge: CameraUiBridge,
    modifier: Modifier = Modifier,
) {
    val state by bridge.uiState.collectAsStateWithLifecycle()
    val haptics = LocalHapticFeedback.current

    Box(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        // Barra superior + telemetria en vivo
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            TopActionBar(
                state = state,
                onCycleFlash = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    bridge.onCycleFlash()
                },
                onCycleTimer = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    bridge.onCycleTimer()
                },
                onToggleHdr = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    bridge.onToggleHdr()
                },
                onCycleRaw = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    bridge.onCycleRaw()
                },
                onOpenQuickSettings = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    bridge.onToggleQuickSettings(true)
                },
            )

            LiveTelemetryBar(state = state)

            if (state.isRecording) {
                RecordingStatusPill(
                    durationMs = state.recordingDurationMs,
                    isPaused = state.isRecordingPaused,
                )
            }
        }

        // Cuenta regresiva centrada
        AnimatedVisibility(
            visible = state.isTimerActive && state.timerRemainingSeconds > 0L,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center),
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.85f),
                contentColor = MaterialTheme.colorScheme.primary,
            ) {
                Text(
                    text = state.timerRemainingSeconds.toString(),
                    style = MaterialTheme.typography.headlineLarge.tabular(),
                    modifier = Modifier.padding(horizontal = 28.dp, vertical = 20.dp),
                )
            }
        }

        // Dock inferior: panel Pro, capsula de zoom, selector de modos y obturador
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            AnimatedVisibility(
                visible = state.selectedMode == CameraMode.PRO && !state.isRecording,
                enter = fadeIn(),
                exit = fadeOut(),
            ) {
                ProManualControlsPanel(
                    state = state,
                    onSelectParameter = bridge::onSelectProParameter,
                    onToggleManualIso = bridge::onToggleManualIso,
                    onIsoFractionChange = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        bridge.onIsoFractionChange(it)
                    },
                    onExposureTimeFractionChange = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        bridge.onExposureTimeFractionChange(it)
                    },
                    onToggleManualFocus = bridge::onToggleManualFocus,
                    onFocusDistanceFractionChange = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        bridge.onFocusDistanceFractionChange(it)
                    },
                    onExposureCompChange = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        bridge.onExposureCompChange(it)
                    },
                    onToggleManualWb = bridge::onToggleManualWb,
                    onWbTempChange = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        bridge.onWbTempChange(it)
                    },
                )
            }

            if (state.supportsZoom && state.maxZoomIndex > 0) {
                ZoomCapsule(
                    state = state,
                    onToggleExpanded = bridge::onToggleZoomExpanded,
                    onZoomIndexChange = { index ->
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        bridge.onZoomIndexChange(index)
                    },
                    onZoomRatioStep = { ratio ->
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        bridge.onZoomRatioStep(ratio)
                    },
                )
            }

            if (!state.isRecording) {
                CameraModeSelector(
                    selectedMode = state.selectedMode,
                    onSelectMode = { mode ->
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        bridge.onSelectMode(mode)
                    },
                )
            }

            BottomCaptureBar(
                state = state,
                onGalleryClick = bridge::onOpenGallery,
                onShutterClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    bridge.onShutterClick()
                },
                onPauseVideoClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    bridge.onPauseVideoClick()
                },
                onSwitchCamera = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    bridge.onSwitchCamera()
                },
            )
        }

        // Hoja modal de ajustes rapidos Material 3
        if (state.isQuickSettingsOpen) {
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ModalBottomSheet(
                onDismissRequest = { bridge.onToggleQuickSettings(false) },
                sheetState = sheetState,
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ) {
                QuickSettingsSheetContent(
                    state = state,
                    onSelectAspectRatio = bridge::onSelectAspectRatio,
                    onSelectTimer = bridge::onSelectTimerSeconds,
                    onCycleRaw = bridge::onCycleRaw,
                    onToggleHdr = bridge::onToggleHdr,
                    onToggleGrid = bridge::onToggleGrid,
                    onToggleHorizonLevel = bridge::onToggleHorizonLevel,
                    onToggleHistogram = bridge::onToggleHistogram,
                    onToggleFocusPeaking = bridge::onToggleFocusPeaking,
                    onToggleAutoLevel = bridge::onToggleAutoLevel,
                    onOpenFullSettings = {
                        bridge.onToggleQuickSettings(false)
                        bridge.onOpenSettings()
                    },
                )
            }
        }
    }
}
