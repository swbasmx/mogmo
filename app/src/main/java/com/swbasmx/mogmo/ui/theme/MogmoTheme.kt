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
    val scheme = if (dark) {
        val primary = lerp(accent, Color.White, 0.45f)
        darkColorScheme(
            primary = primary, onPrimary = Color(0xFF161C32),
            primaryContainer = lerp(accent, Color(0xFF252A36), 0.65f),
            onPrimaryContainer = Color(0xFFE8ECFF),
            surface = Color(0xFF17191F), onSurface = Color(0xFFF2F1ED),
            surfaceContainer = Color(0xFF24272E),
            surfaceContainerLow = Color(0xFF202228),
            surfaceContainerHigh = Color(0xFF30343C),
            onSurfaceVariant = Color(0xFFC7C9D0),
            outlineVariant = Color(0xFF444852)
        )
    } else {
        val primary = accent
        lightColorScheme(
            primary = primary, onPrimary = Color.White,
            primaryContainer = lerp(accent, Color.White, 0.87f),
            onPrimaryContainer = lerp(accent, Color.Black, 0.32f),
            surface = Color(0xFFF7F6F2), onSurface = Color(0xFF202127),
            surfaceContainer = Color.White,
            surfaceContainerLow = Color(0xFFF1F0ED),
            surfaceContainerHigh = Color(0xFFEAE9E6),
            onSurfaceVariant = Color(0xFF62656D),
            outlineVariant = Color(0xFFDFE0E2)
        )
    }
    val manrope = remember { FontFamily(Font(R.font.manrope)) }
    val defaults = remember { Typography() }
    val typography = remember(manrope) {
        Typography(
            displaySmall = defaults.displaySmall.copy(fontFamily = manrope),
            headlineLarge = defaults.headlineLarge.copy(fontFamily = manrope),
            headlineSmall = defaults.headlineSmall.copy(fontFamily = manrope),
            titleLarge = defaults.titleLarge.copy(fontFamily = manrope),
            titleMedium = defaults.titleMedium.copy(fontFamily = manrope),
            titleSmall = defaults.titleSmall.copy(fontFamily = manrope),
            bodyLarge = defaults.bodyLarge.copy(fontFamily = manrope),
            bodyMedium = defaults.bodyMedium.copy(fontFamily = manrope),
            bodySmall = defaults.bodySmall.copy(fontFamily = manrope),
            labelLarge = defaults.labelLarge.copy(fontFamily = manrope),
            labelMedium = defaults.labelMedium.copy(fontFamily = manrope)
        )
    }
    MaterialExpressiveTheme(
        colorScheme = scheme,
        shapes = Shapes(
            small = RoundedCornerShape(8.dp),
            medium = RoundedCornerShape(12.dp),
            large = RoundedCornerShape(14.dp),
            extraLarge = RoundedCornerShape(18.dp)
        ),
        typography = typography,
        content = content
    )
}
