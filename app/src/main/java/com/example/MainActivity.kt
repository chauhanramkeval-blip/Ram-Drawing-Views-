package com.example

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.*
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.ui.screens.*
import com.example.ui.theme.DwgProTheme
import com.example.ui.viewmodel.CadEditorViewModel
import com.example.ui.viewmodel.HomeViewModel
import com.example.ui.viewmodel.SettingsViewModel

object CadRoutes {
    const val SPLASH = "splash"
    const val HOME = "home"
    const val BROWSER = "browser/{mode}"
    const val EDITOR = "editor/{drawingId}"
    const val WORKSPACE_3D = "workspace_3d"
    const val EXPORT = "export"
    const val SETTINGS = "settings"

    fun browser(mode: String = "ALL") = "browser/$mode"
    fun editor(id: String) = "editor/$id"
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val container = (application as CadApplication).container
        val incomingUri: Uri? = if (intent?.action == Intent.ACTION_VIEW) intent.data else null

        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = when {
                modelClass.isAssignableFrom(HomeViewModel::class.java) ->
                    HomeViewModel(container.drawingRepository, container.settingsRepository) as T
                modelClass.isAssignableFrom(CadEditorViewModel::class.java) ->
                    CadEditorViewModel(container.drawingRepository, container.settingsRepository) as T
                modelClass.isAssignableFrom(SettingsViewModel::class.java) ->
                    SettingsViewModel(container.settingsRepository) as T
                else -> error("Unknown ViewModel: ${modelClass.name}")
            }
        }

        setContent {
            val settingsVm: SettingsViewModel = viewModel(factory = factory)
            val settingsState by settingsVm.settings.collectAsState()

            DwgProTheme(themeMode = settingsState.themeMode) {
                val navController = rememberNavController()
                val homeVm: HomeViewModel = viewModel(factory = factory)
                val editorVm: CadEditorViewModel = viewModel(factory = factory)
                val homeState by homeVm.uiState.collectAsState()

                LaunchedEffect(incomingUri) {
                    if (incomingUri != null) {
                        homeVm.importFile(incomingUri) { doc ->
                            navController.navigate(CadRoutes.editor(doc.id)) {
                                popUpTo(CadRoutes.SPLASH) { inclusive = true }
                            }
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = CadRoutes.SPLASH
                ) {
                    composable(CadRoutes.SPLASH) {
                        SplashScreen(
                            onFinished = {
                                navController.navigate(CadRoutes.HOME) {
                                    popUpTo(CadRoutes.SPLASH) { inclusive = true }
                                }
                            }
                        )
                    }

                    composable(CadRoutes.HOME) {
                        HomeScreen(
                            state = homeState,
                            onOpenDrawing = { id -> navController.navigate(CadRoutes.editor(id)) },
                            onOpenBrowser = { mode -> navController.navigate(CadRoutes.browser(mode)) },
                            onOpenSettings = { navController.navigate(CadRoutes.SETTINGS) },
                            onCreateDrawing = { name, unit ->
                                homeVm.createNewDrawing(name, unit) { id ->
                                    navController.navigate(CadRoutes.editor(id))
                                }
                            },
                            onImportUri = { uri ->
                                homeVm.importFile(uri) { doc ->
                                    navController.navigate(CadRoutes.editor(doc.id))
                                }
                            },
                            onTogglePin = { id, cur -> homeVm.togglePin(id, cur) },
                            onRenameDrawing = { id, name -> homeVm.renameDrawing(id, name) },
                            onDuplicateDrawing = { id -> homeVm.duplicateDrawing(id) },
                            onDeleteDrawing = { id -> homeVm.deleteDrawing(id) },
                            onClearMessage = { homeVm.clearMessage() }
                        )
                    }

                    composable(
                        route = CadRoutes.BROWSER,
                        arguments = listOf(navArgument("mode") { type = NavType.StringType })
                    ) { entry ->
                        val mode = entry.arguments?.getString("mode") ?: "ALL"
                        FileBrowserScreen(
                            initialMode = mode,
                            state = homeState,
                            onBack = { navController.popBackStack() },
                            onOpenDrawing = { id -> navController.navigate(CadRoutes.editor(id)) },
                            onImportUri = { uri ->
                                homeVm.importFile(uri) { doc ->
                                    navController.navigate(CadRoutes.editor(doc.id))
                                }
                            },
                            onTogglePin = { id, cur -> homeVm.togglePin(id, cur) },
                            onRenameDrawing = { id, name -> homeVm.renameDrawing(id, name) },
                            onDuplicateDrawing = { id -> homeVm.duplicateDrawing(id) },
                            onDeleteDrawing = { id -> homeVm.deleteDrawing(id) }
                        )
                    }

                    composable(
                        route = CadRoutes.EDITOR,
                        arguments = listOf(navArgument("drawingId") { type = NavType.StringType })
                    ) { entry ->
                        val id = entry.arguments?.getString("drawingId") ?: ""
                        CadEditorScreen(
                            drawingId = id,
                            viewModel = editorVm,
                            onBack = { navController.popBackStack() },
                            onOpen3D = { navController.navigate(CadRoutes.WORKSPACE_3D) },
                            onOpenExport = { navController.navigate(CadRoutes.EXPORT) },
                            onOpenSettings = { navController.navigate(CadRoutes.SETTINGS) }
                        )
                    }

                    composable(CadRoutes.WORKSPACE_3D) {
                        Workspace3DScreen(
                            viewModel = editorVm,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(CadRoutes.EXPORT) {
                        ExportPrintScreen(
                            viewModel = editorVm,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(CadRoutes.SETTINGS) {
                        SettingsScreen(
                            viewModel = settingsVm,
                            onBack = { navController.popBackStack() }
                        )
                    }
                }
            }
        }
    }
}
