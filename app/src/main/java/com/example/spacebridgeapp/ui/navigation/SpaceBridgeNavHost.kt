package com.example.spacebridgeapp.ui.navigation

import android.content.Context
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.remember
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
import com.example.spacebridgeapp.feature.vault.HiddenNotesScreen
import com.example.spacebridgeapp.feature.vault.HiddenNotesViewModel
import com.example.spacebridgeapp.feature.vault.VaultLockMode
import com.example.spacebridgeapp.feature.vault.VaultLockScreen
import com.example.spacebridgeapp.feature.vault.VaultLockViewModel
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
    startDestination: Any? = null,
    onCreateNote: () -> Unit = { navController.navigate(EditorRoute(noteId = null)) },
    modifier: Modifier = Modifier,
) {
    val container = remember(context) { context.appContainer }
    val resolvedStartDestination =
        remember(startDestination) {
            startDestination ?: if (container.authRepository.currentUser.value != null) NotesRoute else LoginRoute
        }
    val currentUser by container.authRepository.currentUser.collectAsStateWithLifecycle()
    val isVaultUnlocked by container.vaultSessionManager.isUnlocked.collectAsStateWithLifecycle()
    val widthClass = rememberSpaceBridgeWidthClass()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination

    val isHiddenEditorDestination =
        currentDestination?.hasRoute<EditorRoute>() == true &&
            navBackStackEntry?.arguments?.getBoolean("isHidden", false) == true
    val isInUnlockedVaultArea =
        currentDestination?.hasRoute<HiddenNotesRoute>() == true || isHiddenEditorDestination
    val isOnVaultLockScreen = currentDestination?.hasRoute<VaultLockRoute>() == true

    LaunchedEffect(isVaultUnlocked, isInUnlockedVaultArea) {
        if (!isVaultUnlocked && isInUnlockedVaultArea) {
            navController.popBackStack<NotesRoute>(inclusive = false)
        }
    }

    LaunchedEffect(currentDestination, isInUnlockedVaultArea, isOnVaultLockScreen) {
        if (currentDestination != null && !isInUnlockedVaultArea && !isOnVaultLockScreen) {
            container.vaultSessionManager.lock()
        }
    }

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

    // Pertahankan NavHost dalam satu slot movableContentOf agar perubahan shell dan ukuran layar tidak membuatnya ulang.
    val movableNavHost =
        remember(navController, resolvedStartDestination) {
            movableContentOf {
                NavHost(
                    navController = navController,
                    startDestination = resolvedStartDestination,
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
                                        preferencesRepository = container.preferencesRepository,
                                    ),
                            )

                        val trashedNoteId by backStackEntry.savedStateHandle
                            .getStateFlow<String?>("trashed_note_id", null)
                            .collectAsStateWithLifecycle()
                        LaunchedEffect(trashedNoteId) {
                            val noteId = trashedNoteId
                            if (noteId != null) {
                                notesViewModel.onNoteTrashedNotice(noteId)
                                backStackEntry.savedStateHandle.remove<String>("trashed_note_id")
                            }
                        }

                        val hiddenNoteHadAttachments by backStackEntry.savedStateHandle
                            .getStateFlow<Boolean?>("hidden_note_had_attachments", null)
                            .collectAsStateWithLifecycle()
                        LaunchedEffect(hiddenNoteHadAttachments) {
                            val hadAttachments = hiddenNoteHadAttachments
                            if (hadAttachments != null) {
                                notesViewModel.onNoteHiddenNotice(hadAttachments)
                                backStackEntry.savedStateHandle.remove<Boolean>("hidden_note_had_attachments")
                            }
                        }

                        val vaultNotice by backStackEntry.savedStateHandle
                            .getStateFlow<String?>("vault_settings_notice", null)
                            .collectAsStateWithLifecycle()
                        LaunchedEffect(vaultNotice) {
                            val message = vaultNotice
                            if (message != null) {
                                notesViewModel.onVaultNotice(message)
                                backStackEntry.savedStateHandle.remove<String>("vault_settings_notice")
                            }
                        }

                        NotesScreen(
                            viewModel = notesViewModel,
                            onNoteClick = { noteId ->
                                navController.navigate(EditorRoute(noteId = noteId))
                            },
                            onCreateNote = onCreateNote,
                            onCreateChecklist = {
                                navController.navigate(EditorRoute(noteId = null, initialType = "checklist"))
                            },
                            onOpenVault = {
                                navController.navigate(VaultLockRoute(mode = VaultLockMode.OPEN_VAULT.name))
                            },
                            onHideNote = { noteId ->
                                navController.navigate(
                                    VaultLockRoute(
                                        mode = VaultLockMode.HIDE_NOTE.name,
                                        pendingNoteId = noteId,
                                    ),
                                )
                            },
                        )
                    }

                    composable<VaultLockRoute> { backStackEntry ->
                        val lockRoute = backStackEntry.toRoute<VaultLockRoute>()
                        val lockMode = VaultLockMode.fromString(lockRoute.mode)
                        val lockViewModel: VaultLockViewModel =
                            viewModel(
                                key = "vault_lock_${lockMode.name}_${lockRoute.pendingNoteId ?: "none"}",
                                factory =
                                    VaultLockViewModel.provideFactory(
                                        vaultRepository = container.vaultRepository,
                                        notesRepository = container.notesRepository,
                                        mode = lockMode,
                                        pendingNoteId = lockRoute.pendingNoteId,
                                    ),
                            )
                        VaultLockScreen(
                            viewModel = lockViewModel,
                            onNavigateBack = {
                                container.vaultSessionManager.lock()
                                navController.popBackStack()
                            },
                            onOpenHiddenNotes = {
                                navController.navigate(HiddenNotesRoute) {
                                    popUpTo<VaultLockRoute> { inclusive = true }
                                }
                            },
                            onNoteHidden = { hadAttachments ->
                                runCatching { navController.getBackStackEntry<NotesRoute>() }
                                    .getOrNull()
                                    ?.savedStateHandle
                                    ?.set("hidden_note_had_attachments", hadAttachments)
                                if (!navController.popBackStack<NotesRoute>(inclusive = false)) {
                                    navController.popBackStack()
                                }
                            },
                            onSetupCompleted = {
                                navController.previousBackStackEntry
                                    ?.savedStateHandle
                                    ?.set("vault_settings_notice", "Kunci catatan tersembunyi telah diaktifkan.")
                                navController.popBackStack()
                            },
                            onLockChanged = {
                                navController.previousBackStackEntry
                                    ?.savedStateHandle
                                    ?.set("vault_settings_notice", "Kunci catatan tersembunyi berhasil diperbarui.")
                                navController.popBackStack()
                            },
                            onVaultReset = {
                                navController.previousBackStackEntry
                                    ?.savedStateHandle
                                    ?.set("vault_settings_notice", "Catatan tersembunyi telah diatur ulang.")
                                navController.popBackStack()
                            },
                            onErrorAndClose = { message ->
                                navController.previousBackStackEntry
                                    ?.savedStateHandle
                                    ?.set("vault_settings_notice", message)
                                navController.popBackStack()
                            },
                        )
                    }

                    composable<HiddenNotesRoute> { backStackEntry ->
                        val hiddenViewModel: HiddenNotesViewModel =
                            viewModel(
                                factory =
                                    HiddenNotesViewModel.provideFactory(
                                        vaultRepository = container.vaultRepository,
                                        networkObserver = container.networkObserver,
                                        preferencesRepository = container.preferencesRepository,
                                    ),
                            )

                        val hiddenNotice by backStackEntry.savedStateHandle
                            .getStateFlow<String?>("hidden_note_notice", null)
                            .collectAsStateWithLifecycle()
                        LaunchedEffect(hiddenNotice) {
                            val notice = hiddenNotice
                            if (notice != null) {
                                hiddenViewModel.onNoteActionNotice(notice)
                                backStackEntry.savedStateHandle.remove<String>("hidden_note_notice")
                            }
                        }

                        HiddenNotesScreen(
                            viewModel = hiddenViewModel,
                            onNoteClick = { noteId ->
                                navController.navigate(EditorRoute(noteId = noteId, isHidden = true))
                            },
                            onCreateNote = {
                                navController.navigate(EditorRoute(noteId = null, isHidden = true))
                            },
                            onCreateChecklist = {
                                navController.navigate(
                                    EditorRoute(noteId = null, initialType = "checklist", isHidden = true),
                                )
                            },
                            onExitVault = {
                                container.vaultSessionManager.lock()
                                navController.popBackStack<NotesRoute>(inclusive = false)
                            },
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
                        FilesScreen(viewModel = filesViewModel)
                    }

                    composable<EditorRoute> { backStackEntry ->
                        val editorRoute = backStackEntry.toRoute<EditorRoute>()
                        val editorViewModel: EditorViewModel =
                            viewModel(
                                key =
                                    "editor_${editorRoute.isHidden}_${editorRoute.noteId ?: "new"}_${editorRoute.initialType ?: "text"}",
                                factory =
                                    EditorViewModel.provideFactory(
                                        notesRepository = container.notesRepository,
                                        networkObserver = container.networkObserver,
                                        noteId = editorRoute.noteId,
                                        initialType = editorRoute.initialType,
                                        isHidden = editorRoute.isHidden,
                                        vaultRepository = container.vaultRepository,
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
                            onRequestHideNote = { noteId ->
                                navController.navigate(
                                    VaultLockRoute(
                                        mode = VaultLockMode.HIDE_NOTE.name,
                                        pendingNoteId = noteId,
                                    ),
                                )
                            },
                            onHiddenNoteAction = { notice ->
                                navController.previousBackStackEntry
                                    ?.savedStateHandle
                                    ?.set("hidden_note_notice", notice)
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
                        TrashScreen(viewModel = trashViewModel)
                    }

                    composable<SettingsRoute> { backStackEntry ->
                        val settingsViewModel: SettingsViewModel =
                            viewModel(
                                factory =
                                    SettingsViewModel.provideFactory(
                                        authRepository = container.authRepository,
                                        preferencesRepository = container.preferencesRepository,
                                        fileCacheManager = container.fileCacheManager,
                                        networkObserver = container.networkObserver,
                                        driveAuthManager = container.driveAuthManager,
                                        vaultRepository = container.vaultRepository,
                                    ),
                            )

                        val vaultSettingsNotice by backStackEntry.savedStateHandle
                            .getStateFlow<String?>("vault_settings_notice", null)
                            .collectAsStateWithLifecycle()
                        LaunchedEffect(vaultSettingsNotice) {
                            val notice = vaultSettingsNotice
                            if (notice != null) {
                                settingsViewModel.onVaultNotice(notice)
                                backStackEntry.savedStateHandle.remove<String>("vault_settings_notice")
                            }
                        }

                        SettingsScreen(
                            viewModel = settingsViewModel,
                            onSignedOut = {
                                navController.navigate(LoginRoute) {
                                    popUpTo(0) { inclusive = true }
                                }
                            },
                            onSetupVaultLock = {
                                navController.navigate(VaultLockRoute(mode = VaultLockMode.SETUP_ONLY.name))
                            },
                            onChangeVaultLock = {
                                navController.navigate(VaultLockRoute(mode = VaultLockMode.CHANGE_LOCK.name))
                            },
                        )
                    }
                }
            }
        }

    AdaptiveNavigationShell(
        currentDestination = topLevelDestination,
        onDestinationSelected = navigateTopLevel,
        user = currentUser,
        widthClass = widthClass,
        modifier = modifier,
        content = movableNavHost,
    )
}
