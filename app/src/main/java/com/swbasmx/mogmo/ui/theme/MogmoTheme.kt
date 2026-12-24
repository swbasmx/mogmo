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
        val primary = lerp(accent, Color.White, 0.46f)
        darkColorScheme(
            primary = primary, onPrimary = Color(0xFF1C1B1F),
            primaryContainer = lerp(accent, Color(0xFF211F26), 0.69f),
            onPrimaryContainer = Color(0xFFF3EDF7),
            surface = Color(0xFF141218), onSurface = Color(0xFFE6E1E5),
            surfaceContainer = Color(0xFF211F26),
            surfaceContainerLow = Color(0xFF1D1B20),
            surfaceContainerHigh = Color(0xFF2B2930),
            onSurfaceVariant = Color(0xFFCAC4D0),
            outlineVariant = Color(0xFF49454F)
        )
    } else {
        val primary = lerp(accent, Color.Black, 0.16f)
        lightColorScheme(
            primary = primary, onPrimary = Color.White,
            primaryContainer = lerp(accent, Color.White, 0.86f),
            onPrimaryContainer = lerp(accent, Color.Black, 0.58f),
            surface = Color(0xFFFFFBFE), onSurface = Color(0xFF1C1B1F),
            surfaceContainer = Color(0xFFF3EDF7),
            surfaceContainerLow = Color(0xFFF7F2FA),
            surfaceContainerHigh = Color(0xFFECE6F0),
            onSurfaceVariant = Color(0xFF49454F),
            outlineVariant = Color(0xFFCAC4D0)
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
            small = RoundedCornerShape(12.dp),
            medium = RoundedCornerShape(20.dp),
            large = RoundedCornerShape(28.dp),
            extraLarge = RoundedCornerShape(32.dp)
        ),
        typography = typography,
        content = content
    )
}
