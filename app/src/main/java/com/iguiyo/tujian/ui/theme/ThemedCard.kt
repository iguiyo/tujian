package com.iguiyo.tujian.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 全 App 统一卡片。三套主题复用同一调用方式，差异只在材质装饰：
 * - DRAWER：奶油底色 + 木色细边 + 顶部一条细横线（抽屉拉手）+ 顶部内阴影（下沉、不悬浮）
 * - GLASS：半透磨砂底 + 背景模糊（无描边、阴影与顶部高光）
 * - BOOK：纸页底色 + 钢笔细边 + 左侧装订孔与装订线
 * - FLAT：原样（未启用新主题的旧配色）
 *
 * 所有装饰都是贴在卡片边缘的独立小元素，不参与内容布局，不覆盖文字与图标。
 *
 * @param tint 语义色（如 self 各模块颜色），只做极淡染色，保证深色文字始终可读
 * @param radius 仅 FLAT 使用；三套新主题的圆角由样式令牌固定，保证与截图一致
 * @param section 分组容器；分组不画拉手/装订孔这类小装饰
 */
@Composable
fun ThemedCard(
    modifier: Modifier = Modifier,
    tint: Color? = null,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(14.dp),
    radius: Dp = 10.dp,
    section: Boolean = false,
    fillContentHeight: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val style = LocalThemeStyle.current
    val tokens = styleTokens()
    val click = if (onClick != null) Modifier.clickable { onClick() } else Modifier
    val sizeModifier = if (fillContentHeight) Modifier.fillMaxSize() else Modifier.fillMaxWidth()

    if (style == ThemeStyle.FLAT) {
        val shape = RoundedCornerShape(radius + 6.dp)
        val cs = MaterialTheme.colorScheme
        val dark = cs.surface.luminance() < 0.5f
        // 语义色只做淡染：整块铺满会让深色文字压在深色卡片上，直接看不见
        val colors = if (tint == null) cs.surface
        else lerp(cs.surface, tint, if (dark) 0.28f else 0.12f)
        val border = BorderStroke(1.dp, cs.outline.copy(alpha = 0.45f))
        val surfaceModifier = modifier.then(sizeModifier)
        if (onClick != null) {
            Surface(
                onClick = onClick,
                modifier = surfaceModifier,
                shape = shape,
                color = colors,
                border = border,
                shadowElevation = 2.dp
            ) {
                Column(Modifier.padding(contentPadding), content = content)
            }
        } else {
            Surface(
                modifier = surfaceModifier,
                shape = shape,
                color = colors,
                border = border,
                shadowElevation = 2.dp
            ) {
                Column(Modifier.padding(contentPadding), content = content)
            }
        }
        return
    }

    val shape = RoundedCornerShape(tokens.corner)
    // 卡片底色只在语义色上极淡地偏一点，避免所有模块颜色完全一样
    val base = when {
        tint == null -> tokens.card
        LocalDarkStyle.current -> lerp(tokens.card, tint, 0.18f)
        else -> lerp(tokens.card, tint, 0.12f)
    }
    // 玻璃：卡片底色必须半透，背后的 Haze 模糊才能透出来形成磨砂质感（alpha 0.6~0.68）
    val glassBase = if (style == ThemeStyle.GLASS) {
        base.copy(alpha = if (LocalDarkStyle.current) 0.60f else 0.68f)
    } else base
    val fillColor = if (style == ThemeStyle.GLASS) glassBase else base
    val fill: Brush = Brush.linearGradient(listOf(fillColor, fillColor))
    val borderAlpha = if (style == ThemeStyle.DRAWER) 0.55f else 1f

    Box(
        modifier
            .then(click)
            // 玻璃卡片不加阴影（半透底上阴影会形成暗边，看起来像边框）；其余主题保留低矮阴影
            .shadow(if (style == ThemeStyle.GLASS) 0.dp else tokens.elevation, shape)
            .clip(shape)
            .glassCardEffect()
            .background(fill)
            .then(
                // 玻璃主题去掉描边，只保留半透磨砂；抽屉/书页保留细边
                if (style == ThemeStyle.GLASS) Modifier
                else Modifier.border(1.dp, tokens.cardBorder.copy(alpha = borderAlpha), shape)
            )
    ) {
        // 只有非分组卡片才加装饰，且全部贴边、尺寸固定，不进入内容区
        if (style == ThemeStyle.DRAWER) {
            // 顶部内阴影：让卡片看起来是「嵌进抽屉」，而不是漂浮在上面
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(12.dp)
                    .background(
                        Brush.verticalGradient(
                            listOf(tokens.cardBorder.copy(alpha = 0.10f), Color.Transparent)
                        )
                    )
            )
        }
        if (!section) {
            when (style) {
                ThemeStyle.DRAWER -> Box(
                    Modifier
                        .align(Alignment.TopCenter)
                        .offset(y = 5.dp)
                        .width(40.dp)
                        .height(1.6.dp)
                        .background(tokens.cardBorder.copy(alpha = 0.35f))
                )

                ThemeStyle.GLASS -> Unit // 玻璃不再加顶部高光装饰

                // ★ 用 matchParentSize 包一层：装饰只贴合卡片最终尺寸，不参与测量。
                //   之前直接给 fillMaxHeight，会把卡片（以及外层 Row/Column）撑到可用高度最大，
                //   在「图书书页」主题下统计卡片会拉成长条、把 TabRow/内容挤出屏幕。
                ThemeStyle.BOOK -> Box(Modifier.matchParentSize()) {
                    BookBinding(tokens, Modifier.align(Alignment.CenterStart))
                }

                ThemeStyle.FLAT -> Unit
            }
        }
        CompositionLocalProvider(LocalContentColor provides tokens.title) {
            Column(sizeModifier.padding(contentPadding), content = content)
        }
    }
}

/** 图书卡片的装订装饰：左侧一条细装订线 + 三个小装订孔，紧贴边缘 */
@Composable
private fun BookBinding(tokens: StyleTokens, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxHeight()
            .padding(start = 4.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .width(1.dp)
                .fillMaxHeight()
                .background(tokens.cardBorder.copy(alpha = 0.5f))
        )
        Spacer(Modifier.width(4.dp))
        Column(
            Modifier.fillMaxHeight(),
            verticalArrangement = Arrangement.SpaceEvenly
        ) {
            repeat(3) {
                Box(
                    Modifier
                        .size(3.dp)
                        .border(1.dp, tokens.cardBorder.copy(alpha = 0.55f), CircleShape)
                )
            }
        }
    }
}

/** 供外部在自定义绘制里复用：卡片底色（保持与 [ThemedCard] 一致） */
@Composable
fun themeCardColor(tint: Color? = null): Color {
    val tokens = styleTokens()
    if (LocalThemeStyle.current == ThemeStyle.FLAT) return MaterialTheme.colorScheme.surface
    return when {
        tint == null -> tokens.card
        LocalDarkStyle.current -> lerp(tokens.card, tint, 0.18f)
        else -> lerp(tokens.card, tint, 0.12f)
    }
}
