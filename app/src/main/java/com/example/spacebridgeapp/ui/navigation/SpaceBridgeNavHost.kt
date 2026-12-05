package com.example.spacebridgeapp.ui.navigation

import android.content.Context
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.spacebridgeapp.appContainer
import com.example.spacebridgeapp.feature.auth.AuthViewModel
import com.example.spacebridgeapp.feature.auth.DriveOnboardingScreen
import com.example.spacebridgeapp.feature.auth.LoginScreen
import com.example.spacebridgeapp.feature.editor.EditorScreen
import com.example.spacebridgeapp.feature.editor.EditorViewModel
import com.example.spacebridgeapp.feature.files.FilesScreen
import com.example.spacebridgeapp.feature.files.FilesViewModel
import com.example.spacebridgeapp.feature.notes.NotesScreen
import com.example.spacebridgeapp.feature.notes.NotesViewModel
import com.example.spacebridgeapp.feature.settings.SettingsScreen
import com.example.spacebridgeapp.feature.settings.SettingsViewModel
import com.example.spacebridgeapp.feature.trash.TrashScreen
import com.example.spacebridgeapp.feature.trash.TrashViewModel
import com.example.spacebridgeapp.ui.components.AdaptiveNavigationShell
import com.example.spacebridgeapp.ui.components.TopLevelDestination
import com.example.spacebridgeapp.ui.components.rememberSpaceBridgeWidthClass
import com.example.spacebridgeapp.ui.theme.ControlEasing
import com.example.spacebridgeapp.ui.theme.PANEL_ENTER_MS
import com.example.spacebridgeapp.ui.theme.PANEL_EXIT_MS

@Composable
fun SpaceBridgeNavHost(
    navController: NavHostController = rememberNavController(),
    context: Context = LocalContext.current,
    startDestination: Any =
        if (context.appContainer.auth.currentUser != null) {
            NotesRoute
        } else {
            LoginRoute
        },
    onFabClick: () -> Unit = { navController.navigate(EditorRoute(noteId = null)) },
    modifier: Modifier = Modifier,
) {
    val container = context.appContainer
    val currentUser by container.authRepository.currentUser.collectAsStateWithLifecycle()
    val widthClass = rememberSpaceBridgeWidthClass()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination

    val topLevelDestination =
        when {
            currentDestination?.hasRoute<NotesRoute>() == true -> TopLevelDestination.NOTES
            currentDestination?.hasRoute<FilesRoute>() == true -> TopLevelDestination.FILES
            currentDestination?.hasRoute<TrashRoute>() == true -> TopLevelDestination.TRASH
            currentDestination?.hasRoute<SettingsRoute>() == true -> TopLevelDestination.SETTINGS
            else -> null
        }

    val navigateTopLevel: (TopLevelDestination) -> Unit = { destination ->
        val targetRoute: Any =
            when (destination) {
                TopLevelDestination.NOTES -> NotesRoute
                TopLevelDestination.FILES -> FilesRoute
                TopLevelDestination.TRASH -> TrashRoute
                TopLevelDestination.SETTINGS -> SettingsRoute
            }
        navController.navigate(targetRoute) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    val navContent: @Composable () -> Unit = {
        NavHost(
            navController = navController,
            startDestination = startDestination,
            enterTransition = { fadeIn(animationSpec = tween(PANEL_ENTER_MS, easing = ControlEasing)) },
            exitTransition = { fadeOut(animationSpec = tween(PANEL_EXIT_MS, easing = ControlEasing)) },
            popEnterTransition = { fadeIn(animationSpec = tween(PANEL_ENTER_MS, easing = ControlEasing)) },
            popExitTransition = { fadeOut(animationSpec = tween(PANEL_EXIT_MS, easing = ControlEasing)) },
            modifier = Modifier.fillMaxSize(),
        ) {
            composable<LoginRoute> {
                val authViewModel: AuthViewModel =
                    viewModel(
                        factory =
                            AuthViewModel.provideFactory(
                                authRepository = container.authRepository,
                                preferencesRepository = container.preferencesRepository,
                                driveAuthManager = container.driveAuthManager,
                            ),
                    )
                LoginScreen(
                    viewModel = authViewModel,
                    onNavigateToHome = {
                        navController.navigate(NotesRoute) {
                            popUpTo(LoginRoute) { inclusive = true }
                        }
                    },
                    onNavigateToDriveOnboarding = {
                        navController.navigate(DriveOnboardingRoute) {
                            popUpTo(LoginRoute) { inclusive = true }
                        }
                    },
                )
            }

            composable<DriveOnboardingRoute> {
                val authViewModel: AuthViewModel =
                    viewModel(
                        factory =
                            AuthViewModel.provideFactory(
                                authRepository = container.authRepository,
                                preferencesRepository = container.preferencesRepository,
                                driveAuthManager = container.driveAuthManager,
                            ),
                    )
                DriveOnboardingScreen(
                    viewModel = authViewModel,
                    onNavigateToHome = {
                        navController.navigate(NotesRoute) {
                            popUpTo(DriveOnboardingRoute) { inclusive = true }
                        }
                    },
                )
            }

            composable<NotesRoute> { backStackEntry ->
                val notesViewModel: NotesViewModel =
                    viewModel(
                        factory =
                            NotesViewModel.provideFactory(
                                notesRepository = container.notesRepository,
                                networkObserver = container.networkObserver,
                                authRepository = container.authRepository,
                                legacyMigrator = container.legacyMigrator,
                            ),
                    )

                val trashedNoteId = backStackEntry.savedStateHandle.get<String>("trashed_note_id")
                LaunchedEffect(trashedNoteId) {
                    if (trashedNoteId != null) {
                        notesViewModel.onNoteTrashedNotice(trashedNoteId)
                        backStackEntry.savedStateHandle.remove<String>("trashed_note_id")
                    }
                }

                NotesScreen(
                    viewModel = notesViewModel,
                    onNoteClick = { noteId ->
                        navController.navigate(EditorRoute(noteId = noteId))
                    },
                    onCreateNote = onFabClick,
                    onCreateChecklist = {
                        navController.navigate(EditorRoute(noteId = null, initialType = "checklist"))
                    },
                    onNavigateToSettings = { navigateTopLevel(TopLevelDestination.SETTINGS) },
                    onNavigateToTrash = { navigateTopLevel(TopLevelDestination.TRASH) },
                )
            }

            composable<FilesRoute> {
                val filesViewModel: FilesViewModel =
                    viewModel(
                        factory =
                            FilesViewModel.provideFactory(
                                filesRepository = container.filesRepository,
                                driveAuthManager = container.driveAuthManager,
                                authRepository = container.authRepository,
                                networkObserver = container.networkObserver,
                            ),
                    )
                FilesScreen(
                    viewModel = filesViewModel,
                    onNavigateToSettings = { navigateTopLevel(TopLevelDestination.SETTINGS) },
                    onNavigateToTrash = { navigateTopLevel(TopLevelDestination.TRASH) },
                )
            }

            composable<EditorRoute> { backStackEntry ->
                val editorRoute = backStackEntry.toRoute<EditorRoute>()
                val editorViewModel: EditorViewModel =
                    viewModel(
                        key = "editor_${editorRoute.noteId ?: "new"}_${editorRoute.initialType ?: "text"}",
                        factory =
                            EditorViewModel.provideFactory(
                                notesRepository = container.notesRepository,
                                networkObserver = container.networkObserver,
                                noteId = editorRoute.noteId,
                                initialType = editorRoute.initialType,
                            ),
                    )
                EditorScreen(
                    viewModel = editorViewModel,
                    onNavigateBack = { navController.popBackStack() },
                    onNoteTrashed = { trashedId ->
                        navController.previousBackStackEntry
                            ?.savedStateHandle
                            ?.set("trashed_note_id", trashedId)
                        navController.popBackStack()
                    },
                )
            }

            composable<TrashRoute> {
                val trashViewModel: TrashViewModel =
                    viewModel(
                        factory =
                            TrashViewModel.provideFactory(
                                notesRepository = container.notesRepository,
                                filesRepository = container.filesRepository,
                                authRepository = container.authRepository,
                            ),
                    )
                TrashScreen(
                    viewModel = trashViewModel,
                    onNavigateBack = { navController.popBackStack() },
                )
            }

            composable<SettingsRoute> {
                val settingsViewModel: SettingsViewModel =
                    viewModel(
                        factory =
                            SettingsViewModel.provideFactory(
                                authRepository = container.authRepository,
                                preferencesRepository = container.preferencesRepository,
                                fileCacheManager = container.fileCacheManager,
                                networkObserver = container.networkObserver,
                                driveAuthManager = container.driveAuthManager,
                            ),
                    )
                SettingsScreen(
                    viewModel = settingsViewModel,
                    onNavigateBack = { navController.popBackStack() },
                    onSignedOut = {
                        navController.navigate(LoginRoute) {
                            popUpTo(0) { inclusive = true }
                        }
                    },
                )
            }
        }
    }

    if (topLevelDestination != null) {
        AdaptiveNavigationShell(
            currentDestination = topLevelDestination,
            onDestinationSelected = navigateTopLevel,
            user = currentUser,
            widthClass = widthClass,
            modifier = modifier,
            content = navContent,
        )
    } else {
        navContent()
    }
}
