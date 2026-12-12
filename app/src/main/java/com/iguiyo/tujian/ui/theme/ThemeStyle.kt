package com.iguiyo.tujian.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TopAppBarColors
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 画风：与配色正交的「材质」维度。
 * - DRAWER 抽屉收纳：木纹底 + 奶油卡片 + 顶部拉手细线
 * - GLASS 玻璃拟态：冷蓝底 + 无描边、无阴影的半透磨砂卡片
 * - BOOK 图书书页：纸页底 + 装订孔卡片 + 钢笔蓝强调
 * 其余主题保持 FLAT（原样）。
 */
enum class ThemeStyle { FLAT, DRAWER, GLASS, BOOK }

val LocalThemeStyle = staticCompositionLocalOf { ThemeStyle.FLAT }

/** 当前画风是否为暗黑，供样式令牌取色（由 TujianTheme 提供） */
val LocalDarkStyle = staticCompositionLocalOf { false }

/** 主题 id → 画风；暗黑变体用 `_dark` 后缀区分，共用同一套材质 */
fun styleOf(themeId: String): ThemeStyle = when (themeId.removeSuffix("_dark")) {
    ThemeIds.MINIMAL -> ThemeStyle.DRAWER
    ThemeIds.GLASS -> ThemeStyle.GLASS
    ThemeIds.BOOK -> ThemeStyle.BOOK
    else -> ThemeStyle.FLAT
}

@Composable
fun currentThemeStyle(): ThemeStyle = LocalThemeStyle.current

/** 卡片在某种画风下的完整外观 */
@Immutable
data class CardVisual(
    val container: Color,
    val border: BorderStroke?,
    val shape: Shape,
    val elevation: Dp
)

/**
 * 取当前画风的卡片外观，供不经过 [ThemedCard] 的零散 Surface 使用。
 * @param tint 语义色（如 self 各模块的主题色），只做极淡染色，保证深色文字可读
 */
@Composable
fun cardVisual(tint: Color? = null): CardVisual {
    val t = styleTokens()
    val style = LocalThemeStyle.current
    if (style == ThemeStyle.FLAT) {
        val cs = MaterialTheme.colorScheme
        return CardVisual(
            container = if (tint == null) cs.surface
            else lerp(cs.surface, tint, if (cs.surface.isDarkColor()) 0.28f else 0.12f),
            border = BorderStroke(1.dp, cs.outline.copy(alpha = 0.45f)),
            shape = RoundedCornerShape(16.dp),
            elevation = 2.dp
        )
    }
    val glass = style == ThemeStyle.GLASS
    val base = if (tint == null) t.card else lerp(t.card, tint, 0.10f)
    val container = if (glass) {
        base.copy(alpha = if (LocalDarkStyle.current) 0.60f else 0.68f)
    } else base
    return CardVisual(
        container = container,
        border = if (glass) null else BorderStroke(1.dp, t.cardBorder.copy(alpha = 0.55f)),
        shape = RoundedCornerShape(t.corner),
        elevation = if (glass) 0.dp else t.elevation
    )
}

/** 分组容器（区块）在某种画风下的外观：与卡片同一套材质，阴影更克制 */
@Composable
fun sectionVisual(): CardVisual {
    val t = styleTokens()
    if (LocalThemeStyle.current == ThemeStyle.FLAT) {
        return CardVisual(
            container = MaterialTheme.colorScheme.surfaceVariant,
            border = null,
            shape = RoundedCornerShape(20.dp),
            elevation = 0.dp
        )
    }
    val glass = LocalThemeStyle.current == ThemeStyle.GLASS
    return CardVisual(
        container = if (glass) {
            t.card.copy(alpha = if (LocalDarkStyle.current) 0.60f else 0.68f)
        } else t.card,
        border = if (glass) null else BorderStroke(1.dp, t.cardBorder.copy(alpha = 0.6f)),
        shape = RoundedCornerShape(t.corner),
        elevation = 0.dp
    )
}

/** 页头：非扁平画风让 TopAppBar 透明，露出背景材质 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun styleTopBarColors(): TopAppBarColors = TopAppBarDefaults.topAppBarColors(
    containerColor = if (LocalThemeStyle.current == ThemeStyle.FLAT) {
        MaterialTheme.colorScheme.surface
    } else {
        Color.Transparent
    }
)

/** 底栏底色：跟随样式令牌 */
@Composable
fun bottomBarColor(): Color = styleTokens().navContainer

/** 底栏选中项的高亮底色 */
@Composable
fun tabIndicatorColor(): Color = styleTokens().navSelected

/**
 * 把当前画风的材质铺成背景。
 * 纹理全部低透明度，只做氛围，不压过文字。
 */
@Composable
fun Modifier.themeBackground(): Modifier {
    val style = LocalThemeStyle.current
    val tokens = styleTokens()
    val dark = LocalDarkStyle.current
    val flatBackground = MaterialTheme.colorScheme.background
    return drawBehind {
        if (style == ThemeStyle.FLAT) {
            drawRect(flatBackground)
            return@drawBehind
        }
        val brush = tokens.backgroundBrush
        if (brush != null) drawRect(brush) else drawRect(tokens.background)
        when (style) {
            ThemeStyle.DRAWER -> drawWoodGrain(tokens)
            ThemeStyle.GLASS -> drawGlassGlow(tokens, dark)
            ThemeStyle.BOOK -> drawBookLines(tokens)
            ThemeStyle.FLAT -> Unit
        }
    }
}

private fun Color.isDarkColor(): Boolean = luminance() < 0.5f

/** 木纹：极细横纹 + 轻微上下色差，透明度压到 2% 左右，不抢文字 */
private fun DrawScope.drawWoodGrain(tokens: StyleTokens) {
    val ink = tokens.cardBorder
    val w = size.width
    var y = 2f
    var i = 0
    while (y < size.height) {
        drawLine(
            color = ink.copy(alpha = if (i % 4 == 0) 0.028f else 0.014f),
            start = Offset(0f, y),
            end = Offset(w, y + ((i % 5) - 2) * 0.8f),
            strokeWidth = if (i % 4 == 0) 1.4f else 0.9f
        )
        y += 6f + (i % 4) * 1.5f
        i++
    }
}

/** 玻璃：冷蓝渐变 + 两团极柔和的光斑，给卡片一点可折射的景深（暗色下用强调色，避免发灰） */
private fun DrawScope.drawGlassGlow(tokens: StyleTokens, dark: Boolean) {
    fun blob(cx: Float, cy: Float, r: Float, color: Color, alpha: Float) {
        drawCircle(
            brush = Brush.radialGradient(
                listOf(color.copy(alpha = alpha), Color.Transparent),
                center = Offset(cx, cy),
                radius = r
            ),
            radius = r,
            center = Offset(cx, cy)
        )
    }
    if (dark) {
        blob(size.width * 0.16f, size.height * 0.10f, size.width * 0.60f, tokens.accent, 0.10f)
        blob(size.width * 0.86f, size.height * 0.78f, size.width * 0.62f, tokens.accent, 0.07f)
    } else {
        // accent 彩色光斑，让玻璃卡片能模糊出可辨识内容；alpha 克制不刺眼
        blob(size.width * 0.14f, size.height * 0.10f, size.width * 0.55f, tokens.accent, 0.30f)
        blob(size.width * 0.88f, size.height * 0.80f, size.width * 0.60f, tokens.accent, 0.22f)
    }
}

/** 图书：笔记本横线底纹（间距 24dp，透明度 5% 下），不压文字 */
private fun DrawScope.drawBookLines(tokens: StyleTokens) {
    val line = tokens.divider
    var y = 24.dp.toPx()
    while (y < size.height) {
        drawLine(
            color = line.copy(alpha = 0.22f),
            start = Offset(0f, y),
            end = Offset(size.width, y),
            strokeWidth = 1f
        )
        y += 24.dp.toPx()
    }
}
