package com.swbasmx.mogmo.util

import android.content.res.ColorStateList
import android.view.View
import android.widget.ImageView
import com.swbasmx.mogmo.R
import com.swbasmx.mogmo.model.Cuenta

object AccountAvatar {

    fun load(imageView: ImageView, cuenta: Cuenta) {
        val context = imageView.context
        val drawable = AccountImageStore.loadRounded(context, cuenta.imagen, 12)
        if (drawable != null) {
            imageView.setImageDrawable(drawable)
            imageView.background = androidx.core.content.ContextCompat.getDrawable(
                context,
                R.drawable.bg_icon_circle
            )
            imageView.backgroundTintList = null
            imageView.clipToOutline = true
            imageView.imageTintList = null
            imageView.scaleType = ImageView.ScaleType.CENTER_CROP
            imageView.setPadding(0, 0, 0, 0)
        } else {
            imageView.setImageResource(Iconos.resFor(cuenta.icono))
            imageView.background = androidx.core.content.ContextCompat.getDrawable(
                context,
                R.drawable.bg_icon_circle
            )
            ThemeUtils.tintIconCircle(imageView)
            imageView.scaleType = ImageView.ScaleType.CENTER_INSIDE
            val padding = (11 * context.resources.displayMetrics.density).toInt()
            imageView.setPadding(padding, padding, padding, padding)
        }
    }

    fun loadCoverBackdrop(imageView: ImageView, cuenta: Cuenta) {
        val context = imageView.context
        val drawable = AccountImageStore.loadRounded(context, cuenta.imagen, 0)
        if (drawable != null) {
            imageView.setImageDrawable(drawable)
            imageView.background = null
            imageView.clipToOutline = false
            imageView.imageTintList = null
            imageView.scaleType = ImageView.ScaleType.CENTER_CROP
            imageView.setPadding(0, 0, 0, 0)
            imageView.alpha = 0.28f
        } else {
            imageView.setImageDrawable(null)
            imageView.background = androidx.core.content.ContextCompat.getDrawable(
                context,
                R.drawable.bg_cover_placeholder
            )
            imageView.alpha = 1f
        }
    }

    fun loadCover(imageView: ImageView, cuenta: Cuenta) {
        val context = imageView.context
        val drawable = AccountImageStore.loadRounded(context, cuenta.imagen, 0)
        if (drawable != null) {
            imageView.setImageDrawable(drawable)
            imageView.background = null
            imageView.imageTintList = null
            imageView.scaleType = ImageView.ScaleType.FIT_CENTER
            imageView.setPadding(0, 0, 0, 0)
        } else {
            imageView.setImageResource(Iconos.resFor(cuenta.icono))
            imageView.background = androidx.core.content.ContextCompat.getDrawable(
                context,
                R.drawable.bg_cover_placeholder
            )
            imageView.imageTintList = ColorStateList.valueOf(android.graphics.Color.WHITE)
            imageView.scaleType = ImageView.ScaleType.CENTER_INSIDE
            val padding = (52 * context.resources.displayMetrics.density).toInt()
            imageView.setPadding(padding, padding, padding, padding)
        }
    }

    fun preview(imageView: ImageView, path: String?) {
        val context = imageView.context
        val drawable = AccountImageStore.loadRounded(context, path, 16)
        if (drawable != null) {
            imageView.setImageDrawable(drawable)
            imageView.background = androidx.core.content.ContextCompat.getDrawable(
                context,
                R.drawable.bg_icon_circle
            )
            imageView.backgroundTintList = null
            imageView.clipToOutline = true
            imageView.imageTintList = null
            imageView.scaleType = ImageView.ScaleType.CENTER_CROP
            imageView.setPadding(0, 0, 0, 0)
        } else {
            imageView.setImageResource(R.drawable.ic_photo)
            imageView.background = androidx.core.content.ContextCompat.getDrawable(
                context,
                R.drawable.bg_icon_circle
            )
            imageView.backgroundTintList = ColorStateList.valueOf(
                com.google.android.material.color.MaterialColors.getColor(
                    imageView,
                    com.google.android.material.R.attr.colorPrimaryContainer
                )
            )
            imageView.imageTintList = ColorStateList.valueOf(
                com.google.android.material.color.MaterialColors.getColor(
                    imageView,
                    com.google.android.material.R.attr.colorPrimary
                )
            )
            imageView.scaleType = ImageView.ScaleType.CENTER_INSIDE
            val padding = (16 * context.resources.displayMetrics.density).toInt()
            imageView.setPadding(padding, padding, padding, padding)
        }
    }
}
