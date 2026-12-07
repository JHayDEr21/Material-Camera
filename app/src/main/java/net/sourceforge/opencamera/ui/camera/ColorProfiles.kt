package net.sourceforge.opencamera.ui.camera

import androidx.compose.ui.graphics.ColorMatrix

enum class ColorProfile(val label: String, val matrixValues: FloatArray) {
    NATURAL(
        "Pixel Natural",
        floatArrayOf(
            1f, 0f, 0f, 0f, 0f,
            0f, 1f, 0f, 0f, 0f,
            0f, 0f, 1f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f,
        ),
    ),
    VIVID(
        "Vívido",
        floatArrayOf(
            1.17f, -0.16f, -0.01f, 0f, -8f,
            -0.04f, 1.08f, -0.04f, 0f, -8f,
            -0.01f, -0.15f, 1.16f, 0f, -8f,
            0f, 0f, 0f, 1f, 0f,
        ),
    ),
    LEICA(
        "Óptico Contraste",
        floatArrayOf(
            1.12f, -0.08f, -0.02f, 0f, -8f,
            -0.06f, 1.08f, -0.02f, 0f, -10f,
            -0.02f, -0.08f, 1.10f, 0f, -12f,
            0f, 0f, 0f, 1f, 0f,
        ),
    ),
    FILM(
        "Película Portra",
        floatArrayOf(
            0.96f, 0.02f, 0f, 0f, 8f,
            0.01f, 0.94f, 0.01f, 0f, 9f,
            0f, 0.02f, 0.91f, 0f, 11f,
            0f, 0f, 0f, 1f, 0f,
        ),
    ),
    MONO(
        "B&N Clásico",
        floatArrayOf(
            0.38f, 0.73f, 0.07f, 0f, -22f,
            0.38f, 0.73f, 0.07f, 0f, -22f,
            0.38f, 0.73f, 0.07f, 0f, -22f,
            0f, 0f, 0f, 1f, 0f,
        ),
    );

    fun colorMatrix(): ColorMatrix = ColorMatrix(matrixValues.copyOf())
}

fun combineColorMatrices(first: ColorMatrix, second: ColorMatrix): ColorMatrix {
    val a = first.values
    val b = second.values
    val result = FloatArray(20)
    for (row in 0..3) {
        for (column in 0..3) {
            for (index in 0..3) {
                result[row * 5 + column] += a[row * 5 + index] * b[index * 5 + column]
            }
        }
        result[row * 5 + 4] = a[row * 5 + 4]
        for (index in 0..3) {
            result[row * 5 + 4] += a[row * 5 + index] * b[index * 5 + 4]
        }
    }
    return ColorMatrix(result)
}

object ColorProfileMatrices {
    @JvmStatic
    fun valuesForName(name: String): FloatArray? =
        ColorProfile.entries.firstOrNull { it.name == name }?.matrixValues?.copyOf()
}
