@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.swbasmx.mogmo.ui.theme

import android.content.res.Configuration
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.swbasmx.mogmo.R
import com.swbasmx.mogmo.data.AppSettings
import com.swbasmx.mogmo.model.Accent

@Composable
fun MogmoTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val accent = Color(Accent.fromKey(AppSettings.prefs.accent).previewColor)
    val systemDark = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
    val dark = when (AppSettings.prefs.tema) {
        "dark" -> true
        "light" -> false
        else -> systemDark
    }
    val scheme = if (dark) darkColorScheme(
        primary = lerp(accent, Color.White, 0.48f), onPrimary = Color(0xFF101712),
        surface = Color(0xFF151D19), onSurface = Color(0xFFF0F3EE),
        surfaceContainer = Color(0xFF25332A),
        primaryContainer = lerp(accent, Color.Black, 0.57f), onPrimaryContainer = Color.White
    ) else lightColorScheme(
        primary = accent, onPrimary = Color.White,
        surface = Color(0xFFFAF9F6), onSurface = Color(0xFF1D2520),
        surfaceContainer = Color(0xFFECEFE8),
        primaryContainer = Color(0xFFDDF3E8), onPrimaryContainer = Color(0xFF103D2B)
    )
    val manrope = remember { FontFamily(Font(R.font.manrope)) }
    val defaults = remember { Typography() }
    val typography = remember(manrope) {
        Typography(
            headlineLarge = defaults.headlineLarge.copy(fontFamily = manrope),
            headlineSmall = defaults.headlineSmall.copy(fontFamily = manrope),
            titleLarge = defaults.titleLarge.copy(fontFamily = manrope),
            titleMedium = defaults.titleMedium.copy(fontFamily = manrope),
            bodyMedium = defaults.bodyMedium.copy(fontFamily = manrope),
            bodySmall = defaults.bodySmall.copy(fontFamily = manrope),
            labelLarge = defaults.labelLarge.copy(fontFamily = manrope),
            labelMedium = defaults.labelMedium.copy(fontFamily = manrope)
        )
    }
    MaterialExpressiveTheme(
        colorScheme = scheme,
        shapes = Shapes(large = RoundedCornerShape(28.dp), extraLarge = RoundedCornerShape(36.dp)),
        typography = typography,
        content = content
    )
}
