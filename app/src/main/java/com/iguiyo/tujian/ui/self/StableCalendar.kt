package com.iguiyo.tujian.ui.self

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.iguiyo.tujian.ui.theme.ThemedCard
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * 稳定日历 — 不再重建 Calendar 实例导致点击跳动
 */
@Composable
internal fun StableCalendar(
    year: Int,
    month: Int,           // 1-12
    selectedDay: Int,
    onSelectDay: (Int) -> Unit,
    dayBadges: Map<Int, String> = emptyMap(),       // 日 -> 角标文字
    dayBackgrounds: Map<Int, Color> = emptyMap()     // 日 -> 背景色
) {
    val sdf = SimpleDateFormat("yyyy年 M月", Locale.CHINA)

    // 只用一个 Calendar 算布局（稳定）
    val cal = Calendar.getInstance().apply {
        set(Calendar.YEAR, year)
        set(Calendar.MONTH, month - 1)
        set(Calendar.DAY_OF_MONTH, 1)
        set(Calendar.HOUR_OF_DAY, 0)
        clear(Calendar.MINUTE); clear(Calendar.SECOND); clear(Calendar.MILLISECOND)
    }
    val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    val firstDow = (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7  // 周一=0

    ThemedCard(contentPadding = PaddingValues(0.dp)) {
        Column(Modifier.padding(12.dp)) {
            Text(sdf.format(cal.time), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                listOf("一","二","三","四","五","六","日").forEach {
                    Text(it, Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(6.dp))
            val cells = (0 until firstDow).map { null } + (1..daysInMonth).toList()
            cells.chunked(7).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    (0 until 7).forEach { idx ->
                        val day = row.getOrNull(idx)
                        Box(Modifier.weight(1f).height(38.dp)) {
                            if (day != null) {
                                val isSel = day == selectedDay
                                val bgColor = when {
                                    isSel -> MaterialTheme.colorScheme.primary
                                    dayBackgrounds[day] != null -> dayBackgrounds[day]!!
                                    else -> Color.Transparent
                                }
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(1.dp)
                                        .clickable { onSelectDay(day) }
                                        .background(bgColor, RoundedCornerShape(6.dp)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            "$day",
                                            color = if (isSel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                        dayBadges[day]?.let {
                                            Text(it, fontSize = MaterialTheme.typography.labelSmall.fontSize,
                                                color = if (isSel) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f) else MaterialTheme.colorScheme.primary)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
