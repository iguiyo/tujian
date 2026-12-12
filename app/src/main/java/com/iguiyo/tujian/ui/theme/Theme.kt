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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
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

    // 三套新主题的暗黑变体，共用同一套材质，只换配色
    const val BOOK_DARK = "book_dark"
    const val MINIMAL_DARK = "minimal_dark"
    const val GLASS_DARK = "glass_dark"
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
    // 容器色由主色与底色混合：浅色主题往白里调，暗黑主题往底色里调，
    // 否则暗色下会得到一块过亮的容器，配浅色文字直接看不见
    val containerBase = if (dark) Color(background) else Color.White
    fun tint(color: Long, amount: Float) = lerp(Color(color), containerBase, amount)
    val base = if (dark) {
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
    return base.copy(
        primaryContainer = tint(primary, if (dark) 0.62f else 0.84f),
        onPrimaryContainer = Color(onBackground),
        secondaryContainer = tint(secondary, if (dark) 0.62f else 0.82f),
        onSecondaryContainer = Color(onBackground),
        tertiary = Color(secondary),
        tertiaryContainer = tint(secondary, if (dark) 0.62f else 0.84f),
        onTertiaryContainer = Color(onBackground),
        errorContainer = tint(error, if (dark) 0.80f else 0.86f),
        onErrorContainer = Color(error),
        surfaceContainer = Color(surface),
        surfaceContainerHigh = Color(surfaceVariant),
        surfaceContainerLow = Color(background)
    )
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
        ThemeIds.BOOK, "图书书页", dark = false,
        scheme(false, 0xFF365F80, 0xFFFFFFFF, 0xFF365F80, 0xFFF8F3E9, 0xFFFFF8EF, 0xFFF2EAD9, 0xFF222222, 0xFFE2D5BE)
    ),
    ThemeSpec(
        ThemeIds.BOOK_DARK, "图书书页 · 暗", dark = true,
        scheme(true, 0xFF8FB6D6, 0xFF2C2822, 0xFF8FB6D6, 0xFF2C2822, 0xFF38332D, 0xFF26221D, 0xFFE7DDC7, 0xFF4C443A)
    ),
    ThemeSpec(
        ThemeIds.MINIMAL, "抽屉收纳", dark = false,
        scheme(false, 0xFFA65B32, 0xFFFFFFFF, 0xFF8B6B4D, 0xFFF7F1E8, 0xFFFFF7ED, 0xFFEFE2CE, 0xFF5A4030, 0xFF8B6B4D)
    ),
    ThemeSpec(
        ThemeIds.MINIMAL_DARK, "抽屉收纳 · 暗", dark = true,
        scheme(true, 0xFFC98A5E, 0xFF2B211A, 0xFF8B6B4D, 0xFF2B211A, 0xFF3A2F24, 0xFF241C16, 0xFFE9DDC8, 0xFF7C5C3C)
    ),
    ThemeSpec(
        ThemeIds.GLASS, "玻璃拟态", dark = false,
        scheme(false, 0xFF7FB8E6, 0xFF2C3844, 0xFF7FB8E6, 0xFFE8F0F8, 0xFFF4F8FC, 0xFFE2EBF5, 0xFF2C3844, 0xFFB8CDE0)
    ),
    ThemeSpec(
        ThemeIds.GLASS_DARK, "玻璃拟态 · 暗", dark = true,
        scheme(true, 0xFF7FB8E6, 0xFF10202E, 0xFF7FB8E6, 0xFF121822, 0xFF1A2230, 0xFF223042, 0xFFDCE4EC, 0xFF2E4056)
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
    performanceMode: Boolean = false,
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
    // 性能模式：配色仍跟随用户所选主题，但材质强制回退 FLAT，关闭所有装饰（模糊/纹理/卡片装饰）
    val effectiveStyle = if (performanceMode) ThemeStyle.FLAT else styleOf(themeId)
    MaterialTheme(colorScheme = scheme, typography = AppTypography) {
        CompositionLocalProvider(
            LocalThemeStyle provides effectiveStyle,
            LocalDarkStyle provides useDark,
            LocalPerformanceMode provides performanceMode
        ) {
            content()
        }
    }
}
