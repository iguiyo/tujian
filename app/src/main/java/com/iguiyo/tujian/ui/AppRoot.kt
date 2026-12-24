package com.iguiyo.tujian.ui

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.iguiyo.tujian.AppGraph
import com.iguiyo.tujian.data.db.entity.AppSettings
import com.iguiyo.tujian.ui.ai.AiHomeScreen
import com.iguiyo.tujian.ui.ai.ChatScreen
import com.iguiyo.tujian.ui.ai.ModelDownloadScreen
import com.iguiyo.tujian.ui.ai.ModelManageScreen
import com.iguiyo.tujian.ui.gallery.CategoryDetailScreen
import com.iguiyo.tujian.ui.gallery.FieldConfigScreen
import com.iguiyo.tujian.ui.gallery.GalleryScreen
import com.iguiyo.tujian.ui.gallery.RecordEditScreen
import com.iguiyo.tujian.ui.plan.*
import com.iguiyo.tujian.ui.self.*
import com.iguiyo.tujian.ui.profile.AboutScreen
import com.iguiyo.tujian.ui.profile.AiSettingsScreen
import com.iguiyo.tujian.ui.profile.BackupScreen
import com.iguiyo.tujian.ui.profile.ExportFilesScreen
import com.iguiyo.tujian.ui.profile.MediaSettingsScreen
import com.iguiyo.tujian.ui.profile.SettingsScreen
import com.iguiyo.tujian.ui.profile.StorageCleanScreen
import com.iguiyo.tujian.ui.profile.ThemeScreen
import com.iguiyo.tujian.ui.theme.LocalHazeState
import com.iguiyo.tujian.ui.theme.TujianTheme
import com.iguiyo.tujian.ui.theme.ThemeStyle
import com.iguiyo.tujian.ui.theme.bottomBarColor
import com.iguiyo.tujian.ui.theme.currentThemeStyle
import com.iguiyo.tujian.ui.theme.glassBackgroundSource
import com.iguiyo.tujian.ui.theme.rememberAppHazeState
import com.iguiyo.tujian.ui.theme.styleTokens
import com.iguiyo.tujian.ui.theme.tabIndicatorColor
import com.iguiyo.tujian.ui.theme.themeBackground

private data class TabItem(val route: String, val label: String, val icon: ImageVector)

/**
 * 导航冷却：Tab 切换瞬间完成，但仍有极短的一帧同步窗口，期间的点击可能落到旧界面上。
 * 切换后 100ms 内忽略内容点击，同时 400ms 内的重复 Tab 点击只生效一次。
 */
object NavGuard {
    @Volatile private var lastTabSwitchAt = 0L
    @Volatile private var lastTabClickAt = 0L

    fun shouldHandleTabClick(): Boolean {
        val now = android.os.SystemClock.elapsedRealtime()
        if (now - lastTabClickAt < 400L) return false
        lastTabClickAt = now
        lastTabSwitchAt = now
        return true
    }

    fun allowContentClick(): Boolean =
        android.os.SystemClock.elapsedRealtime() - lastTabSwitchAt > 100L
}

/** 统一切换到底部 Tab 路由，保证与底栏点击一致，避免返回栈错乱 */
fun NavHostController.navigateToTab(route: String) {
    if (!NavGuard.shouldHandleTabClick()) return
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

private val tabs = listOf(
    TabItem(Routes.GALLERY, "图鉴", Icons.Filled.Home),
    TabItem(Routes.SELF, "self", Icons.Filled.Person),
    TabItem(Routes.AI, "AI", Icons.Filled.Star),
    TabItem(Routes.SETTINGS, "设置", Icons.Filled.Settings)
)

@Composable
fun AppRoot() {
    val settings by AppGraph.settingsRepository.settings
        .collectAsStateWithLifecycle(initialValue = AppSettings())

    TujianTheme(
        themeId = settings.themeId,
        dynamicColor = settings.dynamicColor,
        performanceMode = settings.performanceMode
    ) {
        // 玻璃主题：根背景捕获进 HazeState，供 ThemedCard 的玻璃卡片模糊
        val hazeState = rememberAppHazeState()
        CompositionLocalProvider(LocalHazeState provides hazeState) {
            val navController = rememberNavController()
            val backStackEntry by navController.currentBackStackEntryAsState()
            val currentRoute = backStackEntry?.destination?.route
            val tabRoutes = remember { tabs.map { it.route }.toSet() }

            Scaffold(
                modifier = Modifier.themeBackground().glassBackgroundSource(),
            containerColor = Color.Transparent,
            bottomBar = {
                if (currentRoute in tabRoutes) {
                    if (currentThemeStyle() == ThemeStyle.FLAT) {
                        NavigationBar {
                            tabs.forEach { tab ->
                                NavigationBarItem(
                                    selected = currentRoute == tab.route,
                                    onClick = { navController.navigateToTab(tab.route) },
                                    icon = { Icon(tab.icon, contentDescription = tab.label) },
                                    label = { Text(tab.label) }
                                )
                            }
                        }
                    } else {
                        StyledTabBar(
                            currentRoute = currentRoute,
                            tabs = tabs,
                            onSelect = { navController.navigateToTab(it) }
                        )
                    }
                }
            }
        ) { padding ->
            NavHost(
                navController = navController,
                startDestination = Routes.GALLERY,
                modifier = Modifier.padding(padding),
                // 底部 Tab 切换不要淡入淡出：默认转场约 300ms，两页同帧渲染会留下残影
                enterTransition = { EnterTransition.None },
                exitTransition = { ExitTransition.None },
                popEnterTransition = { EnterTransition.None },
                popExitTransition = { ExitTransition.None }
            ) {
                composable(Routes.GALLERY) { GalleryScreen(navController) }
                composable(Routes.SELF) { SelfHomeScreen(navController) }
                composable(Routes.AI) { AiHomeScreen(navController) }
                composable(Routes.SETTINGS) { SettingsScreen(navController) }

                // self 二级模块（「今日计划」已是 self 首页，不再有独立计划页）
                composable(Routes.SELF_FITNESS) { FitnessScreen(navController) }
                composable(Routes.SELF_DIET) { DietScreen(navController) }
                composable(Routes.SELF_DEV) { DevScreen(navController) }
                composable(Routes.SELF_MEDIA) { MediaScreen(navController) }
                composable(Routes.SELF_GAME) { GameScreen(navController) }
                composable(Routes.SELF_CONSULT) { ConsultScreen(navController) }
                composable(
                    route = Routes.SELF_MODULE,
                    arguments = listOf(navArgument("moduleKey") { type = NavType.StringType })
                ) { entry ->
                    val moduleKey = entry.arguments?.getString("moduleKey") ?: "plan"
                    SelfModuleScreen(navController, moduleKey)
                }

                composable(Routes.GALLERY_DETAIL) { entry ->
                    val categoryId = entry.arguments?.getString("categoryId")?.toLongOrNull() ?: 0L
                    CategoryDetailScreen(
                        navController = navController,
                        categoryId = categoryId,
                        onBack = { navController.popBackStack() }
                    )
                }
                composable(Routes.GALLERY_FIELDS) { entry ->
                    val categoryId = entry.arguments?.getString("categoryId")?.toLongOrNull() ?: 0L
                    FieldConfigScreen(
                        navController = navController,
                        categoryId = categoryId,
                        onBack = { navController.popBackStack() }
                    )
                }
                composable(
                    route = Routes.RECORD_EDIT,
                    arguments = listOf(
                        navArgument("categoryId") { type = NavType.LongType },
                        navArgument("recordId") { type = NavType.LongType }
                    )
                ) { entry ->
                    val categoryId = entry.arguments?.getLong("categoryId") ?: 0L
                    val recordId = entry.arguments?.getLong("recordId") ?: 0L
                    RecordEditScreen(
                        navController = navController,
                        categoryId = categoryId,
                        recordId = recordId,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(Routes.PLAN_DETAIL) { entry ->
                    val planId = entry.arguments?.getString("planId")?.toLongOrNull() ?: 0L
                    PlanDetailScreen(
                        navController = navController,
                        planId = planId,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(Routes.AI_CHAT) { entry ->
                    val sessionId = entry.arguments?.getString("sessionId")?.toLongOrNull() ?: 0L
                    ChatScreen(
                        navController = navController,
                        sessionId = sessionId,
                        onBack = { navController.popBackStack() }
                    )
                }
                composable(Routes.MODEL_MANAGE) {
                    ModelManageScreen(
                        navController = navController,
                        onBack = { navController.popBackStack() }
                    )
                }
                composable(Routes.MODEL_DOWNLOAD) {
                    ModelDownloadScreen(onBack = { navController.popBackStack() })
                }

                composable(Routes.THEME) {
                    ThemeScreen(onBack = { navController.popBackStack() })
                }
                composable(Routes.AI_SETTINGS) {
                    AiSettingsScreen(onBack = { navController.popBackStack() })
                }
                composable(Routes.MEDIA_SETTINGS) {
                    MediaSettingsScreen(onBack = { navController.popBackStack() })
                }
                composable(Routes.STORAGE_CLEAN) {
                    StorageCleanScreen(onBack = { navController.popBackStack() })
                }
                composable(Routes.EXPORT_FILES) {
                    ExportFilesScreen(onBack = { navController.popBackStack() })
                }
                composable(Routes.BACKUP) {
                    BackupScreen(onBack = { navController.popBackStack() })
                }
                composable(Routes.ABOUT) {
                    AboutScreen(onBack = { navController.popBackStack() })
                }
            }
        }
        }
    }
}

/** 三套主题的底栏：木纹卡扣 / 磨砂玻璃胶囊 / 书签标签；位置与四个 tab 顺序不变 */
@Composable
private fun StyledTabBar(
    currentRoute: String?,
    tabs: List<TabItem>,
    onSelect: (String) -> Unit
) {
    val style = currentThemeStyle()
    val tokens = styleTokens()
    val shape = when (style) {
        ThemeStyle.GLASS -> RoundedCornerShape(26.dp)
        ThemeStyle.BOOK -> RoundedCornerShape(0.dp)
        else -> RoundedCornerShape(0.dp)
    }
    val border = when (style) {
        ThemeStyle.DRAWER -> BorderStroke(1.dp, tokens.cardBorder.copy(alpha = 0.45f))
        ThemeStyle.GLASS -> null
        ThemeStyle.BOOK -> BorderStroke(1.dp, tokens.cardBorder)
        ThemeStyle.FLAT -> null
    }
    // 玻璃底栏做成悬浮胶囊：左右留白 + 四角圆角（只改外观，不改占位高度）
    val barModifier = if (style == ThemeStyle.GLASS) {
        Modifier.padding(horizontal = 10.dp, vertical = 6.dp).fillMaxWidth()
    } else {
        Modifier.fillMaxWidth()
    }
    Surface(
        modifier = barModifier,
        shape = shape,
        color = tokens.navContainer,
        border = border,
        shadowElevation = if (style == ThemeStyle.GLASS) 0.dp else 2.dp
    ) {
        Column(Modifier.navigationBarsPadding()) {
            // 抽屉底栏顶部一道细凹槽，呼应木质收纳的接缝
            if (style == ThemeStyle.DRAWER) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .background(tokens.cardBorder.copy(alpha = 0.35f))
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                tabs.forEach { tab ->
                    val selected = currentRoute == tab.route
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onSelect(tab.route) },
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .width(58.dp)
                                .height(32.dp)
                                .then(
                                    if (selected && style == ThemeStyle.GLASS) {
                                        // 玻璃选中：淡蓝微光晕，不用模糊，零开销
                                        Modifier.drawBehind {
                                            drawCircle(
                                                brush = Brush.radialGradient(
                                                    listOf(
                                                        tokens.accent.copy(alpha = 0.45f),
                                                        Color.Transparent
                                                    ),
                                                    center = center,
                                                    radius = size.width * 0.75f
                                                )
                                            )
                                        }
                                    } else {
                                        Modifier
                                    }
                                )
                                .clip(
                                    when (style) {
                                        ThemeStyle.DRAWER -> RoundedCornerShape(6.dp)
                                        ThemeStyle.BOOK -> RoundedCornerShape(4.dp)
                                        else -> RoundedCornerShape(50)
                                    }
                                )
                                .background(if (selected) tokens.navSelected else Color.Transparent),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                tab.icon,
                                contentDescription = tab.label,
                                tint = if (selected) tokens.navSelectedContent else tokens.navContent
                            )
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            tab.label,
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            // 标签在胶囊外，用高对比的选中标签色，避免和底栏同色看不见
                            color = if (selected) tokens.navLabelSelected else tokens.navContent
                        )
                    }
                }
            }
            // 图书底栏保留一条细书签边，强调「书页」而不是新增控件
            if (style == ThemeStyle.BOOK) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(tokens.divider.copy(alpha = 0.55f))
                )
            }
        }
    }
}
