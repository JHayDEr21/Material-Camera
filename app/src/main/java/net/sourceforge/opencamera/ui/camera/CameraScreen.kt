package net.sourceforge.opencamera.ui.camera

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BrightnessMedium
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import net.sourceforge.opencamera.R
import net.sourceforge.opencamera.ui.settings.FullSettingsScreen
import net.sourceforge.opencamera.ui.theme.tabular
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

private val PixelSpring = spring<Float>(dampingRatio = 0.78f, stiffness = 400f)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CameraScreen(
    bridge: CameraUiBridge,
    modifier: Modifier = Modifier,
) {
    val state by bridge.uiState.collectAsStateWithLifecycle()
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current

    var shutterBouncePulse by remember { mutableIntStateOf(0) }
    var tapFocusPoint by remember { mutableStateOf<Offset?>(null) }
    var focusSessionId by remember { mutableIntStateOf(0) }
    var isDraggingExposure by remember { mutableStateOf(false) }

    val focusRingScale = remember { Animatable(1.4f) }
    val focusRingAlpha = remember { Animatable(0f) }
    val captureFlashAlpha = remember { Animatable(0f) }
    val switchBlurDp = remember { Animatable(0f) }
    val switchScale = remember { Animatable(1f) }
    val switchAlpha = remember { Animatable(1f) }

    BackHandler(enabled = state.isFullSettingsOpen || state.isProTrayVisible) {
        if (state.isFullSettingsOpen) {
            bridge.onCloseFullSettings()
        } else if (state.isProTrayVisible) {
            bridge.onToggleProTray()
        }
    }

    // Animacion de giro/escala/desenfoque al alternar camara frontal/trasera
    LaunchedEffect(state.cameraSwitchPulse) {
        if (state.cameraSwitchPulse > 0) {
            launch {
                switchScale.snapTo(0.92f)
                switchScale.animateTo(1f, animationSpec = PixelSpring)
            }
            launch {
                switchAlpha.snapTo(0.55f)
                switchAlpha.animateTo(1f, animationSpec = tween(220))
            }
            launch {
                switchBlurDp.snapTo(12f)
                switchBlurDp.animateTo(0f, animationSpec = tween(240))
            }
        }
    }

    // Destello rapido al capturar (hardware y demo)
    LaunchedEffect(shutterBouncePulse, state.demoFlashPulse) {
        if (shutterBouncePulse > 0 || state.demoFlashPulse > 0) {
            captureFlashAlpha.snapTo(0.65f)
            captureFlashAlpha.animateTo(0f, animationSpec = tween(durationMillis = 180))
        }
    }

    // Anillo tactil de enfoque + auto-atenuacion tras 2 segundos
    LaunchedEffect(focusSessionId, isDraggingExposure) {
        if (focusSessionId > 0 && tapFocusPoint != null) {
            focusRingAlpha.snapTo(1f)
            focusRingScale.snapTo(1.4f)
            focusRingScale.animateTo(1.0f, animationSpec = PixelSpring)
            if (!isDraggingExposure) {
                delay(2000L)
                focusRingAlpha.animateTo(0f, animationSpec = tween(280))
                tapFocusPoint = null
            }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Bisel superior OLED negro puro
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
                    onOpenColorProfiles = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        bridge.onToggleQuickSettings(true)
                    },
                    onAnalyzeScene = bridge::onAnalyzeScene,
                )
            }

            // Contenedor del visor con morfing animado de relacion de aspecto
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(if (state.isDemoMode) Color.Black else Color.Transparent),
                contentAlignment = Alignment.Center,
            ) {
                val viewportWidthPx = constraints.maxWidth.toFloat()
                val viewportHeightPx = constraints.maxHeight.toFloat()
                val containerAspect = (viewportWidthPx / viewportHeightPx.coerceAtLeast(1f))
                    .coerceIn(0.01f, 4.0f)
                val targetAspectRatio = when (state.selectedAspectRatio) {
                    AspectRatioOption.RATIO_1_1 -> 1f
                    AspectRatioOption.RATIO_4_3 -> 3f / 4f
                    AspectRatioOption.RATIO_3_2 -> 2f / 3f
                    AspectRatioOption.RATIO_16_9 -> 9f / 16f
                    AspectRatioOption.RATIO_21_9 -> 9f / 21f
                    AspectRatioOption.RATIO_FULL -> containerAspect
                }
                val animatedAspect by animateFloatAsState(
                    targetValue = targetAspectRatio,
                    animationSpec = PixelSpring,
                    label = "viewfinderAspect",
                )

                Canvas(modifier = Modifier.fillMaxSize()) {
                    val viewportRatio = animatedAspect.coerceAtLeast(0.01f)
                    val frameHeight = minOf(size.height, size.width / viewportRatio)
                    val frameWidth = frameHeight * viewportRatio
                    val left = (size.width - frameWidth) / 2f
                    val top = (size.height - frameHeight) / 2f
                    val corner = 28.dp.toPx()
                    val mask = Path().apply {
                        fillType = PathFillType.EvenOdd
                        addRect(Rect(0f, 0f, size.width, size.height))
                        addRoundRect(
                            RoundRect(
                                rect = Rect(left, top, left + frameWidth, top + frameHeight),
                                cornerRadius = CornerRadius(corner, corner),
                            ),
                        )
                    }
                    drawPath(mask, Color.Black)
                }

                val currentZoomDelta by rememberUpdatedState(bridge::onPinchZoomFactor)
                val currentTap by rememberUpdatedState { offset: Offset ->
                    tapFocusPoint = offset
                    focusSessionId++
                    bridge.onViewfinderTap(offset.x, offset.y)
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false)
                                do {
                                    val event = awaitPointerEvent()
                                    val pressedCount = event.changes.count { it.pressed }
                                    if (pressedCount >= 2) {
                                        val zoomChange = event.calculateZoom()
                                        if (abs(zoomChange - 1f) > 0.005f) {
                                            currentZoomDelta(zoomChange)
                                        }
                                        event.changes.forEach { it.consume() }
                                    }
                                } while (event.changes.any { it.pressed })
                            }
                        }
                        .pointerInput(Unit) {
                            var totalX = 0f
                            var totalY = 0f
                            var handled = false
                            detectDragGestures(
                                onDragStart = {
                                    totalX = 0f
                                    totalY = 0f
                                    handled = false
                                },
                            ) { change, dragAmount ->
                                totalX += dragAmount.x
                                totalY += dragAmount.y
                                if (!handled) {
                                    if (totalY > 110f && abs(totalY) > abs(totalX) * 1.4f) {
                                        handled = true
                                        change.consume()
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        bridge.onToggleQuickSettings(true)
                                    } else if (abs(totalX) > 110f && abs(totalX) > abs(totalY) * 1.4f) {
                                        handled = true
                                        change.consume()
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        bridge.onStepModeSwipe(if (totalX < 0f) 1 else -1)
                                    }
                                }
                            }
                        }
                        .pointerInput(Unit) {
                            detectTapGestures { offset ->
                                currentTap(offset)
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    // Ventana del visor encuadrada a RoundedCornerShape(28.dp)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(animatedAspect)
                            .graphicsLayer {
                                scaleX = switchScale.value
                                scaleY = switchScale.value
                                alpha = switchAlpha.value
                            }
                            .then(
                                if (switchBlurDp.value > 0.5f) {
                                    Modifier.blur(switchBlurDp.value.dp)
                                } else {
                                    Modifier
                                },
                            ),
                    ) {
                        if (state.isDemoMode) {
                            DemoViewfinderLayer(
                                state = state,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(MaterialTheme.shapes.extraLarge),
                            )
                        } else {
                            // Recorte visual de esquinas de 28.dp en negro OLED sobre el preview real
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

                    androidx.compose.animation.AnimatedVisibility(
                        visible = state.statusBanner != null,
                        enter = fadeIn(),
                        exit = fadeOut(),
                        modifier = Modifier.align(Alignment.TopCenter).padding(top = 62.dp),
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.inverseSurface.copy(alpha = 0.94f),
                            contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                        ) {
                            Text(
                                text = state.statusBanner.orEmpty(),
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            )
                        }
                    }

                    androidx.compose.animation.AnimatedVisibility(
                        visible = state.showAiEnhanceChip && !state.aiAutoEnhanceWifiOnly,
                        enter = fadeIn() + slideInVertically { it / 2 },
                        exit = fadeOut() + slideOutVertically { it / 2 },
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 62.dp),
                    ) {
                        AssistChip(
                            onClick = bridge::onEnhanceLatestPhoto,
                            enabled = !state.isAiProcessing,
                            label = { Text("✨ Mejorar con IA") },
                            leadingIcon = {
                                Icon(
                                    imageVector = androidx.compose.material.icons.Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                )
                            },
                        )
                    }

                    androidx.compose.animation.AnimatedVisibility(
                        visible = state.selectedPixelMode == PixelCameraMode.NIGHT && !state.isVideoMode,
                        enter = fadeIn(),
                        exit = fadeOut(),
                        modifier = Modifier.align(Alignment.TopCenter).padding(top = 14.dp),
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = if (state.isDeviceSteady) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.9f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.9f)
                            },
                            contentColor = if (state.isDeviceSteady) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                        ) {
                            Text(
                                text = if (state.isDeviceSteady) "Pulso estable · Listo" else "Mantén firme el teléfono...",
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            )
                        }
                    }

                    // Cuenta regresiva animada en el centro del visor
                    androidx.compose.animation.AnimatedVisibility(
                        visible = state.isTimerActive && state.timerRemainingSeconds > 0L,
                        enter = fadeIn(),
                        exit = fadeOut(),
                        modifier = Modifier.align(Alignment.Center),
                    ) {
                        val countdownScale = remember { Animatable(1.35f) }
                        LaunchedEffect(state.timerRemainingSeconds) {
                            countdownScale.snapTo(1.35f)
                            countdownScale.animateTo(1.0f, animationSpec = PixelSpring)
                        }
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.82f),
                            contentColor = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.graphicsLayer {
                                scaleX = countdownScale.value
                                scaleY = countdownScale.value
                            },
                        ) {
                            Text(
                                text = state.timerRemainingSeconds.toString(),
                                style = MaterialTheme.typography.headlineLarge.tabular(),
                                modifier = Modifier.padding(horizontal = 30.dp, vertical = 22.dp),
                            )
                        }
                    }

                    // Anillo tactil de enfoque + barra vertical lateral de exposicion (sol)
                    val activeTap = tapFocusPoint
                    if (activeTap != null && focusRingAlpha.value > 0.01f) {
                        val focusRingColor = MaterialTheme.colorScheme.primary
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            drawCircle(
                                color = focusRingColor.copy(alpha = focusRingAlpha.value),
                                radius = 32.dp.toPx() * focusRingScale.value,
                                center = activeTap,
                                style = Stroke(width = 2.dp.toPx()),
                            )
                        }

                        if (state.supportsExposureComp) {
                            val minEv = state.minExposureComp.toFloat()
                            val maxEv = state.maxExposureComp.coerceAtLeast(state.minExposureComp + 1).toFloat()
                            val evFrac = ((state.exposureComp - minEv) / (maxEv - minEv)).coerceIn(0f, 1f)
                            val offsetX = (activeTap.x + with(density) { 46.dp.toPx() })
                                .coerceIn(0f, (viewportWidthPx - with(density) { 40.dp.toPx() }).coerceAtLeast(0f))
                            val offsetY = (activeTap.y - with(density) { 70.dp.toPx() })
                                .coerceIn(0f, (viewportHeightPx - with(density) { 140.dp.toPx() }).coerceAtLeast(0f))

                            InlineExposureBar(
                                fraction = evFrac,
                                alpha = focusRingAlpha.value,
                                onFractionChange = { newFrac ->
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    bridge.onExposureFractionChange(newFrac)
                                },
                                onDragStateChange = { dragging ->
                                    isDraggingExposure = dragging
                                },
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) },
                            )
                        }
                    }

                    // Destello rapido al capturar
                    if (captureFlashAlpha.value > 0.01f) {
                        val flashColor = MaterialTheme.colorScheme.onSurface
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            drawRect(color = flashColor.copy(alpha = captureFlashAlpha.value))
                        }
                    }

                    // Zona inferior dentro del visor: Capsula de Zoom + Bandeja Pro con coreografia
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
                                    bridge.onZoomRatioStep(ratio)
                                },
                                onZoomFractionChange = bridge::onZoomFractionChange,
                                onSetRulerExpanded = bridge::onSetZoomRulerExpanded,
                                modifier = Modifier.padding(
                                    bottom = if (state.isProTrayVisible && !state.isRecording) 8.dp else 16.dp,
                                ),
                            )
                        }

                        androidx.compose.animation.AnimatedVisibility(
                            visible = state.isProTrayVisible && !state.isRecording && !state.isVideoMode,
                            enter = slideInVertically { it / 2 } + fadeIn(),
                            exit = slideOutVertically { it / 2 } + fadeOut(),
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
            }

            // Dock inferior OLED negro puro de 3 niveles
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black)
                    .navigationBarsPadding(),
            ) {
                PixelBottomDock(
                    state = state,
                    shutterBouncePulse = shutterBouncePulse,
                    onGalleryClick = bridge::onOpenGallery,
                    onShutterClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        shutterBouncePulse++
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
                    onCycleFlash = bridge::onCycleFlash,
                    onToggleHdr = bridge::onToggleHdr,
                    onCycleRaw = bridge::onCycleRaw,
                    onToggleGrid = bridge::onToggleGrid,
                    onToggleHorizonLevel = bridge::onToggleHorizonLevel,
                    onToggleHistogram = bridge::onToggleHistogram,
                    onToggleFocusPeaking = bridge::onToggleFocusPeaking,
                    onSelectAspectRatio = bridge::onSelectAspectRatio,
                    onSelectColorProfile = bridge::onSelectColorProfile,
                    onSelectTimer = bridge::onSelectTimerSeconds,
                    onOpenFullSettings = bridge::onOpenFullSettings,
                )
            }
        }

        // Pantalla completa de ajustes en Jetpack Compose Material 3
        androidx.compose.animation.AnimatedVisibility(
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
private fun InlineExposureBar(
    fraction: Float,
    alpha: Float,
    onFractionChange: (Float) -> Unit,
    onDragStateChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentFrac by rememberUpdatedState(fraction.coerceIn(0f, 1f))
    val currentOnChange by rememberUpdatedState(onFractionChange)
    var dragFrac by remember { mutableFloatStateOf(currentFrac) }

    val trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f * alpha)
    val activeTrackColor = MaterialTheme.colorScheme.primary.copy(alpha = alpha)

    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.78f * alpha),
        modifier = modifier
            .width(34.dp)
            .height(140.dp)
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = {
                        dragFrac = currentFrac
                        onDragStateChange(true)
                    },
                    onDragEnd = { onDragStateChange(false) },
                    onDragCancel = { onDragStateChange(false) },
                ) { change, dragAmount ->
                    change.consume()
                    val h = size.height.toFloat().coerceAtLeast(1f)
                    dragFrac = (dragFrac - dragAmount / h).coerceIn(0f, 1f)
                    currentOnChange(dragFrac)
                }
            },
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.BrightnessMedium,
                contentDescription = "Exposición",
                tint = MaterialTheme.colorScheme.primary.copy(alpha = alpha),
                modifier = Modifier.size(16.dp),
            )
            Canvas(
                modifier = Modifier
                    .width(4.dp)
                    .fillMaxHeight(),
            ) {
                val x = size.width / 2f
                drawLine(
                    color = trackColor,
                    start = Offset(x, 0f),
                    end = Offset(x, size.height),
                    strokeWidth = 2.dp.toPx(),
                )
                val knobY = size.height * (1f - currentFrac)
                drawLine(
                    color = activeTrackColor,
                    start = Offset(x, size.height),
                    end = Offset(x, knobY),
                    strokeWidth = 2.5.dp.toPx(),
                )
                drawCircle(
                    color = activeTrackColor,
                    radius = 5.dp.toPx(),
                    center = Offset(x, knobY),
                )
            }
        }
    }
}

@Composable
private fun DemoViewfinderLayer(
    state: CameraUiState,
    modifier: Modifier = Modifier,
) {
    val animatedScale by animateFloatAsState(
        targetValue = state.demoZoom.coerceIn(0.6f, 10.0f),
        animationSpec = PixelSpring,
        label = "demoZoomScale",
    )
    val animatedEv by animateFloatAsState(
        targetValue = state.demoExposureEv,
        animationSpec = PixelSpring,
        label = "demoExposureEv",
    )
    val animatedKelvin by animateIntAsState(
        targetValue = state.demoKelvin,
        label = "demoKelvin",
    )

    val colorMatrix = remember(animatedEv, animatedKelvin) {
        combineColorMatrices(
            buildDemoColorMatrix(exposureEv = animatedEv, kelvin = animatedKelvin),
            state.colorProfile.colorMatrix(),
        )
    }
    val focusBlurDp = if (state.isManualFocus) {
        (abs(state.focusDistance - 2.0f) * 0.6f).coerceIn(0f, 6f).dp
    } else {
        0.dp
    }

    val gridLineColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
    val horizonColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)

    Box(modifier = modifier.clipToBounds()) {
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
