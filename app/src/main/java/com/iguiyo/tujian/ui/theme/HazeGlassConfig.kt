package com.iguiyo.tujian.ui.theme

import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeDefaults
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource

/**
 * 全局 Haze 状态：根背景层（hazeSource）与玻璃卡片（hazeEffect）共享同一个 state，
 * 卡片才能模糊到背后的背景。由 AppRoot 在 Composition 顶层持有并通过此 Local 下发。
 */
val LocalHazeState = staticCompositionLocalOf<HazeState?> { null }

/** 性能模式是否开启（由 TujianTheme 下发）。开启后一切自定义装饰关闭，回退 FLAT。 */
val LocalPerformanceMode = staticCompositionLocalOf { false }

/** API 31+（Android 12）才支持 RenderEffect 真实模糊；更低版本由库自动降级为半透 scrim。 */
private val blurSupported: Boolean
    get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

/** 创建并记住全局 HazeState（Haze 1.2.x 无 rememberHazeState 顶层函数，用 remember + 构造）。 */
@Composable
fun rememberAppHazeState(): HazeState = remember { HazeState() }

/** 当前是否应启用真实玻璃模糊：玻璃画风 + API31+ + 未开性能模式。 */
@Composable
private fun glassBlurActive(): Boolean {
    if (LocalPerformanceMode.current) return false
    if (currentThemeStyle() != ThemeStyle.GLASS) return false
    return blurSupported
}

/**
 * 作用于根背景层：把背景（含 themeBackground 纹理/光斑）捕获进 HazeState，
 * 供玻璃卡片模糊。非玻璃 / 低版本 / 性能模式下返回原 Modifier，零开销。
 */
@Composable
fun Modifier.glassBackgroundSource(): Modifier {
    val state = LocalHazeState.current ?: return this
    if (!glassBlurActive()) return this
    return this.then(hazeSource(state))
}

/**
 * 作用于玻璃卡片：模糊其背后的背景内容，叠加半透 tint 形成磨砂质感。
 * 卡片底色由 ThemedCard 的半透背景绘制（alpha 0.6~0.68），文字图标在前景，
 * 不在模糊捕获区内。非启用条件下返回原 Modifier。
 */
@Composable
fun Modifier.glassCardEffect(): Modifier {
    val state = LocalHazeState.current ?: return this
    if (!glassBlurActive()) return this
    val tint = if (LocalDarkStyle.current) Color(0xFF101824) else Color.White
    return this.then(hazeEffect(state) {
        // blurEnabled 不强制设置，沿用库默认：自动排除有 RenderNode 缺陷的平台（如 API 31），
        // 在这些平台用 fallback scrim，其余平台真实模糊。
        backgroundColor = Color.Transparent // 卡片底色由 ThemedCard 的半透背景绘制
        tints = listOf(HazeDefaults.tint(tint.copy(alpha = 0.62f)))
        blurRadius = 14.dp
        noiseFactor = 0.12f
    })
}
