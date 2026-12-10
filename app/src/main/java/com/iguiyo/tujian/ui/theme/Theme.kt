package com.iguiyo.tujian.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** 主题标识 */
object ThemeIds {
    const val SYSTEM = "system"
    const val LIGHT = "light"
    const val DARK = "dark"
    const val BOOK = "book"
    const val MINIMAL = "minimal"
    const val GLASS = "glass"
    const val IOS = "ios"
}

data class ThemeSpec(
    val id: String,
    val label: String,
    val dark: Boolean,
    val scheme: ColorScheme
)

private fun scheme(
    dark: Boolean,
    primary: Long,
    onPrimary: Long,
    secondary: Long,
    background: Long,
    surface: Long,
    surfaceVariant: Long,
    onBackground: Long,
    outline: Long,
    error: Long = 0xFFB3261E
): ColorScheme {
    return if (dark) {
        darkColorScheme(
            primary = Color(primary),
            onPrimary = Color(onPrimary),
            secondary = Color(secondary),
            background = Color(background),
            onBackground = Color(onBackground),
            surface = Color(surface),
            onSurface = Color(onBackground),
            surfaceVariant = Color(surfaceVariant),
            onSurfaceVariant = Color(onBackground),
            outline = Color(outline),
            error = Color(error)
        )
    } else {
        lightColorScheme(
            primary = Color(primary),
            onPrimary = Color(onPrimary),
            secondary = Color(secondary),
            background = Color(background),
            onBackground = Color(onBackground),
            surface = Color(surface),
            onSurface = Color(onBackground),
            surfaceVariant = Color(surfaceVariant),
            onSurfaceVariant = Color(onBackground),
            outline = Color(outline),
            error = Color(error)
        )
    }
}

/** 全部可选主题 */
val allThemes: List<ThemeSpec> = listOf(
    ThemeSpec(
        ThemeIds.SYSTEM, "跟随系统", dark = false,
        scheme(false, 0xFF2F5D50, 0xFFFFFFFF, 0xFFC9A227, 0xFFFAF8F3, 0xFFFFFFFF, 0xFFEDEAE1, 0xFF1F2420, 0xFFB9B2A3)
    ),
    ThemeSpec(
        ThemeIds.LIGHT, "浅色", dark = false,
        scheme(false, 0xFF2F5D50, 0xFFFFFFFF, 0xFFC9A227, 0xFFFAF8F3, 0xFFFFFFFF, 0xFFEDEAE1, 0xFF1F2420, 0xFFB9B2A3)
    ),
    ThemeSpec(
        ThemeIds.DARK, "暗黑", dark = true,
        scheme(true, 0xFF8FD3B8, 0xFF10221C, 0xFFC9A227, 0xFF0E1210, 0xFF161C19, 0xFF222B26, 0xFFE8EFEA, 0xFF4A554E)
    ),
    ThemeSpec(
        "book", "图书系", dark = false,
        scheme(false, 0xFF8C5B2F, 0xFFFFF8EC, 0xFFB07D42, 0xFFF7EFDF, 0xFFFBF4E6, 0xFFEFE3CB, 0xFF3D2E1F, 0xFFCBB794)
    ),
    ThemeSpec(
        ThemeIds.MINIMAL, "抽屉极简系", dark = false,
        scheme(false, 0xFF2B2B2B, 0xFFFFFFFF, 0xFF6B6B6B, 0xFFF5F5F5, 0xFFFFFFFF, 0xFFE8E8E8, 0xFF191919, 0xFFCFCFCF)
    ),
    ThemeSpec(
        ThemeIds.GLASS, "玻璃拟态", dark = true,
        scheme(true, 0xFF9AD8FF, 0xFF06202E, 0xFFB9A8FF, 0xFF0B1622, 0xFF16222F, 0xFF22303F, 0xFFE6F1FA, 0xFF3B4C5C)
    ),
    ThemeSpec(
        ThemeIds.IOS, "仿苹果扁平化", dark = false,
        scheme(false, 0xFF007AFF, 0xFFFFFFFF, 0xFF34C759, 0xFFF2F2F7, 0xFFFFFFFF, 0xFFE5E5EA, 0xFF1C1C1E, 0xFFC7C7CC)
    )
)

fun themeSpec(id: String): ThemeSpec =
    allThemes.firstOrNull { it.id == id } ?: allThemes.first()

private val AppTypography = Typography(
    bodyLarge = TextStyle(fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 24.sp),
    titleLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 20.sp),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp),
    labelSmall = TextStyle(fontWeight = FontWeight.Normal, fontSize = 11.sp)
)

@Composable
fun TujianTheme(
    themeId: String,
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val spec = themeSpec(themeId)
    val useDark = if (themeId == ThemeIds.SYSTEM) isSystemInDarkTheme() else spec.dark
    val scheme = when {
        themeId == ThemeIds.SYSTEM && dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (useDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        themeId == ThemeIds.SYSTEM -> {
            if (useDark) darkColorScheme() else lightColorScheme()
        }
        else -> spec.scheme
    }
    MaterialTheme(colorScheme = scheme, typography = AppTypography, content = content)
}
