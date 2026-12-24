package com.swbasmx.mogmo.util

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.widget.ImageView
import com.google.android.material.color.MaterialColors
import com.google.android.material.R as MaterialR

object ThemeUtils {

    fun tintIconCircle(image: ImageView) {
        val container = MaterialColors.getColor(
            image,
            MaterialR.attr.colorPrimaryContainer,
            Color.parseColor("#E9EDFF")
        )
        val onContainer = MaterialColors.getColor(
            image,
            MaterialR.attr.colorPrimary,
            Color.parseColor("#4356B4")
        )
        image.backgroundTintList = ColorStateList.valueOf(container)
        image.imageTintList = ColorStateList.valueOf(onContainer)
    }

    fun dp(context: Context, value: Int): Int =
        (value * context.resources.displayMetrics.density).toInt()
}
