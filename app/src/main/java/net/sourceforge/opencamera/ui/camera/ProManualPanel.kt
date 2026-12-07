package net.sourceforge.opencamera.ui.camera

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import net.sourceforge.opencamera.ui.theme.tabular
import java.util.Locale
import kotlin.math.ln
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ProManualControlsPanel(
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
