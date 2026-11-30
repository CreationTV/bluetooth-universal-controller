package com.buc.app.ui.navigation

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.buc.app.di.AppContainer
import com.buc.app.help.HelpCenterScreen
import com.buc.app.help.HelpCourseScreen
import com.buc.app.help.HelpNavigator
import com.buc.app.help.HelpSearchScreen
import com.buc.app.help.HelpViewModel
import com.buc.app.help.LocalHelpNavigator
import com.buc.app.help.PageGuideId
import com.buc.app.help.PageGuideScreen
import com.buc.app.ui.AppViewModelFactory
import com.buc.app.ui.commands.CommandManagerScreen
import com.buc.app.ui.commands.CommandManagerViewModel
import com.buc.app.ui.console.ConsoleScreen
import com.buc.app.ui.console.ConsoleViewModel
import com.buc.app.ui.devices.DevicesScreen
import com.buc.app.ui.devices.DevicesViewModel
import com.buc.app.ui.gamepad.GamepadScreen
import com.buc.app.ui.gamepad.GamepadViewModel
import com.buc.app.ui.layout.LayoutEditorScreen
import com.buc.app.ui.layout.LayoutEditorViewModel
import com.buc.app.ui.macros.MacrosScreen
import com.buc.app.ui.macros.MacrosViewModel
import com.buc.app.ui.mapping.MappingEditorScreen
import com.buc.app.ui.mapping.MappingEditorViewModel
import com.buc.app.ui.monitor.MonitorScreen
import com.buc.app.ui.monitor.MonitorViewModel
import com.buc.app.ui.settings.SettingsScreen
import com.buc.app.ui.settings.SettingsViewModel
import com.buc.app.ui.theme.BucCyan
import com.buc.app.ui.theme.BucSurface
import com.buc.app.ui.theme.BucTextMuted

/** Navigation routes. Kept as constants so tests can assert against them. */
object Routes {
    const val DEVICES = "devices"
    const val CONSOLE = "console"
    const val GAMEPAD = "gamepad"
    const val MONITOR = "monitor"
    const val SETTINGS = "settings"
    const val COMMANDS = "commands"
    const val LAYOUT_EDITOR = "layout-editor"
    const val MAPPING_EDITOR = "mapping-editor"
    const val MACROS = "macros"

    const val HELP_GUIDE = "help-guide/{pageId}"
    const val HELP_CENTER = "help-center"
    const val HELP_SEARCH = "help-search"
    const val HELP_COURSE = "help-course/{courseId}"

    fun helpGuide(page: PageGuideId): String = "help-guide/${page.id}"
    fun helpCourse(courseId: String): String = "help-course/$courseId"
}

private data class TabItem(val route: String, val label: String, val symbol: String)

private val tabs = listOf(
    TabItem(Routes.DEVICES, "设备", "◉"),
    TabItem(Routes.CONSOLE, "控制台", "▤"),
    TabItem(Routes.GAMEPAD, "手柄", "⛭"),
    TabItem(Routes.MACROS, "宏", "⌁"),
    TabItem(Routes.MONITOR, "监视", "▦"),
    TabItem(Routes.SETTINGS, "设置", "⚙"),
)

/** App shell: six destinations plus a bottom navigation bar and the help routes. */
@Composable
fun BucApp(container: AppContainer) {
    val factory = remember { AppViewModelFactory(container) }
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination

    val navigator = remember(navController) {
        object : HelpNavigator {
            override fun openGuide(page: PageGuideId) {
                navController.navigate(Routes.helpGuide(page)) { launchSingleTop = true }
            }

            override fun openCenter() {
                navController.navigate(Routes.HELP_CENTER) { launchSingleTop = true }
            }

            override fun openSearch() {
                navController.navigate(Routes.HELP_SEARCH) { launchSingleTop = true }
            }

            override fun openCourse(courseId: String) {
                navController.navigate(Routes.helpCourse(courseId)) { launchSingleTop = true }
            }
        }
    }

    CompositionLocalProvider(LocalHelpNavigator provides navigator) {
        Column(modifier = Modifier.fillMaxSize()) {
            NavHost(
                navController = navController,
                startDestination = Routes.DEVICES,
                modifier = Modifier.weight(1f),
            ) {
                composable(Routes.DEVICES) {
                    val viewModel: DevicesViewModel = viewModel(factory = factory)
                    DevicesScreen(
                        viewModel = viewModel,
                        onOpenConsole = { navController.navigate(Routes.CONSOLE) },
                    )
                }
                composable(Routes.CONSOLE) {
                    val viewModel: ConsoleViewModel = viewModel(factory = factory)
                    ConsoleScreen(
                        viewModel = viewModel,
                        onManageCommands = { navController.navigate(Routes.COMMANDS) },
                    )
                }
                composable(Routes.GAMEPAD) {
                    val viewModel: GamepadViewModel = viewModel(factory = factory)
                    GamepadScreen(
                        viewModel = viewModel,
                        onEditLayout = { navController.navigate(Routes.LAYOUT_EDITOR) },
                        onEditMapping = { navController.navigate(Routes.MAPPING_EDITOR) },
                    )
                }
                composable(Routes.MACROS) {
                    val viewModel: MacrosViewModel = viewModel(factory = factory)
                    MacrosScreen(viewModel = viewModel)
                }
                composable(Routes.MONITOR) {
                    val viewModel: MonitorViewModel = viewModel(factory = factory)
                    MonitorScreen(viewModel)
                }
                composable(Routes.SETTINGS) {
                    val viewModel: SettingsViewModel = viewModel(factory = factory)
                    SettingsScreen(
                        viewModel = viewModel,
                        onOpenLayoutEditor = { navController.navigate(Routes.LAYOUT_EDITOR) },
                        onOpenMappingEditor = { navController.navigate(Routes.MAPPING_EDITOR) },
                        onOpenCommands = { navController.navigate(Routes.COMMANDS) },
                        onOpenHelpCenter = { navController.navigate(Routes.HELP_CENTER) },
                        onOpenHelpSearch = { navController.navigate(Routes.HELP_SEARCH) },
                    )
                }
                composable(Routes.COMMANDS) {
                    val viewModel: CommandManagerViewModel = viewModel(factory = factory)
                    CommandManagerScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
                }
                composable(Routes.LAYOUT_EDITOR) {
                    val viewModel: LayoutEditorViewModel = viewModel(factory = factory)
                    LayoutEditorScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
                }
                composable(Routes.MAPPING_EDITOR) {
                    val viewModel: MappingEditorViewModel = viewModel(factory = factory)
                    MappingEditorScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
                }

                // ---- help routes ----------------------------------------------------------
                composable(
                    route = Routes.HELP_GUIDE,
                    arguments = listOf(navArgument("pageId") { type = NavType.StringType }),
                ) { entry ->
                    val page = PageGuideId.fromId(entry.arguments?.getString("pageId"))
                        ?: PageGuideId.DEVICES
                    val viewModel: HelpViewModel = viewModel(factory = factory)
                    PageGuideScreen(
                        viewModel = viewModel,
                        page = page,
                        onBack = { navController.popBackStack() },
                    )
                }
                composable(Routes.HELP_CENTER) {
                    val viewModel: HelpViewModel = viewModel(factory = factory)
                    HelpCenterScreen(
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() },
                        onOpenCourse = { navigator.openCourse(it) },
                        onOpenGuide = { navigator.openGuide(it) },
                        onSearch = { navigator.openSearch() },
                    )
                }
                composable(Routes.HELP_SEARCH) {
                    val viewModel: HelpViewModel = viewModel(factory = factory)
                    HelpSearchScreen(
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() },
                        onOpenGuide = { navigator.openGuide(it) },
                        onOpenCourse = { navigator.openCourse(it) },
                    )
                }
                composable(
                    route = Routes.HELP_COURSE,
                    arguments = listOf(navArgument("courseId") { type = NavType.StringType }),
                ) { entry ->
                    val courseId = entry.arguments?.getString("courseId").orEmpty()
                    val viewModel: HelpViewModel = viewModel(factory = factory)
                    HelpCourseScreen(
                        viewModel = viewModel,
                        courseId = courseId,
                        onBack = { navController.popBackStack() },
                    )
                }
            }

            NavigationBar(containerColor = BucSurface) {
                tabs.forEach { tab ->
                    val selected = currentDestination?.hierarchy?.any { it.route == tab.route } == true
                    NavigationBarItem(
                        selected = selected,
                        onClick = {
                            navController.navigate(tab.route) {
                                popUpTo(navController.graph.startDestinationId) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Text(tab.symbol, fontSize = 16.sp) },
                        label = { Text(tab.label, fontSize = 10.sp) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = BucCyan,
                            selectedTextColor = BucCyan,
                            unselectedIconColor = BucTextMuted,
                            unselectedTextColor = BucTextMuted,
                            indicatorColor = Color(0x1F22D3EE),
                        ),
                    )
                }
            }
        }
    }
}
