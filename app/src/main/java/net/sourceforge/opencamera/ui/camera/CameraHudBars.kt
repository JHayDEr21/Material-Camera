package net.sourceforge.opencamera.ui.camera

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.FlashAuto
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.HdrOn
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RawOn
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import net.sourceforge.opencamera.ui.theme.tabular
import java.util.Locale
import kotlin.math.roundToInt

@Composable
internal fun TopActionBar(
    state: CameraUiState,
    onCycleFlash: () -> Unit,
    onCycleTimer: () -> Unit,
    onToggleHdr: () -> Unit,
    onCycleRaw: () -> Unit,
    onOpenQuickSettings: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.88f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (state.supportsFlash) {
                    FilledTonalIconButton(
                        onClick = onCycleFlash,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = if (state.currentFlashValue != "flash_off") {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHighest
                            },
                            contentColor = if (state.currentFlashValue != "flash_off") {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        ),
                    ) {
                        Icon(
                            imageVector = flashIconFor(state.currentFlashValue),
                            contentDescription = "Flash",
                        )
                    }
                }

                IconToggleButton(
                    checked = state.timerPrefSeconds > 0L,
                    onCheckedChange = { onCycleTimer() },
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Timer,
                        contentDescription = "Temporizador",
                        tint = if (state.timerPrefSeconds > 0L) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }

                if (state.supportsHdr && state.selectedMode != CameraMode.VIDEO) {
                    IconToggleButton(
                        checked = state.isHdrEnabled,
                        onCheckedChange = { onToggleHdr() },
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.HdrOn,
                            contentDescription = "HDR",
                            tint = if (state.isHdrEnabled) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                }

                if (state.supportsRaw && state.selectedMode != CameraMode.VIDEO) {
                    FilledTonalIconButton(
                        onClick = onCycleRaw,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = if (state.rawMode != RawCaptureMode.OFF) {
                                MaterialTheme.colorScheme.secondaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHighest
                            },
                            contentColor = if (state.rawMode != RawCaptureMode.OFF) {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.RawOn,
                            contentDescription = "RAW",
                        )
                    }
                }
            }

            FilledTonalIconButton(
                onClick = onOpenQuickSettings,
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Settings,
                    contentDescription = "Ajustes",
                )
            }
        }
    }
}

@Composable
internal fun LiveTelemetryBar(state: CameraUiState) {
    val isoDisplay = state.liveIso ?: if (state.isManualIso) state.manualIso else null
    val shutterDisplay = state.liveExposureTimeNs ?: if (state.isManualIso) state.manualExposureTimeNs else null
    val hasBadges = isoDisplay != null ||
        shutterDisplay != null ||
        state.isDemoMode ||
        state.timerPrefSeconds > 0L ||
        (state.supportsHdr && state.isHdrEnabled) ||
        (state.supportsRaw && state.rawMode != RawCaptureMode.OFF)

    if (!hasBadges) return

    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.78f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (state.isDemoMode) {
                Text(
                    text = "DEMO",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.tertiary,
                )
            }
            if (isoDisplay != null) {
                Text(
                    text = "ISO $isoDisplay",
                    style = MaterialTheme.typography.labelMedium.tabular(),
                    color = if (state.isManualIso) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
            if (shutterDisplay != null) {
                Text(
                    text = formatShutterSpeed(shutterDisplay),
                    style = MaterialTheme.typography.labelMedium.tabular(),
                    color = if (state.isManualIso) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
            if (state.supportsHdr && state.isHdrEnabled && state.selectedMode != CameraMode.VIDEO) {
                Text(
                    text = "HDR",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            if (state.supportsRaw && state.rawMode != RawCaptureMode.OFF && state.selectedMode != CameraMode.VIDEO) {
                Text(
                    text = state.rawMode.label,
                    style = MaterialTheme.typography.labelSmall.tabular(),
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
}

@Composable
internal fun RecordingStatusPill(
    durationMs: Long,
    isPaused: Boolean,
) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Surface(
                modifier = Modifier.size(8.dp),
                shape = CircleShape,
                color = if (isPaused) {
                    MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.5f)
                } else {
                    MaterialTheme.colorScheme.error
                },
            ) {}
            Text(
                text = formatDuration(durationMs),
                style = MaterialTheme.typography.labelLarge.tabular(),
            )
        }
    }
}

@Composable
internal fun ZoomCapsule(
    state: CameraUiState,
    onToggleExpanded: () -> Unit,
    onZoomIndexChange: (Int) -> Unit,
    onZoomRatioStep: (Float) -> Unit,
) {
    val quickSteps = buildList {
        if (state.minZoomRatio <= 0.65f || state.isDemoMode) add(0.6f)
        add(1.0f)
        if (state.maxZoomRatio >= 2.0f) add(2.0f)
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        AnimatedVisibility(visible = state.isZoomExpanded) {
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.9f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Slider(
                        value = state.zoomIndex.toFloat(),
                        onValueChange = { onZoomIndexChange(it.roundToInt()) },
                        valueRange = 0f..state.maxZoomIndex.coerceAtLeast(1).toFloat(),
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.88f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                quickSteps.forEach { target ->
                    val selected = kotlin.math.abs(state.zoomRatio - target) < 0.18f
                    val labelText = if (target < 1.0f) {
                        String.format(Locale.US, "%.1fx", target)
                    } else {
                        String.format(Locale.US, "%.0fx", target)
                    }
                    FilterChip(
                        selected = selected,
                        onClick = { onZoomRatioStep(target) },
                        label = {
                            Text(
                                text = labelText,
                                style = MaterialTheme.typography.labelSmall.tabular(),
                            )
                        },
                    )
                }
                IconToggleButton(
                    checked = state.isZoomExpanded,
                    onCheckedChange = { onToggleExpanded() },
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ZoomIn,
                        contentDescription = "Deslizador de zoom",
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CameraModeSelector(
    selectedMode: CameraMode,
    onSelectMode: (CameraMode) -> Unit,
) {
    val modes = CameraMode.entries
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.9f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
    ) {
        PrimaryTabRow(
            selectedTabIndex = modes.indexOf(selectedMode),
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.0f),
            contentColor = MaterialTheme.colorScheme.onSurface,
            divider = {},
            modifier = Modifier.fillMaxWidth(),
        ) {
            modes.forEach { mode ->
                Tab(
                    selected = mode == selectedMode,
                    onClick = { onSelectMode(mode) },
                    text = {
                        Text(
                            text = mode.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (mode == selectedMode) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    },
                )
            }
        }
    }
}

@Composable
internal fun BottomCaptureBar(
    state: CameraUiState,
    onGalleryClick: () -> Unit,
    onShutterClick: () -> Unit,
    onPauseVideoClick: () -> Unit,
    onSwitchCamera: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.9f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (state.isRecording) {
                FilledTonalIconButton(
                    onClick = onPauseVideoClick,
                    modifier = Modifier.size(52.dp),
                    shape = CircleShape,
                ) {
                    Icon(
                        imageVector = if (state.isRecordingPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                        contentDescription = if (state.isRecordingPaused) "Reanudar video" else "Pausar video",
                    )
                }
            } else {
                FilledTonalIconButton(
                    onClick = onGalleryClick,
                    modifier = Modifier.size(52.dp),
                    shape = CircleShape,
                ) {
                    val thumb = state.galleryThumbnail
                    if (thumb != null) {
                        Image(
                            bitmap = thumb,
                            contentDescription = "Galeria",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.PhotoLibrary,
                            contentDescription = "Galeria",
                        )
                    }
                }
            }

            val isVideoMode = state.selectedMode == CameraMode.VIDEO
            val shutterContainerColor by animateColorAsState(
                targetValue = when {
                    state.isRecording -> MaterialTheme.colorScheme.error
                    isVideoMode -> MaterialTheme.colorScheme.errorContainer
                    else -> MaterialTheme.colorScheme.primaryContainer
                },
                label = "shutterContainer",
            )
            val shutterContentColor by animateColorAsState(
                targetValue = when {
                    state.isRecording -> MaterialTheme.colorScheme.onError
                    isVideoMode -> MaterialTheme.colorScheme.onErrorContainer
                    else -> MaterialTheme.colorScheme.onPrimaryContainer
                },
                label = "shutterContent",
            )
            val innerSize by animateDpAsState(
                targetValue = if (isVideoMode && !state.isRecording) 28.dp else 58.dp,
                label = "shutterInnerSize",
            )

            Surface(
                onClick = onShutterClick,
                enabled = state.cameraReady && !state.isQueueFull,
                shape = CircleShape,
                color = shutterContainerColor,
                contentColor = shutterContentColor,
                border = BorderStroke(3.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.size(76.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (state.isRecording) {
                        Icon(
                            imageVector = Icons.Rounded.Stop,
                            contentDescription = "Detener grabacion",
                            modifier = Modifier.size(34.dp),
                        )
                    } else {
                        Surface(
                            modifier = Modifier.size(innerSize),
                            shape = CircleShape,
                            color = if (isVideoMode) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.primary
                            },
                        ) {}
                    }
                }
            }

            if (state.hasMultipleCameras && !state.isRecording) {
                FilledTonalIconButton(
                    onClick = onSwitchCamera,
                    modifier = Modifier.size(52.dp),
                    shape = CircleShape,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Cameraswitch,
                        contentDescription = "Cambiar camara",
                    )
                }
            } else {
                Spacer(modifier = Modifier.size(52.dp))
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
    if (exposureTimeNs <= 0L) return "AUTO"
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
