package net.sourceforge.opencamera.ui.camera

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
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
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import net.sourceforge.opencamera.ui.theme.tabular
import java.util.Locale
import kotlin.math.exp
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

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color.Black.copy(alpha = 0.76f),
                    ),
                ),
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Transicion animada al cambiar entre parametros Pro
        AnimatedContent(
            targetState = activeParam,
            transitionSpec = {
                (fadeIn() + slideInHorizontally { it / 6 }) togetherWith
                    (fadeOut() + slideOutHorizontally { -it / 6 })
            },
            label = "proParamContent",
        ) { param ->
            val model = buildProRulerModel(
                param = param,
                state = state,
                onToggleManualIso = onToggleManualIso,
                onIsoFractionChange = onIsoFractionChange,
                onExposureTimeFractionChange = onExposureTimeFractionChange,
                onToggleManualFocus = onToggleManualFocus,
                onFocusDistanceFractionChange = onFocusDistanceFractionChange,
                onExposureCompChange = onExposureCompChange,
                onToggleManualWb = onToggleManualWb,
                onWbTempChange = onWbTempChange,
            )

            Column(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f),
                        modifier = Modifier.align(Alignment.Center),
                    ) {
                        Text(
                            text = model.valueText,
                            style = MaterialTheme.typography.labelLarge.tabular(),
                            color = if (model.isManual) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
                        )
                    }

                    if (model.isManual) {
                        AssistChip(
                            onClick = model.onResetAuto,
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

                PrecisionOpticalRuler(
                    fraction = model.fraction,
                    majorLabels = model.majorLabels,
                    onFractionChange = model.onFractionChange,
                )
            }
        }

        // Fila de chips de parametros Pro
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
    majorLabels: List<String>,
    onFractionChange: (Float) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val textMeasurer = rememberTextMeasurer()
    val currentFraction by rememberUpdatedState(fraction.coerceIn(0f, 1f))
    val currentOnChange by rememberUpdatedState(onFractionChange)
    var dragAccumulator by remember { mutableFloatStateOf(0f) }
    var lastHapticTick by remember { mutableIntStateOf(-1) }

    val majorTickColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f)
    val minorTickColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.42f)
    val indicatorColor = MaterialTheme.colorScheme.primary
    val tickLabelStyle = MaterialTheme.typography.labelSmall.tabular().copy(
        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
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
                .height(48.dp),
        ) {
            val totalTicks = 40
            val padX = 16.dp.toPx()
            val usableW = (size.width - padX * 2f).coerceAtLeast(1f)
            val bottomY = size.height - 4.dp.toPx()

            // Etiquetas numericas sutiles sobre las marcas principales
            val labelCount = majorLabels.size
            if (labelCount >= 2) {
                majorLabels.forEachIndexed { idx, text ->
                    val frac = idx.toFloat() / (labelCount - 1).toFloat()
                    val x = padX + frac * usableW
                    val measured = textMeasurer.measure(text, style = tickLabelStyle)
                    drawText(
                        textLayoutResult = measured,
                        topLeft = Offset(
                            x = (x - measured.size.width / 2f).coerceIn(0f, size.width - measured.size.width),
                            y = 0f,
                        ),
                    )
                }
            }

            for (i in 0..totalTicks) {
                val x = padX + (i.toFloat() / totalTicks) * usableW
                val isMajor = i % 5 == 0
                val tickH = if (isMajor) 15.dp.toPx() else 8.dp.toPx()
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
                start = Offset(indicatorX, 14.dp.toPx()),
                end = Offset(indicatorX, size.height),
                strokeWidth = 3.dp.toPx(),
            )
        }
    }
}

private fun buildProRulerModel(
    param: ProParameter,
    state: CameraUiState,
    onToggleManualIso: (Boolean) -> Unit,
    onIsoFractionChange: (Float) -> Unit,
    onExposureTimeFractionChange: (Float) -> Unit,
    onToggleManualFocus: (Boolean) -> Unit,
    onFocusDistanceFractionChange: (Float) -> Unit,
    onExposureCompChange: (Int) -> Unit,
    onToggleManualWb: (Boolean) -> Unit,
    onWbTempChange: (Int) -> Unit,
): ProRulerModel = when (param) {
    ProParameter.EV -> {
        val minEv = state.minExposureComp.toFloat()
        val maxEv = state.maxExposureComp.coerceAtLeast(state.minExposureComp + 1).toFloat()
        val frac = ((state.exposureComp - minEv) / (maxEv - minEv)).coerceIn(0f, 1f)
        val evVal = state.exposureComp * state.exposureStep
        ProRulerModel(
            valueText = String.format(Locale.US, "%+.1f EV", evVal),
            isManual = state.exposureComp != 0,
            fraction = frac,
            majorLabels = listOf(
                String.format(Locale.US, "%+.0f", minEv * state.exposureStep),
                "0",
                String.format(Locale.US, "%+.0f", maxEv * state.exposureStep),
            ),
            onFractionChange = { f ->
                val step = (minEv + f * (maxEv - minEv)).roundToInt()
                onExposureCompChange(step)
            },
            onResetAuto = { onExposureCompChange(0) },
        )
    }
    ProParameter.ISO -> {
        val minD = state.minIso.toDouble().coerceAtLeast(1.0)
        val maxD = state.maxIso.toDouble().coerceAtLeast(minD + 1.0)
        val midIso = exp((ln(minD) + ln(maxD)) / 2.0).roundToInt()
        ProRulerModel(
            valueText = if (state.isManualIso) "ISO ${state.manualIso}" else "Auto",
            isManual = state.isManualIso,
            fraction = logFraction(state.manualIso.toDouble(), minD, maxD),
            majorLabels = listOf(state.minIso.toString(), midIso.toString(), state.maxIso.toString()),
            onFractionChange = onIsoFractionChange,
            onResetAuto = { onToggleManualIso(false) },
        )
    }
    ProParameter.SHUTTER -> {
        val minD = state.minExposureTimeNs.toDouble().coerceAtLeast(1.0)
        val maxD = state.maxExposureTimeNs.toDouble().coerceAtLeast(minD + 1.0)
        val midNs = exp((ln(minD) + ln(maxD)) / 2.0).toLong()
        ProRulerModel(
            valueText = if (state.isManualIso) formatShutterSpeed(state.manualExposureTimeNs) else "Auto",
            isManual = state.isManualIso,
            fraction = logFraction(state.manualExposureTimeNs.toDouble(), minD, maxD),
            majorLabels = listOf(
                formatShutterSpeed(state.minExposureTimeNs),
                formatShutterSpeed(midNs),
                formatShutterSpeed(state.maxExposureTimeNs),
            ),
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
            majorLabels = listOf("Inf", "1m", "Macro"),
            onFractionChange = onFocusDistanceFractionChange,
            onResetAuto = { onToggleManualFocus(false) },
        )
    }
    ProParameter.WB -> {
        val minWb = state.minWbTemp.toFloat()
        val maxWb = state.maxWbTemp.coerceAtLeast(state.minWbTemp + 100).toFloat()
        val frac = ((state.wbTemperature - minWb) / (maxWb - minWb)).coerceIn(0f, 1f)
        val midWb = ((minWb + maxWb) / 2f).roundToInt()
        ProRulerModel(
            valueText = if (state.isManualWb) "${state.wbTemperature}K" else "Auto",
            isManual = state.isManualWb,
            fraction = frac,
            majorLabels = listOf("${state.minWbTemp}K", "${midWb}K", "${state.maxWbTemp}K"),
            onFractionChange = { f ->
                val kelvin = (minWb + f * (maxWb - minWb)).roundToInt()
                onWbTempChange((kelvin / 100) * 100)
            },
            onResetAuto = { onToggleManualWb(false) },
        )
    }
}

private data class ProRulerModel(
    val valueText: String,
    val isManual: Boolean,
    val fraction: Float,
    val majorLabels: List<String>,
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
