package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.ui.components.MiniPlayerBar
import com.example.ui.screens.FloatingReaderScreen
import com.example.ui.screens.LanguagesVoiceScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.ReaderScreen
import com.example.ui.theme.EqraliTheme
import com.example.ui.viewmodel.LibraryViewModel
import com.example.ui.viewmodel.ReaderViewModel
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable
object LibraryRoute

@Serializable
object FloatingRoute

@Serializable
object LanguagesRoute

@Serializable
data class ReaderRoute(val documentId: Long)

private data class TopTab(
    val route: Any,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                EqraliTheme {
                    EqraliAppRoot()
                }
            }
        }
    }
}

@Composable
fun EqraliAppRoot() {
    val navController = rememberNavController()
    val libraryViewModel: LibraryViewModel = viewModel(factory = LibraryViewModel.Factory)
    val ttsState by libraryViewModel.ttsState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val showSnackbar: (String) -> Unit = { msg ->
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(msg)
        }
    }

    val topTabs = remember {
        listOf(
            TopTab(
                route = LibraryRoute,
                labelRes = R.string.nav_library,
                selectedIcon = Icons.Rounded.AutoStories,
                unselectedIcon = Icons.Outlined.AutoStories,
                tag = "nav_tab_library"
            ),
            TopTab(
                route = FloatingRoute,
                labelRes = R.string.nav_floating,
                selectedIcon = Icons.Rounded.RecordVoiceOver,
                unselectedIcon = Icons.Outlined.RecordVoiceOver,
                tag = "nav_tab_floating"
            ),
            TopTab(
                route = LanguagesRoute,
                labelRes = R.string.nav_settings,
                selectedIcon = Icons.Rounded.Language,
                unselectedIcon = Icons.Outlined.Language,
                tag = "nav_tab_languages"
            )
        )
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val isReaderDestination = currentDestination?.hasRoute<ReaderRoute>() == true

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!isReaderDestination) {
                    Column {
                        MiniPlayerBar(
                            ttsState = ttsState,
                            onTogglePlayPause = { libraryViewModel.ttsManager.togglePlayPause() },
                            onStop = { libraryViewModel.ttsManager.stop() },
                            onOpenActiveDocument = { docId ->
                                navController.navigate(ReaderRoute(docId))
                            }
                        )
                        if (!useRail) {
                            NavigationBar(
                                windowInsets = WindowInsets.navigationBars
                            ) {
                                topTabs.forEach { tab ->
                                    val selected = when (tab.route) {
                                        is LibraryRoute -> currentDestination?.hasRoute<LibraryRoute>() == true
                                        is FloatingRoute -> currentDestination?.hasRoute<FloatingRoute>() == true
                                        is LanguagesRoute -> currentDestination?.hasRoute<LanguagesRoute>() == true
                                        else -> false
                                    }
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = {
                                            navController.navigate(tab.route) {
                                                popUpTo(navController.graph.findStartDestination().id) {
                                                    saveState = true
                                                }
                                                launchSingleTop = true
                                                restoreState = true
                                            }
                                        },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = stringResource(tab.labelRes)
                                            )
                                        },
                                        label = { Text(stringResource(tab.labelRes)) },
                                        modifier = Modifier.testTag(tab.tag)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail && !isReaderDestination) {
                    NavigationRail(
                        modifier = Modifier
                            .fillMaxHeight()
                            .windowInsetsPadding(WindowInsets.navigationBars)
                    ) {
                        topTabs.forEach { tab ->
                            val selected = when (tab.route) {
                                is LibraryRoute -> currentDestination?.hasRoute<LibraryRoute>() == true
                                is FloatingRoute -> currentDestination?.hasRoute<FloatingRoute>() == true
                                is LanguagesRoute -> currentDestination?.hasRoute<LanguagesRoute>() == true
                                else -> false
                            }
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(tab.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.tag)
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = LibraryRoute,
                    modifier = Modifier.weight(1f).fillMaxSize()
                ) {
                    composable<LibraryRoute> {
                        LibraryScreen(
                            viewModel = libraryViewModel,
                            onOpenDocument = { docId ->
                                navController.navigate(ReaderRoute(docId))
                            },
                            onShowSnackbar = showSnackbar
                        )
                    }
                    composable<FloatingRoute> {
                        FloatingReaderScreen(
                            onShowSnackbar = showSnackbar
                        )
                    }
                    composable<LanguagesRoute> {
                        LanguagesVoiceScreen(
                            onShowSnackbar = showSnackbar
                        )
                    }
                    composable<ReaderRoute> { entry ->
                        val route = entry.toRoute<ReaderRoute>()
                        val readerVm: ReaderViewModel = viewModel(
                            key = "reader_${route.documentId}",
                            factory = ReaderViewModel.provideFactory(route.documentId)
                        )
                        ReaderScreen(
                            viewModel = readerVm,
                            onBack = { navController.popBackStack() }
                        )
                    }
                }
            }
        }
    }
}
