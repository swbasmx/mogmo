package com.swbasmx.mogmo.model

import androidx.annotation.StyleRes
import com.swbasmx.mogmo.R

enum class Accent(
    val key: String,
    @StyleRes val overlayRes: Int,
    val previewColor: Int
) {
    INK("ink", R.style.ThemeOverlay_Mogmo_Green, 0xFF4356B4.toInt()),
    BLUE("blue", R.style.ThemeOverlay_Mogmo_Blue, 0xFF2563EB.toInt()),
    PURPLE("purple", R.style.ThemeOverlay_Mogmo_Purple, 0xFF7C3AED.toInt()),
    ORANGE("orange", R.style.ThemeOverlay_Mogmo_Orange, 0xFFD97706.toInt()),
    RED("red", R.style.ThemeOverlay_Mogmo_Red, 0xFFDC2626.toInt());

    companion object {
        fun fromKey(key: String?): Accent =
            entries.firstOrNull { it.key == key } ?: INK
    }
}
