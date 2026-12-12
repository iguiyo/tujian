package com.iguiyo.tujian.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.iguiyo.tujian.ui.theme.ThemedCard
import com.iguiyo.tujian.ui.theme.styleTokens

/** 当前主题是否偏暗：按 surface 亮度判断，兼容「跟随系统」与全部内置主题 */
@Composable
fun isDarkScheme(): Boolean = MaterialTheme.colorScheme.surface.luminance() < 0.5f

/** 硬编码强调色在暗色主题下自动提亮，避免深色文字压在深色背景上看不清 */
@Composable
fun themedAccent(color: Color): Color =
    if (isDarkScheme()) lerp(color, Color.White, 0.45f) else color

/** 硬编码浅底色在暗色主题下改为半透明叠色，避免暗色界面里出现刺眼的整片浅色块 */
@Composable
fun themedTint(color: Color): Color =
    if (isDarkScheme()) color.copy(alpha = 0.30f) else color

/** 卡片描边色：用 outline 半透明近似原型 line 色，兼顾暗色主题 */
@Composable
fun appCardBorder() = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))

/** 统一卡片：外观由当前画风决定（木框 / 玻璃 / 纸质 / 扁平） */
@Composable
fun AppCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(16.dp),
    onClick: (() -> Unit)? = null,
    tint: Color? = null,
    contentPadding: PaddingValues = PaddingValues(14.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    // 统一走主题卡片组件：三套主题复用同一调用方式
    ThemedCard(
        modifier = modifier,
        tint = tint,
        onClick = onClick,
        contentPadding = contentPadding,
        radius = 16.dp,
        content = content
    )
}

/** 分组容器：外观同样跟随画风，对应原型 .section-card */
@Composable
fun AppSection(
    title: String? = null,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val tokens = styleTokens()
    ThemedCard(
        modifier = modifier,
        contentPadding = PaddingValues(14.dp),
        radius = 16.dp,
        section = true
    ) {
        if (title != null) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = tokens.title)
            Spacer(Modifier.height(10.dp))
        }
        content()
    }
}

/** 单个统计方块：大号特粗数值 + 小号灰标签，对应原型 .stat-item */
@Composable
fun StatBlock(value: String, label: String, modifier: Modifier = Modifier) {
    val tokens = styleTokens()
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = tokens.title)
        Spacer(Modifier.height(2.dp))
        Text(
            label,
            fontSize = 10.5.sp,
            color = tokens.body
        )
    }
}

/** 三/多联统计行 */
@Composable
fun AppStatRow(items: List<Pair<String, String>>, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        items.forEach { (label, value) -> StatBlock(value = value, label = label) }
    }
}

/** 药丸选择器：选中填充主色，对应原型 .range button */
@Composable
fun PillChip(text: String, selected: Boolean, onClick: () -> Unit) {
    val bg = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface
    val fg = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
    val borderColor =
        if (selected) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = bg,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Text(
            text,
            color = fg,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp)
        )
    }
}
