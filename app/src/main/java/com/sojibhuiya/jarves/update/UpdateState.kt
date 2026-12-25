package com.sojibhuiya.jarves.update

/**
 * What the "Update" section of Settings is showing right now. One value, so the UI can never show
 * "checking" and "up to date" at the same time, and never announces success before the system
 * installer has said so.
 */
sealed interface UpdateUiState {

    data object Idle : UpdateUiState

    data object Checking : UpdateUiState

    data class UpToDate(val current: AppVersion, val latest: String) : UpdateUiState

    data class Available(val current: AppVersion, val release: ReleaseInfo) : UpdateUiState

    data class Downloading(val release: ReleaseInfo, val progress: Float) : UpdateUiState

    /** Downloaded and verified; the installer has not been asked yet. */
    data class ReadyToInstall(val release: ReleaseInfo, val path: String) : UpdateUiState

    data class Failed(val failure: UpdateFailure, val detail: String = "") : UpdateUiState

    /** A plain message, used for install outcomes reported by the system. */
    data class Message(val text: String) : UpdateUiState

    /** True while a check or a download is running, so the buttons can be disabled. */
    val isBusy: Boolean get() = this is Checking || this is Downloading
}

/** English status text for the Update section. */
fun UpdateUiState.statusText(currentVersionName: String): String = when (this) {
    is UpdateUiState.Idle -> "Current version: $currentVersionName"
    is UpdateUiState.Checking -> "Current version: $currentVersionName — checking GitHub…"
    is UpdateUiState.UpToDate -> "Current version: $currentVersionName — you're up to date."
    is UpdateUiState.Available ->
        "Current version: $currentVersionName → new version: ${release.versionName} (${formatSize(release.apkSize)})"
    is UpdateUiState.Downloading ->
        "Downloading ${release.versionName}: ${(progress * 100).toInt()}%"
    is UpdateUiState.ReadyToInstall ->
        "${release.versionName} downloaded and verified (SHA-256 + certificate). Ready to install."
    is UpdateUiState.Failed -> "Update failed: " + detail.ifBlank { failure.name } + if (detail.isBlank()) "" else "\n($detail)"
    is UpdateUiState.Message -> text
}

/** Short English result line shown under the update button. */
fun UpdateUiState.resultLine(): String = when (this) {
    is UpdateUiState.Idle -> ""
    is UpdateUiState.Checking -> "Checking for updates…"
    is UpdateUiState.UpToDate -> "You're up to date."
    is UpdateUiState.Available -> "New version: ${release.versionName} (${formatSize(release.apkSize)})"
    is UpdateUiState.Downloading -> "Downloading… ${(progress * 100).toInt()}%"
    is UpdateUiState.ReadyToInstall -> "Verification complete (SHA-256 + certificate). Ready to install."
    is UpdateUiState.Failed -> "Update failed: " + detail.ifBlank { failure.name }
    is UpdateUiState.Message -> text
}
