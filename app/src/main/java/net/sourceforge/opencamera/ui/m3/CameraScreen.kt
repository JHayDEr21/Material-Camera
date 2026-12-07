package net.sourceforge.opencamera.ui.m3

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.FlashAuto
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RawOn
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import net.sourceforge.opencamera.ui.theme.tabular
import java.util.Locale
import kotlin.math.ln
import kotlin.math.roundToInt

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
        // Barra superior: acciones rapidas + telemetria en vivo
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
                onCycleRaw = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    bridge.onCycleRaw()
                },
                onOpenQuickSettings = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    bridge.onToggleQuickSettings(true)
                },
                onOpenSettings = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    bridge.onOpenSettings()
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

        // Cuenta regresiva del temporizador en el centro del visor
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

        // Dock inferior: controles Pro, zoom, selector de modo y obturador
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
                ZoomControlBar(
                    zoomIndex = state.zoomIndex,
                    maxZoomIndex = state.maxZoomIndex,
                    zoomRatio = state.zoomRatio,
                    onZoomIndexChange = { index ->
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        bridge.onZoomIndexChange(index)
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

        // Hoja modal de ajustes rapidos M3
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
                    onSelectTimer = bridge::onSelectTimerSeconds,
                    onCycleRaw = bridge::onCycleRaw,
                    onToggleGrid = bridge::onToggleGrid,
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

@Composable
private fun TopActionBar(
    state: CameraUiState,
    onCycleFlash: () -> Unit,
    onCycleRaw: () -> Unit,
    onOpenQuickSettings: () -> Unit,
    onOpenSettings: () -> Unit,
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
                    onCheckedChange = { onOpenQuickSettings() },
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Timer,
                        contentDescription = "Temporizador y ajustes rapidos",
                    )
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

            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilledTonalIconButton(
                    onClick = onOpenQuickSettings,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = "Ajustes rapidos",
                    )
                }

                FilledTonalIconButton(
                    onClick = onOpenSettings,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = "Configuracion",
                    )
                }
            }
        }
    }
}

@Composable
private fun LiveTelemetryBar(state: CameraUiState) {
    val isoDisplay = state.liveIso ?: if (state.isManualIso) state.manualIso else null
    val shutterDisplay = state.liveExposureTimeNs ?: if (state.isManualIso) state.manualExposureTimeNs else null
    if (isoDisplay == null && shutterDisplay == null && !state.supportsZoom) return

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
            if (state.supportsZoom) {
                Text(
                    text = String.format(Locale.US, "%.1fx", state.zoomRatio),
                    style = MaterialTheme.typography.labelMedium.tabular(),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@Composable
private fun RecordingStatusPill(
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProManualControlsPanel(
    state: CameraUiState,
    onSelectParameter: (ProParameter) -> Unit,
    onToggleManualIso: (Boolean) -> Unit,
    onIsoFractionChange: (Float) -> Unit,
    onExposureTimeFractionChange: (Float) -> Unit,
    onToggleManualFocus: (Boolean) -> Unit,
    onFocusDistanceFractionChange: (Float) -> Unit,
    onExposureCompChange: (Int) -> Unit,
    onToggleManualWb: (Boolean) -> Unit,
    onWbTempChange: (Int) -> Unit,
) {
    val availableParams = buildList {
        if (state.supportsIsoRange) add(ProParameter.ISO)
        if (state.supportsExposureTime) add(ProParameter.SHUTTER)
        if (state.supportsManualFocus) add(ProParameter.FOCUS)
        if (state.supportsManualWb) add(ProParameter.WB)
        if (state.supportsExposureComp) add(ProParameter.EV)
    }
    if (availableParams.isEmpty()) return

    val activeParam = if (state.activeProParameter in availableParams) {
        state.activeProParameter
    } else {
        availableParams.first()
    }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier.fillMaxWidth(),
            ) {
                availableParams.forEachIndexed { index, param ->
                    SegmentedButton(
                        selected = param == activeParam,
                        onClick = { onSelectParameter(param) },
                        shape = SegmentedButtonDefaults.itemShape(
                            index = index,
                            count = availableParams.size,
                        ),
                        label = {
                            Text(
                                text = param.shortLabel,
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                    )
                }
            }

            when (activeParam) {
                ProParameter.ISO -> {
                    val fraction = logFraction(
                        value = state.manualIso.toDouble(),
                        min = state.minIso.toDouble().coerceAtLeast(1.0),
                        max = state.maxIso.toDouble().coerceAtLeast(state.minIso + 1.0),
                    )
                    ManualSliderRow(
                        label = "ISO",
                        valueText = if (state.isManualIso) state.manualIso.toString() else "AUTO",
                        isManual = state.isManualIso,
                        showAutoToggle = true,
                        onToggleAutoManual = { onToggleManualIso(!state.isManualIso) },
                        sliderValue = fraction,
                        onValueChange = onIsoFractionChange,
                    )
                }
                ProParameter.SHUTTER -> {
                    val fraction = logFraction(
                        value = state.manualExposureTimeNs.toDouble(),
                        min = state.minExposureTimeNs.toDouble().coerceAtLeast(1.0),
                        max = state.maxExposureTimeNs.toDouble().coerceAtLeast(state.minExposureTimeNs + 1.0),
                    )
                    ManualSliderRow(
                        label = "Obturacion",
                        valueText = if (state.isManualIso) {
                            formatShutterSpeed(state.manualExposureTimeNs)
                        } else {
                            "AUTO"
                        },
                        isManual = state.isManualIso,
                        showAutoToggle = true,
                        onToggleAutoManual = { onToggleManualIso(!state.isManualIso) },
                        sliderValue = fraction,
                        onValueChange = onExposureTimeFractionChange,
                    )
                }
                ProParameter.FOCUS -> {
                    val maxDist = state.minFocusDistance.coerceAtLeast(0.001f)
                    val linear = (state.focusDistance / maxDist).coerceIn(0f, 1f)
                    val fraction = (ln(99.0 * linear + 1.0) / ln(100.0)).toFloat().coerceIn(0f, 1f)
                    ManualSliderRow(
                        label = "Enfoque",
                        valueText = if (state.isManualFocus) {
                            formatFocusDistance(state.focusDistance)
                        } else {
                            "AUTO"
                        },
                        isManual = state.isManualFocus,
                        showAutoToggle = true,
                        onToggleAutoManual = { onToggleManualFocus(!state.isManualFocus) },
                        sliderValue = fraction,
                        onValueChange = onFocusDistanceFractionChange,
                    )
                }
                ProParameter.WB -> {
                    val minWb = state.minWbTemp.toFloat()
                    val maxWb = state.maxWbTemp.coerceAtLeast(state.minWbTemp + 100).toFloat()
                    val fraction = ((state.wbTemperature - minWb) / (maxWb - minWb)).coerceIn(0f, 1f)
                    ManualSliderRow(
                        label = "Balance WB",
                        valueText = if (state.isManualWb) "${state.wbTemperature}K" else "AUTO",
                        isManual = state.isManualWb,
                        showAutoToggle = true,
                        onToggleAutoManual = { onToggleManualWb(!state.isManualWb) },
                        sliderValue = fraction,
                        onValueChange = { frac ->
                            val kelvin = (minWb + frac * (maxWb - minWb)).roundToInt()
                            onWbTempChange((kelvin / 100) * 100)
                        },
                    )
                }
                ProParameter.EV -> {
                    val minEv = state.minExposureComp.toFloat()
                    val maxEv = state.maxExposureComp.coerceAtLeast(state.minExposureComp + 1).toFloat()
                    val fraction = ((state.exposureComp - minEv) / (maxEv - minEv)).coerceIn(0f, 1f)
                    val evValue = state.exposureComp * state.exposureStep
                    ManualSliderRow(
                        label = "Comp. EV",
                        valueText = String.format(Locale.US, "%+.1f EV", evValue),
                        isManual = state.exposureComp != 0,
                        showAutoToggle = state.exposureComp != 0,
                        autoToggleLabel = "RESET",
                        onToggleAutoManual = { onExposureCompChange(0) },
                        sliderValue = fraction,
                        onValueChange = { frac ->
                            val stepInt = (minEv + frac * (maxEv - minEv)).roundToInt()
                            onExposureCompChange(stepInt)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun ManualSliderRow(
    label: String,
    valueText: String,
    isManual: Boolean,
    showAutoToggle: Boolean,
    autoToggleLabel: String? = null,
    onToggleAutoManual: () -> Unit,
    sliderValue: Float,
    onValueChange: (Float) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = valueText,
                    style = MaterialTheme.typography.labelLarge.tabular(),
                    color = if (isManual) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }

            if (showAutoToggle) {
                AssistChip(
                    onClick = onToggleAutoManual,
                    label = {
                        Text(
                            text = autoToggleLabel ?: if (isManual) "MANUAL" else "AUTO",
                            style = MaterialTheme.typography.labelSmall,
                        )
                    },
                    colors = AssistChipDefaults.assistChipColors(
                        containerColor = if (isManual) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHighest
                        },
                        labelColor = if (isManual) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    ),
                )
            }
        }

        Slider(
            value = sliderValue.coerceIn(0f, 1f),
            onValueChange = onValueChange,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun ZoomControlBar(
    zoomIndex: Int,
    maxZoomIndex: Int,
    zoomRatio: Float,
    onZoomIndexChange: (Int) -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.85f),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = String.format(Locale.US, "%.1fx", zoomRatio),
                style = MaterialTheme.typography.labelMedium.tabular(),
                color = MaterialTheme.colorScheme.primary,
            )
            Slider(
                value = zoomIndex.toFloat(),
                onValueChange = { onZoomIndexChange(it.roundToInt()) },
                valueRange = 0f..maxZoomIndex.toFloat(),
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CameraModeSelector(
    selectedMode: CameraMode,
    onSelectMode: (CameraMode) -> Unit,
) {
    val modes = CameraMode.entries
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.9f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
    ) {
        SecondaryTabRow(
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
private fun BottomCaptureBar(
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
            // Miniatura de galeria o boton de pausa en grabacion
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

            // Boton obturador principal Material 3
            val isVideoMode = state.selectedMode == CameraMode.VIDEO
            val shutterContainerColor = when {
                state.isRecording -> MaterialTheme.colorScheme.error
                isVideoMode -> MaterialTheme.colorScheme.errorContainer
                else -> MaterialTheme.colorScheme.primaryContainer
            }
            val shutterContentColor = when {
                state.isRecording -> MaterialTheme.colorScheme.onError
                isVideoMode -> MaterialTheme.colorScheme.onErrorContainer
                else -> MaterialTheme.colorScheme.onPrimaryContainer
            }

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
                    } else if (isVideoMode) {
                        Surface(
                            modifier = Modifier.size(28.dp),
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.error,
                        ) {}
                    } else {
                        Surface(
                            modifier = Modifier.size(58.dp),
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary,
                        ) {}
                    }
                }
            }

            // Boton cambiar camara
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuickSettingsSheetContent(
    state: CameraUiState,
    onSelectTimer: (Long) -> Unit,
    onCycleRaw: () -> Unit,
    onToggleGrid: (Boolean) -> Unit,
    onToggleFocusPeaking: (Boolean) -> Unit,
    onToggleAutoLevel: (Boolean) -> Unit,
    onOpenFullSettings: () -> Unit,
) {
    val timerOptions = listOf(0L, 3L, 5L, 10L)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = "Ajustes rapidos",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Temporizador",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                timerOptions.forEachIndexed { index, sec ->
                    SegmentedButton(
                        selected = state.timerPrefSeconds == sec,
                        onClick = { onSelectTimer(sec) },
                        shape = SegmentedButtonDefaults.itemShape(index, timerOptions.size),
                        label = {
                            Text(
                                text = if (sec == 0L) "Off" else "${sec}s",
                                style = MaterialTheme.typography.labelMedium.tabular(),
                            )
                        },
                    )
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        if (state.supportsRaw) {
            ListItem(
                headlineContent = { Text("Formato de captura") },
                supportingContent = { Text("Actual: ${state.rawMode.label}") },
                leadingContent = {
                    Icon(Icons.Rounded.RawOn, contentDescription = null)
                },
                trailingContent = {
                    AssistChip(
                        onClick = onCycleRaw,
                        label = { Text(state.rawMode.label) },
                    )
                },
                colors = ListItemDefaults.colors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                ),
            )
        }

        ListItem(
            headlineContent = { Text("Cuadricula 3x3") },
            leadingContent = { Icon(Icons.Rounded.GridOn, contentDescription = null) },
            trailingContent = {
                Switch(
                    checked = state.isGridEnabled,
                    onCheckedChange = onToggleGrid,
                )
            },
            colors = ListItemDefaults.colors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ),
        )

        if (state.supportsFocusPeaking) {
            ListItem(
                headlineContent = { Text("Focus Peaking") },
                leadingContent = { Icon(Icons.Rounded.CenterFocusStrong, contentDescription = null) },
                trailingContent = {
                    Switch(
                        checked = state.isFocusPeakingEnabled,
                        onCheckedChange = onToggleFocusPeaking,
                    )
                },
                colors = ListItemDefaults.colors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                ),
            )
        }

        if (state.supportsAutoLevel) {
            ListItem(
                headlineContent = { Text("Nivel automatico") },
                leadingContent = { Icon(Icons.Rounded.ScreenRotation, contentDescription = null) },
                trailingContent = {
                    Switch(
                        checked = state.isAutoLevelEnabled,
                        onCheckedChange = onToggleAutoLevel,
                    )
                },
                colors = ListItemDefaults.colors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                ),
            )
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        ListItem(
            headlineContent = { Text("Todos los ajustes de camara") },
            leadingContent = { Icon(Icons.Rounded.Settings, contentDescription = null) },
            trailingContent = {
                FilledIconButton(onClick = onOpenFullSettings) {
                    Icon(Icons.Rounded.Settings, contentDescription = "Abrir ajustes")
                }
            },
            colors = ListItemDefaults.colors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ),
        )
    }
}

private fun flashIconFor(flashValue: String): ImageVector = when (flashValue) {
    "flash_auto" -> Icons.Rounded.FlashAuto
    "flash_on", "flash_frontscreen_on" -> Icons.Rounded.FlashOn
    "flash_torch", "flash_frontscreen_torch" -> Icons.Rounded.FlashlightOn
    else -> Icons.Rounded.FlashOff
}

private fun logFraction(value: Double, min: Double, max: Double): Float {
    if (max <= min) return 0f
    return (ln(value.coerceIn(min, max) / min) / ln(max / min)).toFloat().coerceIn(0f, 1f)
}

private fun formatShutterSpeed(exposureTimeNs: Long): String {
    if (exposureTimeNs <= 0L) return "AUTO"
    val seconds = exposureTimeNs / 1_000_000_000.0
    return if (seconds >= 1.0) {
        String.format(Locale.US, "%.1fs", seconds)
    } else {
        val denom = (1.0 / seconds).roundToInt().coerceAtLeast(1)
        "1/${denom}s"
    }
}

private fun formatFocusDistance(diopters: Float): String {
    if (diopters <= 0.01f) return "Inf"
    val meters = 1.0f / diopters
    return if (meters < 1.0f) {
        String.format(Locale.US, "%.0fcm", meters * 100f)
    } else {
        String.format(Locale.US, "%.2fm", meters)
    }
}

private fun formatDuration(durationMs: Long): String {
    val totalSec = (durationMs / 1000L).coerceAtLeast(0L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return String.format(Locale.US, "%02d:%02d", mins, secs)
}
