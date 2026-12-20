package com.example.spacebridgeapp.ui.navigation

import kotlinx.serialization.Serializable

@Serializable
object LoginRoute

@Serializable
object DriveOnboardingRoute

@Serializable
object NotesRoute

@Serializable
data class EditorRoute(
    val noteId: String? = null,
    val initialType: String? = null,
    val isHidden: Boolean = false,
)

@Serializable
data class VaultLockRoute(
    val mode: String = "OPEN_VAULT",
    val pendingNoteId: String? = null,
)

@Serializable
object HiddenNotesRoute

@Serializable
object FilesRoute

@Serializable
object TrashRoute

@Serializable
object SettingsRoute
