package net.sourceforge.opencamera.ui.camera

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FlashAuto
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.PanoramaHorizontal
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import net.sourceforge.opencamera.ui.theme.tabular
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.roundToInt

private val PixelSpringFloat = spring<Float>(dampingRatio = 0.78f, stiffness = 400f)
private val PixelSpringDp = spring<androidx.compose.ui.unit.Dp>(dampingRatio = 0.78f, stiffness = 400f)

/** Barra superior minimalista sobre el bisel negro superior (estilo Pixel Camera). */
@Composable
internal fun PixelTopBar(
    state: CameraUiState,
    onOpenQuickSettings: () -> Unit,
    onCycleFlash: () -> Unit,
    onOpenColorProfiles: () -> Unit,
    onAnalyzeScene: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Izquierda: insignia de relacion de aspecto + chips compactos activos (Timer / RAW / HDR)
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                onClick = onOpenQuickSettings,
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ) {
                Text(
                    text = state.selectedAspectRatio.label,
                    style = MaterialTheme.typography.labelMedium.tabular(),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }

            if (state.timerPrefSeconds > 0L) {
                Surface(
                    onClick = onOpenQuickSettings,
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                ) {
                    Text(
                        text = "${state.timerPrefSeconds}s",
                        style = MaterialTheme.typography.labelSmall.tabular(),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                    )
                }
            }

            if (state.supportsRaw && state.rawMode != RawCaptureMode.OFF && !state.isVideoMode) {
                Surface(
                    onClick = onOpenQuickSettings,
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ) {
                    Text(
                        text = state.rawMode.label,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                    )
                }
            }

            if (state.supportsHdr && state.isHdrEnabled && !state.isVideoMode) {
                Surface(
                    onClick = onOpenQuickSettings,
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                ) {
                    Text(
                        text = "HDR",
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                    )
                }
            }
        }

        // Centro: duracion en vivo solo cuando graba video
        if (state.isRecording) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(
                                if (state.isRecordingPaused) {
                                    MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.5f)
                                } else {
                                    MaterialTheme.colorScheme.error
                                },
                            ),
                    )
                    Text(
                        text = formatDuration(state.recordingDurationMs),
                        style = MaterialTheme.typography.labelMedium.tabular(),
                    )
                }
            }
        }

        // Derecha: indicador discreto DEMO + Flash rapido compacto
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (state.aiProvider == "gemini" && state.aiApiKey.isNotBlank()) {
                AssistChip(
                    onClick = onAnalyzeScene,
                    enabled = !state.isAiAnalyzing,
                    label = { Text("IA Auto", style = MaterialTheme.typography.labelSmall) },
                    leadingIcon = {
                        if (state.isAiAnalyzing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 2.dp,
                            )
                        } else {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null)
                        }
                    },
                )
            }
            if (state.isDemoMode) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                ) {
                    Text(
                        text = "DEMO",
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }

            if (state.supportsFlash) {
                FilledTonalIconButton(
                    onClick = onCycleFlash,
                    modifier = Modifier.size(38.dp),
                ) {
                    Icon(
                        imageVector = flashIconFor(state.currentFlashValue),
                        contentDescription = "Flash",
                        tint = if (state.currentFlashValue != "flash_off") {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }
            FilledTonalIconButton(
                onClick = onOpenColorProfiles,
                modifier = Modifier.size(38.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Palette,
                    contentDescription = "Perfiles de color",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * Capsula flotante de Zoom Pixel (.6x / 1x / 2x / 5x) con indicador deslizante real
 * y expansion por pulsacion larga o arrastre a regla continua (0.6x - 10.0x).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PixelZoomCapsule(
    state: CameraUiState,
    onZoomRatioStep: (Float) -> Unit,
    onZoomFractionChange: (Float) -> Unit,
    onSetRulerExpanded: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val steps = buildList {
        if (state.minZoomRatio <= 0.65f || state.isDemoMode) add(0.6f)
        add(1.0f)
        if (state.maxZoomRatio >= 2.0f || state.isDemoMode) add(2.0f)
        if (state.maxZoomRatio >= 4.8f || state.isDemoMode) add(5.0f)
    }

    AnimatedContent(
        targetState = state.isZoomRulerExpanded,
        transitionSpec = {
            (fadeIn() + scaleIn(initialScale = 0.9f)) togetherWith fadeOut()
        },
        modifier = modifier,
        label = "zoomRulerSwap",
    ) { expanded ->
        if (!expanded) {
            val closestIndex = steps.indices.minByOrNull { idx ->
                abs(steps[idx] - state.zoomRatio)
            } ?: 0
            val slotSize = 36.dp
            val slotGap = 2.dp
            val indicatorOffsetX by animateDpAsState(
                targetValue = (slotSize + slotGap) * closestIndex,
                animationSpec = PixelSpringDp,
                label = "zoomIndicatorOffset",
            )

            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.8f),
                modifier = Modifier
                    .combinedClickable(
                        onClick = {},
                        onLongClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onSetRulerExpanded(true)
                        },
                    )
                    .pointerInput(Unit) {
                        var accum = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { accum = 0f },
                        ) { _, dragAmount ->
                            accum += abs(dragAmount)
                            if (accum > 24f) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSetRulerExpanded(true)
                            }
                        }
                    },
            ) {
                Box(modifier = Modifier.padding(4.dp)) {
                    // Circulo blanco deslizante detras del lente activo
                    Surface(
                        shape = CircleShape,
                        color = Color.White,
                        modifier = Modifier
                            .offset(x = indicatorOffsetX)
                            .size(slotSize),
                    ) {}

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(slotGap),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        steps.forEachIndexed { idx, target ->
                            val isSelected = idx == closestIndex
                            val textScale by animateFloatAsState(
                                targetValue = if (isSelected) 1.08f else 1.0f,
                                animationSpec = PixelSpringFloat,
                                label = "zoomTextScale",
                            )
                            val displayText = if (isSelected) {
                                if (abs(state.zoomRatio - target) >= 0.15f) {
                                    String.format(Locale.US, "%.1fx", state.zoomRatio)
                                } else if (target < 1.0f) {
                                    ".6x"
                                } else {
                                    String.format(Locale.US, "%.0fx", target)
                                }
                            } else {
                                if (target < 1.0f) ".6" else String.format(Locale.US, "%.0f", target)
                            }

                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(slotSize)
                                    .clip(CircleShape)
                                    .clickable {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onZoomRatioStep(target)
                                    },
                            ) {
                                Text(
                                    text = displayText,
                                    style = MaterialTheme.typography.labelSmall.tabular(),
                                    color = if (isSelected) Color.Black else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.graphicsLayer {
                                        scaleX = textScale
                                        scaleY = textScale
                                    },
                                )
                            }
                        }
                    }
                }
            }
        } else {
            // Regla deslizante continua de zoom (0.6x a 10.0x)
            val minR = if (state.isDemoMode) 0.6f else state.minZoomRatio.coerceAtLeast(0.5f)
            val maxR = if (state.isDemoMode) 10.0f else state.maxZoomRatio.coerceAtLeast(minR + 0.5f)
            val currentFrac = (ln(state.zoomRatio.coerceIn(minR, maxR).toDouble() / minR) /
                ln(maxR.toDouble() / minR)).toFloat().coerceIn(0f, 1f)
            val currentFracState by rememberUpdatedState(currentFrac)
            var dragFrac by remember { mutableFloatStateOf(currentFrac) }
            var lastTick by remember { mutableIntStateOf(-1) }

            val tickColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
            val activeColor = MaterialTheme.colorScheme.primary

            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.9f),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = String.format(Locale.US, "%.1fx", state.zoomRatio),
                        style = MaterialTheme.typography.labelMedium.tabular(),
                        color = MaterialTheme.colorScheme.primary,
                    )

                    Canvas(
                        modifier = Modifier
                            .weight(1f)
                            .height(28.dp)
                            .pointerInput(Unit) {
                                detectHorizontalDragGestures(
                                    onDragStart = {
                                        dragFrac = currentFracState
                                        lastTick = (dragFrac * 30f).roundToInt()
                                    },
                                ) { change, dragAmount ->
                                    change.consume()
                                    val w = size.width.toFloat().coerceAtLeast(1f)
                                    dragFrac = (dragFrac + dragAmount / w).coerceIn(0f, 1f)
                                    val tick = (dragFrac * 30f).roundToInt()
                                    if (tick != lastTick) {
                                        lastTick = tick
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    onZoomFractionChange(dragFrac)
                                }
                            },
                    ) {
                        val ticks = 30
                        val pad = 6.dp.toPx()
                        val usable = (size.width - pad * 2f).coerceAtLeast(1f)
                        for (i in 0..ticks) {
                            val x = pad + (i.toFloat() / ticks) * usable
                            val h = if (i % 5 == 0) 14.dp.toPx() else 7.dp.toPx()
                            drawLine(
                                color = tickColor,
                                start = Offset(x, (size.height - h) / 2f),
                                end = Offset(x, (size.height + h) / 2f),
                                strokeWidth = if (i % 5 == 0) 1.5.dp.toPx() else 1.dp.toPx(),
                            )
                        }
                        val indX = pad + currentFracState * usable
                        drawLine(
                            color = activeColor,
                            start = Offset(indX, 2.dp.toPx()),
                            end = Offset(indX, size.height - 2.dp.toPx()),
                            strokeWidth = 3.dp.toPx(),
                        )
                    }

                    FilledTonalIconButton(
                        onClick = { onSetRulerExpanded(false) },
                        modifier = Modifier.size(28.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Cerrar zoom",
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }
    }
}

/** Dock inferior de 3 niveles (Firma Pixel Camera 9). */
@Composable
internal fun PixelBottomDock(
    state: CameraUiState,
    shutterBouncePulse: Int,
    onGalleryClick: () -> Unit,
    onShutterClick: () -> Unit,
    onPauseVideoClick: () -> Unit,
    onSwitchCamera: () -> Unit,
    onSelectPixelMode: (PixelCameraMode) -> Unit,
    onToggleVideoMode: (Boolean) -> Unit,
    onOpenQuickSettings: () -> Unit,
    onToggleProTray: () -> Unit,
) {
    val switchRotation by animateFloatAsState(
        targetValue = state.cameraSwitchPulse * 180f,
        animationSpec = PixelSpringFloat,
        label = "cameraSwitchRotation",
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.Black)
            .padding(top = 12.dp, bottom = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Nivel 1: Galeria animada + Obturador Pixel + Cambio camara con giro 180
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 28.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (state.isRecording) {
                FilledTonalIconButton(
                    onClick = onPauseVideoClick,
                    modifier = Modifier.size(48.dp),
                    shape = CircleShape,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ),
                ) {
                    Icon(
                        imageVector = if (state.isRecordingPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                        contentDescription = if (state.isRecordingPaused) "Reanudar" else "Pausar",
                    )
                }
            } else {
                Surface(
                    onClick = onGalleryClick,
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.size(48.dp),
                ) {
                    AnimatedContent(
                        targetState = state.galleryThumbnail,
                        transitionSpec = {
                            (fadeIn() + scaleIn(initialScale = 0.72f, animationSpec = PixelSpringFloat)) togetherWith
                                fadeOut()
                        },
                        label = "galleryThumbAnim",
                    ) { thumb ->
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            if (thumb != null) {
                                Image(
                                    bitmap = thumb,
                                    contentDescription = "Galeria",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.PhotoLibrary,
                                    contentDescription = "Galeria",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            if (state.isAiProcessing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(42.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }
            }

            PixelShutterButton(
                state = state,
                bouncePulse = shutterBouncePulse,
                onClick = onShutterClick,
            )

            if (state.hasMultipleCameras && !state.isRecording) {
                FilledTonalIconButton(
                    onClick = onSwitchCamera,
                    modifier = Modifier.size(48.dp),
                    shape = CircleShape,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Cameraswitch,
                        contentDescription = "Cambiar camara",
                        modifier = Modifier.graphicsLayer {
                            rotationZ = switchRotation
                        },
                    )
                }
            } else {
                Spacer(modifier = Modifier.size(48.dp))
            }
        }

        // Nivel 2: Carrusel horizontal de modos (Retrato, Foto, Pro, Noche, Panoramica)
        if (!state.isRecording) {
            PixelModeCarousel(
                selectedMode = state.selectedPixelMode,
                isVideoMode = state.isVideoMode,
                onSelectMode = onSelectPixelMode,
            )
        }

        // Nivel 3: Barra inferior dividida (Ajustes | Switch deslizante Foto/Video | Tune Pro)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilledTonalIconButton(
                onClick = onOpenQuickSettings,
                enabled = !state.isRecording,
                modifier = Modifier.size(48.dp),
                shape = CircleShape,
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Settings,
                    contentDescription = "Ajustes rapidos",
                )
            }

            PixelPhotoVideoToggle(
                isVideoMode = state.isVideoMode,
                enabled = !state.isRecording,
                onToggle = onToggleVideoMode,
            )

            FilledTonalIconButton(
                onClick = onToggleProTray,
                enabled = !state.isRecording && !state.isVideoMode,
                modifier = Modifier.size(48.dp),
                shape = CircleShape,
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = if (state.isProTrayVisible) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    contentColor = if (state.isProTrayVisible) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                ),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Tune,
                    contentDescription = "Controles Pro",
                )
            }
        }
    }
}

@Composable
private fun PixelShutterButton(
    state: CameraUiState,
    bouncePulse: Int,
    onClick: () -> Unit,
) {
    val bounceScale = remember { Animatable(1f) }
    LaunchedEffect(bouncePulse) {
        if (bouncePulse > 0) {
            bounceScale.snapTo(0.84f)
            bounceScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.45f, stiffness = 500f),
            )
        }
    }

    val innerSize by animateDpAsState(
        targetValue = if (state.isRecording) 28.dp else 64.dp,
        animationSpec = PixelSpringDp,
        label = "pixelShutterSize",
    )
    val innerColor by animateColorAsState(
        targetValue = when {
            state.isRecording || state.isVideoMode -> MaterialTheme.colorScheme.error
            else -> Color.White
        },
        label = "pixelShutterColor",
    )

    // Consistencia Pixel: en Pro sigue siendo circulo blanco solido; icono solo en Noche o Panoramica
    val centerIcon: ImageVector? = when {
        state.isRecording || state.isVideoMode -> null
        state.selectedPixelMode == PixelCameraMode.NIGHT -> Icons.Rounded.NightsStay
        state.selectedPixelMode == PixelCameraMode.PANORAMA -> Icons.Rounded.PanoramaHorizontal
        else -> null
    }

    Surface(
        onClick = onClick,
        enabled = state.cameraReady && !state.isQueueFull,
        shape = CircleShape,
        color = Color.Transparent,
        border = BorderStroke(2.dp, Color.White),
        modifier = Modifier.size(76.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Surface(
                shape = if (state.isRecording) MaterialTheme.shapes.small else CircleShape,
                color = innerColor,
                modifier = Modifier
                    .size(innerSize)
                    .graphicsLayer {
                        scaleX = bounceScale.value
                        scaleY = bounceScale.value
                    },
            ) {
                if (centerIcon != null) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = centerIcon,
                            contentDescription = state.selectedPixelMode.label,
                            tint = Color.Black,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PixelModeCarousel(
    selectedMode: PixelCameraMode,
    isVideoMode: Boolean,
    onSelectMode: (PixelCameraMode) -> Unit,
) {
    val modes = PixelCameraMode.entries
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isVideoMode) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            ) {
                Text(
                    text = "Video",
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                )
            }
        } else {
            modes.forEach { mode ->
                val active = mode == selectedMode
                val bgColor by animateColorAsState(
                    targetValue = if (active) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
                    label = "modePillBg",
                )
                val fgColor by animateColorAsState(
                    targetValue = if (active) {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    label = "modePillFg",
                )
                val pillScale by animateFloatAsState(
                    targetValue = if (active) 1.04f else 1.0f,
                    animationSpec = PixelSpringFloat,
                    label = "modePillScale",
                )

                Surface(
                    onClick = { onSelectMode(mode) },
                    shape = CircleShape,
                    color = bgColor,
                    contentColor = fgColor,
                    modifier = Modifier.graphicsLayer {
                        scaleX = pillScale
                        scaleY = pillScale
                    },
                ) {
                    Text(
                        text = mode.label,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }
}

/** Switch inferior [Foto | Video] con pildora deslizante animada por spring. */
@Composable
private fun PixelPhotoVideoToggle(
    isVideoMode: Boolean,
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
) {
    val slotWidth = 52.dp
    val slotHeight = 36.dp
    val pillOffset by animateDpAsState(
        targetValue = if (isVideoMode) slotWidth else 0.dp,
        animationSpec = PixelSpringDp,
        label = "photoVideoPillOffset",
    )
    val photoTint by animateColorAsState(
        targetValue = if (!isVideoMode) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
        label = "photoIconTint",
    )
    val videoTint by animateColorAsState(
        targetValue = if (isVideoMode) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
        label = "videoIconTint",
    )

    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Box(modifier = Modifier.padding(4.dp)) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier
                    .offset(x = pillOffset)
                    .width(slotWidth)
                    .height(slotHeight),
            ) {}

            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .width(slotWidth)
                        .height(slotHeight)
                        .clip(CircleShape)
                        .clickable(enabled = enabled) { onToggle(false) },
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PhotoCamera,
                        contentDescription = "Modo Foto",
                        tint = photoTint,
                        modifier = Modifier.size(20.dp),
                    )
                }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .width(slotWidth)
                        .height(slotHeight)
                        .clip(CircleShape)
                        .clickable(enabled = enabled) { onToggle(true) },
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Videocam,
                        contentDescription = "Modo Video",
                        tint = videoTint,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

private fun flashIconFor(flashValue: String): ImageVector = when (flashValue) {
    "flash_auto" -> Icons.Rounded.FlashAuto
    "flash_on", "flash_frontscreen_on" -> Icons.Rounded.FlashOn
    "flash_torch", "flash_frontscreen_torch" -> Icons.Rounded.FlashlightOn
    else -> Icons.Rounded.FlashOff
}

internal fun formatShutterSpeed(exposureTimeNs: Long): String {
    if (exposureTimeNs <= 0L) return "Auto"
    val seconds = exposureTimeNs / 1_000_000_000.0
    return if (seconds >= 1.0) {
        String.format(Locale.US, "%.1fs", seconds)
    } else {
        val denom = (1.0 / seconds).roundToInt().coerceAtLeast(1)
        "1/${denom}s"
    }
}

internal fun formatDuration(durationMs: Long): String {
    val totalSec = (durationMs / 1000L).coerceAtLeast(0L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return String.format(Locale.US, "%02d:%02d", mins, secs)
}
