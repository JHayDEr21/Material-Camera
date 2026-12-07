package net.sourceforge.opencamera.ui.camera

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.FlashAuto
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.PanoramaHorizontal
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import net.sourceforge.opencamera.ui.theme.tabular
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** Barra superior minimalista sobre el bisel negro superior (estilo Pixel Camera). */
@Composable
internal fun PixelTopBar(
    state: CameraUiState,
    onOpenQuickSettings: () -> Unit,
    onCycleFlash: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Izquierda: insignia compacta de relacion de aspecto + tags diminutos RAW/HDR
        Surface(
            onClick = onOpenQuickSettings,
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = state.selectedAspectRatio.label,
                    style = MaterialTheme.typography.labelMedium.tabular(),
                )
                if (state.supportsRaw && state.rawMode != RawCaptureMode.OFF && !state.isVideoMode) {
                    Text(
                        text = state.rawMode.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                if (state.supportsHdr && state.isHdrEnabled && !state.isVideoMode) {
                    Text(
                        text = "HDR",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.tertiary,
                    )
                }
                if (state.timerPrefSeconds > 0L) {
                    Text(
                        text = "${state.timerPrefSeconds}s",
                        style = MaterialTheme.typography.labelSmall.tabular(),
                        color = MaterialTheme.colorScheme.secondary,
                    )
                }
            }
        }

        // Centro opcional: duracion en vivo solo cuando graba video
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
                IconButton(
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
        }
    }
}

/** Capsula flotante de Zoom estilo Pixel (.6x / 1x / 2x / 5x) con lente activo resaltado. */
@Composable
internal fun PixelZoomCapsule(
    state: CameraUiState,
    onZoomRatioStep: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val steps = buildList {
        if (state.minZoomRatio <= 0.65f || state.isDemoMode) add(0.6f)
        add(1.0f)
        if (state.maxZoomRatio >= 2.0f || state.isDemoMode) add(2.0f)
        if (state.maxZoomRatio >= 4.8f || state.isDemoMode) add(5.0f)
    }

    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.78f),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Determinar cual paso es el mas cercano al zoom actual
            val closestStep = steps.minByOrNull { abs(it - state.zoomRatio) } ?: 1.0f

            steps.forEach { target ->
                val isSelected = abs(target - closestStep) < 0.01f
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

                Surface(
                    onClick = { onZoomRatioStep(target) },
                    shape = CircleShape,
                    color = if (isSelected) Color.White else Color.Transparent,
                    contentColor = if (isSelected) Color.Black else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(34.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = displayText,
                            style = MaterialTheme.typography.labelSmall.tabular(),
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
    onGalleryClick: () -> Unit,
    onShutterClick: () -> Unit,
    onPauseVideoClick: () -> Unit,
    onSwitchCamera: () -> Unit,
    onSelectPixelMode: (PixelCameraMode) -> Unit,
    onToggleVideoMode: (Boolean) -> Unit,
    onOpenQuickSettings: () -> Unit,
    onToggleProTray: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.Black)
            .padding(top = 12.dp, bottom = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Nivel 1: Galeria (48.dp, 14.dp) + Obturador Pixel (76.dp) + Cambio camara (48.dp)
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
                    val thumb = state.galleryThumbnail
                    if (thumb != null) {
                        Image(
                            bitmap = thumb,
                            contentDescription = "Galeria",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.PhotoLibrary,
                                contentDescription = "Galeria",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }
            }

            PixelShutterButton(
                state = state,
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

        // Nivel 3: Barra inferior dividida de utilidades (Ajustes | Foto/Video | Tune Pro)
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
    onClick: () -> Unit,
) {
    val innerSize by animateDpAsState(
        targetValue = if (state.isRecording) 28.dp else 64.dp,
        label = "pixelShutterSize",
    )
    val innerColor by animateColorAsState(
        targetValue = when {
            state.isRecording || state.isVideoMode -> MaterialTheme.colorScheme.error
            else -> Color.White
        },
        label = "pixelShutterColor",
    )

    val centerIcon: ImageVector? = when {
        state.isRecording || state.isVideoMode -> null
        state.selectedPixelMode == PixelCameraMode.NIGHT -> Icons.Rounded.NightsStay
        state.selectedPixelMode == PixelCameraMode.PANORAMA -> Icons.Rounded.PanoramaHorizontal
        state.selectedPixelMode == PixelCameraMode.PRO -> Icons.Rounded.Tune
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
                modifier = Modifier.size(innerSize),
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
                Surface(
                    onClick = { onSelectMode(mode) },
                    shape = CircleShape,
                    color = if (active) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
                    contentColor = if (active) {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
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

@Composable
private fun PixelPhotoVideoToggle(
    isVideoMode: Boolean,
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Row(
            modifier = Modifier.padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = CircleShape,
                color = if (!isVideoMode) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
                contentColor = if (!isVideoMode) {
                    MaterialTheme.colorScheme.onSecondaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(enabled = enabled) { onToggle(false) },
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PhotoCamera,
                        contentDescription = "Modo Foto",
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            Surface(
                shape = CircleShape,
                color = if (isVideoMode) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
                contentColor = if (isVideoMode) {
                    MaterialTheme.colorScheme.onSecondaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(enabled = enabled) { onToggle(true) },
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Videocam,
                        contentDescription = "Modo Video",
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
