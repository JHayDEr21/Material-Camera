package net.sourceforge.opencamera.ui.camera

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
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
import net.sourceforge.opencamera.ui.settings.FullSettingsScreen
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

    BackHandler(enabled = state.isFullSettingsOpen || state.isProTrayVisible) {
        if (state.isFullSettingsOpen) {
            bridge.onCloseFullSettings()
        } else if (state.isProTrayVisible) {
            bridge.onToggleProTray()
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Bisel superior OLED negro puro con barra minimalista
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black)
                    .statusBarsPadding(),
            ) {
                PixelTopBar(
                    state = state,
                    onOpenQuickSettings = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        bridge.onToggleQuickSettings(true)
                    },
                    onCycleFlash = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        bridge.onCycleFlash()
                    },
                )
            }

            // Visor central encuadrado con esquinas redondeadas de 28.dp (MaterialTheme.shapes.extraLarge)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .then(
                        if (state.isDemoMode) {
                            Modifier
                                .background(Color.Black)
                                .clip(MaterialTheme.shapes.extraLarge)
                        } else {
                            Modifier
                        },
                    ),
            ) {
                if (state.isDemoMode) {
                    DemoViewfinderLayer(
                        state = state,
                        onPinchZoom = bridge::onDemoPinchZoom,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    // Recorta visualmente el visor de hardware en negro OLED sin tapar el centro
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val cornerPx = 28.dp.toPx()
                        val maskPath = Path().apply {
                            fillType = PathFillType.EvenOdd
                            addRect(Rect(0f, 0f, size.width, size.height))
                            addRoundRect(
                                RoundRect(
                                    rect = Rect(0f, 0f, size.width, size.height),
                                    cornerRadius = CornerRadius(cornerPx, cornerPx),
                                ),
                            )
                        }
                        drawPath(path = maskPath, color = Color.Black)
                    }
                }

                // Fallback discreto si la camara aun no abre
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
                        modifier = Modifier.align(Alignment.Center),
                    )
                }

                // Cuenta regresiva centrada
                androidx.compose.animation.AnimatedVisibility(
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

                // Zona inferior despejada dentro del visor: Capsula de Zoom + Bandeja Pro (cuando este activa)
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (state.supportsZoom && state.maxZoomIndex > 0) {
                        PixelZoomCapsule(
                            state = state,
                            onZoomRatioStep = { ratio ->
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                bridge.onZoomRatioStep(ratio)
                            },
                            modifier = Modifier.padding(
                                bottom = if (state.isProTrayVisible && !state.isRecording) 8.dp else 16.dp,
                            ),
                        )
                    }

                    AnimatedVisibility(
                        visible = state.isProTrayVisible && !state.isRecording && !state.isVideoMode,
                        enter = fadeIn() + slideInVertically { it / 2 },
                        exit = fadeOut() + slideOutVertically { it / 2 },
                    ) {
                        PixelProTray(
                            state = state,
                            onSelectParameter = bridge::onSelectProParameter,
                            onToggleManualIso = bridge::onToggleManualIso,
                            onIsoFractionChange = bridge::onIsoFractionChange,
                            onExposureTimeFractionChange = bridge::onExposureTimeFractionChange,
                            onToggleManualFocus = bridge::onToggleManualFocus,
                            onFocusDistanceFractionChange = bridge::onFocusDistanceFractionChange,
                            onExposureCompChange = bridge::onExposureCompChange,
                            onToggleManualWb = bridge::onToggleManualWb,
                            onWbTempChange = bridge::onWbTempChange,
                        )
                    }
                }
            }

            // Dock inferior OLED negro puro de 3 niveles (Firma Pixel Camera 9)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black)
                    .navigationBarsPadding(),
            ) {
                PixelBottomDock(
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
                    onSelectPixelMode = { mode ->
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        bridge.onSelectPixelMode(mode)
                    },
                    onToggleVideoMode = { video ->
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        bridge.onToggleVideoMode(video)
                    },
                    onOpenQuickSettings = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        bridge.onToggleQuickSettings(true)
                    },
                    onToggleProTray = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        bridge.onToggleProTray()
                    },
                )
            }
        }

        // Hoja modal de ajustes rapidos Material 3 (Pixel Camera)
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
                    onCycleFlash = bridge::onCycleFlash,
                    onToggleHdr = bridge::onToggleHdr,
                    onCycleRaw = bridge::onCycleRaw,
                    onToggleGrid = bridge::onToggleGrid,
                    onToggleHorizonLevel = bridge::onToggleHorizonLevel,
                    onToggleHistogram = bridge::onToggleHistogram,
                    onToggleFocusPeaking = bridge::onToggleFocusPeaking,
                    onSelectAspectRatio = bridge::onSelectAspectRatio,
                    onSelectTimer = bridge::onSelectTimerSeconds,
                    onOpenFullSettings = bridge::onOpenFullSettings,
                )
            }
        }

        // Pantalla completa de ajustes en Jetpack Compose Material 3
        AnimatedVisibility(
            visible = state.isFullSettingsOpen,
            enter = fadeIn() + slideInVertically { it / 8 },
            exit = fadeOut() + slideOutVertically { it / 8 },
        ) {
            FullSettingsScreen(
                state = state,
                bridge = bridge,
                onBack = bridge::onCloseFullSettings,
            )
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
        targetValue = state.demoZoom.coerceIn(0.6f, 5.0f),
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
        (abs(state.focusDistance - 2.0f) * 0.6f).coerceIn(0f, 6.dp.value).dp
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
        color = Color.Black,
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = frameModifier
                    .clip(MaterialTheme.shapes.extraLarge)
                    .clipToBounds(),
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
