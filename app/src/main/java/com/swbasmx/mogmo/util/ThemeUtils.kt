package com.swbasmx.mogmo.util

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.widget.ImageView
import androidx.core.graphics.ColorUtils
import com.google.android.material.color.MaterialColors
import com.google.android.material.R as MaterialR

object ThemeUtils {

    fun headerGradient(context: Context): GradientDrawable {
        val primary = MaterialColors.getColor(
            context,
            MaterialR.attr.colorPrimary,
            Color.parseColor("#2D6A4F")
        )
        val dark = ColorUtils.blendARGB(primary, Color.BLACK, 0.38f)
        return GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(dark, primary)
        ).apply {
            cornerRadius = dp(context, 24).toFloat()
        }
    }

    fun tintIconCircle(image: ImageView) {
        val container = MaterialColors.getColor(
            image,
            MaterialR.attr.colorPrimaryContainer,
            Color.parseColor("#EAF4EE")
        )
        val onContainer = MaterialColors.getColor(
            image,
            MaterialR.attr.colorPrimary,
            Color.parseColor("#2D6A4F")
        )
        image.backgroundTintList = ColorStateList.valueOf(container)
        image.imageTintList = ColorStateList.valueOf(onContainer)
    }

    fun dp(context: Context, value: Int): Int =
        (value * context.resources.displayMetrics.density).toInt()
}
