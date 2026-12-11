package com.iguiyo.tujian.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.iguiyo.tujian.ui.theme.TujianTheme

private data class TabItem(val route: String, val label: String, val icon: ImageVector)

/** 统一切换到底部 Tab 路由，保证与底栏点击一致，避免返回栈错乱 */
fun NavHostController.navigateToTab(route: String) {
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

    TujianTheme(themeId = settings.themeId, dynamicColor = settings.dynamicColor) {
        val navController = rememberNavController()
        val backStackEntry by navController.currentBackStackEntryAsState()
        val currentRoute = backStackEntry?.destination?.route

        Scaffold(
            bottomBar = {
                if (currentRoute in tabs.map { it.route }) {
                    NavigationBar {
                        tabs.forEach { tab ->
                            NavigationBarItem(
                                selected = currentRoute == tab.route,
                                onClick = {
                                    navController.navigate(tab.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label) }
                            )
                        }
                    }
                }
            }
        ) { padding ->
            NavHost(
                navController = navController,
                startDestination = Routes.GALLERY,
                modifier = Modifier.padding(padding)
            ) {
                composable(Routes.GALLERY) { GalleryScreen(navController) }
                composable(Routes.SELF) { SelfHomeScreen(navController) }
                composable(Routes.AI) { AiHomeScreen(navController) }
                composable(Routes.SETTINGS) { SettingsScreen(navController) }

                // self 二级模块
                composable(Routes.SELF_PLAN) {
                    PlanScreen(navController, onBack = { navController.popBackStack() })
                }
                composable(Routes.SELF_FITNESS) { FitnessScreen(navController) }
                composable(Routes.SELF_DIET) { DietScreen(navController) }
                composable(Routes.SELF_DEV) { DevScreen(navController) }
                composable(Routes.SELF_MEDIA) { MediaScreen(navController) }
                composable(Routes.SELF_GAME) { GameScreen(navController) }
                composable(Routes.SELF_CONSULT) { ConsultScreen(navController) }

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
