package net.sourceforge.opencamera.ui.camera

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import net.sourceforge.opencamera.R
import net.sourceforge.opencamera.ui.theme.tabular
import kotlin.math.abs
import kotlin.math.pow

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CameraScreen(
    bridge: CameraUiBridge,
    modifier: Modifier = Modifier,
) {
    val state by bridge.uiState.collectAsStateWithLifecycle()
    val haptics = LocalHapticFeedback.current

    Box(modifier = modifier.fillMaxSize()) {
        // Visor simulado interactivo para pruebas de UI en Waydroid / emuladores sin sensor
        if (state.isDemoMode) {
            DemoViewfinderLayer(
                state = state,
                onPinchZoom = bridge::onDemoPinchZoom,
                modifier = Modifier.fillMaxSize(),
            )
        }

        Box(
            modifier = Modifier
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

            // Boton discreto de respaldo si la camara aun no abre o pantalla negra
            if (!state.cameraReady && !state.isDemoMode) {
                AssistChip(
                    onClick = bridge::enableDemoMode,
                    label = {
                        Text(
                            text = "Demo UI",
                            style = MaterialTheme.typography.labelMedium,
                        )
                    },
                    colors = AssistChipDefaults.assistChipColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f),
                        labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(top = 120.dp),
                )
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
}

@Composable
private fun DemoViewfinderLayer(
    state: CameraUiState,
    onPinchZoom: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val animatedScale by animateFloatAsState(
        targetValue = state.demoZoom.coerceIn(0.6f, 4.0f),
        label = "demoZoomScale",
    )
    val animatedEv by animateFloatAsState(
        targetValue = state.demoExposureEv,
        label = "demoExposureEv",
    )
    val animatedKelvin by animateIntAsState(
        targetValue = state.demoKelvin,
        label = "demoKelvin",
    )
    val flashAlpha = remember { Animatable(0f) }
    var tapFocusPoint by remember { mutableStateOf<Offset?>(null) }

    LaunchedEffect(state.demoFlashPulse) {
        if (state.demoFlashPulse > 0) {
            val peakAlpha = if (state.currentFlashValue != "flash_off") 0.9f else 0.45f
            flashAlpha.snapTo(peakAlpha)
            flashAlpha.animateTo(0f, animationSpec = tween(durationMillis = 220))
        }
    }

    LaunchedEffect(tapFocusPoint) {
        if (tapFocusPoint != null) {
            delay(1100L)
            tapFocusPoint = null
        }
    }

    val colorMatrix = remember(animatedEv, animatedKelvin) {
        buildDemoColorMatrix(exposureEv = animatedEv, kelvin = animatedKelvin)
    }
    val focusBlurDp = if (state.isManualFocus) {
        (abs(state.focusDistance - 2.0f) * 0.6f).coerceIn(0f, 6f).dp
    } else {
        0.dp
    }

    val frameModifier = when (state.selectedAspectRatio) {
        AspectRatioOption.RATIO_4_3 -> Modifier
            .fillMaxWidth()
            .aspectRatio(3f / 4f)
        AspectRatioOption.RATIO_16_9 -> Modifier
            .fillMaxWidth()
            .aspectRatio(9f / 16f)
        AspectRatioOption.RATIO_FULL -> Modifier.fillMaxSize()
    }

    val gridLineColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
    val horizonColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)
    val focusRingColor = MaterialTheme.colorScheme.primary
    val flashOverlayColor = MaterialTheme.colorScheme.onSurface
    val currentZoom by rememberUpdatedState(state.demoZoom)

    Surface(
        modifier = modifier
            .pointerInput(Unit) {
                detectTransformGestures { _, _, zoom, _ ->
                    if (zoom != 1f) {
                        onPinchZoom(currentZoom * zoom)
                    }
                }
            }
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    tapFocusPoint = offset
                }
            },
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = frameModifier.clipToBounds(),
            ) {
                Image(
                    painter = painterResource(id = R.drawable.demo_camera_feed),
                    contentDescription = "Visor simulado",
                    contentScale = ContentScale.Crop,
                    colorFilter = ColorFilter.colorMatrix(colorMatrix),
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = animatedScale * if (state.isFrontCamera) -1f else 1f
                            scaleY = animatedScale
                        }
                        .then(if (focusBlurDp > 0.dp) Modifier.blur(focusBlurDp) else Modifier),
                )

                // Asistentes visuales simulados (cuadricula 3x3 y nivel de horizonte)
                if (state.isGridEnabled || state.isHorizonLevelEnabled) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        if (state.isGridEnabled) {
                            val w = size.width
                            val h = size.height
                            drawLine(gridLineColor, Offset(w / 3f, 0f), Offset(w / 3f, h), strokeWidth = 1.dp.toPx())
                            drawLine(gridLineColor, Offset(2f * w / 3f, 0f), Offset(2f * w / 3f, h), strokeWidth = 1.dp.toPx())
                            drawLine(gridLineColor, Offset(0f, h / 3f), Offset(w, h / 3f), strokeWidth = 1.dp.toPx())
                            drawLine(gridLineColor, Offset(0f, 2f * h / 3f), Offset(w, 2f * h / 3f), strokeWidth = 1.dp.toPx())
                        }
                        if (state.isHorizonLevelEnabled) {
                            val cy = size.height / 2f
                            val cx = size.width / 2f
                            drawLine(
                                color = horizonColor,
                                start = Offset(cx - 56.dp.toPx(), cy),
                                end = Offset(cx + 56.dp.toPx(), cy),
                                strokeWidth = 2.dp.toPx(),
                            )
                        }
                    }
                }
            }

            // Anillo de enfoque al tocar el visor demo
            tapFocusPoint?.let { point ->
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawCircle(
                        color = focusRingColor,
                        radius = 32.dp.toPx(),
                        center = point,
                        style = Stroke(width = 2.dp.toPx()),
                    )
                }
            }

            // Destello de captura / flash
            if (flashAlpha.value > 0.01f) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawRect(color = flashOverlayColor.copy(alpha = flashAlpha.value))
                }
            }
        }
    }
}

private fun buildDemoColorMatrix(exposureEv: Float, kelvin: Int): ColorMatrix {
    val brightnessGain = 2f.pow(exposureEv * 0.45f).coerceIn(0.25f, 2.8f)
    val tempNorm = ((kelvin - 5500) / 4500f).coerceIn(-1f, 1f)
    val rBalance = 1f + (tempNorm * 0.22f)
    val gBalance = 1f + (if (tempNorm > 0f) tempNorm * 0.04f else 0f)
    val bBalance = 1f - (tempNorm * 0.26f)

    return ColorMatrix(
        floatArrayOf(
            brightnessGain * rBalance, 0f, 0f, 0f, 0f,
            0f, brightnessGain * gBalance, 0f, 0f, 0f,
            0f, 0f, brightnessGain * bBalance, 0f, 0f,
            0f, 0f, 0f, 1f, 0f,
        ),
    )
}
