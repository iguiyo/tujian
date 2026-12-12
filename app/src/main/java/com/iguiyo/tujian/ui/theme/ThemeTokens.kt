package com.iguiyo.tujian.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 三套主题的样式令牌。
 *
 * 只描述「视觉」：底色、边线、文字色、强调色、圆角、阴影，
 * 不包含任何布局尺寸，保证切换主题时页面布局与截图完全一致。
 */
@Immutable
data class StyleTokens(
    /** 页面底色（玻璃主题由 backgroundBrush 覆盖） */
    val background: Color,
    /** 可选的背景渐变；为空时用纯色 background */
    val backgroundBrush: Brush? = null,
    /** 卡片底色 */
    val card: Color,
    /** 卡片边线色 */
    val cardBorder: Color,
    /** 卡片标题文字 */
    val title: Color,
    /** 卡片正文文字 */
    val body: Color,
    /** 强调色：加号、打卡标记、进度 */
    val accent: Color,
    /** 分割线 */
    val divider: Color,
    /** 底部导航底色 */
    val navContainer: Color,
    /** 底部导航选中项底色 */
    val navSelected: Color,
    /** 底部导航选中项前景 */
    val navSelectedContent: Color,
    /** 底部导航选中项的标签色（在胶囊外，需要与底栏背景对比） */
    val navLabelSelected: Color,
    /** 底部导航未选中前景 */
    val navContent: Color,
    /** 卡片圆角 */
    val corner: Dp,
    /** 卡片阴影（克制，不厚重） */
    val elevation: Dp
)

// ===== 抽屉收纳 DRAWER =====

/** 浅色：米白木纹 + 奶油卡片 + 木色边线 */
private val DrawerLight = StyleTokens(
    background = Color(0xFFF7F1E8),
    card = Color(0xFFFFF7ED),
    cardBorder = Color(0xFF8B6B4D),
    title = Color(0xFF5A4030),
    body = Color(0xFF6B5342),
    accent = Color(0xFFA65B32),
    divider = Color(0xFFDCC9AE),
    navContainer = Color(0xFFEFE2CE),
    navSelected = Color(0xFF5A4030),
    navSelectedContent = Color(0xFFF7E7CC),
    navLabelSelected = Color(0xFF5A4030),
    navContent = Color(0xFF6B5342),
    corner = 8.dp,
    elevation = 2.dp
)

/** 暗黑：深棕木纹 + 暖褐卡片 */
private val DrawerDark = StyleTokens(
    background = Color(0xFF2B211A),
    card = Color(0xFF3A2F24),
    cardBorder = Color(0xFF7C5C3C),
    title = Color(0xFFE9DDC8),
    body = Color(0xFFC6B49B),
    accent = Color(0xFFC98A5E),
    divider = Color(0xFF4A3B2D),
    navContainer = Color(0xFF241C16),
    navSelected = Color(0xFF8B6B4D),
    navSelectedContent = Color(0xFFF7E7CC),
    navLabelSelected = Color(0xFFE9DDC8),
    navContent = Color(0xFFC6B49B),
    corner = 8.dp,
    elevation = 0.dp
)

// ===== 玻璃拟态 GLASS =====

/** 浅色：冷蓝渐变 + 半透磨砂卡片 */
private val GlassLight = StyleTokens(
    background = Color(0xFFE8F0F8),
    backgroundBrush = Brush.verticalGradient(
        listOf(Color(0xFFE8F0F8), Color(0xFFDCE6F2))
    ),
    card = Color(0xFFF9FBFD),
    cardBorder = Color(0xFFD6E3F0),
    title = Color(0xFF2C3844),
    body = Color(0xFF546270),
    accent = Color(0xFF7FB8E6),
    divider = Color.White.copy(alpha = 0.45f),
    navContainer = Color(0xFFF7FAFD),
    navSelected = Color(0xFF7FB8E6).copy(alpha = 0.28f),
    navSelectedContent = Color(0xFF2C3844),
    navLabelSelected = Color(0xFF2C3844),
    navContent = Color(0xFF546270),
    corner = 16.dp,
    elevation = 0.dp
)

/** 暗黑：深空渐变 + 半透黑玻璃 + 浅蓝微光边 */
private val GlassDark = StyleTokens(
    background = Color(0xFF121822),
    backgroundBrush = Brush.verticalGradient(
        listOf(Color(0xFF121822), Color(0xFF1A2230))
    ),
    card = Color(0xFF171E28),
    cardBorder = Color(0xFF7FB8E6).copy(alpha = 0.35f),
    title = Color(0xFFDCE4EC),
    body = Color(0xFFA9B6C6),
    accent = Color(0xFF7FB8E6),
    divider = Color.White.copy(alpha = 0.18f),
    navContainer = Color(0xFF1A2230),
    navSelected = Color(0xFF7FB8E6).copy(alpha = 0.22f),
    navSelectedContent = Color(0xFFDCE4EC),
    navLabelSelected = Color(0xFFDCE4EC),
    navContent = Color(0xFFA9B6C6),
    corner = 16.dp,
    elevation = 0.dp
)

// ===== 图书书页 BOOK =====

/** 浅色：米色纸页 + 装订孔 + 钢笔蓝强调 */
private val BookLight = StyleTokens(
    background = Color(0xFFF8F3E9),
    card = Color(0xFFFFF8EF),
    cardBorder = Color(0xFFE2D5BE),
    title = Color(0xFF222222),
    body = Color(0xFF746658),
    accent = Color(0xFF365F80),
    divider = Color(0xFFC9B99E),
    navContainer = Color(0xFFF2EAD9),
    navSelected = Color(0xFFCFE0EA),
    navSelectedContent = Color(0xFF365F80),
    navLabelSelected = Color(0xFF365F80),
    navContent = Color(0xFF746658),
    corner = 10.dp,
    elevation = 2.dp
)

/** 暗黑：羊皮深色 + 暖白文字 */
private val BookDark = StyleTokens(
    background = Color(0xFF2C2822),
    card = Color(0xFF38332D),
    cardBorder = Color(0xFF4C443A),
    title = Color(0xFFE7DDC7),
    body = Color(0xFFB7AB95),
    accent = Color(0xFF8FB6D6),
    divider = Color(0xFF4C443A),
    navContainer = Color(0xFF26221D),
    navSelected = Color(0xFF3C4A55),
    navSelectedContent = Color(0xFF8FB6D6),
    navLabelSelected = Color(0xFF8FB6D6),
    navContent = Color(0xFFB7AB95),
    corner = 10.dp,
    elevation = 0.dp
)

/** 取当前画风 + 明暗对应的令牌；扁平主题直接跟随 Material 配色 */
@Composable
fun styleTokens(): StyleTokens {
    val dark = LocalDarkStyle.current
    return when (LocalThemeStyle.current) {
        ThemeStyle.DRAWER -> if (dark) DrawerDark else DrawerLight
        ThemeStyle.GLASS -> if (dark) GlassDark else GlassLight
        ThemeStyle.BOOK -> if (dark) BookDark else BookLight
        ThemeStyle.FLAT -> {
            val cs = MaterialTheme.colorScheme
            StyleTokens(
                background = cs.background,
                card = cs.surface,
                cardBorder = cs.outline.copy(alpha = 0.45f),
                title = cs.onSurface,
                body = cs.onSurfaceVariant,
                accent = cs.primary,
                divider = cs.outline.copy(alpha = 0.35f),
                navContainer = cs.surface,
                navSelected = cs.primary.copy(alpha = 0.12f),
                navSelectedContent = cs.primary,
                navLabelSelected = cs.primary,
                navContent = cs.onSurfaceVariant,
                corner = 14.dp,
                elevation = 2.dp
            )
        }
    }
}
