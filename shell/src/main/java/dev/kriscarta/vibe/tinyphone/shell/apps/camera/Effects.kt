package dev.kriscarta.vibe.tinyphone.shell.apps.camera

/**
 * The silly mirror's effects (SPEC §3). Colour effects are 4×5 colour matrices (the
 * layout android.graphics.ColorMatrix takes: each row is R', G', B', A' as
 * a·R + b·G + c·B + d·A + e). Shape effects stretch or turn the picture. Pure data, so
 * the JVM tests can check the maths.
 */
enum class Effect(
    /** Colour matrix, or null for no colour change. */
    val colour: FloatArray?,
    val stretchX: Float = 1f,
    val stretchY: Float = 1f,
    val upsideDown: Boolean = false,
) {
    NORMAL(null),
    BLACK_AND_WHITE(
        floatArrayOf(
            LR, LG, LB, 0f, 0f,
            LR, LG, LB, 0f, 0f,
            LR, LG, LB, 0f, 0f,
            0f, 0f, 0f, 1f, 0f,
        )
    ),
    SEPIA(
        floatArrayOf(
            0.393f, 0.769f, 0.189f, 0f, 0f,
            0.349f, 0.686f, 0.168f, 0f, 0f,
            0.272f, 0.534f, 0.131f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f,
        )
    ),
    NEGATIVE(
        floatArrayOf(
            -1f, 0f, 0f, 0f, 255f,
            0f, -1f, 0f, 0f, 255f,
            0f, 0f, -1f, 0f, 255f,
            0f, 0f, 0f, 1f, 0f,
        )
    ),
    PINK(
        floatArrayOf(
            1f, 0f, 0f, 0f, 60f,
            0f, 0.75f, 0f, 0f, 10f,
            0f, 0f, 0.9f, 0f, 50f,
            0f, 0f, 0f, 1f, 0f,
        )
    ),
    UPSIDE_DOWN(null, upsideDown = true),
    TALL(null, stretchY = 1.6f),
    WIDE(null, stretchX = 1.6f);

    companion object {
        /** Applies a colour matrix to one RGB colour (0–255 channels), clamped like the GPU. */
        fun apply(m: FloatArray, r: Float, g: Float, b: Float): FloatArray = FloatArray(3) { row ->
            val o = row * 5
            (m[o] * r + m[o + 1] * g + m[o + 2] * b + m[o + 3] * 255f + m[o + 4]).coerceIn(0f, 255f)
        }
    }
}

// Rec. 601 luma weights, so grey looks as bright as the colour did.
private const val LR = 0.299f
private const val LG = 0.587f
private const val LB = 0.114f
