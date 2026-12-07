package net.sourceforge.opencamera.ui.camera

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import net.sourceforge.opencamera.ui.theme.tabular
import java.util.Locale
import kotlin.math.ln
import kotlin.math.roundToInt

@Composable
internal fun PixelProTray(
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
    modifier: Modifier = Modifier,
) {
    val availableParams = buildList {
        if (state.supportsExposureComp) add(ProParameter.EV)
        if (state.supportsIsoRange) add(ProParameter.ISO)
        if (state.supportsExposureTime) add(ProParameter.SHUTTER)
        if (state.supportsManualFocus) add(ProParameter.FOCUS)
        if (state.supportsManualWb) add(ProParameter.WB)
    }
    if (availableParams.isEmpty()) return

    val activeParam = if (state.activeProParameter in availableParams) {
        state.activeProParameter
    } else {
        availableParams.first()
    }

    val (valueText, isManual, fraction, onFractionUpdate, onResetAuto) = when (activeParam) {
        ProParameter.EV -> {
            val minEv = state.minExposureComp.toFloat()
            val maxEv = state.maxExposureComp.coerceAtLeast(state.minExposureComp + 1).toFloat()
            val frac = ((state.exposureComp - minEv) / (maxEv - minEv)).coerceIn(0f, 1f)
            val evVal = state.exposureComp * state.exposureStep
            ProRulerModel(
                valueText = String.format(Locale.US, "%+.1f EV", evVal),
                isManual = state.exposureComp != 0,
                fraction = frac,
                onFractionChange = { f ->
                    val step = (minEv + f * (maxEv - minEv)).roundToInt()
                    onExposureCompChange(step)
                },
                onResetAuto = { onExposureCompChange(0) },
            )
        }
        ProParameter.ISO -> {
            val frac = logFraction(
                value = state.manualIso.toDouble(),
                min = state.minIso.toDouble().coerceAtLeast(1.0),
                max = state.maxIso.toDouble().coerceAtLeast(state.minIso + 1.0),
            )
            ProRulerModel(
                valueText = if (state.isManualIso) "ISO ${state.manualIso}" else "Auto",
                isManual = state.isManualIso,
                fraction = frac,
                onFractionChange = onIsoFractionChange,
                onResetAuto = { onToggleManualIso(false) },
            )
        }
        ProParameter.SHUTTER -> {
            val frac = logFraction(
                value = state.manualExposureTimeNs.toDouble(),
                min = state.minExposureTimeNs.toDouble().coerceAtLeast(1.0),
                max = state.maxExposureTimeNs.toDouble().coerceAtLeast(state.minExposureTimeNs + 1.0),
            )
            ProRulerModel(
                valueText = if (state.isManualIso) formatShutterSpeed(state.manualExposureTimeNs) else "Auto",
                isManual = state.isManualIso,
                fraction = frac,
                onFractionChange = onExposureTimeFractionChange,
                onResetAuto = { onToggleManualIso(false) },
            )
        }
        ProParameter.FOCUS -> {
            val maxDist = state.minFocusDistance.coerceAtLeast(0.001f)
            val linear = (state.focusDistance / maxDist).coerceIn(0f, 1f)
            val frac = (ln(99.0 * linear + 1.0) / ln(100.0)).toFloat().coerceIn(0f, 1f)
            ProRulerModel(
                valueText = if (state.isManualFocus) formatFocusDistance(state.focusDistance) else "Auto",
                isManual = state.isManualFocus,
                fraction = frac,
                onFractionChange = onFocusDistanceFractionChange,
                onResetAuto = { onToggleManualFocus(false) },
            )
        }
        ProParameter.WB -> {
            val minWb = state.minWbTemp.toFloat()
            val maxWb = state.maxWbTemp.coerceAtLeast(state.minWbTemp + 100).toFloat()
            val frac = ((state.wbTemperature - minWb) / (maxWb - minWb)).coerceIn(0f, 1f)
            ProRulerModel(
                valueText = if (state.isManualWb) "${state.wbTemperature}K" else "Auto",
                isManual = state.isManualWb,
                fraction = frac,
                onFractionChange = { f ->
                    val kelvin = (minWb + f * (maxWb - minWb)).roundToInt()
                    onWbTempChange((kelvin / 100) * 100)
                },
                onResetAuto = { onToggleManualWb(false) },
            )
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color.Black.copy(alpha = 0.72f),
                    ),
                ),
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Lectura numerica tabular arriba + boton Auto
        Box(modifier = Modifier.fillMaxWidth()) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f),
                modifier = Modifier.align(Alignment.Center),
            ) {
                Text(
                    text = valueText,
                    style = MaterialTheme.typography.labelLarge.tabular(),
                    color = if (isManual) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
                )
            }

            if (isManual) {
                AssistChip(
                    onClick = onResetAuto,
                    label = {
                        Text(
                            text = "Auto",
                            style = MaterialTheme.typography.labelSmall,
                        )
                    },
                    colors = AssistChipDefaults.assistChipColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.9f),
                        labelColor = MaterialTheme.colorScheme.onSurface,
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.align(Alignment.CenterEnd),
                )
            }
        }

        // Regla optica de precision (dial lineal graduado en Canvas)
        PrecisionOpticalRuler(
            fraction = fraction,
            onFractionChange = onFractionUpdate,
        )

        // Fila superior/compacta de parametros Pro
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            availableParams.forEach { param ->
                val selected = param == activeParam
                FilterChip(
                    selected = selected,
                    onClick = { onSelectParameter(param) },
                    label = {
                        Text(
                            text = param.shortLabel,
                            style = MaterialTheme.typography.labelMedium,
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.78f),
                        labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
                    border = null,
                )
            }
        }
    }
}

@Composable
private fun PrecisionOpticalRuler(
    fraction: Float,
    onFractionChange: (Float) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val currentFraction by rememberUpdatedState(fraction.coerceIn(0f, 1f))
    val currentOnChange by rememberUpdatedState(onFractionChange)
    var dragAccumulator by remember { mutableFloatStateOf(0f) }
    var lastHapticTick by remember { mutableIntStateOf(-1) }

    val majorTickColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
    val minorTickColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
    val indicatorColor = MaterialTheme.colorScheme.primary

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val widthPx = size.width.toFloat().coerceAtLeast(1f)
                    val tapFrac = (offset.x / widthPx).coerceIn(0f, 1f)
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    currentOnChange(tapFrac)
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = {
                        dragAccumulator = currentFraction
                        lastHapticTick = (currentFraction * 40f).roundToInt()
                    },
                ) { change, dragAmount ->
                    change.consume()
                    val widthPx = size.width.toFloat().coerceAtLeast(1f)
                    dragAccumulator = (dragAccumulator + (dragAmount / widthPx)).coerceIn(0f, 1f)
                    val tick = (dragAccumulator * 40f).roundToInt()
                    if (tick != lastHapticTick) {
                        lastHapticTick = tick
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    currentOnChange(dragAccumulator)
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp),
        ) {
            val totalTicks = 40
            val padX = 12.dp.toPx()
            val usableW = (size.width - padX * 2f).coerceAtLeast(1f)
            val bottomY = size.height - 4.dp.toPx()

            for (i in 0..totalTicks) {
                val x = padX + (i.toFloat() / totalTicks) * usableW
                val isMajor = i % 5 == 0
                val tickH = if (isMajor) 16.dp.toPx() else 9.dp.toPx()
                drawLine(
                    color = if (isMajor) majorTickColor else minorTickColor,
                    start = Offset(x, bottomY - tickH),
                    end = Offset(x, bottomY),
                    strokeWidth = if (isMajor) 1.5.dp.toPx() else 1.dp.toPx(),
                )
            }

            // Barra indicadora central activa en color primary
            val indicatorX = padX + currentFraction * usableW
            drawLine(
                color = indicatorColor,
                start = Offset(indicatorX, 2.dp.toPx()),
                end = Offset(indicatorX, size.height),
                strokeWidth = 3.dp.toPx(),
            )
        }
    }
}

private data class ProRulerModel(
    val valueText: String,
    val isManual: Boolean,
    val fraction: Float,
    val onFractionChange: (Float) -> Unit,
    val onResetAuto: () -> Unit,
)

private fun logFraction(value: Double, min: Double, max: Double): Float {
    if (max <= min) return 0f
    return (ln(value.coerceIn(min, max) / min) / ln(max / min)).toFloat().coerceIn(0f, 1f)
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
