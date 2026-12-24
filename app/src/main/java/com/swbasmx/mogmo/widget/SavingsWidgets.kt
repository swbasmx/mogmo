package com.swbasmx.mogmo.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.util.Log
import android.view.View
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import com.swbasmx.mogmo.MainActivity
import com.swbasmx.mogmo.R
import com.swbasmx.mogmo.data.AppSettings
import com.swbasmx.mogmo.data.Repositorio
import com.swbasmx.mogmo.model.Accent
import com.swbasmx.mogmo.model.CuentaTipo
import com.swbasmx.mogmo.util.AccountImageStore
import com.swbasmx.mogmo.util.Iconos
import com.swbasmx.mogmo.util.Money

enum class SavingsWidgetKind(
    val layoutRes: Int,
    val providerClass: Class<out SavingsWidgetProvider>
) {
    COMPACT(R.layout.widget_savings_compact, SavingsCompactWidget::class.java),
    MEDIUM(R.layout.widget_savings_medium, SavingsMediumWidget::class.java),
    MULTI(R.layout.widget_savings_multi, SavingsMultiWidget::class.java)
}

data class WidgetGoal(
    val id: Long,
    val name: String,
    val saved: Long,
    val target: Long,
    val image: String?,
    val iconRes: Int
) {
    val progress: Int
        get() = if (target > 0) {
            ((saved.coerceAtLeast(0) * 100) / target).coerceIn(0, 100).toInt()
        } else 0
}

object SavingsWidgets {

    private const val TAG = "SavingsWidgets"

    fun refresh(context: Context) {
        val appContext = context.applicationContext
        Thread {
            SavingsWidgetKind.entries.forEach { kind ->
                try {
                    update(appContext, kind)
                } catch (t: Throwable) {
                    Log.w(TAG, "No se pudo actualizar ${kind.name}", t)
                }
            }
        }.start()
    }

    fun update(context: Context, kind: SavingsWidgetKind) {
        val manager = AppWidgetManager.getInstance(context)
        val ids = manager.getAppWidgetIds(ComponentName(context, kind.providerClass))
        if (ids.isEmpty()) return
        val goals = loadGoals(context)
        ids.forEach { id ->
            try {
                val options = manager.getAppWidgetOptions(id)
                val minHeight = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)
                manager.updateAppWidget(id, render(context, kind, goals, minHeight))
            } catch (t: Throwable) {
                Log.w(TAG, "Error dibujando widget ${kind.name}", t)
            }
        }
    }

    private fun loadGoals(context: Context): List<WidgetGoal> {
        val repo = Repositorio(context)
        return try {
            repo.listarCuentas()
                .filter { it.tipo == CuentaTipo.AHORRO }
                .sortedBy { it.creadaEn }
                .map { cuenta ->
                    WidgetGoal(
                        id = cuenta.id,
                        name = cuenta.nombre,
                        saved = repo.resumen(cuenta.id).ahorrado,
                        target = cuenta.metaCentavos,
                        image = cuenta.imagen,
                        iconRes = Iconos.resFor(cuenta.icono)
                    )
                }
        } finally {
            repo.close()
        }
    }

    private fun render(
        context: Context,
        kind: SavingsWidgetKind,
        goals: List<WidgetGoal>,
        minHeight: Int
    ): RemoteViews {
        val palette = palette(context)
        val views = RemoteViews(context.packageName, kind.layoutRes)
        views.setInt(R.id.widget_root, "setBackgroundResource", palette.backgroundRes)
        when (kind) {
            SavingsWidgetKind.COMPACT -> bindCompact(
                context,
                views,
                goals.firstOrNull(),
                palette,
                showTarget = minHeight == 0 || minHeight >= 112
            )
            SavingsWidgetKind.MEDIUM -> bindMedium(context, views, goals.firstOrNull(), palette)
            SavingsWidgetKind.MULTI -> bindMulti(
                context,
                views,
                goals.take(if (minHeight in 1..219) 2 else 3),
                palette
            )
        }
        return views
    }

    // ------------------------------------------------------------- compacto

    private fun bindCompact(
        context: Context,
        views: RemoteViews,
        goal: WidgetGoal?,
        palette: Palette,
        showTarget: Boolean
    ) {
        views.setImageViewBitmap(
            R.id.widget_icon,
            iconTile(
                context,
                goal?.iconRes ?: R.drawable.ic_savings,
                dp(context, 22f),
                palette
            )
        )
        views.setTextColor(R.id.widget_title, palette.onSurface)
        views.setTextColor(R.id.widget_goal, palette.onSurface)
        views.setTextColor(R.id.widget_saved, palette.onSurface)
        views.setTextColor(R.id.widget_target, palette.muted)
        views.setViewVisibility(R.id.widget_percent, View.GONE)
        views.setViewVisibility(R.id.widget_target, if (showTarget) View.VISIBLE else View.GONE)

        if (goal == null) {
            views.setTextViewText(R.id.widget_title, context.getString(R.string.widget_savings))
            views.setTextViewText(R.id.widget_goal, context.getString(R.string.widget_no_goal))
            views.setTextViewText(R.id.widget_saved, "")
            views.setTextViewText(R.id.widget_target, "")
            views.setImageViewBitmap(
                R.id.widget_ring,
                ringBitmap(context, dp(context, 120f), 0, palette)
            )
            views.setOnClickPendingIntent(R.id.widget_root, openApp(context))
            return
        }

        views.setTextViewText(R.id.widget_title, context.getString(R.string.widget_savings))
        views.setTextViewText(R.id.widget_goal, goal.name)
        views.setTextViewText(R.id.widget_saved, Money.format(goal.saved))
        views.setTextViewText(
            R.id.widget_target,
            if (goal.target > 0) {
                context.getString(R.string.widget_of_target, Money.format(goal.target))
            } else {
                context.getString(R.string.widget_no_target)
            }
        )
        views.setImageViewBitmap(
            R.id.widget_ring,
            ringBitmap(context, dp(context, 120f), goal.progress, palette)
        )
        views.setOnClickPendingIntent(R.id.widget_root, openGoal(context, goal.id))
    }

    // ---------------------------------------------------------------- medio

    private fun bindMedium(
        context: Context,
        views: RemoteViews,
        goal: WidgetGoal?,
        palette: Palette
    ) {
        views.setTextColor(R.id.widget_goal, palette.onSurface)
        views.setTextColor(R.id.widget_saved, palette.onSurface)
        views.setTextColor(R.id.widget_target, palette.muted)
        views.setTextColor(R.id.widget_remaining, palette.muted)
        views.setTextColor(R.id.widget_percent, palette.accent)
        views.setTextColor(R.id.widget_action, palette.accent)
        views.setInt(R.id.widget_percent, "setBackgroundResource", palette.pillRes)
        views.setInt(R.id.widget_action, "setBackgroundResource", palette.pillRes)

        if (goal == null) {
            views.setImageViewBitmap(
                R.id.widget_cover,
                coverBitmap(context, null, dp(context, 64f), dp(context, 64f), palette)
            )
            views.setTextViewText(R.id.widget_goal, context.getString(R.string.widget_no_goal))
            views.setTextViewText(R.id.widget_saved, "")
            views.setTextViewText(R.id.widget_target, "")
            views.setTextViewText(R.id.widget_remaining, "")
            views.setTextViewText(R.id.widget_percent, "")
            views.setViewVisibility(R.id.widget_percent, View.GONE)
            views.setViewVisibility(R.id.widget_action, View.GONE)
            views.setImageViewBitmap(
                R.id.widget_progress,
                progressBitmap(context, 0, palette)
            )
            views.setOnClickPendingIntent(R.id.widget_root, openApp(context))
            return
        }

        views.setImageViewBitmap(
            R.id.widget_cover,
            coverBitmap(context, goal, dp(context, 64f), dp(context, 64f), palette)
        )
        views.setTextViewText(R.id.widget_goal, goal.name)
        views.setTextViewText(R.id.widget_saved, Money.format(goal.saved))
        views.setTextViewText(
            R.id.widget_target,
            if (goal.target > 0) {
                context.getString(R.string.widget_of_target, Money.format(goal.target))
            } else {
                context.getString(R.string.widget_no_target)
            }
        )
        views.setTextViewText(
            R.id.widget_remaining,
            when {
                goal.target <= 0 -> context.getString(R.string.widget_no_target)
                goal.saved >= goal.target -> context.getString(R.string.goal_completed)
                else -> context.getString(
                    R.string.remaining_amount,
                    Money.format(goal.target - goal.saved)
                )
            }
        )
        views.setViewVisibility(R.id.widget_percent, View.VISIBLE)
        views.setTextViewText(R.id.widget_percent, "${goal.progress}%")
        views.setImageViewBitmap(
            R.id.widget_progress,
            progressBitmap(context, goal.progress, palette)
        )
        views.setViewVisibility(R.id.widget_action, View.VISIBLE)
        views.setOnClickPendingIntent(R.id.widget_root, openGoal(context, goal.id))
        views.setOnClickPendingIntent(
            R.id.widget_action,
            openGoal(context, goal.id, contribute = true)
        )
    }

    // ------------------------------------------------------------- multimeta

    private fun bindMulti(
        context: Context,
        views: RemoteViews,
        goals: List<WidgetGoal>,
        palette: Palette
    ) {
        views.setTextColor(R.id.widget_title, palette.onSurface)
        views.setTextColor(R.id.widget_total, palette.muted)
        views.setTextColor(R.id.widget_empty, palette.muted)
        views.setTextColor(R.id.widget_open, palette.accent)
        views.setImageViewBitmap(
            R.id.widget_icon,
            iconTile(context, R.drawable.ic_savings, dp(context, 26f), palette)
        )
        views.setOnClickPendingIntent(R.id.widget_open, openApp(context))

        val rowIds = intArrayOf(R.id.widget_row1, R.id.widget_row2, R.id.widget_row3)
        val iconIds = intArrayOf(R.id.widget_icon1, R.id.widget_icon2, R.id.widget_icon3)
        val nameIds = intArrayOf(R.id.widget_name1, R.id.widget_name2, R.id.widget_name3)
        val amountIds = intArrayOf(
            R.id.widget_amount1,
            R.id.widget_amount2,
            R.id.widget_amount3
        )
        val percentIds = intArrayOf(
            R.id.widget_percent1,
            R.id.widget_percent2,
            R.id.widget_percent3
        )
        val progressIds = intArrayOf(
            R.id.widget_progress1,
            R.id.widget_progress2,
            R.id.widget_progress3
        )

        views.setTextViewText(R.id.widget_total, Money.format(goals.sumOf { it.saved }))
        views.setViewVisibility(R.id.widget_empty, if (goals.isEmpty()) View.VISIBLE else View.GONE)

        rowIds.indices.forEach { index ->
            val goal = goals.getOrNull(index)
            if (goal == null) {
                views.setViewVisibility(rowIds[index], View.GONE)
                return@forEach
            }
            views.setViewVisibility(rowIds[index], View.VISIBLE)
            views.setImageViewBitmap(
                iconIds[index],
                iconTile(context, goal.iconRes, dp(context, 32f), palette)
            )
            views.setTextViewText(nameIds[index], goal.name)
            views.setTextColor(nameIds[index], palette.onSurface)
            views.setTextViewText(
                amountIds[index],
                if (goal.target > 0) {
                    context.getString(
                        R.string.goal_summary,
                        Money.format(goal.saved),
                        Money.format(goal.target)
                    )
                } else {
                    Money.format(goal.saved)
                }
            )
            views.setTextColor(amountIds[index], palette.muted)
            views.setTextViewText(percentIds[index], "${goal.progress}%")
            views.setTextColor(percentIds[index], palette.accent)
            views.setImageViewBitmap(
                progressIds[index],
                progressBitmap(context, goal.progress, palette)
            )
            views.setOnClickPendingIntent(rowIds[index], openGoal(context, goal.id))
        }
    }

    // --------------------------------------------------------------- dibujo

    private data class Palette(
        val night: Boolean,
        val accent: Int,
        val accentContainer: Int,
        val accentOnContainer: Int,
        val onAccent: Int,
        val onSurface: Int,
        val muted: Int,
        val outline: Int,
        val backgroundRes: Int,
        val pillRes: Int
    )

    private fun palette(context: Context): Palette {
        val night = when (AppSettings.prefs.tema) {
            "light" -> false
            "dark" -> true
            else -> (context.resources.configuration.uiMode and
                Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        }
        val config = Configuration(context.resources.configuration).apply {
            uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
                if (night) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
        }
        val themed = context.createConfigurationContext(config)
        val accent = Accent.fromKey(AppSettings.prefs.accent)
        val accentRes = when (accent) {
            Accent.GREEN -> R.color.accent_green
            Accent.BLUE -> R.color.accent_blue
            Accent.PURPLE -> R.color.accent_purple
            Accent.ORANGE -> R.color.accent_orange
            Accent.RED -> R.color.accent_red
            Accent.TEAL -> R.color.accent_teal
        }
        val containerRes = when (accent) {
            Accent.GREEN -> R.color.accent_green_container
            Accent.BLUE -> R.color.accent_blue_container
            Accent.PURPLE -> R.color.accent_purple_container
            Accent.ORANGE -> R.color.accent_orange_container
            Accent.RED -> R.color.accent_red_container
            Accent.TEAL -> R.color.accent_teal_container
        }
        val onContainerRes = when (accent) {
            Accent.GREEN -> R.color.accent_green_on_container
            Accent.BLUE -> R.color.accent_blue_on_container
            Accent.PURPLE -> R.color.accent_purple_on_container
            Accent.ORANGE -> R.color.accent_orange_on_container
            Accent.RED -> R.color.accent_red_on_container
            Accent.TEAL -> R.color.accent_teal_on_container
        }
        val transparent = AppSettings.prefs.widgetTransparent
        val backgroundRes = when {
            night && transparent -> R.drawable.widget_bg_dark_clear
            night -> R.drawable.widget_bg_dark
            transparent -> R.drawable.widget_bg_light_clear
            else -> R.drawable.widget_bg_light
        }
        return Palette(
            night = night,
            accent = color(themed, accentRes),
            accentContainer = color(themed, containerRes),
            accentOnContainer = color(themed, onContainerRes),
            onAccent = color(themed, R.color.accent_on_primary),
            onSurface = color(themed, R.color.text_primary),
            muted = color(themed, R.color.text_muted),
            outline = color(themed, R.color.outline),
            backgroundRes = backgroundRes,
            pillRes = if (night) R.drawable.widget_pill_dark else R.drawable.widget_pill_light
        )
    }

    private fun color(context: Context, res: Int): Int = ContextCompat.getColor(context, res)

    private fun iconTile(context: Context, iconRes: Int, size: Int, palette: Palette): Bitmap {
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.accentContainer }
        val radius = size * 0.33f
        canvas.drawRoundRect(RectF(0f, 0f, size.toFloat(), size.toFloat()), radius, radius, fill)

        val drawable = ContextCompat.getDrawable(context, iconRes)?.mutate()
        if (drawable != null) {
            drawable.setTint(palette.accentOnContainer)
            val inset = (size * 0.24f).toInt()
            drawable.setBounds(inset, inset, size - inset, size - inset)
            drawable.draw(canvas)
        }
        return bitmap
    }

    private fun ringBitmap(context: Context, size: Int, progress: Int, palette: Palette): Bitmap {
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val stroke = size * 0.10f
        val pad = stroke / 2f + size * 0.02f
        val rect = RectF(pad, pad, size - pad, size - pad)
        val track = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.outline
            style = Paint.Style.STROKE
            strokeWidth = stroke
            strokeCap = Paint.Cap.ROUND
        }
        canvas.drawArc(rect, -90f, 360f, false, track)
        if (progress > 0) {
            val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = palette.accent
                style = Paint.Style.STROKE
                strokeWidth = stroke
                strokeCap = Paint.Cap.ROUND
            }
            canvas.drawArc(rect, -90f, 360f * (progress.coerceIn(0, 100) / 100f), false, ring)
        }
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.accent
            textAlign = Paint.Align.CENTER
            textSize = size * 0.29f
            typeface = ResourcesCompat.getFont(context, R.font.manrope) ?: Typeface.DEFAULT_BOLD
            isFakeBoldText = true
        }
        val baseline = size / 2f - (text.descent() + text.ascent()) / 2f
        canvas.drawText("$progress%", size / 2f, baseline, text)
        return bitmap
    }

    private fun progressBitmap(context: Context, progress: Int, palette: Palette): Bitmap {
        val width = 400
        val height = dp(context, 6f).coerceAtLeast(8)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val radius = height / 2f
        val track = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.outline }
        canvas.drawRoundRect(RectF(0f, 0f, width.toFloat(), height.toFloat()), radius, radius, track)
        if (progress > 0) {
            val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.accent }
            val filled = width * (progress.coerceIn(0, 100) / 100f)
            val corner = minOf(radius, filled / 2f)
            canvas.drawRoundRect(
                RectF(0f, 0f, filled, height.toFloat()),
                corner,
                corner,
                fill
            )
        }
        return bitmap
    }

    private fun coverBitmap(
        context: Context,
        goal: WidgetGoal?,
        width: Int,
        height: Int,
        palette: Palette
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val radius = width * 0.16f
        val clip = Path().apply {
            addRoundRect(
                RectF(0f, 0f, width.toFloat(), height.toFloat()),
                radius,
                radius,
                Path.Direction.CW
            )
        }
        canvas.save()
        canvas.clipPath(clip)

        val image = goal?.let { AccountImageStore.loadRounded(context, it.image, 0) }
        if (image != null) {
            val scale = maxOf(
                width.toFloat() / image.intrinsicWidth.coerceAtLeast(1),
                height.toFloat() / image.intrinsicHeight.coerceAtLeast(1)
            )
            val w = image.intrinsicWidth * scale
            val h = image.intrinsicHeight * scale
            val left = (width - w) / 2f
            val top = (height - h) / 2f
            image.setBounds(left.toInt(), top.toInt(), (left + w).toInt(), (top + h).toInt())
            image.draw(canvas)
        } else {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f,
                    0f,
                    width.toFloat(),
                    height.toFloat(),
                    palette.accentContainer,
                    palette.accent,
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
            val drawable = ContextCompat.getDrawable(
                context,
                goal?.iconRes ?: R.drawable.ic_savings
            )?.mutate()
            if (drawable != null) {
                drawable.setTint(palette.onAccent)
                val size = (minOf(width, height) * 0.42f).toInt()
                val left = (width - size) / 2
                val top = (height - size) / 2
                drawable.setBounds(left, top, left + size, top + size)
                drawable.draw(canvas)
            }
        }
        canvas.restore()
        return bitmap
    }

    // ----------------------------------------------------------- intents

    private fun openGoal(context: Context, accountId: Long, contribute: Boolean = false): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_WIDGET_ACCOUNT, accountId)
            if (contribute) {
                putExtra(MainActivity.EXTRA_WIDGET_ACTION, MainActivity.WIDGET_ACTION_CONTRIBUTE)
            }
        }
        val code = (accountId * 31L + if (contribute) 7L else 3L).toInt()
        return PendingIntent.getActivity(
            context,
            code,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun openApp(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            9081,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun dp(context: Context, value: Float): Int =
        (value * context.resources.displayMetrics.density).toInt().coerceAtLeast(1)
}
