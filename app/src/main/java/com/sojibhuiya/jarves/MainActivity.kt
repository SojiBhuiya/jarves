package com.sojibhuiya.jarves

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.app.NotificationManager
import android.content.Intent
import android.app.AppOpsManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock
import android.view.KeyEvent
import android.view.MotionEvent
import android.app.Activity
import android.os.UserManager
import android.net.Uri
import android.provider.Settings
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.datastore.preferences.core.edit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.sojibhuiya.jarves.apiproviders.ApiProviderRecord
import com.sojibhuiya.jarves.apiproviders.ApiProviderResult
import com.sojibhuiya.jarves.apiproviders.CredentialResult
import com.sojibhuiya.jarves.apiproviders.GeminiLiveAdapter
import com.sojibhuiya.jarves.apiproviders.MigrationResult
import com.sojibhuiya.jarves.chat.ChatSource
import com.sojibhuiya.jarves.intelligence.CachedSearchBackend
import com.sojibhuiya.jarves.intelligence.LiveSearchSession
import com.sojibhuiya.jarves.intelligence.MusicVolumeMath
import com.sojibhuiya.jarves.intelligence.MusicVolumeReport
import com.sojibhuiya.jarves.intelligence.MusicVolumeState
import com.sojibhuiya.jarves.intelligence.OkHttpLiveSearchTransport
import com.sojibhuiya.jarves.update.AndroidInstalledAppReader
import com.sojibhuiya.jarves.update.InstallOutcome
import com.sojibhuiya.jarves.update.InstallResultBus
import com.sojibhuiya.jarves.update.UpdateCheck
import com.sojibhuiya.jarves.update.UpdateDownload
import com.sojibhuiya.jarves.update.UpdateInstaller
import com.sojibhuiya.jarves.update.UpdateManager
import com.sojibhuiya.jarves.update.UpdateCommand
import com.sojibhuiya.jarves.browser.ShareIntake
import com.sojibhuiya.jarves.browser.SocialLoginCommand
import com.sojibhuiya.jarves.capture.FloatingJarvesOverlay
import com.sojibhuiya.jarves.capture.ReelAudioCaptureService
import com.sojibhuiya.jarves.update.UpdateUiState
import com.sojibhuiya.jarves.update.resultLine
import com.sojibhuiya.jarves.intelligence.GroundingAvailability
import com.sojibhuiya.jarves.intelligence.LiveState
import com.sojibhuiya.jarves.intelligence.LiveStateRouting
import com.sojibhuiya.jarves.intelligence.VoiceSearchModeSettings
import com.sojibhuiya.jarves.intelligence.CloseInitiator
import com.sojibhuiya.jarves.intelligence.MicSensitivity
import com.sojibhuiya.jarves.intelligence.MicSensitivitySettings
import com.sojibhuiya.jarves.intelligence.LinkReader
import com.sojibhuiya.jarves.intelligence.VoiceSearchMode
import com.sojibhuiya.jarves.chat.Conversation
import com.sojibhuiya.jarves.chat.Project
import com.sojibhuiya.jarves.chat.ProjectContext
import com.sojibhuiya.jarves.storage.ApiProvidersModule
import com.sojibhuiya.jarves.storage.ConversationModule
import com.sojibhuiya.jarves.storage.ProjectModule
import com.sojibhuiya.jarves.youtube.YouTubeApiKeyStore
import com.sojibhuiya.jarves.youtube.YouTubeBrowserController
import com.sojibhuiya.jarves.youtube.YouTubeBrowserPlayer
import com.sojibhuiya.jarves.youtube.YouTubePlaybackIssue
import com.sojibhuiya.jarves.youtube.YouTubeSearchClient
import com.sojibhuiya.jarves.youtube.YouTubeVersionPicker
import com.sojibhuiya.jarves.youtube.YouTubeVideo
import com.sojibhuiya.jarves.youtube.officialYouTubeWatchUrl
import kotlinx.coroutines.flow.first
import com.sojibhuiya.jarves.ui.chats.ChatsScreen
import com.sojibhuiya.jarves.storage.AndroidMicSensitivityStore
import com.sojibhuiya.jarves.storage.AndroidLivePingStore
import com.sojibhuiya.jarves.intelligence.LivePingSetting
import com.sojibhuiya.jarves.intelligence.LivePingSettings
import com.sojibhuiya.jarves.intelligence.LiveVoice
import com.sojibhuiya.jarves.intelligence.LiveVoiceSettings
import com.sojibhuiya.jarves.storage.AndroidLiveVoiceStore
import com.sojibhuiya.jarves.system.AndroidLiveWakeLock
import com.sojibhuiya.jarves.system.AndroidNetworkMonitor
import com.sojibhuiya.jarves.system.SessionEnvironmentReader
import com.sojibhuiya.jarves.system.SystemChecks
import com.sojibhuiya.jarves.system.installCrashHandler
import com.sojibhuiya.jarves.system.readLastCrash
import com.sojibhuiya.jarves.storage.AndroidVoiceModeStore
import com.sojibhuiya.jarves.storage.PrefKeys
import com.sojibhuiya.jarves.plugins.PluginRegistry
import com.sojibhuiya.jarves.plugins.PluginRunners
import com.sojibhuiya.jarves.plugins.SkillRegistry
import com.sojibhuiya.jarves.ui.plugins.PluginsScreen
import com.sojibhuiya.jarves.ui.plugins.SkillsScreen
import com.sojibhuiya.jarves.noor.NoorLinkClient
import com.sojibhuiya.jarves.noor.NoorMessage
import com.sojibhuiya.jarves.ui.projects.ProjectsScreen
import com.sojibhuiya.jarves.storage.jarvesDataStore
import com.sojibhuiya.jarves.ui.apiproviders.ApiProvidersScreen
import com.sojibhuiya.jarves.ui.components.JarvesBackRow
import com.sojibhuiya.jarves.ui.components.JarvesCard
import com.sojibhuiya.jarves.ui.components.JarvesIcon
import com.sojibhuiya.jarves.ui.components.JarvesIconButton
import com.sojibhuiya.jarves.ui.components.JarvesIconTextAction
import com.sojibhuiya.jarves.ui.components.JarvesNavigation
import com.sojibhuiya.jarves.ui.components.JarvesTextAction
import com.sojibhuiya.jarves.ui.components.JarvesTextField
import com.sojibhuiya.jarves.ui.components.MuseCard
import com.sojibhuiya.jarves.ui.components.MuseRow
import com.sojibhuiya.jarves.ui.components.MuseSectionLabel
import com.sojibhuiya.jarves.ui.components.MuseTopBar
import com.sojibhuiya.jarves.ui.components.SectionLabel
import com.sojibhuiya.jarves.ui.icons.JarvesIcons
import com.sojibhuiya.jarves.ui.home.Avatar3dController
import com.sojibhuiya.jarves.ui.home.Avatar3dLoadState
import com.sojibhuiya.jarves.ui.home.AvatarVoiceState
import com.sojibhuiya.jarves.ui.home.avatarDiagnosticsText
import com.sojibhuiya.jarves.ui.home.ChatMicLanguage
import com.sojibhuiya.jarves.ui.home.ChatPopupDialog
import com.sojibhuiya.jarves.ui.home.HomeCommand
import com.sojibhuiya.jarves.ui.home.HomeCommandParser
import com.sojibhuiya.jarves.ui.home.HomePopup
import com.sojibhuiya.jarves.ui.home.JarvesHomeScreen
import com.sojibhuiya.jarves.ui.home.MemoryScreen
import com.sojibhuiya.jarves.ui.home.WakeWordListener
import com.sojibhuiya.jarves.ui.home.avatarVoiceState
import com.sojibhuiya.jarves.ui.home.popupMessages
import com.sojibhuiya.jarves.ui.home.WakeWordSpeech
import com.sojibhuiya.jarves.ui.home.WakeWordState
import com.sojibhuiya.jarves.ui.home.WakeWordStateMachine
import com.sojibhuiya.jarves.ui.home.VoiceCommand
import com.sojibhuiya.jarves.ui.home.VoiceCommandParser
import com.sojibhuiya.jarves.ui.home.VoiceDestination
import com.sojibhuiya.jarves.ui.home.YourWorldDialog
import com.sojibhuiya.jarves.ui.home.demoYourWorldItems
import com.sojibhuiya.jarves.ui.theme.JarvesColors
import com.sojibhuiya.jarves.ui.theme.JarvesDimens
import com.sojibhuiya.jarves.ui.theme.MuseColors
import com.sojibhuiya.jarves.ui.theme.MuseDimens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 0.2.34: keep the last crash in a file, so the diagnostics can say
        // why the app closed — the 0.2.33 phone test played 12 s then the
        // app closed, and nothing recorded why.
        installCrashHandler(applicationContext)
        com.sojibhuiya.jarves.intelligence.LinkAudio.appContext = applicationContext
        // 0.0.118: erase any Facebook/Instagram session left in Jarves and
        // take in a video/link shared from those apps.
        ShareIntake.clearSocialCookies()
        ShareIntake.capture(intent)
        setContent { AgiApp() }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        ShareIntake.capture(intent)
    }
}

@Composable
private fun AgiApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repository = remember { ApiProvidersModule.repository(context) }
    val prefs by context.jarvesDataStore.data.collectAsState(initial = null)
    // 0.2.6: the voice/search mode is read once from its own prefs file and kept in state, so the
    // Settings selector and the session start can never disagree.
    val modeSettings = remember { VoiceSearchModeSettings(AndroidVoiceModeStore(context.applicationContext)) }
    var voiceMode by remember { mutableStateOf(modeSettings.current()) }
    // 0.2.28: the Live voice is read once from its own prefs file and kept in state, like the
    // mode, so Settings and the session start can never disagree. Default Aoede.
    val voiceSettings = remember { LiveVoiceSettings(AndroidLiveVoiceStore(context.applicationContext)) }
    var liveVoice by remember { mutableStateOf(voiceSettings.current()) }
    // 0.2.8: mic sensitivity is read once, like the mode, so Settings and the session agree.
    val micSettings = remember { MicSensitivitySettings(AndroidMicSensitivityStore(context.applicationContext)) }
    var micSensitivity by remember { mutableStateOf(micSettings.current()) }
    // 0.2.13 (task 3): the hidden WebSocket-ping experiment. Off unless the user turns it on in
    // Settings → Advanced; nothing else in the app reads it.
    val pingSettings = remember { LivePingSettings(AndroidLivePingStore(context.applicationContext)) }
    var pingSeconds by remember { mutableStateOf(pingSettings.current()) }
    // 0.2.9: real readings for the end-of-session diagnostic (foreground, screen, network change,
    // battery saver). Created once, so the ConnectivityManager callback is registered once.
    // 0.2.10: one network monitor for the whole app — the reconnect logic and the diagnostics read
    // the same values, so they can never disagree.
    val networkMonitor = remember { AndroidNetworkMonitor(context.applicationContext) }
    val environmentReader = remember {
        SessionEnvironmentReader(context.applicationContext, networkMonitor)
    }
    var lastEndDiagnostics by remember { mutableStateOf("none") }
    var screen by remember { mutableStateOf(JarvesNavigation.HOME) }
    // Settings-owned child screens return to Settings; Home-owned ones keep
    // returning Home. The flag is reset whenever Home is entered.
    var settingsChildReturnToSettings by remember { mutableStateOf(false) }

    fun openSettingsChild(route: String) {
        settingsChildReturnToSettings = true
        screen = route
    }

    fun returnFromSettingsChild() {
        val returnToSettings = settingsChildReturnToSettings
        settingsChildReturnToSettings = false
        screen = if (returnToSettings) JarvesNavigation.SETTINGS else JarvesNavigation.HOME
    }

    LaunchedEffect(screen) {
        if (screen == JarvesNavigation.HOME) {
            settingsChildReturnToSettings = false
        }
    }

    // ---- 0.2.47: the new home page — which popup is open, the wake-word
    // state machine (the single source of truth for silent / listening /
    // awake), and text typed in the chat popup that is still waiting for a
    // live session to send it into.
    var homePopup by remember { mutableStateOf(HomePopup.NONE) }
    // Explicit user sleep is separate from lifecycle SLEEPING: leaving the app must not be
    // confused with the user asking Jarves to stay asleep, and the wake effect must not undo it.
    var homeSleepRequested by remember { mutableStateOf(false) }
    var homeSilenced by remember { mutableStateOf(false) }
    val wakeMachine = remember { WakeWordStateMachine() }
    var wakeState by remember { mutableStateOf(wakeMachine.state) }
    var wakeListenerAvailable by remember { mutableStateOf(true) }
    var pendingChatText by remember { mutableStateOf<String?>(null) }
    var isForeground by remember { mutableStateOf(true) }
    // 0.2.48: the chat popup's mic owns the mic — while it is on, the wake
    // listener stays stopped (see the wake LaunchedEffect below).
    var chatMicActive by remember { mutableStateOf(false) }
    // 0.2.48: the wake listener is created after startLive() in this file,
    // so startLive() stops it through this holder instead of calling it
    // forward (Kotlin local functions cannot be called before declaration).
    var wakeListenerRef: WakeWordListener? = null

    // ---- 0.2.49: the real 3D avatar — the WebView controller, whether the
    // figure rendered yet, which model loaded, the live voice level (0..1)
    // and the derived voice state for the status line under the panel.
    val avatar3dController = remember { Avatar3dController() }
    var avatar3dState by remember { mutableStateOf(Avatar3dLoadState.LOADING) }
    var avatar3dModel by remember { mutableStateOf("") }
    // 0.2.50: the exact 3D failure reason — kept and shown on Home and in
    // Diagnostics. In 0.2.49 the message was thrown away and the user saw
    // only the swaying flat picture with no explanation.
    var avatar3dError by remember { mutableStateOf("") }
    // 0.2.51: the last one-shot gesture ("wave" / "nod") from the Gesture
    // tab — the native 2D fallback figure needs it too when the WebView
    // is dead. Cleared a moment later so the same gesture can be tapped
    // again.
    var avatarGesture by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(avatarGesture) {
        if (avatarGesture != null) {
            kotlinx.coroutines.delay(2000)
            avatarGesture = null
        }
    }
    var talkLevel by remember { mutableStateOf(0f) }
    // 0.0.127: core busy light while searching (update busy is read from updateState).
    var searchBusy by remember { mutableStateOf(false) }
    var attachmentBusy by remember { mutableStateOf(false) }
    var avatarVoice by remember { mutableStateOf(AvatarVoiceState.IDLE) }

    // 0.2.49: if the 3D page never reports back, stop waiting after 30 s.
    // 0.2.50: the page has no downloads any more (the figure is built
    // in), so a timeout now means the page itself never started — and the
    // reason is recorded, not swallowed.
    LaunchedEffect(avatar3dState) {
        if (avatar3dState == Avatar3dLoadState.LOADING) {
            kotlinx.coroutines.delay(30_000)
            if (avatar3dState == Avatar3dLoadState.LOADING) {
                avatar3dError = "Timed out waiting for the 3D avatar to start"
                avatar3dState = Avatar3dLoadState.FAILED
            }
        }
    }

    /** Keeps the Compose-visible wake state in sync with the state machine. */
    fun refreshWakeState() {
        wakeState = wakeMachine.state
    }

    /** Wakes only the name listener; Live Active separately starts the live session. */
    fun resumeHomeListening() {
        homeSleepRequested = false
        // An explicit wake is also a retry after a previous recogniser-unavailable report.
        wakeListenerAvailable = true
        if (wakeMachine.state == WakeWordState.SLEEPING) wakeMachine.onAppOpened()
        refreshWakeState()
    }

    // ---- 0.2.40: plugin + skill toggles, read from the same DataStore as the
    // rest of the settings. 0.2.42: connected ids come from the stored
    // encrypted tokens — a Facebook Page token connects Facebook and
    // Messenger, a Shopify token connects Shopify. A token that will not
    // decrypt is treated as not connected, never as connected. Until a
    // real token exists, no plugin tool is ever declared.
    var connectedPluginIds by remember { mutableStateOf(emptySet<String>()) }
    LaunchedEffect(prefs) {
        val stored = prefs ?: return@LaunchedEffect
        val cipher = ApiProvidersModule.credentialCipher()
        val next = mutableSetOf<String>()
        stored[PrefKeys.FACEBOOK_PAGE_TOKEN_ENCRYPTED]?.takeIf { it.isNotBlank() }?.let { ciphertext ->
            runCatching { cipher.decrypt(ciphertext) }.onSuccess { plain ->
                if (plain.isNotBlank()) {
                    next += PluginRegistry.ID_FACEBOOK
                    next += PluginRegistry.ID_MESSENGER
                }
            }
        }
        stored[PrefKeys.SHOPIFY_TOKEN_ENCRYPTED]?.takeIf { it.isNotBlank() }?.let { ciphertext ->
            runCatching { cipher.decrypt(ciphertext) }.onSuccess { plain ->
                if (plain.isNotBlank()) next += PluginRegistry.ID_SHOPIFY
            }
        }
        if (stored[PrefKeys.WHATSAPP_CONNECTED] == true) next += PluginRegistry.ID_WHATSAPP
        connectedPluginIds = next
    }
    var enabledPluginIds by remember(prefs) {
        mutableStateOf(
            prefs?.get(PrefKeys.PLUGIN_ENABLED_IDS).orEmpty()
                .split(",").map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        )
    }
    var enabledSkillIds by remember(prefs) {
        mutableStateOf(
            prefs?.get(PrefKeys.SKILL_ENABLED_IDS).orEmpty()
                .split(",").map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        )
    }

    // ---- 0.2.7 in-app updater. The install itself is done by the system installer; this app only
    // checks GitHub Releases, downloads, verifies (SHA-256 + certificate) and hands the file over.
    val appReader = remember { AndroidInstalledAppReader(context.applicationContext) }
    val updateManager = remember {
        UpdateManager(reader = appReader, cacheDir = context.applicationContext.cacheDir)
    }
    val installer = remember { UpdateInstaller(context.applicationContext) }
    val appVersionName = remember { appReader.installedVersion().name }
    var updateState by remember { mutableStateOf<UpdateUiState>(UpdateUiState.Idle) }
    var status by remember { mutableStateOf("") }
    // The system's verdict arrives here; success is never assumed before it does.
    val installOutcome by InstallResultBus.outcome.collectAsState()
    LaunchedEffect(installOutcome) {
        when (val outcome = installOutcome) {
            null -> Unit
            InstallOutcome.Success -> {
                updateState = UpdateUiState.Message("ইনস্টল সফল হয়েছে — নতুন ভার্সন চালু হচ্ছে।")
                InstallResultBus.clear()
            }
            InstallOutcome.Cancelled -> {
                updateState = UpdateUiState.Message("ইনস্টল বাতিল হয়েছে। অ্যাপ আগের মতোই আছে।")
                InstallResultBus.clear()
            }
            is InstallOutcome.Failed -> {
                updateState = UpdateUiState.Message("Installation failed: ${outcome.message}")
                InstallResultBus.clear()
            }
            InstallOutcome.NeedsPermission -> {
                updateState = UpdateUiState.Message(
                    "অ্যাপ ইনস্টল করার অনুমতি নেই। সেটিংসে \"Install unknown apps\" চালু করুন।"
                )
                InstallResultBus.clear()
            }
            InstallOutcome.Started -> InstallResultBus.clear()
        }
    }
    LaunchedEffect(Unit) { UpdateManager.pruneCache(context.applicationContext.cacheDir) }
    // 0.0.109: self-update trigger. Noor's command or Sojeeb's own voice/text
    // command runs the whole path — check, download, verify, system Install
    // prompt — so he only taps Install once (Android's rule). Returns a plain
    // Bengali result for chat and for the report back to Noor.
    var selfUpdateRunning by remember { mutableStateOf(false) }
    // 0.0.109: a newer release was found on open/periodic check and Sojeeb has
    // been asked. His yes/no (voice or text) is handled in code below.
    var pendingUpdatePrompt by remember { mutableStateOf<String?>(null) }
    suspend fun runSelfUpdate(): String {
        if (selfUpdateRunning || updateState.isBusy) return "Update-এর কাজ চলছে, একটু অপেক্ষা করো।"
        selfUpdateRunning = true
        try {
            status = "নতুন version আছে কিনা দেখছি…"
            updateState = UpdateUiState.Checking
            return when (val result = updateManager.check()) {
                is UpdateCheck.UpToDate -> {
                    updateState = UpdateUiState.UpToDate(result.current, result.latestName)
                    "তুমি সবচেয়ে নতুন version-এই আছো (${result.current.name})। Update লাগবে না।"
                }
                is UpdateCheck.Failed -> {
                    updateState = UpdateUiState.Failed(result.failure, result.detail)
                    "Update দেখতে পারলাম না: " + result.detail.ifBlank { result.failure.message }
                }
                is UpdateCheck.Available -> {
                    val release = result.release
                    status = "নতুন version ${release.versionName} নামাচ্ছি…"
                    updateState = UpdateUiState.Downloading(release, 0f)
                    when (val downloaded = updateManager.downloadAndVerify(release) { progress ->
                        updateState = UpdateUiState.Downloading(release, progress)
                    }) {
                        is UpdateDownload.Failed -> {
                            updateState = UpdateUiState.Failed(downloaded.failure, downloaded.detail)
                            "Update নামাতে পারলাম না: " + downloaded.detail.ifBlank { downloaded.failure.message }
                        }
                        is UpdateDownload.Ready -> {
                            updateState = UpdateUiState.ReadyToInstall(release, downloaded.path)
                            when (val outcome = installer.install(java.io.File(downloaded.path))) {
                                InstallOutcome.NeedsPermission -> {
                                    installer.openInstallPermissionSettings()
                                    updateState = UpdateUiState.Message(
                                        "Allow app installs, then say \"update করো\" again."
                                    )
                                    "নতুন version ${release.versionName} নামানো হয়ে গেছে। Install-এর অনুমতি চালু করে আবার বলো \"update করো\"।"
                                }
                                is InstallOutcome.Failed -> {
                                    updateState = UpdateUiState.Message("Installation failed: ${outcome.message}")
                                    "নতুন version ${release.versionName} নামানো হয়েছে, কিন্তু Install শুরু করা যায়নি: ${outcome.message}"
                                }
                                else -> "নতুন version ${release.versionName} নামানো আর যাচাই হয়ে গেছে। এখন শুধু Install চাপ দাও।"
                            }
                        }
                    }
                }
            }
        } finally {
            selfUpdateRunning = false
        }
    }

    /** Voice "update আসছে কিনা দেখো": check only, never download or install. */
    suspend fun runUpdateCheck(): String {
        if (selfUpdateRunning || updateState.isBusy) return "Update-এর কাজ চলছে, একটু অপেক্ষা করো।"
        selfUpdateRunning = true
        try {
            status = "নতুন version আছে কিনা দেখছি…"
            updateState = UpdateUiState.Checking
            return when (val result = updateManager.check()) {
                is UpdateCheck.UpToDate -> {
                    updateState = UpdateUiState.UpToDate(result.current, result.latestName)
                    "তুমি সবচেয়ে নতুন version-এই আছো (${result.current.name})।"
                }
                is UpdateCheck.Failed -> {
                    updateState = UpdateUiState.Failed(result.failure, result.detail)
                    "Update দেখতে পারলাম না: " + result.detail.ifBlank { result.failure.message }
                }
                is UpdateCheck.Available -> {
                    val release = result.release
                    updateState = UpdateUiState.Available(result.current, release)
                    "নতুন version ${release.versionName} আছে। install করতে \"update দাও\" বলো।"
                }
            }
        } finally {
            selfUpdateRunning = false
        }
    }

    var assistantNameInput by remember(prefs) { mutableStateOf(prefs?.get(PrefKeys.ASSISTANT_NAME).orEmpty()) }
    // 0.2.57: the chat mic's speech language — Bengali by default, picked
    // in the chat popup and stored like the assistant name above.
    var chatMicLanguage by remember(prefs) { mutableStateOf(ChatMicLanguage.fromTag(prefs?.get(PrefKeys.CHAT_MIC_LANGUAGE))) }
    // 0.2.86: the volume trail, rendered ABOVE everything else on Home for
    // every volume command. 0.2.85 built this text but Home never drew it
    // (JarvesHomeScreen ignored its `status` argument), so a failed change and
    // a change that never ran looked the same on the phone. This state is
    // cleared 20 seconds after the last volume command.
    var volumeReport by remember { mutableStateOf("") }
    var volumeReportJob by remember { mutableStateOf<Job?>(null) }
    // 0.2.86: put that trail on Home and let it fade after 20 seconds, so the
    // next phone test reads the real before → after index instead of guessing.
    val showVolumeAttempt: (VolumeAttempt) -> Unit = { attempt ->
        // 0.2.87: two lines — what the phone did, and the phone state that
        // decides whether Android accepts the write at all.
        // 0.2.91: three lines now — what the phone did, the conditions the
        // write happened in, and the phone state. The middle line is what
        // distinguishes a tap from a voice command that made the same call.
        volumeReport = MusicVolumeReport.format(
            before = attempt.before,
            after = attempt.after,
            mechanism = attempt.mechanism,
            permitted = attempt.permitted,
            error = attempt.error
        ) + if (attempt.diagnostics.isNotBlank()) {
            "\n" + attempt.diagnostics
        } else {
            ""
        } + if (attempt.environment.isNotBlank()) {
            "\n" + attempt.environment
        } else {
            ""
        }
        scope.launch {
            val noor = NoorLinkClient(context)
            val token = noor.savedToken()
            if (token != null) runCatching {
                noor.report(token, listOf(NoorLinkClient.volumeEvent(
                    requested = attempt.mechanism,
                    before = attempt.before?.percent ?: 0,
                    after = attempt.after?.percent ?: 0,
                    success = MusicVolumeReport.moved(attempt.before, attempt.after),
                    failure = attempt.error
                )))
            }
        }
        volumeReportJob?.cancel()
        volumeReportJob = scope.launch {
            delay(20_000)
            volumeReport = ""
        }
    }
    var connected by remember { mutableStateOf(false) }
    var connecting by remember { mutableStateOf(false) }
    var engine by remember { mutableStateOf<GeminiLiveVoice?>(null) }
    // Invalidates asynchronous credential/start work when Sleep or another explicit stop wins.
    var liveSessionGeneration by remember { mutableStateOf(0) }

    // 0.2.49: the avatar's voice — about 7 times a second, read the real
    // audio level and the speech timestamps from the engine, derive the
    // voice state (speaking / thinking / listening / idle) and feed the
    // level into the 3D page so the glow and mouth follow the voice. With
    // no session the level is 0 and the state comes from the wake machine.
    // (Sits here, after engine/connected/connecting are declared above:
    // Kotlin locals cannot be referenced before their declaration.)
    LaunchedEffect(engine, connected, connecting, wakeState) {
        while (true) {
            val eng = engine
            searchBusy = eng?.isSearchBusy() == true
            if (eng != null && connected) {
                val level = eng.playbackLevel()
                talkLevel = level
                avatar3dController.setTalkLevel(level)
                avatarVoice = avatarVoiceState(
                    connected = true,
                    connecting = false,
                    wakeState = wakeState,
                    nowMillis = System.currentTimeMillis(),
                    lastUserSpeechMillis = eng.lastUserSpeechMillis(),
                    lastResponseAudioMillis = eng.lastResponseAudioMillis()
                )
            } else {
                talkLevel = 0f
                avatar3dController.setTalkLevel(0f)
                avatarVoice = avatarVoiceState(
                    connected = false,
                    connecting = connecting,
                    wakeState = wakeState,
                    nowMillis = System.currentTimeMillis(),
                    lastUserSpeechMillis = 0L,
                    lastResponseAudioMillis = 0L
                )
            }
            kotlinx.coroutines.delay(60)
        }
    }
    var providers by remember { mutableStateOf<List<ApiProviderRecord>>(emptyList()) }
    var providersLoaded by remember { mutableStateOf(false) }

    // ---- 0.2.20: YouTube search. Created once; the voice session searches
    // through these, and the in-app browser plays the picked video.
    val youTubeSearchClient = remember { YouTubeSearchClient() }
    val youTubeKeyStore = remember {
        YouTubeApiKeyStore(
            readEncrypted = { context.jarvesDataStore.data.first()[PrefKeys.YOUTUBE_API_KEY_ENCRYPTED] },
            writeEncrypted = { value ->
                context.jarvesDataStore.edit { prefs ->
                    if (value == null) prefs.remove(PrefKeys.YOUTUBE_API_KEY_ENCRYPTED)
                    else prefs[PrefKeys.YOUTUBE_API_KEY_ENCRYPTED] = value
                }
            },
            cipher = ApiProvidersModule.credentialCipher()
        )
    }
    var youTubeIssue by remember { mutableStateOf<YouTubePlaybackIssue?>(null) }
    // 0.2.37: the own player is gone — the browser IS the player now. A
    // picked video opens it at once (no extraction attempts first, so no
    // 10–20 s wait); the page itself still takes a few seconds on mobile data.
    var browserVideoId by remember { mutableStateOf<String?>(null) }
    // 0.2.38: the browser is a browser now, not just a video player — a
    // general page (a search, GitHub, any site) opens here too.
    var browserPageUrl by remember { mutableStateOf<String?>(null) }
    // 0.2.39: the small-window state lives here now (it was a local
    // `remember` in the player), so a voice command can minimize/maximize
    // the browser exactly like the manual resize button.
    var browserSmall by remember { mutableStateOf(false) }
    // 0.2.36: voice control for the browser player (pause, resume, mute,
    // unmute) — the page, not an own player, plays the video there.
    val youTubeBrowserController = remember { YouTubeBrowserController() }
    // 0.2.79: audio ducking — while Jarves speaks or the user is talking,
    // the music volume drops so nobody shouts over it; it comes back when
    // the talk ends, like a phone notification ducking the music.
    LaunchedEffect(engine, connected) {
        var ducked = false
        while (true) {
            val eng = engine
            val talking = eng != null && connected && (
                eng.playbackLevel() > 0.02f ||
                    System.currentTimeMillis() - eng.lastUserSpeechMillis() < 1500L ||
                    System.currentTimeMillis() - eng.lastResponseAudioMillis() < 1500L
                )
            if (talking != ducked) {
                ducked = talking
                youTubeBrowserController.setDucked(ducked)
            }
            kotlinx.coroutines.delay(300)
        }
    }
    // 0.2.34: the last crash, read once at startup from the file CrashLog
    // keeps — the 0.2.33 phone test played 12 s then the app closed, and the
    // diagnostics said nothing about why. Read-only here (a new crash
    // overwrites the file, read next start).
    val lastCrash = remember { readLastCrash(context.applicationContext) ?: "none" }
    var videoQueue by remember { mutableStateOf<List<YouTubeVideo>>(emptyList()) }
    var queueIndex by remember { mutableStateOf(-1) }
    // The version list a search returns ("কোনটা শুনবেন?") — tap one, or
    // answer by voice; the pick opens the browser.
    var versionChoices by remember { mutableStateOf<List<YouTubeVideo>?>(null) }

    fun closeYouTubePlayer() {
        youTubeIssue = null
        browserVideoId = null
        browserPageUrl = null
        // The window opens full again next time — the old local player state
        // reset the same way when the player left the tree.
        browserSmall = false
    }

    /**
     * 0.2.39: one place that changes the browser size — the manual resize
     * button and the voice minimize/maximize commands both go through here.
     * Going small also drops the playback quality (the small window
     * stuttered because it decoded full quality); going full lets YouTube
     * pick the quality again.
     */
    fun setBrowserSmall(small: Boolean) {
        browserSmall = small
        if (small) youTubeBrowserController.setSmallQuality()
        else youTubeBrowserController.restoreQuality()
    }

    // Noor diagnostics are metadata-only; never attach audio or transcript text.
    val reportNoorDiagnostic: (String, String) -> Unit = { eventName, target ->
        scope.launch {
            val client = NoorLinkClient(context.applicationContext)
            val token = client.savedToken()
            if (token != null) runCatching {
                client.report(token, listOf(
                    org.json.JSONObject().put("kind", "diagnostics")
                        .put("event", eventName).put("target", target.take(180))
                ))
            }
        }
    }
    /** Plays a video picked from a card, from the queue (next / previous), or by voice. */
    fun playYouTubeVideo(video: YouTubeVideo) {
        youTubeIssue = null
        versionChoices = null
        browserPageUrl = null
        if (officialYouTubeWatchUrl(video.videoId) != null) {
            queueIndex = videoQueue.indexOfFirst { it.videoId == video.videoId }
            browserVideoId = video.videoId
            reportNoorDiagnostic("youtube_open", "video")
        } else {
            youTubeIssue = YouTubePlaybackIssue(video.videoId, "invalid videoId")
            reportNoorDiagnostic("youtube_error", "invalid_video_id")
        }
    }

    /** Opens a web page in the in-app browser (0.2.38: search, GitHub, any site). */
    fun openBrowserPage(url: String) {
        youTubeIssue = null
        versionChoices = null
        browserVideoId = null
        browserPageUrl = url
        reportNoorDiagnostic("browser_open", "url")
        // Already open: navigate in place instead of reopening. Closed: the
        // player opens with this URL and the load does nothing.
        youTubeBrowserController.loadUrl(url)
    }

    // 0.0.114: link-audio diagnostics to Noor + visible-browser extraction.
    com.sojibhuiya.jarves.intelligence.LinkAudio.diagnosticsSink = { detail ->
        scope.launch {
            val client = NoorLinkClient(context.applicationContext)
            val token = client.savedToken()
            if (token != null) runCatching {
                client.report(token, listOf(
                    org.json.JSONObject().put("kind", "diagnostics")
                        .put("event", "link_audio").put("message", detail.take(3500))
                ))
            }
        }
    }
    // 0.0.118: logged-in WebView extraction removed for safety.
    com.sojibhuiya.jarves.intelligence.LinkAudio.visibleExtractor = null

    fun playQueueIndex(index: Int) {
        val videos = videoQueue
        if (videos.isEmpty()) return
        playYouTubeVideo(videos[(index + videos.size) % videos.size])
    }

    // ---- Chats: conversations live in their own store; only ids are held in the UI layer.
    val conversationRepository = remember { ConversationModule.repository(context) }
    var conversations by remember { mutableStateOf<List<Conversation>>(emptyList()) }
    var activeConversationId by remember { mutableStateOf<String?>(null) }
    var conversationsReady by remember { mutableStateOf(false) }
    val noorPendingMessages = remember { mutableStateListOf<NoorMessage>() }
    val noorPendingReports = remember { mutableStateListOf<org.json.JSONObject>() }
    val noorHandledIds = remember { mutableSetOf<String>() }
    var selectedConversationId by remember { mutableStateOf<String?>(null) }

    // ---- Projects (0.2.43): named groups of conversations, stored in DataStore like chats.
    val projectRepository = remember { ProjectModule.repository(context) }
    var projects by remember { mutableStateOf<List<Project>>(emptyList()) }
    var selectedProjectId by remember { mutableStateOf<String?>(null) }
    var projectCreateDialogOpen by remember { mutableStateOf(false) }
    val userBuffer = remember { StringBuilder() }
    val assistantBuffer = remember { StringBuilder() }
    var activeNoorMessageId by remember { mutableStateOf<String?>(null) }
    val noorAssistantBuffer = remember { StringBuilder() }
    // Web sources returned by Google Search grounding for the current assistant turn.
    var pendingSources by remember { mutableStateOf<List<ChatSource>>(emptyList()) }
    var flushJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    // 0.0.135: WhatsApp command waiting for a number (unknown recipient).
    var pendingWhatsAppSend by remember {
        mutableStateOf<com.sojibhuiya.jarves.whatsapp.WhatsAppCommand.Send?>(null)
    }
    // 0.0.136: several contacts matched the spoken name; he picks one and
    // the pending send keeps its recipient+message across turns.
    var pendingWhatsAppCandidates by remember {
        mutableStateOf<List<com.sojibhuiya.jarves.whatsapp.WhatsAppContactMatch>>(emptyList())
    }
    var whatsAppRetryAfterContactsPermission by remember {
        mutableStateOf<(() -> Unit)?>(null)
    }
    val contactsPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val retry = whatsAppRetryAfterContactsPermission
        whatsAppRetryAfterContactsPermission = null
        // The retry uses searchedContacts=true, so it skips the permission
        // request and falls back to real WhatsApp lists when access is denied.
        if (granted || pendingWhatsAppSend != null) retry?.invoke()
    }
    var whatsAppDebounceJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    // 0.0.138: dedupe — the same command/report must not fire x3 (2026-12-29
    // screenshot: three near-identical chat-list answers in a row).
    var lastWhatsAppCommandKey by remember { mutableStateOf("") }
    var lastWhatsAppCommandAt by remember { mutableStateOf(0L) }
    var lastWhatsAppReport by remember { mutableStateOf("") }
    var lastWhatsAppReportAt by remember { mutableStateOf(0L) }
    // 0.0.143: last dictated number / last read chat, for follow-ups like
    // "WhatsApp এ ঢুকে দেখো এটার কি নাম লেখা আছে" / "পুরাতন যা আছে পড়ো".
    var lastWhatsAppPhone by remember { mutableStateOf("") }
    var lastWhatsAppChatName by remember { mutableStateOf("") }

    // Android Back: walk back up the screen stack. (0.2.48: the drawer is
    // gone, so there is no drawer to close first.)
    BackHandler(
        enabled = screen != JarvesNavigation.HOME ||
            (screen == JarvesNavigation.CHATS && selectedConversationId != null) ||
            screen == JarvesNavigation.PROJECTS
    ) {
        when {
            screen == JarvesNavigation.CHATS && selectedConversationId != null -> {
                // 0.2.46: back from a chat inside a project returns to that
                // project's chat list — a general chat just closes to the list.
                val projectId = projectIdOfOpenChat(conversations, selectedConversationId)
                selectedConversationId = null
                if (projectId != null) {
                    selectedProjectId = projectId
                    screen = JarvesNavigation.PROJECTS
                }
            }
            screen == JarvesNavigation.PROJECTS && selectedProjectId != null ->
                selectedProjectId = null
            screen == JarvesNavigation.API_PROVIDERS ||
                screen == JarvesNavigation.PLUGINS ||
                screen == JarvesNavigation.SKILLS -> returnFromSettingsChild()
            screen == JarvesNavigation.PROJECTS -> returnFromSettingsChild()
            else -> screen = JarvesNavigation.HOME
        }
    }

    suspend fun reloadProviders() {
        when (val loaded = repository.load()) {
            is ApiProviderResult.Success -> providers = loaded.records
            else -> Unit // keep the previous list; storage errors surface in the providers screen
        }
        providersLoaded = true
    }

    /** Persists a finished turn into the active conversation (transcripts are no longer shown). */
    fun flushTranscript(fromUser: Boolean) {
        val buffer = if (fromUser) userBuffer else assistantBuffer
        val text = buffer.toString().trim()
        buffer.setLength(0)
        if (text.isEmpty()) return
        val conversationId = activeConversationId ?: return
        val sources = if (fromUser) emptyList() else pendingSources
        if (!fromUser) pendingSources = emptyList()
        scope.launch {
            val last = conversations.firstOrNull { it.id == conversationId }?.messages?.lastOrNull()
            if (last == null || last.text != text || last.fromUser != fromUser) {
                conversationRepository.appendMessage(conversationId, text, fromUser, sources)?.let { conversations = it }
            }
        }
    }

    /**
     * 0.2.47: moved above [onTranscriptChunk] — the silence-command path
     * stops the session from inside the transcript callback, and Kotlin
     * local functions cannot be called before their declaration.
     */
    fun stopLive(initiator: CloseInitiator) {
        // Also invalidate a credential/start coroutine which has not created its engine yet.
        liveSessionGeneration++
        val live = engine
        if (live == null) {
            connecting = false
            LiveSessionService.stop(context.applicationContext)
            pendingChatText = null
            return
        }
        live.stop(initiator)
        if (engine === live) lastEndDiagnostics = live.endDiagnostics()
        status = "ভয়েস সেশন বন্ধ হয়েছে।"
        engine = null
        connected = false
        connecting = false
        LiveSessionService.stop(context.applicationContext)
        // 0.2.47: a stopped session drops the queued chat text — the message
        // itself is already saved in the conversation, so nothing is lost.
        pendingChatText = null
    }

    /** Shared deterministic HOME actions for spoken and typed commands. */
    fun handleHomeCommand(command: HomeCommand) {
        when (command) {
            HomeCommand.OPEN_CHAT -> {
                // 0.0.127: do NOT stop the live session. 0.0.126 stopped it here, so
                // opening chat disconnected and the close command could never be heard
                // (no wake listener runs on core Home). The command is already
                // intercepted before the model answers it.
                screen = JarvesNavigation.HOME
                homePopup = HomePopup.CHAT
                wakeListenerRef?.stop()
                status = "চ্যাটবক্স খুলেছি।"
            }
            HomeCommand.HIDE_CHAT -> {
                chatMicActive = false
                homePopup = HomePopup.NONE
                screen = JarvesNavigation.HOME
                status = "চ্যাটবক্স বন্ধ করেছি।"
            }
            HomeCommand.OPEN_SETTINGS -> {
                // 0.0.127: keep live connected in Settings too, so "settings বন্ধ করো"
                // is heard. Stopping here was why he had to exit by hand to reconnect.
                chatMicActive = false
                homePopup = HomePopup.NONE
                settingsChildReturnToSettings = false
                screen = JarvesNavigation.SETTINGS
                wakeListenerRef?.stop()
                status = "Settings খুলেছি।"
            }
            HomeCommand.CLOSE_SETTINGS -> {
                settingsChildReturnToSettings = false
                screen = JarvesNavigation.HOME
                status = "Settings বন্ধ করেছি।"
            }
            HomeCommand.SLEEP -> {
                homeSleepRequested = true
                wakeListenerAvailable = true
                chatMicActive = false
                homePopup = HomePopup.NONE
                screen = JarvesNavigation.HOME
                wakeListenerRef?.stop()
                // Change the state before stopping the engine: an ENDED callback must not turn
                // an explicit sleep back into LISTENING.
                wakeMachine.onAppExited()
                refreshWakeState()
                stopLive(CloseInitiator.USER_STOP)
                LiveSessionService.stop(context.applicationContext)
                status = "${assistantNameInput.ifBlank { "Maya" }} ঘুমে — Hello ${assistantNameInput.ifBlank { "Maya" }} বললেই জাগবে।"
            }
        }
        // 0.0.130: truthful confirmation he can SEE on every screen —
        // the status line is not shown inside Settings, so opening it
        // looked silent. The model turn is suppressed; this is the reply.
        runCatching {
            android.widget.Toast.makeText(context, status, android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    /** A voice confirmation which does not invent a chat message or a WhatsApp result. */
    fun showVoiceStatus(text: String) {
        status = text
        runCatching {
            android.widget.Toast.makeText(context, text, android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    /** Shared deterministic voice actions for live speech, wake-word speech and typed chat. */
    fun handleVoiceCommand(command: VoiceCommand) {
        when (command) {
            is VoiceCommand.OpenDestination -> {
                when (command.destination) {
                    VoiceDestination.CHAT_BOX -> handleHomeCommand(HomeCommand.OPEN_CHAT)
                    VoiceDestination.SETTINGS -> handleHomeCommand(HomeCommand.OPEN_SETTINGS)
                    VoiceDestination.PLUGINS -> {
                        settingsChildReturnToSettings = screen == JarvesNavigation.SETTINGS
                        homePopup = HomePopup.NONE
                        screen = JarvesNavigation.PLUGINS
                        showVoiceStatus("Plugins খুলেছি।")
                    }
                    VoiceDestination.SKILLS -> {
                        settingsChildReturnToSettings = screen == JarvesNavigation.SETTINGS
                        homePopup = HomePopup.NONE
                        screen = JarvesNavigation.SKILLS
                        showVoiceStatus("Skills খুলেছি।")
                    }
                    VoiceDestination.API_KEYS -> {
                        settingsChildReturnToSettings = screen == JarvesNavigation.SETTINGS
                        homePopup = HomePopup.NONE
                        screen = JarvesNavigation.API_PROVIDERS
                        showVoiceStatus("API Keys খুলেছি।")
                    }
                    VoiceDestination.CHATS -> {
                        selectedConversationId = null
                        settingsChildReturnToSettings = false
                        homePopup = HomePopup.NONE
                        screen = JarvesNavigation.CHATS
                        showVoiceStatus("Chats খুলেছি।")
                    }
                    VoiceDestination.PROJECTS -> {
                        selectedProjectId = null
                        settingsChildReturnToSettings = false
                        homePopup = HomePopup.NONE
                        screen = JarvesNavigation.PROJECTS
                        showVoiceStatus("Projects খুলেছি।")
                    }
                    VoiceDestination.MEMORY -> {
                        settingsChildReturnToSettings = false
                        homePopup = HomePopup.NONE
                        screen = JarvesNavigation.MEMORY
                        showVoiceStatus("Memory খুলেছি।")
                    }
                }
            }
            is VoiceCommand.CloseDestination -> {
                when (command.destination) {
                    VoiceDestination.CHAT_BOX -> handleHomeCommand(HomeCommand.HIDE_CHAT)
                    VoiceDestination.SETTINGS -> handleHomeCommand(HomeCommand.CLOSE_SETTINGS)
                    else -> {
                        if (settingsChildReturnToSettings || screen == JarvesNavigation.SETTINGS) {
                            returnFromSettingsChild()
                        } else {
                            screen = JarvesNavigation.HOME
                        }
                        showVoiceStatus("বন্ধ করেছি।")
                    }
                }
            }
            is VoiceCommand.SetPluginEnabled -> {
                if (command.pluginId == PluginRegistry.ID_BUILT_IN) {
                    showVoiceStatus("Jarves-এর built-in tools সবসময় চালু।")
                    return
                }
                val next = if (command.enabled) enabledPluginIds + command.pluginId
                else enabledPluginIds - command.pluginId
                enabledPluginIds = next
                val name = PluginRegistry.pluginById(command.pluginId)?.nameBn ?: command.pluginId
                showVoiceStatus("$name ${if (command.enabled) "চালু" else "বন্ধ"} করা হয়েছে।")
                scope.launch {
                    context.jarvesDataStore.edit {
                        it[PrefKeys.PLUGIN_ENABLED_IDS] = next.joinToString(",")
                    }
                }
            }
            is VoiceCommand.SetSkillEnabled -> {
                val next = if (command.enabled) enabledSkillIds + command.skillId
                else enabledSkillIds - command.skillId
                enabledSkillIds = next
                val name = SkillRegistry.allSkills().firstOrNull { it.id == command.skillId }?.nameBn
                    ?: command.skillId
                showVoiceStatus("$name ${if (command.enabled) "চালু" else "বন্ধ"} করা হয়েছে।")
                scope.launch {
                    context.jarvesDataStore.edit {
                        it[PrefKeys.SKILL_ENABLED_IDS] = next.joinToString(",")
                    }
                }
            }
            VoiceCommand.CheckVersion -> {
                val current = appReader.installedVersion()
                showVoiceStatus("এখনকার version: ${current.name} (versionCode ${current.code})।")
            }
            VoiceCommand.CheckUpdate -> scope.launch {
                val result = runUpdateCheck()
                showVoiceStatus(result)
            }
            VoiceCommand.InstallUpdate -> scope.launch {
                val result = runSelfUpdate()
                showVoiceStatus(result)
            }
            VoiceCommand.ForbiddenApiKeyAction -> {
                // Do not offer a delete/edit control or call the credential repository.
                showVoiceStatus("API Keys-এর জন্য voice edit/delete নিয়ন্ত্রণ নেই।")
            }
        }
    }

    /** Parse the additional app commands without changing the existing Home parser contract. */
    fun parseVoiceCommand(raw: String): VoiceCommand? =
        VoiceCommandParser.parse(raw, assistantNameInput)

    /** One entry point for every deterministic app command, shared by all input methods. */
    fun handleAppCommand(raw: String): Boolean {
        // The new parser knows chat-list destinations too; running it first prevents
        // the older generic "chat" matcher from opening the chat box by mistake.
        parseVoiceCommand(raw)?.let {
            handleVoiceCommand(it)
            return true
        }
        HomeCommandParser.parse(
            raw, assistantNameInput, homePopup == HomePopup.CHAT,
            screen == JarvesNavigation.SETTINGS
        )?.let {
            handleHomeCommand(it)
            return true
        }
        return false
    }


    /** 0.0.135: saved WhatsApp name->number map (asked once, remembered). */
    fun whatsAppSavedNumber(name: String): String? {
        val prefs = context.getSharedPreferences("jarves_whatsapp_contacts", Context.MODE_PRIVATE)
        return prefs.getString(name.trim().lowercase(), null)
            ?: prefs.getString(name.trim().lowercase().removeSuffix(" ভাই").removeSuffix(" আপু"), null)
    }

    fun whatsAppSaveNumber(name: String, number: String) {
        context.getSharedPreferences("jarves_whatsapp_contacts", Context.MODE_PRIVATE)
            .edit().putString(name.trim().lowercase(), number).apply()
    }

    /** 0.0.135: truthful WhatsApp result on screen + in chat (model turn suppressed). */
    fun whatsAppReport(text: String) {
        val nowMs = System.currentTimeMillis()
        if (text == lastWhatsAppReport && nowMs - lastWhatsAppReportAt < 15_000L) return
        lastWhatsAppReport = text
        lastWhatsAppReportAt = nowMs
        status = text
        runCatching {
            android.widget.Toast.makeText(context, text, android.widget.Toast.LENGTH_LONG).show()
        }
        val conversationId = activeConversationId
        if (conversationId != null) {
            scope.launch {
                conversationRepository.appendMessage(conversationId, text, fromUser = false)
                    ?.let { conversations = it }
            }
        }
    }

    /**
     * 0.0.138: his chosen interim route — Maya herself opens his WhatsApp
     * app, the dictated text sits in that chat's box, and Maya presses
     * send herself (accessibility). The linked-device server stays as
     * fallback for incoming/chat-list only. Success is reported only when
     * the send click happened and the box cleared; otherwise she says
     * honestly that the text was placed but send is unconfirmed.
     */
    fun whatsAppSendNow(
        command: com.sojibhuiya.jarves.whatsapp.WhatsAppCommand.Send,
        number: String
    ) {
        pendingWhatsAppSend = null
        pendingWhatsAppCandidates = emptyList()
        val outgoingMessage = if (command.voiceNote) {
            com.sojibhuiya.jarves.whatsapp.WhatsAppMessageText.composeVoiceNote(
                command.message,
                assistantName = assistantNameInput.ifBlank { "Maya" }
            )
        } else {
            com.sojibhuiya.jarves.whatsapp.WhatsAppMessageText.compose(
                command.message,
                assistantName = assistantNameInput.ifBlank { "Maya" }
            )
        }
        if (command.voiceNote) {
            val appIntent = com.sojibhuiya.jarves.whatsapp.WhatsAppAppIntent
            if (!appIntent.isAccessibilityEnabled(context)) {
                pendingWhatsAppSend = command
                whatsAppReport(
                    "একবার শুধু এইটা চালু করতে হবে, তাহলে আমিই WhatsApp খুলে send চাপতে পারবো। " +
                        "যে screen খুললাম সেখানে Jarves-এ চাপ দিয়ে Use Jarves / Allow চালু করো, " +
                        "তারপর ফিরে এসে আবার বলো।"
                )
                runCatching { context.startActivity(appIntent.accessibilitySettingsIntent()) }
                return
            }
            // Voice notes retain the existing Cartesia + linked-device transport;
            // the transcript is composed exactly like a written message.
            scope.launch {
                try {
                    com.sojibhuiya.jarves.whatsapp.WhatsAppClient(context.applicationContext)
                        .sendVoiceNote(number, outgoingMessage)
                    whatsAppReport("${command.recipient}কে voice note পাঠিয়ে দিয়েছি।")
                } catch (error: Exception) {
                    whatsAppReport("Voice note পাঠানো যায়নি: ${error.message ?: "অজানা সমস্যা"}।")
                }
            }
            return
        }
        val appIntent = com.sojibhuiya.jarves.whatsapp.WhatsAppAppIntent
        if (!appIntent.isAccessibilityEnabled(context)) {
            // One-time step, said plainly; she opens the right screen and
            // keeps the pending send so returning here can retry.
            pendingWhatsAppSend = command
            whatsAppReport(
                "একবার শুধু এইটা চালু করতে হবে, তাহলে আমিই WhatsApp খুলে send চাপতে পারবো। " +
                    "যে screen খুললাম সেখানে Jarves-এ চাপ দিয়ে Use Jarves / Allow চালু করো, " +
                    "তারপর ফিরে এসে আবার বলো।"
            )
            runCatching { context.startActivity(appIntent.accessibilitySettingsIntent()) }
            return
        }
        whatsAppReport("${command.recipient}র WhatsApp খুলছি, আমিই পাঠিয়ে দিচ্ছি।")
        com.sojibhuiya.jarves.whatsapp.JarvesAccessibilityService.arm(outgoingMessage) { sent ->
            scope.launch {
                // Come back to Jarves either way and report truthfully.
                runCatching {
                    context.startActivity(
                        android.content.Intent(context, MainActivity::class.java)
                            .addFlags(
                                android.content.Intent.FLAG_ACTIVITY_NEW_TASK or
                                    android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP
                            )
                    )
                }
                whatsAppReport(
                    if (sent)
                        "${command.recipient}কে WhatsApp-এ পাঠিয়ে দিয়েছি: \"$outgoingMessage\""
                    else
                        "${command.recipient}র chat-এ লেখাটা বসিয়েছিলাম, কিন্তু send হয়েছে কিনা " +
                            "নিশ্চিত হতে পারিনি। একবার WhatsApp-এ দেখে নাও।"
                )
            }
        }
        val opened = runCatching {
            context.startActivity(appIntent.buildIntent(number, outgoingMessage))
        }.isSuccess
        if (!opened) {
            com.sojibhuiya.jarves.whatsapp.JarvesAccessibilityService.disarm()
            whatsAppReport("তোমার ফোনে WhatsApp appটা খুলতে পারলাম না, তাই পাঠানো হয়নি।")
            return
        }
        // Watchdog: if the accessibility service never confirms within
        // 25s, say so honestly instead of claiming sent.
        scope.launch {
            delay(25_000)
            if (com.sojibhuiya.jarves.whatsapp.JarvesAccessibilityService.pendingMessage ==
                outgoingMessage
            ) {
                com.sojibhuiya.jarves.whatsapp.JarvesAccessibilityService.disarm()
                whatsAppReport(
                    "${command.recipient}র chat-এ লেখাটা বসিয়েছিলাম, কিন্তু send হয়েছে কিনা " +
                        "নিশ্চিত হতে পারিনি। একবার WhatsApp-এ দেখে নাও।"
                )
            }
        }
    }

    /**
     * Resolve by actual lists, in this order (0.0.142, Sojeeb's rule): WhatsApp
     * chat list FIRST (existing chats carry distinguishing context), then phone
     * contacts, WhatsApp contacts, WhatsApp search, new-chat, then call metadata.
     * A single strong
     * match may proceed. Every multiple/weak match set waits for an explicit
     * numbered choice; no saved number can silently break that ambiguity.
     */
    fun whatsAppResolveAndSend(
        command: com.sojibhuiya.jarves.whatsapp.WhatsAppCommand.Send,
        searchedContacts: Boolean = false
    ) {
        if (com.sojibhuiya.jarves.whatsapp.WhatsAppMessageText
                .isAssistantRecipient(command.recipient)
        ) {
            pendingWhatsAppSend = null
            pendingWhatsAppCandidates = emptyList()
            whatsAppReport("Recipient হিসাবে Maya/মায়া নয়। আসল contact-এর নাম বলো।")
            return
        }
        command.phone?.let {
            whatsAppSendNow(command, it)
            return
        }
        pendingWhatsAppSend = command
        pendingWhatsAppCandidates = emptyList()
        // 0.0.142: truthful status first — searching, not sent.
        whatsAppReport("${command.recipient}কে WhatsApp chat list-এ খুঁজছি, একটু দাঁড়াও।")
        scope.launch {
            val client = com.sojibhuiya.jarves.whatsapp.WhatsAppClient(context.applicationContext)
            val unsynced = mutableListOf<String>()
            val unavailable = mutableListOf<String>()

            fun accept(
                source: String,
                synced: Boolean,
                matches: List<com.sojibhuiya.jarves.whatsapp.WhatsAppContactMatch>
            ): Boolean {
                if (!synced) unsynced += source
                val strong = com.sojibhuiya.jarves.whatsapp.WhatsAppNameMatching
                    .filterStrongMatches(matches, command.recipient)
                if (matches.size == 1 && strong.size == 1) {
                    val match = matches[0]
                    if (match.number.isNotBlank()) {
                        whatsAppSaveNumber(command.recipient, match.number)
                        whatsAppSendNow(command, match.number)
                    } else if (match.jid.isNotBlank()) {
                        // @lid chat with no phone number yet: server send.
                        scope.launch {
                            runCatching {
                                com.sojibhuiya.jarves.whatsapp
                                    .WhatsAppClient(context.applicationContext)
                                    .sendMessage(
                                        match.jid,
                                        com.sojibhuiya.jarves.whatsapp.WhatsAppMessageText
                                            .compose(
                                                command.message,
                                                assistantName = assistantNameInput
                                                    .ifBlank { "Maya" }
                                            )
                                    )
                            }.onSuccess {
                                pendingWhatsAppSend = null
                                whatsAppReport("${command.recipient}কে WhatsApp-এ পাঠিয়ে দিয়েছি।")
                            }.onFailure {
                                whatsAppReport(
                                    "পাঠানো যায়নি: ${it.message ?: "server সাড়া দেয়নি"}।"
                                )
                            }
                        }
                    }
                    return true
                }
                if (matches.isNotEmpty()) {
                    // Even one strong match out of several raw matches is not
                    // an automatic choice. Show the narrowed list and wait.
                    val candidates = strong.ifEmpty { matches }
                    pendingWhatsAppCandidates = candidates
                    val list = candidates.mapIndexed { index, match ->
                        "${index + 1}. ${match.name} (…${match.number.takeLast(4)})"
                    }.joinToString("\n")
                    whatsAppReport(
                        "${command.recipient} নামের সম্ভাব্য contact পেয়েছি। " +
                            "তালিকা থেকে নম্বরটি (১, ২ …) বলো:\n$list"
                    )
                    return true
                }
                return false
            }

            fun failed(source: String) {
                unavailable += source
            }

            // Whole-list endpoints (chats/contacts/new-chat/calls) must be
            // narrowed to this name before accept() judges ambiguity.
            fun acceptFiltered(
                source: String,
                synced: Boolean,
                all: List<com.sojibhuiya.jarves.whatsapp.WhatsAppContactMatch>
            ): Boolean = accept(
                source, synced,
                com.sojibhuiya.jarves.whatsapp.WhatsAppNameMatching
                    .filterStrongMatches(all, command.recipient)
            )

            // 0.0.143: Personal Note is his own self chat. If the saved
            // WhatsApp phone is known, send there directly; the chat
            // directory also carries it as a self entry now.
            val recipientNorm = com.sojibhuiya.jarves.whatsapp.WhatsAppNameMatching
                .normalize(command.recipient)
            if (recipientNorm in setOf(
                    "personal note", "পার্সোনাল নোট", "পারসোনাল নোট", "message yourself"
                )
            ) {
                val own = runCatching {
                    context.jarvesDataStore.data.first()[
                        com.sojibhuiya.jarves.storage.PrefKeys.WHATSAPP_PHONE]
                }.getOrNull()?.filter { it.isDigit() }.orEmpty()
                val ownNormalized = com.sojibhuiya.jarves.whatsapp.WhatsAppNameMatching
                    .normalizePhone(own)
                if (ownNormalized != null) {
                    whatsAppSaveNumber(command.recipient, ownNormalized)
                    whatsAppSendNow(command, ownNormalized)
                    return@launch
                }
            }

            // 1. WhatsApp chat list FIRST (0.0.142): an existing chat with
            // this name is the person he means; several same-name chats
            // wait for his numbered choice, never an auto-send.
            val chats = runCatching { client.chatDirectory() }.getOrNull()
            if (chats == null) failed("WhatsApp chat list")
            else if (acceptFiltered("WhatsApp chat list", chats.first, chats.second)) return@launch

            // 2. Phone contact list (local, no network). The one-time
            // permission ask happens only after the chat list missed.
            val hasContactsPermission = com.sojibhuiya.jarves.whatsapp.WhatsAppPhoneContacts
                .hasPermission(context)
            if (!searchedContacts && !hasContactsPermission) {
                whatsAppRetryAfterContactsPermission = {
                    whatsAppResolveAndSend(command, searchedContacts = true)
                }
                whatsAppReport(
                    "Chat list-এ ${command.recipient}কে পাইনি। ফোনের contacts দেখার " +
                        "অনুমতিটা Allow করো, ওখানে খুঁজে দেখি।"
                )
                contactsPermission.launch(android.Manifest.permission.READ_CONTACTS)
                return@launch
            }
            val phoneMatches = if (hasContactsPermission) {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    com.sojibhuiya.jarves.whatsapp.WhatsAppPhoneContacts
                        .search(context.applicationContext, command.recipient)
                }
            } else {
                emptyList()
            }
            if (accept("phone contacts", hasContactsPermission, phoneMatches)) return@launch

            // 3. Linked WhatsApp contact list.
            val contacts = runCatching { client.contactList() }.getOrNull()
            if (contacts == null) failed("WhatsApp contacts")
            else if (acceptFiltered("WhatsApp contacts", contacts.first, contacts.second)) return@launch

            // 4. WhatsApp search. The older deployed server may only have
            // /lookup, so retain that as a compatibility fallback.
            val search = runCatching { client.searchByName(command.recipient) }.getOrNull()
            if (search != null) {
                if (accept("WhatsApp search", search.first, search.second)) return@launch
            } else {
                failed("WhatsApp search")
                val legacy = runCatching { client.lookupByName(command.recipient) }.getOrNull()
                if (legacy != null && accept("WhatsApp search", true, legacy)) return@launch
                else if (legacy == null) failed("WhatsApp lookup")
            }

            // 5. New-chat candidates from the linked directory.
            val newChats = runCatching { client.newChatList() }.getOrNull()
            if (newChats == null) failed("WhatsApp new-chat")
            else if (acceptFiltered("WhatsApp new-chat", newChats.first, newChats.second)) return@launch

            // 6. Call metadata, only when Baileys actually supplied it.
            val calls = runCatching { client.callList() }.getOrNull()
            if (calls == null) failed("WhatsApp calls")
            else if (acceptFiltered("WhatsApp calls", calls.first, calls.second)) return@launch

            // A previously explicit saved mapping is a fallback only after all
            // lists missed. It never overrides a pending ambiguity.
            val saved = whatsAppSavedNumber(command.recipient)
            if (saved != null) {
                whatsAppSendNow(command, saved)
                return@launch
            }
            val state = when {
                unavailable.isNotEmpty() -> "কিছু list পাওয়া যায়নি (${unavailable.joinToString(", ")})। "
                unsynced.isNotEmpty() -> "কিছু list এখনো sync হয়নি (${unsynced.joinToString(", ")})। "
                else -> "সব list খোঁজা হয়েছে, কিন্তু নামটা মেলেনি। "
            }
            whatsAppReport(
                state + "${command.recipient}র আসল contact-এর নাম আবার বলো; " +
                    "মেসেজটা মনে রেখেছি।"
            )
        }
    }

    /**
     * 0.0.135/0.0.136: deterministic WhatsApp routing. Returns true when the
     * utterance was a WhatsApp command or a follow-up to a pending send
     * (handled in code, model must not refuse it or lose the context).
     */
    fun handleWhatsAppCommand(raw: String): Boolean {
        val parser = com.sojibhuiya.jarves.whatsapp.WhatsAppCommandParser
        // Plain open wins even over a pending send. Clear all recipient/message/
        // accessibility state before the normal OpenApp branch opens WhatsApp.
        val plainOpen = parser.parse(raw, whatsappConnected = true)
        val pending = if (plainOpen is com.sojibhuiya.jarves.whatsapp.WhatsAppCommand.OpenApp) {
            pendingWhatsAppSend = null
            pendingWhatsAppCandidates = emptyList()
            whatsAppRetryAfterContactsPermission = null
            com.sojibhuiya.jarves.whatsapp.JarvesAccessibilityService.disarm()
            null
        } else {
            pendingWhatsAppSend
        }
        if (pending != null) {
            // He picked one of several same-name contacts.
            val candidates = pendingWhatsAppCandidates
            if (candidates.isNotEmpty()) {
                val trimmed = raw.trim()
                val cancel = trimmed.contains("বাদ") || trimmed.contains("থাক") ||
                    (trimmed.length <= 12 && trimmed.contains("না"))
                if (cancel) {
                    pendingWhatsAppSend = null
                    pendingWhatsAppCandidates = emptyList()
                    whatsAppReport("ঠিক আছে, WhatsApp মেসেজটা পাঠাচ্ছি না।")
                    return true
                }
                // Never infer a choice from a name or a partial match here.
                // Sojeeb must explicitly pick a numbered row.
                val chosen = com.sojibhuiya.jarves.whatsapp.WhatsAppNameMatching
                    .explicitCandidateChoice(raw, candidates)
                if (chosen != null) {
                    whatsAppSaveNumber(pending.recipient, chosen.number)
                    whatsAppSendNow(pending, chosen.number)
                    return true
                }
                whatsAppReport(
                    "আগে পাওয়া তালিকা থেকে ১, ২ … এর মতো নম্বরটি বলো; " +
                        "আমি নিজে contact বেছে নেব না।"
                )
                return true
            }
            // 0.0.139: pending message with unclear name ("হাই মেসেজ
            // পাঠাও") — his next short utterance is the name; keep message.
            if (pending.recipient.isBlank()) {
                val name = raw.trim().trimEnd('।', '.')
                    .replace(Regex("""^(ওই|এই)\s+"""), "")
                    .replace(Regex("""(কে|রে)$"""), "").trim()
                if (com.sojibhuiya.jarves.whatsapp.WhatsAppMessageText
                        .isAssistantRecipient(name)
                ) {
                    pendingWhatsAppSend = null
                    pendingWhatsAppCandidates = emptyList()
                    whatsAppReport("Recipient হিসাবে Maya/মায়া নয়। আসল contact-এর নাম বলো।")
                    return true
                }
                val cancel = name.contains("বাদ") || name.contains("থাক") ||
                    (name.length <= 12 && name.contains("না"))
                if (cancel) {
                    pendingWhatsAppSend = null
                    pendingWhatsAppCandidates = emptyList()
                    whatsAppReport("ঠিক আছে, WhatsApp মেসেজটা পাঠাচ্ছি না।")
                    return true
                }
                if (name.isNotBlank() && name.split(Regex("""\s+""")).size <= 4 &&
                    !parser.mentionsWhatsApp(name)
                ) {
                    whatsAppResolveAndSend(pending.copy(recipient = name))
                    return true
                }
                whatsAppReport("কাকে পাঠাবো? শুধু নামটা বলো, মেসেজ \"${pending.message}\" মনে রেখেছি।")
                return true
            }
            val number = parser.extractPhone(raw)
            if (number != null) {
                whatsAppSaveNumber(pending.recipient, number)
                whatsAppSendNow(pending, number)
                return true
            }
            val trimmed = raw.trim()
            if (trimmed.contains("বাদ") || trimmed.contains("থাক") ||
                (trimmed.length <= 12 && trimmed.contains("না"))
            ) {
                pendingWhatsAppSend = null
                pendingWhatsAppCandidates = emptyList()
                whatsAppReport("ঠিক আছে, WhatsApp মেসেজটা পাঠাচ্ছি না।")
                return true
            }
            // 0.0.136: follow-ups like "tamim vai", "নাম্বার দেওয়া আছে তুমি
            // হোয়াটসঅ্যাপ চেক করো তাহলেই তো খুইজা পাও", "WhatsApp চ্যাটে যাও
            // চ্যাটে গিয়ে দেখো" keep the pending send and search again —
            // never reset to "কাকে কি পাঠাবো বুঝতে পারিনি".
            val searchHints = listOf(
                "চেক", "খুঁজ", "খুইজ", "দেখো", "দেওয়া আছে", "দেয়া আছে",
                "চ্যাট", "check", "chat", "khuj", "dekho"
            )
            val nameOnly = com.sojibhuiya.jarves.whatsapp.WhatsAppNameMatching
                .variants(pending.recipient)
                .any { it == com.sojibhuiya.jarves.whatsapp.WhatsAppNameMatching.normalize(raw) }
            if (parser.mentionsWhatsApp(raw) || searchHints.any { raw.contains(it, true) } ||
                nameOnly
            ) {
                whatsAppReport("${pending.recipient}র নম্বরটা খুঁজছি, একটু দাঁড়াও।")
                whatsAppResolveAndSend(pending, searchedContacts = true)
                return true
            }
        }
        val connected = com.sojibhuiya.jarves.plugins.PluginRegistry.ID_WHATSAPP in connectedPluginIds
        val enabled = com.sojibhuiya.jarves.plugins.PluginRegistry.ID_WHATSAPP in enabledPluginIds
        // 0.0.138: sending goes through his own WhatsApp app, so a send
        // order routes even without the linked-device link and without
        // the word WhatsApp ("তামিম ভাইরে মেসেজ করো। বলো …").
        val command = parser.parse(raw, whatsappConnected = true)
            ?: return false
        // Dedupe x3 replies: same command inside 30s runs once.
        val commandKey = command.toString()
        val nowMs = System.currentTimeMillis()
        if (commandKey == lastWhatsAppCommandKey && nowMs - lastWhatsAppCommandAt < 30_000L) {
            return true
        }
        lastWhatsAppCommandKey = commandKey
        lastWhatsAppCommandAt = nowMs
        if (command !is com.sojibhuiya.jarves.whatsapp.WhatsAppCommand.Send &&
            command !is com.sojibhuiya.jarves.whatsapp.WhatsAppCommand.OpenApp &&
            command !is com.sojibhuiya.jarves.whatsapp.WhatsAppCommand.RecipientRejected &&
            (!connected || !enabled)
        ) {
            whatsAppReport("WhatsApp এখনো connect করা নেই। Settings → Plugins → WhatsApp → Connect করে আগে link করো, তারপর এইটা দেখতে পারবো।")
            return true
        }
        when (command) {
            is com.sojibhuiya.jarves.whatsapp.WhatsAppCommand.CheckIncoming -> scope.launch {
                whatsAppReport(
                    com.sojibhuiya.jarves.whatsapp.WhatsAppToolRunner.run(
                        context.applicationContext, "whatsapp_check_messages", null
                    )
                )
            }
            is com.sojibhuiya.jarves.whatsapp.WhatsAppCommand.ChatList -> scope.launch {
                whatsAppReport(
                    com.sojibhuiya.jarves.whatsapp.WhatsAppToolRunner.run(
                        context.applicationContext, "whatsapp_chat_list", null
                    )
                )
            }
            is com.sojibhuiya.jarves.whatsapp.WhatsAppCommand.ContactList -> scope.launch {
                whatsAppReport(
                    com.sojibhuiya.jarves.whatsapp.WhatsAppToolRunner.run(
                        context.applicationContext, "whatsapp_contact_list", null
                    )
                )
            }
            is com.sojibhuiya.jarves.whatsapp.WhatsAppCommand.NewChatList -> scope.launch {
                whatsAppReport(
                    com.sojibhuiya.jarves.whatsapp.WhatsAppToolRunner.run(
                        context.applicationContext, "whatsapp_new_chat_list", null
                    )
                )
            }
            is com.sojibhuiya.jarves.whatsapp.WhatsAppCommand.CallList -> scope.launch {
                whatsAppReport(
                    com.sojibhuiya.jarves.whatsapp.WhatsAppToolRunner.run(
                        context.applicationContext, "whatsapp_call_list", null
                    )
                )
            }
            is com.sojibhuiya.jarves.whatsapp.WhatsAppCommand.NoteNumber -> {
                lastWhatsAppPhone = command.phone
                whatsAppReport(
                    "নম্বরটা নোট করলাম (…${command.phone.takeLast(4)})। " +
                        "এবার বলো এই নম্বরে কি করতে হবে।"
                )
            }
            is com.sojibhuiya.jarves.whatsapp.WhatsAppCommand.NumberName -> {
                val phone = command.phone.ifBlank { lastWhatsAppPhone }
                if (phone.isBlank()) {
                    whatsAppReport("কোন নম্বরের নাম দেখবো? নম্বরটা বলো।")
                } else {
                    lastWhatsAppPhone = phone
                    scope.launch {
                        whatsAppReport(
                            runCatching {
                                val client = com.sojibhuiya.jarves.whatsapp
                                    .WhatsAppClient(context.applicationContext)
                                com.sojibhuiya.jarves.whatsapp.WhatsAppToolRunner
                                    .numberNameReport(client, phone)
                            }.getOrElse {
                                "WhatsApp-এ নামটা দেখা যায়নি: ${it.message ?: "server সাড়া দেয়নি"}।"
                            }
                        )
                    }
                }
            }
            is com.sojibhuiya.jarves.whatsapp.WhatsAppCommand.ReadChat -> {
                val who = command.recipient.ifBlank { lastWhatsAppChatName }
                if (who.isNotBlank()) lastWhatsAppChatName = who
                whatsAppReport(
                    (who.ifBlank { "WhatsApp chat" }) + "-এর chat খুলে পড়ছি, একটু দাঁড়াও।"
                )
                scope.launch {
                    whatsAppReport(
                        runCatching {
                            val client = com.sojibhuiya.jarves.whatsapp
                                .WhatsAppClient(context.applicationContext)
                            // Blank recipient = top chat in WhatsApp order.
                            var query = who
                            var jid = ""
                            if (query.isBlank() && command.phone == null) {
                                val (_, chats) = client.chatDirectory()
                                chats.firstOrNull()?.let {
                                    query = it.name; jid = it.jid
                                    lastWhatsAppChatName = it.name
                                }
                            }
                            com.sojibhuiya.jarves.whatsapp.WhatsAppToolRunner
                                .readChatReport(
                                    client, query, command.phone, jid,
                                    voiceOnly = command.voiceOnly
                                )
                        }.getOrElse {
                            "Chat-টা পড়া যায়নি: ${it.message ?: "server সাড়া দেয়নি"}। " +
                                "আরেকবার বলো।"
                        }
                    )
                }
            }
            is com.sojibhuiya.jarves.whatsapp.WhatsAppCommand.OpenApp -> {
                // Plain open is not a send follow-up. Drop every pending recipient/message and
                // accessibility arm so opening WhatsApp cannot send an old dictated message.
                pendingWhatsAppSend = null
                pendingWhatsAppCandidates = emptyList()
                whatsAppRetryAfterContactsPermission = null
                whatsAppDebounceJob?.cancel()
                com.sojibhuiya.jarves.whatsapp.JarvesAccessibilityService.disarm()
                // 0.0.139: plain "WhatsApp ওপেন করো" just opens his app.
                val launch = context.packageManager
                    .getLaunchIntentForPackage("com.whatsapp")
                    ?.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                if (launch != null && runCatching { context.startActivity(launch) }.isSuccess) {
                    whatsAppReport("WhatsApp খুলে দিলাম।")
                } else {
                    whatsAppReport("তোমার ফোনে WhatsApp appটা খুলতে পারলাম না।")
                }
            }
            is com.sojibhuiya.jarves.whatsapp.WhatsAppCommand.RecipientRejected -> {
                pendingWhatsAppSend = null
                pendingWhatsAppCandidates = emptyList()
                whatsAppReport("Recipient হিসাবে Maya/মায়া নয়। আসল contact-এর নাম বলো।")
            }
            is com.sojibhuiya.jarves.whatsapp.WhatsAppCommand.Send -> {
                if (command.recipient.isBlank() && command.phone == null) {
                    pendingWhatsAppSend = command
                    pendingWhatsAppCandidates = emptyList()
                    whatsAppReport(
                        "কাকে পাঠাবো? শুধু নামটা বলো, মেসেজ \"${command.message}\" মনে রেখেছি।"
                    )
                } else {
                    whatsAppResolveAndSend(command)
                }
            }
        }
        return true
    }

    /** Live chunks arrive incrementally: accumulate per speaker and flush when they switch/idle. */
    fun onTranscriptChunk(text: String, isAssistant: Boolean) {
        if (text.isBlank()) return
        // New HOME commands are deterministic and must never be answered by the model. The
        // accumulated buffer handles a phrase split across incremental recogniser chunks.
        if (!isAssistant) {
            val buffered = userBuffer.toString()
            // New app-control commands are handled before the model. Try both
            // concatenation (a word split across deltas) and a space (separate
            // utterance chunks), just as for the older HOME commands.
            val voiceCommand = parseVoiceCommand(buffered + text)
                ?: parseVoiceCommand("$buffered $text")
            if (voiceCommand != null) {
                engine?.suppressCurrentModelTurn()
                userBuffer.append(text)
                flushTranscript(fromUser = true)
                scope.launch { handleVoiceCommand(voiceCommand) }
                return
            }
            // Try both concatenation (a word split across deltas) and a space (separate
            // utterance chunks). The parser still rejects ordinary sentences in either form.
            val homeCommand = HomeCommandParser.parse(buffered + text, assistantNameInput, homePopup == HomePopup.CHAT, screen == JarvesNavigation.SETTINGS)
                ?: HomeCommandParser.parse("$buffered $text", assistantNameInput, homePopup == HomePopup.CHAT, screen == JarvesNavigation.SETTINGS)
            if (homeCommand != null) {
                // 0.0.129: the command audio already reached the model, so
                // silence its reply for this turn (it claimed "closed" /
                // refused settings aloud), then do the real UI action on
                // the main thread with a truthful status confirmation.
                engine?.suppressCurrentModelTurn()
                userBuffer.append(text)
                flushTranscript(fromUser = true)
                scope.launch { handleHomeCommand(homeCommand) }
                return
            }
        }
        // 0.2.47: the user told Jarves to be quiet — stop the session at once
        // and stay silent until the name is heard again. Silence wins over
        // the name, so "Jarves, চুপ থাকো" is an order to be quiet.
        // 0.0.128: while silenced, only calling the chosen name resumes
        // talking. The session stays connected the whole time — silence is
        // not offline, and nothing else he says is answered.
        if (!isAssistant && homeSilenced) {
            val called = listOf(assistantNameInput, "Maya", "মায়া", "মায়া")
                .filter { it.isNotBlank() }
                .any { text.contains(it, ignoreCase = true) }
            if (called) {
                homeSilenced = false
                engine?.setOutputMuted(false)
                wakeMachine.onNameHeard()
                refreshWakeState()
                status = ""
            }
            return
        }
        if (!isAssistant &&
            WakeWordStateMachine.classifyUserSpeech(userBuffer.toString() + text) == WakeWordSpeech.SILENCE_COMMAND
        ) {
            userBuffer.append(text)
            flushTranscript(fromUser = true)
            flushTranscript(fromUser = false)
            homeSilenced = true
            engine?.setOutputMuted(true)
            wakeMachine.onSilenceCommand()
            refreshWakeState()
            status = "চুপ আছি — ${assistantNameInput.ifBlank { "Maya" }} বলে ডাকলেই আবার বলবো।"
            return
        }
        // 0.0.109: answer to the update prompt, in code.
        if (!isAssistant && pendingUpdatePrompt != null) {
            val spoken = userBuffer.toString() + text
            if (UpdateCommand.isYes(spoken) || UpdateCommand.isNo(spoken)) {
                val yes = UpdateCommand.isYes(spoken)
                val version = pendingUpdatePrompt
                pendingUpdatePrompt = null
                userBuffer.append(text)
                scope.launch {
                    flushTranscript(fromUser = true)
                    val result = if (yes) runSelfUpdate() else {
                        context.getSharedPreferences("jarves_update_prompt", Context.MODE_PRIVATE)
                            .edit().putString("dismissed_version", version).apply()
                        "ঠিক আছে, এখন update দিচ্ছি না। পরে চাইলে বলো \"update করো\"।"
                    }
                    status = result
                    val conversationId = activeConversationId
                    if (conversationId != null) {
                        conversationRepository.appendMessage(conversationId, result, fromUser = false)
                            ?.let { conversations = it }
                    }
                }
                return
            }
        }

        // 0.0.135: WhatsApp commands run in code. Chunks arrive incrementally,
        // so wait for the full sentence, suppress the model refusal turn.
        if (!isAssistant && run {
                val spoken = userBuffer.toString() + text
                val parser = com.sojibhuiya.jarves.whatsapp.WhatsAppCommandParser
                parser.mentionsWhatsApp(spoken) ||
                    parser.parse(spoken, whatsappConnected = true) != null
            }
        ) {
            engine?.suppressCurrentModelTurn()
            userBuffer.append(text)
            whatsAppDebounceJob?.cancel()
            whatsAppDebounceJob = scope.launch {
                delay(2_500)
                val spokenText = userBuffer.toString()
                flushTranscript(fromUser = true)
                if (!handleWhatsAppCommand(spokenText)) {
                    whatsAppReport("WhatsApp-এ কাকে, কি পাঠাবো বুঝতে পারিনি। নাম আর মেসেজটা আবার বলো।")
                }
            }
            return
        }
        // 0.0.135/0.0.136: follow-up to a pending WhatsApp send — a number,
        // the name again ("tamim vai"), a candidate pick, or "নাম্বার দেওয়া
        // আছে চেক করো" — handled in code so the context is never lost.
        if (!isAssistant && pendingWhatsAppSend != null && run {
                val spoken = userBuffer.toString() + text
                pendingWhatsAppSend!!.recipient.isBlank() ||
                com.sojibhuiya.jarves.whatsapp.WhatsAppCommandParser
                    .extractPhone(spoken) != null ||
                    listOf("চেক", "খুঁজ", "খুইজ", "দেখো", "চ্যাট", "check", "chat")
                        .any { spoken.contains(it, true) } ||
                    com.sojibhuiya.jarves.whatsapp.WhatsAppNameMatching
                        .variants(pendingWhatsAppSend!!.recipient)
                        .any {
                            it == com.sojibhuiya.jarves.whatsapp.WhatsAppNameMatching
                                .normalize(spoken)
                        } ||
                    pendingWhatsAppCandidates.isNotEmpty()
            }
        ) {
            engine?.suppressCurrentModelTurn()
            userBuffer.append(text)
            whatsAppDebounceJob?.cancel()
            whatsAppDebounceJob = scope.launch {
                delay(1_500)
                val spokenText = userBuffer.toString()
                flushTranscript(fromUser = true)
                handleWhatsAppCommand(spokenText)
            }
            return
        }
        // 0.0.112: spoken social-login command opens the visible browser login.
        if (!isAssistant) {
            val site = SocialLoginCommand.detect(userBuffer.toString() + text)
            if (site != null) {
                userBuffer.append(text)
                scope.launch {
                    flushTranscript(fromUser = true)
                    status = SocialLoginCommand.prompt(site)
                }
                return
            }
        }
        // 0.0.109: spoken update command runs in code, not via the model.
        // Keep this fallback intent-aware too: checking must never download.
        val updateIntent = if (!isAssistant) {
            UpdateCommand.updateIntent(userBuffer.toString() + text)
        } else null
        if (!isAssistant && updateIntent != null) {
            val intent = updateIntent
            userBuffer.append(text)
            scope.launch {
                flushTranscript(fromUser = true)
                val result = when (intent) {
                    UpdateCommand.UpdateIntent.CHECK -> runUpdateCheck()
                    UpdateCommand.UpdateIntent.INSTALL -> runSelfUpdate()
                    UpdateCommand.UpdateIntent.VERSION -> {
                        val current = appReader.installedVersion()
                        "এখনকার version: ${current.name} (versionCode ${current.code})।"
                    }
                }
                status = result
                val conversationId = activeConversationId
                if (conversationId != null) {
                    conversationRepository.appendMessage(conversationId, result, fromUser = false)
                        ?.let { conversations = it }
                }
            }
            return
        }
        if (isAssistant) {
            if (activeNoorMessageId != null) noorAssistantBuffer.append(text)
            if (userBuffer.isNotEmpty()) flushTranscript(fromUser = true)
            assistantBuffer.append(text)
        } else {
            if (assistantBuffer.isNotEmpty()) flushTranscript(fromUser = false)
            userBuffer.append(text)
        }
        flushJob?.cancel()
        flushJob = scope.launch {
            kotlinx.coroutines.delay(1200)
            flushTranscript(fromUser = !isAssistant)
        }
    }

    /**
     * Design 4 (0.2.4): writes the search failure report into the active conversation as its own
     * message, so the real HTTP status and Google's own error text are visible and selectable in
     * the chat instead of only being spoken by the model. Any speech still buffered for this turn
     * is flushed first, so the report never lands in the middle of a sentence.
     */
    fun appendSearchReport(report: String) {
        if (report.isBlank()) return
        flushTranscript(fromUser = true)
        flushTranscript(fromUser = false)
        val conversationId = activeConversationId ?: return
        scope.launch {
            conversationRepository.appendMessage(conversationId, report, fromUser = false)
                ?.let { conversations = it }
        }
    }

    /**
     * New Chat: a brand new conversation with its own id, plus a stopped voice session so the next
     * Gemini Live connection starts without the previous conversation's context.
     *
     * 0.2.43: when [projectId] is given, the new chat is filed in that project as well.
     * 0.2.44: the new chat opens ON the Home screen itself — the voice orb and the
     * Start Live Conversation button are there, ready to talk. It used to open the
     * separate Chats screen, which showed an empty conversation telling the user to
     * "start talking from the Home screen" — a dead end. That screen is no longer
     * the New Chat destination.
     */
    fun startNewChat(projectId: String? = null) {
        stopLive(CloseInitiator.NEW_CHAT)
        userBuffer.setLength(0)
        assistantBuffer.setLength(0)
        scope.launch {
            val updated = conversationRepository.newConversation(projectId)
            conversations = updated
            val newId = updated.firstOrNull { it.isEmpty }?.id ?: updated.firstOrNull()?.id
            activeConversationId = newId
            selectedConversationId = newId
            if (projectId != null && newId != null) {
                projectRepository.addConversation(projectId, newId)?.let { projects = it }
            }
            // 0.2.44: New Chat opens on Home itself, not on the Chats screen.
            screen = JarvesNavigation.HOME
        }
    }

    /**
     * 0.2.46: continue an old chat — from its history screen back to Home with
     * that chat active, so the voice orb talks into the same conversation and
     * new turns are saved there (see flushTranscript). Any live session for a
     * different chat stops first, like New Chat. The project memory rule still
     * applies: sessionProjectContext() reads the active chat's project.
     */
    fun continueChat(conversationId: String) {
        stopLive(CloseInitiator.NEW_CHAT)
        userBuffer.setLength(0)
        assistantBuffer.setLength(0)
        activeConversationId = conversationId
        selectedConversationId = conversationId
        screen = JarvesNavigation.HOME
    }

    /**
     * 0.2.45: the memory this voice session starts with.
     * Inside a project: only that project's history, plus the hard rule to talk
     * only about this project (ask-first exception for other projects).
     * In a general chat: recent history from everywhere — memory is one shared
     * store, projects included. Empty when there is nothing earlier to recall.
     */
    fun sessionProjectContext(): String {
        val activeId = activeConversationId ?: return ""
        val active = conversations.firstOrNull { it.id == activeId } ?: return ""
        val projectId = active.projectId
        if (projectId != null) {
            val project = projects.firstOrNull { it.id == projectId } ?: return ""
            val projectChats = conversations.filter { it.projectId == projectId }
            val otherNames = projects.filter { it.id != projectId }.map { it.name }
            return ProjectContext.forProject(project.name, projectChats, activeId, otherNames)
        }
        return ProjectContext.forGeneral(conversations, activeId)
    }

    /**
     * 0.2.45: rename a chat from the long-press menu. Only the title changes —
     * the messages and the chat's place in the list are untouched, and a renamed
     * title is never overwritten by the next message (auto-naming only applies
     * while the title is still "New Chat").
     */
    fun renameConversation(conversationId: String, name: String) {
        scope.launch {
            conversationRepository.renameConversation(conversationId, name)?.let { conversations = it }
        }
    }

    /**
     * 0.2.45: the actual chat delete, shared by the single-chat menu and by
     * project delete. The chat is removed from every project that filed it, so
     * no project keeps a dead entry or a stale chat count. If it was the active
     * chat, the live session stops first and the next chat becomes active —
     * a general chat when one exists; if it was the last chat, a fresh empty
     * one is created so Home always has somewhere to write to.
     */
    suspend fun deleteConversationNow(conversationId: String) {
        if (conversationId == activeConversationId) stopLive(CloseInitiator.USER_STOP)
        val updated = conversationRepository.deleteConversation(conversationId) ?: return
        projects.filter { conversationId in it.conversationIds }.forEach { project ->
            projectRepository.removeConversation(project.id, conversationId)?.let { projects = it }
        }
        conversations = updated
        if (conversations.isEmpty()) {
            conversations = conversationRepository.newConversation()
        }
        if (activeConversationId == conversationId) {
            val next = conversations.firstOrNull { it.projectId == null }?.id
                ?: conversations.firstOrNull()?.id
            activeConversationId = next
            selectedConversationId = next
        } else if (selectedConversationId == conversationId) {
            selectedConversationId = null
        }
    }

    /** 0.2.45: delete a chat from the long-press menu (see [deleteConversationNow]). */
    fun deleteConversation(conversationId: String) {
        scope.launch { deleteConversationNow(conversationId) }
    }

    /**
     * 0.2.45: rename a project from the long-press menu. Only the name changes.
     */
    fun renameProject(projectId: String, name: String) {
        scope.launch {
            projectRepository.renameProject(projectId, name)?.let { projects = it }
        }
    }

    /**
     * 0.2.45: deleting a project deletes the project AND all chats inside it —
     * project chats only exist inside their project. Chats are deleted first,
     * then the project; if the app is stopped halfway, any leftover chat still
     * points at a deleted project and the startup repair releases it back to
     * general chats, so nothing is silently lost.
     */
    fun deleteProjectWithChats(projectId: String) {
        scope.launch {
            val project = projects.firstOrNull { it.id == projectId } ?: return@launch
            if (selectedProjectId == projectId) selectedProjectId = null
            val chatIds = (project.conversationIds +
                conversations.filter { it.projectId == projectId }.map { it.id }).distinct()
            chatIds.forEach { chatId -> deleteConversationNow(chatId) }
            projectRepository.deleteProject(projectId)?.let { projects = it }
        }
    }

    // One-time migration of the pre-provider-store Gemini key, then the initial list load.
    LaunchedEffect(Unit) {
        when (val migration = ApiProvidersModule.migration(context).migrate()) {
            is MigrationResult.Migrated ->
                status = "আগের Gemini API Key API Providers-এ নিরাপদে স্থানান্তরিত হয়েছে"
            is MigrationResult.Failed ->
                status = migration.message
            else -> Unit
        }
        reloadProviders()
    }

    // Load saved chats once, and make sure there is always an active conversation to write to.
    LaunchedEffect(Unit) {
        val stored = conversationRepository.load()
        val list = if (stored.isEmpty()) conversationRepository.newConversation() else stored
        conversations = list
        activeConversationId = list.firstOrNull()?.id
        projects = projectRepository.load()
        // 0.2.45: one-time repair — chats filed in a project before `projectId`
        // existed get it from the project's list, and chats pointing at a deleted
        // project are released back to general chats so they never vanish.
        val loadedProjects = projects
        var repaired = conversationRepository.load()
        for (project in loadedProjects) {
            for (chatId in project.conversationIds) {
                val chat = repaired.firstOrNull { it.id == chatId }
                if (chat != null && chat.projectId == null) {
                    repaired = conversationRepository.setProjectId(chatId, project.id) ?: repaired
                }
            }
        }
        for (chat in repaired) {
            val projectId = chat.projectId
            if (projectId != null && loadedProjects.none { it.id == projectId }) {
                repaired = conversationRepository.setProjectId(chat.id, null) ?: repaired
            }
        }
        conversations = repaired
        if (activeConversationId != null && repaired.none { it.id == activeConversationId }) {
            activeConversationId = repaired.firstOrNull()?.id
        }
        conversationsReady = true
    }

    val assistantName = prefs?.get(PrefKeys.ASSISTANT_NAME).orEmpty()
    val geminiRecord = providers.firstOrNull { it.providerId == GeminiLiveAdapter.PROVIDER_ID }
    val legacyEncryptedKey = prefs?.get(PrefKeys.GEMINI_KEY_ENCRYPTED).orEmpty()
    val geminiEnabled = geminiRecord?.enabled ?: (prefs?.get(PrefKeys.GEMINI_ENABLED) ?: false)

    // API Providers is the single place where Gemini Live is enabled/disabled. Keep the legacy
    // preference (used only as a fallback) in sync and end any live session when it is disabled.
    LaunchedEffect(geminiRecord?.id, geminiRecord?.enabled) {
        val record = geminiRecord ?: return@LaunchedEffect
        if ((prefs?.get(PrefKeys.GEMINI_ENABLED) ?: false) != record.enabled) {
            context.jarvesDataStore.edit { it[PrefKeys.GEMINI_ENABLED] = record.enabled }
        }
        if (!record.enabled && engine != null) {
            stopLive(CloseInitiator.PROVIDER_DISABLED)
        }
    }
    val hasKey = geminiRecord?.hasCredential == true || legacyEncryptedKey.isNotBlank()
    // 0.2.47: read fresh on every recomposition — the wake listener and the
    // avatar tap both depend on it.
    val micPermissionGranted = ContextCompat.checkSelfPermission(
        context, Manifest.permission.RECORD_AUDIO
    ) == PackageManager.PERMISSION_GRANTED

    /**
     * F6 — a deliberate credential/configuration change is the moment to re-check grounding.
     * Saving a different key (or editing the saved record) clears the remembered "search
     * unavailable" result, so the next session asks Google for live search again. Nothing is
     * written, read or logged here: the memo is memory-only.
     */
    LaunchedEffect(geminiRecord?.id, geminiRecord?.updatedAt, hasKey) {
        GroundingAvailability.shared.recheck()
    }

    /** Last-resort decrypt of the legacy preference if it was never migrated. */
    suspend fun legacyFallbackKey(): String? {
        val blob = legacyEncryptedKey.takeIf { it.isNotBlank() } ?: return null
        return runCatching { ApiProvidersModule.credentialCipher().decrypt(blob) }.getOrNull()
            ?: runCatching { ApiProvidersModule.legacyCipher().decrypt(blob) }.getOrNull()
    }

    fun startLive() {
        // 0.2.48: stop the wake listener NOW, before the async credential
        // work — its recogniser holds the mic, and the live session's
        // AudioRecord starting into that is what made voice choppy and
        // slow. Waiting for `engine` to become non-null left the mic
        // contested for the whole credential-resolution window.
        wakeListenerRef?.stop()
        if (homeSleepRequested) return
        if (engine != null || connecting) return
        // Every explicit start is also a wake action, including a typed chat turn or a
        // permission result. Sleep remains sticky until one of those actions is taken.
        resumeHomeListening()
        if (!geminiEnabled) { status = "API Providers থেকে Gemini চালু করুন"; return }
        if (!hasKey) { status = "API Providers থেকে Gemini Key যোগ করুন"; return }
        connecting = true
        status = "সংযোগ হচ্ছে…"
        val generation = ++liveSessionGeneration
        scope.launch {
            val credentialKey = when (val credential = repository.resolveGeminiLiveCredential()) {
                is CredentialResult.Success -> credential.apiKey
                is CredentialResult.Failure -> legacyFallbackKey()
            }
            if (generation != liveSessionGeneration || homeSleepRequested) {
                if (generation == liveSessionGeneration) connecting = false
                return@launch
            }
            if (credentialKey.isNullOrBlank()) {
                status = "সংরক্ষিত API Key পড়া যায়নি। নতুন Key দিন।"
                connecting = false
                return@launch
            }
            // 0.2.9 fix: the callbacks below cannot see `live` while it is being constructed
            // (Kotlin: "unresolved reference"), so they read it through this holder.
            var created: GeminiLiveVoice? = null
            val live = GeminiLiveVoice(
                apiKey = credentialKey,
                assistantName = assistantName,
                // Design 4: the app performs the search over REST with the same key, so the live
                // session never has to declare the Live grounding tool.
                // 0.2.7 backend per mode:
                //  * AUTO        -> the second, short-lived 2.5 Live session (+ short cache);
                //  * VOICE_ONLY  -> none (no tools at all);
                //  * SEARCH_ONLY -> none (Google searches inside the 2.5 conversation session).
                // The REST GroundedSearchClient is deliberately NOT wired here; it stays in the
                // code base as a fallback but is off the default path.
                searchBackend = if (voiceMode.usesSecondSearchSession) {
                    CachedSearchBackend(
                        LiveSearchSession(
                            OkHttpLiveSearchTransport(credentialKey),
                            voice = liveVoice
                        )
                    )
                } else {
                    null
                },
                // 0.2.20: YouTube — the session searches through these; a picked
                // video opens in the in-app browser (0.2.37: no own player any
                // more). The callbacks below run on the runner's background
                // scope, so they hand UI work back to the main scope.
                youtubeSearchClient = youTubeSearchClient,
                youtubeKeyProvider = { youTubeKeyStore.load() },
                onYouTubeBrowserPlay = { video ->
                    withContext(Dispatchers.Main.immediate) {
                        playYouTubeVideo(video)
                    }
                },
                onYouTubePlayFailure = { issue ->
                    withContext(Dispatchers.Main.immediate) {
                        // 0.2.37: the only failure left is an unusable video id,
                        // which the browser cannot open — show the dialog.
                        youTubeIssue = issue
                    }
                },
                onYouTubeControl = { action ->
                    // The runner awaits this callback. Do not launch a detached
                    // coroutine: its volume read-back must happen after this finishes.
                    withContext(Dispatchers.Main.immediate) {
                        when (action) {
                            "pause" -> youTubeBrowserController.pause()
                            "resume" -> youTubeBrowserController.resume()
                            "mute" -> youTubeBrowserController.setMuted(true)
                            "unmute" -> youTubeBrowserController.setMuted(false)
                            "minimize" -> setBrowserSmall(true)
                            "maximize" -> setBrowserSmall(false)
                            "stop", "close" -> {
                                versionChoices = null
                                closeYouTubePlayer()
                            }
                            "close_card" -> versionChoices = null
                            // 0.2.86: one verified path for every phone-volume
                            // command — unmute, move at least one real step,
                            // fall back to the platform step if the ROM ignored
                            // us, and show the real before → after trail on
                            // Home so the phone test is decisive either way.
                            // 0.2.93: the hands-free path tries every route
                            // the phone might accept; the coroutine is inside
                            // onControl, so its delay-based deferral does not
                            // block the UI thread.
                            "volume_up" -> showVolumeAttempt(
                                applyMusicVolume(
                                    context,
                                    "volume_up",
                                    wakeListening = wakeState == WakeWordState.LISTENING,
                                    voiceRoutes = true
                                )
                            )
                            "volume_down" -> showVolumeAttempt(
                                applyMusicVolume(
                                    context,
                                    "volume_down",
                                    wakeListening = wakeState == WakeWordState.LISTENING,
                                    voiceRoutes = true
                                )
                            )
                            "next" -> if (queueIndex >= 0) playQueueIndex(queueIndex + 1)
                            "previous" -> if (queueIndex >= 0) playQueueIndex(queueIndex - 1)
                            else -> if (action.startsWith("volume_set:")) {
                                showVolumeAttempt(
                                    applyMusicVolume(
                                        context,
                                        action,
                                        wakeListening = wakeState == WakeWordState.LISTENING,
                                        voiceRoutes = true
                                    )
                                )
                            }
                        }
                    }
                },
                onYouTubeSearchResults = { videos ->
                    scope.launch {
                        youTubeIssue = null
                        videoQueue = videos
                        queueIndex = -1
                        versionChoices = videos
                    }
                },
                // 0.2.38: the browser tools — scroll, open a page, search in
                // the browser, list the links and click one. The open/scroll/
                // click callbacks run on the main scope, like the controls.
                onYouTubeBrowseOpen = { url ->
                    scope.launch { openBrowserPage(url) }
                },
                onYouTubeBrowseScroll = { direction ->
                    scope.launch {
                        if (direction == "up") youTubeBrowserController.scrollUp()
                        else youTubeBrowserController.scrollDown()
                    }
                },
                onYouTubeBrowseClick = { index ->
                    scope.launch { youTubeBrowserController.clickLink(index) }
                },
                onYouTubeListLinks = {
                    suspendCancellableCoroutine { continuation ->
                        youTubeBrowserController.listLinks { raw ->
                            // resumeWith is a member of Continuation itself, so it
                            // needs no import — the `resume` extension import failed
                            // to compile (it resolved to an internal declaration).
                            if (continuation.isActive) continuation.resumeWith(Result.success(raw))
                        }
                    }
                },
                // 0.2.39: the real playback state read back from the page
                // after a pause/resume, so the tool result reports what
                // actually happened.
                onYouTubeVolumePercent = { musicVolumePercent(context) },
                // 0.2.85: the full read-back (index, max, muted) so the tool
                // result can report what the phone really did, not a guess.
                onYouTubeVolumeState = {
                    withContext(Dispatchers.Main.immediate) { musicVolumeState(context) }
                },
                // 0.2.87: read only when a change did not move the index — the
                // phone state that decides whether Android accepts a write.
                onYouTubeVolumeEnvironment = {
                    withContext(Dispatchers.Main.immediate) { volumeEnvironment(context) }
                },
                // 0.2.85: isMusicActive() is true for ANY playback on the music
                // stream — including Jarves' own voice, which Android plays as
                // USAGE_ASSISTANT on that stream. Without this guard Jarves
                // counted its own speech as "a song is playing" and went silent
                // exactly when it should have said the new percent.
                onYouTubeMusicPlaying = {
                    val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                    val musicOnTheStream = audio?.isMusicActive == true
                    if (!musicOnTheStream) {
                        false
                    } else {
                        val voice = engine
                        val jarvesIsTalking = voice != null && (
                            voice.playbackLevel() > 0.01f ||
                                System.currentTimeMillis() - voice.lastResponseAudioMillis() <
                                ASSISTANT_SPEECH_WINDOW_MILLIS
                            )
                        !jarvesIsTalking
                    }
                },
                onYouTubeAssistantSpeaking = {
                    val voice = engine
                    voice != null && (
                        voice.playbackLevel() > 0.01f ||
                            System.currentTimeMillis() - voice.lastResponseAudioMillis() <
                            ASSISTANT_SPEECH_WINDOW_MILLIS
                        )
                },
                onYouTubePlaybackState = {
                    // 0.2.85: answer at once when no page is open — before this
                    // the runner waited up to 1.5 s for a page that did not
                    // exist before deciding whether a song was playing.
                    val pageOpen = browserVideoId != null || browserPageUrl != null
                    if (!pageOpen) {
                        null
                    } else {
                        suspendCancellableCoroutine<String?> { continuation ->
                            youTubeBrowserController.playbackState { raw ->
                                if (continuation.isActive) continuation.resumeWith(Result.success(raw))
                            }
                        }
                    }
                },
                mode = voiceMode,
                voice = liveVoice,
                micSensitivity = micSensitivity,
                environmentProvider = environmentReader,
                networkMonitor = networkMonitor,
                systemDiagnostics = {
                    SystemChecks.line(context.applicationContext, LiveSessionService.isRunning())
                },
                // 0.2.13 (task 3): off by default; only the hidden Advanced row changes it.
                pingIntervalSeconds = pingSeconds,
                wakeLock = AndroidLiveWakeLock(context.applicationContext),
                onStatus = { value -> scope.launch { if (engine === created) status = value } },
                // Explicit state: the single source of truth for these booleans and for releasing
                // the engine. No Bengali substring matching anywhere.
                onState = { state ->
                    scope.launch {
                        if (engine !== created) return@launch
                        val next = LiveStateRouting.route(state)
                        connected = next.connected
                        connecting = next.connecting
                        // 0.2.47: a connected session is awake, however it started.
                        if (next.connected) {
                            status = ""
                            wakeMachine.onSessionStarted()
                            refreshWakeState()
                            // A chat-popup message was waiting for a session —
                            // send it as the first turn now.
                            pendingChatText?.let { queued ->
                                if (created?.sendUserText(queued) == true) pendingChatText = null
                            }
                        }
                        if (next.releaseEngine) {
                            // The engine owns audio and wake lock teardown; keep its diagnostics
                            // in Settings only and remove the foreground notification.
                            lastEndDiagnostics = created?.endDiagnostics() ?: lastEndDiagnostics
                            LiveSessionService.stop(context.applicationContext)
                            engine = null
                            // 0.2.47: the session ended on its own — back to
                            // listening for the name.
                            wakeMachine.onSessionEnded()
                            refreshWakeState()
                            if (state == LiveState.ENDED) {
                                flushTranscript(fromUser = true)
                                flushTranscript(fromUser = false)
                            }
                        }
                    }
                },
                onTranscript = { text, isAssistant -> onTranscriptChunk(text, isAssistant) },
                onTurnComplete = {
                    scope.launch {
                        delay(1_500)
                        flushTranscript(fromUser = false)
                        val messageId = activeNoorMessageId
                        val reply = noorAssistantBuffer.toString().trim()
                        noorAssistantBuffer.setLength(0)
                        if (messageId != null) {
                            noorPendingReports.add(
                                org.json.JSONObject().put("kind", "reply")
                                    .put("message_id", messageId).put("text", reply.ifBlank {
                                        "Jarves received the message, but the live session ended before a text reply was available."
                                    })
                            )
                            val noor = NoorLinkClient(context.applicationContext)
                            noor.savePendingReports(noorPendingReports.toList())
                        }
                        activeNoorMessageId = null
                    }
                },
                onGrounding = { sources ->
                    // 0.2.14 (task D): the stored/rendered title is the real site name from the
                    // grounding metadata; when the metadata only has a redirect wrapper the label
                    // says so, instead of showing "google.com" for every publisher.
                    pendingSources = sources.map { ChatSource(title = it.label, url = it.url) }
                },
                onSearchReport = { report -> scope.launch { appendSearchReport(report) } },
                onError = { message -> scope.launch { if (engine === created) status = message } },
                // 0.2.40: plugin tools + skills for this session. Connected ids
                // come from the stored tokens (0.2.42), so enabledPluginTools
                // is empty (built-in tools filtered out) and the session
                // behaves exactly like 0.2.39 until a real token exists. The
                // skill text is included only when a skill is switched on.
                enabledPluginTools = PluginRegistry.enabledTools(enabledPluginIds, connectedPluginIds)
                    .filter { tool -> tool.name !in PluginRegistry.builtInTools.map { it.name } },
                enabledPluginNamesBn = PluginRegistry.allPlugins()
                    .filter { it.id in enabledPluginIds && it.id in connectedPluginIds }
                    .map { it.nameBn },
                skillInstruction = SkillRegistry.skillInstructionSection(enabledSkillIds),
                // 0.2.45: project memory for this session (see sessionProjectContext).
                projectContext = sessionProjectContext(),
                pluginState = PluginRunners.PluginState(
                    enabledIds = enabledPluginIds,
                    connectedIds = connectedPluginIds,
                    shopifyDemoWanted = false
                ),
                onWhatsAppTool = { toolName, args ->
                    if (toolName == "whatsapp_send_message" ||
                        toolName == "whatsapp_send_voice_note"
                    ) {
                        val to = args?.get("to")?.toString().orEmpty().trim()
                        val text = args?.get("text")?.toString().orEmpty().trim()
                        if (to.isBlank() || text.isBlank()) {
                            com.sojibhuiya.jarves.whatsapp.WhatsAppToolRunner.run(
                                context.applicationContext, toolName, args
                            )
                        } else if (com.sojibhuiya.jarves.whatsapp.WhatsAppMessageText
                                .isAssistantRecipient(to)
                        ) {
                            val message = "Recipient হিসাবে Maya/মায়া নয়। আসল contact-এর নাম বলো।"
                            whatsAppReport(message)
                            message
                        } else {
                            val phone = com.sojibhuiya.jarves.whatsapp.WhatsAppNameMatching
                                .normalizePhone(to)
                            val command = com.sojibhuiya.jarves.whatsapp.WhatsAppCommand.Send(
                                recipient = to,
                                message = text,
                                phone = phone,
                                voiceNote = toolName == "whatsapp_send_voice_note"
                            )
                            whatsAppResolveAndSend(command)
                            "WhatsApp send request নেওয়া হয়েছে; contact/send result পরে জানানো হবে।"
                        }
                    } else {
                        com.sojibhuiya.jarves.whatsapp.WhatsAppToolRunner.run(
                            context.applicationContext, toolName, args
                        )
                    }
                }
            )
            if (generation != liveSessionGeneration || homeSleepRequested) {
                runCatching { live.stop(CloseInitiator.USER_STOP) }
                return@launch
            }
            created = live
            engine = live
            // 0.2.9: keep the process alive for the whole conversation (microphone foreground
            // service). Started here — with the activity visible — because the platform refuses to
            // create a microphone foreground service from the background.
            LiveSessionService.start(context.applicationContext)
            live.start()
        }
    }

    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startLive() else status = "Live Voice ব্যবহারের জন্য Microphone permission দিন"
    }

    /** The Live Active button always starts/resumes the live voice session. */
    fun liveActiveHome() {
        if (homeSilenced) {
            homeSilenced = false
            engine?.setOutputMuted(false)
            wakeMachine.onNameHeard()
            refreshWakeState()
            status = ""
            return
        }
        resumeHomeListening()
        if (engine != null || connecting) return
        if (micPermissionGranted) startLive() else micPermission.launch(Manifest.permission.RECORD_AUDIO)
    }

    /**
     * Core tap preserves the old tap-to-talk toggle, but from an explicit Sleep it only wakes
     * the name listener. A second tap can then start Live, just like the old avatar path.
     */
    fun coreHomeClick() {
        if (homeSleepRequested) {
            resumeHomeListening()
            if (!micPermissionGranted) micPermission.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        if (engine != null) {
            flushTranscript(fromUser = true)
            flushTranscript(fromUser = false)
            stopLive(CloseInitiator.USER_STOP)
            wakeMachine.onSessionEnded()
            refreshWakeState()
        } else if (micPermissionGranted) {
            startLive()
        } else {
            micPermission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    // 0.0.124: the core HOME is Live Active by default (Techshutter-style):
    // opening Home starts the live session itself, so Jarves actually talks.
    // Before this, Home only ran the name-listener recogniser loop — the mic
    // switched on/off and Jarves said nothing until the name or a tap.
    // Keys deliberately exclude engine/connecting: if a session ends or the
    // user stops it, this does not restart it in a loop; returning to Home,
    // waking from Sleep, or tapping Live Active starts it again.
    LaunchedEffect(screen, isForeground, homeSleepRequested, geminiEnabled, hasKey, micPermissionGranted) {
        if (screen == JarvesNavigation.HOME && isForeground && !homeSleepRequested &&
            geminiEnabled && hasKey && micPermissionGranted && engine == null && !connecting
        ) {
            startLive()
        }
    }

    /**
     * 0.2.47: send typed text from the chat popup. The message is always saved
     * to the active conversation. When a live session is running, the text is
     * sent into it as a real user turn and Jarves answers by voice; otherwise
     * the live session starts and the text is sent as its first turn once it
     * connects (pendingChatText). Starting needs the mic permission — without
     * it the message stays saved and the popup says so.
     */

    // ---- 0.0.118 safe reel hearing: his own Facebook app + consented
    // playback-audio capture. Jarves never logs into Facebook/Instagram.
    var pendingCapture by remember { mutableStateOf<Triple<String, String, (String) -> Unit>?>(null) }

    suspend fun geminiKey(): String = when (val c = repository.resolveGeminiLiveCredential()) {
        is CredentialResult.Success -> c.apiKey
        is CredentialResult.Failure -> legacyFallbackKey()
    }.orEmpty()

    fun openInSocialApp(url: String) {
        val id = Regex("""/(?:reel|videos)/(\d+)""").find(url)?.groupValues?.getOrNull(1)
        val candidates = mutableListOf<Intent>()
        if (url.contains("instagram.com")) {
            candidates += Intent(Intent.ACTION_VIEW, Uri.parse(url)).setPackage("com.instagram.android")
        } else {
            if (id != null) candidates += Intent(
                Intent.ACTION_VIEW, Uri.parse("fb://fullscreen_video/$id")
            ).setPackage("com.facebook.katana")
            candidates += Intent(Intent.ACTION_VIEW, Uri.parse(url)).setPackage("com.facebook.katana")
        }
        candidates += Intent(Intent.ACTION_VIEW, Uri.parse(url))
        for (candidate in candidates) {
            candidate.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (runCatching { context.startActivity(candidate) }.isSuccess) return
        }
    }

    val captureConsent = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val pending = pendingCapture
        pendingCapture = null
        if (pending == null) return@rememberLauncherForActivityResult
        val (url, question, onDone) = pending
        if (result.resultCode != Activity.RESULT_OK || result.data == null) {
            onDone("ঠিক আছে সজীব, অনুমতি দাওনি বলে শব্দ শুনতে পারলাম না। চাইলে video-টা Share করে আমাকে পাঠাও, তাহলেই শুনে বলবো।")
            return@rememberLauncherForActivityResult
        }
        // 0.0.119 adaptive: ~22s to identify; if he asked for the whole
        // thing (পুরোটা/সব কথা/full...), listen up to ~90s.
        val wantsFull = listOf(
            "পুরোটা", "পুরো", "সব কথা", "সবটা", "সম্পূর্ণ", "full", "complete", "entire"
        ).any { question.lowercase().contains(it) }
        val recordMs = if (wantsFull) ReelAudioCaptureService.MAX_RECORD_MS
            else ReelAudioCaptureService.RECORD_MS
        val seconds = (recordMs / 1000).toInt()
        status = "সজীব, তোমার Facebook app-এ reel-টা খুলছি। মাত্র ~$seconds সেকেন্ড চলতে দাও, আমি শব্দ শুনেই নিজে ফিরে আসবো।"
        FloatingJarvesOverlay.show(context)
        openInSocialApp(url)
        ReelAudioCaptureService.start(
            context.applicationContext, result.resultCode, result.data!!, recordMs
        ) { wav ->
            FloatingJarvesOverlay.hide(context)
            // 0.0.119: capture done -> come straight back to Jarves so he
            // is not left sitting in Facebook. (Returning earlier would
            // pause the reel, so FB stays in front only while listening.)
            runCatching {
                context.startActivity(
                    Intent(context, MainActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                )
            }
            scope.launch {
                if (wav == null) {
                    onDone("সজীব, reel-টা চললেও Facebook app শব্দটা আমাকে শুনতে দেয়নি। তাহলে video-টা Facebook থেকে Share করে আমাকে পাঠাও, আমি শুনে বলবো।")
                } else {
                    status = "শুনে ফেলেছি সজীব, এখন খুঁজে দেখছি এটা কোন নাটক/গান…"
                    val answer = withContext(Dispatchers.IO) {
                        val key = geminiKey()
                        val heard = com.sojibhuiya.jarves.intelligence.LinkAudio.transcribe(
                            key,
                            com.sojibhuiya.jarves.intelligence.LinkAudio.Media(wav, "audio/wav")
                        )
                        if (heard.isBlank()) "" else {
                            val caption = runCatching { LinkReader.read(url) }.getOrDefault("")
                            com.sojibhuiya.jarves.intelligence.LinkAudio.explainReel(key, question, caption, heard)
                        }
                    }
                    onDone(
                        answer.ifBlank { "শব্দটা পেয়েছি কিন্তু ঠিকমতো বুঝতে পারলাম না। video-টা Share করে আমাকে পাঠালে আবার শুনে বলবো।" }
                    )
                    // One-time: floating logo needs "display over other apps".
                    if (!FloatingJarvesOverlay.canShow(context)) {
                        status = "সজীব, পরের বার reel শোনার সময় গোল logo-টা ভেসে থাকতে চাইলে এই অনুমতিটা একবার দাও। না দিলেও কাজ চলবে।"
                        FloatingJarvesOverlay.requestPermissionOnce(context)
                    }
                }
            }
        }
    }

    /** Ask consent (Bengali first), then open reel in his FB app and listen. */
    fun hearReelInSocialApp(url: String, question: String = "", onDone: (String) -> Unit) {
        if (android.os.Build.VERSION.SDK_INT < 29) {
            onDone("এই ফোনে ওইভাবে শব্দ শোনা যাবে না। video-টা Share করে আমাকে পাঠাও, শুনে বলবো।")
            return
        }
        pendingCapture = Triple(url, question, onDone)
        status = "সজীব, reel-এর শব্দ শুনতে তোমার অনুমতি লাগবে। পরের screen-এ Start now চাপ দাও, তারপর Facebook app-এ reel-টা চলবে আর আমি শুধু শব্দটা শুনবো।"
        val manager = context.getSystemService(android.media.projection.MediaProjectionManager::class.java)
        captureConsent.launch(manager.createScreenCaptureIntent())
    }

    fun sendChatText(text: String) {
        // Typed app commands use the same actions as spoken commands and are not saved as
        // ordinary model turns. All other text continues through the existing chat pipeline.
        if (handleAppCommand(text)) return
        // A pending update consent is also deterministic when no chat is open.
        if (activeConversationId == null && pendingUpdatePrompt != null &&
            (UpdateCommand.isYes(text) || UpdateCommand.isNo(text))
        ) {
            val yes = UpdateCommand.isYes(text)
            val version = pendingUpdatePrompt
            pendingUpdatePrompt = null
            scope.launch {
                val result = if (yes) runSelfUpdate() else {
                    context.getSharedPreferences("jarves_update_prompt", Context.MODE_PRIVATE)
                        .edit().putString("dismissed_version", version).apply()
                    "ঠিক আছে, এখন update দিচ্ছি না। পরে চাইলে বলো \"update করো\"।"
                }
                status = result
            }
            return
        }
        // WhatsApp commands are independent of an open chat. In particular, do not
        // drop a typed send/list/open command just because no conversation is active.
        if (activeConversationId == null && handleWhatsAppCommand(text)) return
        val conversationId = activeConversationId ?: return
        scope.launch {
            conversationRepository.appendMessage(conversationId, text, fromUser = true)
                ?.let { conversations = it }

            // 0.0.109: typed answer to the update prompt, in code.
            if (pendingUpdatePrompt != null &&
                (UpdateCommand.isYes(text) || UpdateCommand.isNo(text))
            ) {
                val yes = UpdateCommand.isYes(text)
                val version = pendingUpdatePrompt
                pendingUpdatePrompt = null
                val result = if (yes) runSelfUpdate() else {
                    context.getSharedPreferences("jarves_update_prompt", Context.MODE_PRIVATE)
                        .edit().putString("dismissed_version", version).apply()
                    "ঠিক আছে, এখন update দিচ্ছি না। পরে চাইলে বলো \"update করো\"।"
                }
                status = result
                conversationRepository.appendMessage(conversationId, result, fromUser = false)
                    ?.let { conversations = it }
                return@launch
            }
            // 0.0.135: typed WhatsApp command / number answer runs in code.
            if (handleWhatsAppCommand(text)) return@launch
            // 0.0.112: typed social-login command opens the visible browser login.
            val loginSite = SocialLoginCommand.detect(text)
            if (loginSite != null) {
                status = SocialLoginCommand.prompt(loginSite)
                conversationRepository.appendMessage(
                    conversationId, SocialLoginCommand.prompt(loginSite), fromUser = false
                )?.let { conversations = it }
                return@launch
            }
            // 0.0.109: typed update command runs in code, not via the model.
            val typedUpdateIntent = UpdateCommand.updateIntent(text)
            if (typedUpdateIntent == UpdateCommand.UpdateIntent.CHECK ||
                typedUpdateIntent == UpdateCommand.UpdateIntent.INSTALL
            ) {
                val result = if (typedUpdateIntent == UpdateCommand.UpdateIntent.CHECK) {
                    runUpdateCheck()
                } else {
                    runSelfUpdate()
                }
                status = result
                conversationRepository.appendMessage(conversationId, result, fromUser = false)
                    ?.let { conversations = it }
                return@launch
            }

            // 0.0.118: Facebook/Instagram link -> hear it in his own app.
            val socialUrl = LinkReader.extractUrls(text).firstOrNull { ShareIntake.isSocialUrl(it) }
            if (socialUrl != null) {
                hearReelInSocialApp(socialUrl, text) { answer ->
                    status = answer
                    scope.launch {
                        conversationRepository.appendMessage(conversationId, answer, fromUser = false)
                            ?.let { conversations = it }
                    }
                }
                return@launch
            }
            // Read links before sending the turn to Gemini Live. This keeps the visible
            // user message unchanged while giving the model page/audio evidence to answer from.
            val urls = LinkReader.extractUrls(text)
            val modelText = if (urls.isEmpty()) {
                text
            } else {
                val apiKey = when (val credential = repository.resolveGeminiLiveCredential()) {
                    is CredentialResult.Success -> credential.apiKey
                    is CredentialResult.Failure -> legacyFallbackKey()
                }.orEmpty()
                withContext(kotlinx.coroutines.Dispatchers.IO) {
                    LinkReader.readMessageWithAudio(text, apiKey)
                }
            }

            val live = engine
            if (live != null) {
                if (!live.sendUserText(modelText)) pendingChatText = modelText
                return@launch
            }
            pendingChatText = modelText
            if (micPermissionGranted) {
                startLive()
            } else {
                micPermission.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    /**
     * 0.0.127: chat + attachment. Photo/screenshot/video/audio/PDF up to 15 MB is
     * sent to Gemini and the answer lands in the same chat; other files are
     * attached by name with an honest note (the model cannot read them here).
     */
    fun sendChatAttachment(uri: Uri, caption: String) {
        val conversationId = activeConversationId ?: return
        scope.launch {
            val resolver = context.contentResolver
            val mime = resolver.getType(uri) ?: "application/octet-stream"
            var name = "file"
            runCatching {
                resolver.query(uri, null, null, null, null)?.use { cursor ->
                    val idx = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0 && cursor.moveToFirst()) name = cursor.getString(idx) ?: name
                }
            }
            val label = if (caption.isBlank()) "📎 $name" else "📎 $name\n$caption"
            conversationRepository.appendMessage(conversationId, label, fromUser = true)
                ?.let { conversations = it }
            val readable = mime.startsWith("image/") || mime.startsWith("video/") ||
                mime.startsWith("audio/") || mime == "application/pdf"
            if (!readable) {
                val note = "ফাইলটা chat-এ যোগ হয়েছে ($name), কিন্তু এই ধরনের ফাইল আমি এখনো পড়তে পারি না। ছবি, video বা PDF পাঠালে দেখে বলতে পারবো।"
                status = note
                conversationRepository.appendMessage(conversationId, note, fromUser = false)
                    ?.let { conversations = it }
                return@launch
            }
            attachmentBusy = true
            status = "$name দেখছি…"
            try {
                val bytes = withContext(Dispatchers.IO) {
                    resolver.openInputStream(uri)?.use { it.readBytes() }
                }
                val answer = when {
                    bytes == null -> "ফাইলটা খুলতে পারলাম না সজীব। আবার পাঠাও।"
                    bytes.size > 15 * 1024 * 1024 ->
                        "ফাইলটা অনেক বড় (${bytes.size / (1024 * 1024)} MB)। 15 MB-এর নিচে পাঠালে দেখে বলতে পারবো।"
                    else -> runCatching {
                        NoorLinkClient(context.applicationContext).generateAttachmentReply(
                            geminiKey(), assistantNameInput, name, mime, bytes, caption
                        )
                    }.getOrElse { "ফাইলটা দেখতে পারলাম না: ${it.message}" }
                }
                status = answer
                conversationRepository.appendMessage(conversationId, answer, fromUser = false)
                    ?.let { conversations = it }
            } finally {
                attachmentBusy = false
            }
        }
    }

    // Shared video/link from Facebook/Instagram arrives here.
    LaunchedEffect(Unit) {
        while (true) {
            val shared = ShareIntake.pending
            val conversationId = activeConversationId
            if (shared != null && conversationId != null) {
                ShareIntake.pending = null
                if (shared.mediaUri != null) {
                    conversationRepository.appendMessage(
                        conversationId, "একটা video share করলাম, শুনে বলো ভিতরে কী বলছে বা কী গান বাজছে।",
                        fromUser = true
                    )?.let { conversations = it }
                    status = "video-টা শুনছি…"
                    val answer = withContext(Dispatchers.IO) {
                        val media = ShareIntake.readSharedMedia(context.applicationContext, shared)
                        if (media == null) "" else {
                            val key = geminiKey()
                            val heard = com.sojibhuiya.jarves.intelligence.LinkAudio.transcribe(key, media)
                            if (heard.isBlank()) "" else
                                com.sojibhuiya.jarves.intelligence.LinkAudio.explainReel(
                                    key, "এই video-টা কী, ভেতরে কী বলছে বা কোন গান বাজছে, কোন নাটক/সিরিজের?", "", heard
                                )
                        }
                    }.ifBlank { "video-টা শুনতে পারলাম না সজীব — ফাইলটা হয়তো বড়। ছোট করে আবার share করো।" }
                    status = answer
                    conversationRepository.appendMessage(conversationId, answer, fromUser = false)
                        ?.let { conversations = it }
                } else if (shared.text.isNotBlank()) {
                    sendChatText(shared.text)
                }
            }
            delay(1_500)
        }
    }

    /**
     * 0.2.9: the microphone foreground service shows a notification. On Android 13+ that needs
     * POST_NOTIFICATIONS; refusing it does not stop the session, it only hides the notification,
     * so the request is fire-and-forget.
     */
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    LaunchedEffect(Unit) {
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // ---- 0.2.47: wake-word listening. The listener runs Android's
    // SpeechRecognizer in a loop while the app is on Home, in the foreground,
    // with the mic permission, and with no live session. It never runs while
    // a session is live (the session owns the mic) and never after the app
    // leaves the foreground (the mic goes off with it).
    val lifecycleOwner = LocalLifecycleOwner.current
    val wakeListener = remember {
        WakeWordListener(
            context = context.applicationContext,
            assistantName = { assistantNameInput.ifBlank { "Maya" } },
            onWakeWord = {
                // 0.0.129: in in-app sleep, calling the chosen name
                // ("Hello Maya") wakes her and starts the live session.
                if (screen == JarvesNavigation.HOME && isForeground) {
                    resumeHomeListening()
                    wakeMachine.onNameHeard()
                    refreshWakeState()
                    status = ""
                    startLive()
                }
            },
            onUnavailable = { message ->
                wakeListenerAvailable = false
                status = message
            },
            onSpeech = { text ->
                handleAppCommand(text)
            }
        ).also { wakeListenerRef = it }
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> isForeground = true
                Lifecycle.Event.ON_STOP -> {
                    isForeground = false
                    // Leaving the foreground: the wake listener stops and the
                    // mic goes off. A live session keeps running (foreground
                    // service) until the user stops it or the task is removed.
                    wakeListener.stop()
                    if (engine == null) {
                        wakeMachine.onAppExited()
                        refreshWakeState()
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(
        screen, engine, wakeState, isForeground, micPermissionGranted, chatMicActive,
        connecting, homePopup, homeSleepRequested, wakeListenerAvailable
    ) {
        // A stale AWAKE value can remain briefly while an engine is being released. Return to
        // LISTENING before starting the recogniser again; an explicit Sleep is never reset here.
        if (screen == JarvesNavigation.HOME && isForeground && engine == null && !connecting &&
            wakeState == WakeWordState.AWAKE && !homeSleepRequested
        ) {
            wakeMachine.onSessionEnded()
            refreshWakeState()
            return@LaunchedEffect
        }
        // 0.0.124: core HOME never runs the name-listener recogniser loop
        // while awake — the live session owns the mic instead.
        // 0.0.129: the ONE exception is in-app sleep on core Home: a
        // lightweight name listener (beep-muted) so "Hello <name>" wakes
        // her without tapping Live Active. Scoped to sleep only; the
        // general wake-word listener stays off.
        val canListen = homeSleepRequested && screen == JarvesNavigation.HOME &&
            isForeground && engine == null && !connecting && micPermissionGranted &&
            !chatMicActive && wakeListenerAvailable
        if (canListen) {
            if (wakeState == WakeWordState.SLEEPING) wakeMachine.onAppOpened()
            refreshWakeState()
            wakeListener.start()
        } else {
            wakeListener.stop()
            // Leaving Home/foreground turns the microphone off only when there is no live
            // session. A chat popup merely pauses the listener; it is not a Sleep command.
            if ((!isForeground || screen != JarvesNavigation.HOME) && engine == null &&
                !homeSleepRequested && wakeState != WakeWordState.SLEEPING
            ) {
                wakeMachine.onAppExited()
                refreshWakeState()
            }
        }
    }
    // 0.2.47: a chat-popup message waiting for a session is sent as the first
    // turn once the session is connected — retried here because the connected
    // state can arrive just before the session finishes its setup.
    LaunchedEffect(connected) {
        if (connected) {
            pendingChatText?.let { queued ->
                if (engine?.sendUserText(queued) == true) pendingChatText = null
            }
        }
    }

    // Noor's inbox is a destructive queue: always copy the complete batch into
    // a local queue before starting one reply. Never break out of the fetched batch.
    // Ack/reply reports are retried independently so a report failure cannot discard
    // a message that has already been consumed by the server.
    LaunchedEffect(Unit) {
        val noor = NoorLinkClient(context.applicationContext)
        noorPendingMessages.addAll(noor.loadPendingInbox())
        noorPendingReports.addAll(noor.loadPendingReports())
        // 0.0.141: chat snapshot for Noor — sent on open and when chats change,
        // at most once a minute so the free KV write limit is never approached.
        var lastChatSyncFingerprint: String? = null
        var lastChatSyncAt = 0L
        while (true) {
            // 0.0.124: heartbeat + inbox fetch must not wait for chat loading;
            // only message processing below needs conversationsReady.
            val token = noor.savedToken()
            if (token != null) {
                try {
                    noor.heartbeat(token)
                    val inbox = noor.inbox(token)
                    for (message in inbox) {
                        if (message.id.isNotBlank() &&
                            noorPendingMessages.none { it.id == message.id } &&
                            message.id !in noorHandledIds
                        ) noorPendingMessages.add(message)
                    }
                    noor.savePendingInbox(noorPendingMessages.toList())
                } catch (syncError: Exception) {
                    runCatching {
                        noor.report(token, listOf(
                            org.json.JSONObject().put("kind", "diagnostics")
                                .put("event", "inbox_sync_error")
                                .put("reason", (syncError.message ?: "Noor inbox sync failed").take(120))
                        ))
                    }
                }

                // 0.0.141: keep Noor's view of the chat list/conversations fresh.
                // A failed sync never blocks inbox or reports; it retries next minute.
                if (conversationsReady) {
                    val nowMillis = System.currentTimeMillis()
                    if (nowMillis - lastChatSyncAt >= 60_000L) {
                        val allChats = conversationRepository.load()
                        val fingerprint = allChats.joinToString("|") { chat ->
                            "${chat.id}:${chat.title}:${chat.updatedAt}:${chat.messages.size}:${chat.messages.lastOrNull()?.id}"
                        }
                        if (fingerprint != lastChatSyncFingerprint) {
                            lastChatSyncAt = nowMillis
                            if (runCatching { noor.syncChats(token, allChats) }.isSuccess) {
                                lastChatSyncFingerprint = fingerprint
                            }
                        }
                    }
                }

                // Reports are persisted before network delivery and retried after restart.
                val reportBatch = noorPendingReports.toList()
                for (event in reportBatch) {
                    val sent = runCatching { noor.report(token, listOf(event)) }.isSuccess
                    if (sent) {
                        noorPendingReports.remove(event)
                        noor.savePendingReports(noorPendingReports.toList())
                    }
                }

                if (conversationsReady && activeNoorMessageId == null && noorPendingMessages.isNotEmpty()) {
                    val message = noorPendingMessages.first()
                    var targetChat = activeConversationId?.takeIf { id ->
                        conversations.any { it.id == id }
                    }
                    if (targetChat == null) {
                        val existing = conversationRepository.load()
                        val available = if (existing.isEmpty()) conversationRepository.newConversation()
                            else existing
                        conversations = available
                        targetChat = available.firstOrNull { it.projectId == null }?.id
                            ?: available.firstOrNull()?.id
                        if (targetChat == null) {
                            val created = conversationRepository.newConversation()
                            conversations = created
                            targetChat = created.firstOrNull()?.id
                        }
                        activeConversationId = targetChat
                    }
                    val chatId = targetChat
                    if (chatId != null) {
                        // Persist and display before trying to acknowledge or generate a reply.
                        val updated = conversationRepository.appendMessage(chatId, message.text, fromUser = true)
                        if (updated != null) {
                            conversations = updated
                            activeConversationId = chatId
                            selectedConversationId = chatId
                            screen = JarvesNavigation.HOME
                            homePopup = HomePopup.CHAT
                            noorPendingMessages.removeAll { it.id == message.id }
                            noor.savePendingInbox(noorPendingMessages.toList())
                            noorHandledIds.add(message.id)
                            val ackEvent = org.json.JSONObject()
                                .put("kind", "ack")
                                .put("message_id", message.id)
                                .put("message", "Jarves received your message.")
                            noorPendingReports.add(ackEvent)
                            noor.savePendingReports(noorPendingReports.toList())
                            // Acknowledge immediately; keep it persisted if the network call fails.
                            if (runCatching { noor.report(token, listOf(ackEvent)) }.isSuccess) {
                                noorPendingReports.remove(ackEvent)
                                noor.savePendingReports(noorPendingReports.toList())
                            }
                            // Use voice only when a live transport is already ready. A missing or
                            // still-connecting session must never leave Noor waiting for a manual Send.
                            activeNoorMessageId = null
                            noorAssistantBuffer.setLength(0)
                            // 0.0.109: Noor's update command runs the updater in
                            // code and reports the result back; no model involved.
                            val noorLoginSite = SocialLoginCommand.fromNoor(message.kind, message.text)
                            if (noorLoginSite != null) {
                                val result = SocialLoginCommand.prompt(noorLoginSite)
                                status = result
                                conversationRepository.appendMessage(chatId, result, fromUser = false)
                                    ?.let { conversations = it }
                                val replyEvent = org.json.JSONObject()
                                    .put("kind", "reply")
                                    .put("message_id", message.id)
                                    .put("message", result)
                                noorPendingReports.add(replyEvent)
                                noor.savePendingReports(noorPendingReports.toList())
                                if (runCatching { noor.report(token, listOf(replyEvent)) }.isSuccess) {
                                    noorPendingReports.remove(replyEvent)
                                    noor.savePendingReports(noorPendingReports.toList())
                                }
                            } else if (UpdateCommand.isNoorUpdateCommand(message.kind, message.text)) {
                                val result = when (UpdateCommand.updateIntent(message.text)) {
                                    UpdateCommand.UpdateIntent.CHECK -> runUpdateCheck()
                                    UpdateCommand.UpdateIntent.VERSION -> {
                                        val current = appReader.installedVersion()
                                        "এখনকার version: ${current.name} (versionCode ${current.code})।"
                                    }
                                    else -> runSelfUpdate()
                                }
                                status = result
                                conversationRepository.appendMessage(chatId, result, fromUser = false)
                                    ?.let { conversations = it }
                                val replyEvent = org.json.JSONObject()
                                    .put("kind", "reply")
                                    .put("message_id", message.id)
                                    .put("message", result)
                                noorPendingReports.add(replyEvent)
                                noor.savePendingReports(noorPendingReports.toList())
                                if (runCatching { noor.report(token, listOf(replyEvent)) }.isSuccess) {
                                    noorPendingReports.remove(replyEvent)
                                    noor.savePendingReports(noorPendingReports.toList())
                                }
                            } else {
                            val live = engine
                            val sentToLive = live != null && connected &&
                                live.sendUserText(message.text)
                            if (sentToLive) {
                                activeNoorMessageId = message.id
                            } else {
                                activeNoorMessageId = null
                                val apiKey = when (val credential = repository.resolveGeminiLiveCredential()) {
                                    is CredentialResult.Success -> credential.apiKey
                                    is CredentialResult.Failure -> legacyFallbackKey()
                                }
                                val chatContext = updated.firstOrNull { it.id == chatId }
                                    ?.messages?.dropLast(1)?.takeLast(12)
                                    ?.joinToString("\n") {
                                        if (it.fromUser) "User: ${it.text}" else "Jarves: ${it.text}"
                                    }.orEmpty()
                                val socialUrl = LinkReader.extractUrls(message.text)
                                    .firstOrNull { ShareIntake.isSocialUrl(it) }
                                val answer = if (socialUrl != null) {
                                    // 0.0.118: hear reel in his own FB app, report back.
                                    suspendCancellableCoroutine { cont ->
                                        hearReelInSocialApp(socialUrl, message.text) { heard ->
                                            if (cont.isActive) cont.resume(heard)
                                        }
                                    }
                                } else try {
                                    if (apiKey.isNullOrBlank()) {
                                        "I received your message, but Jarves has no available Gemini API key. Please configure Gemini in API Providers."
                                    } else {
                                        noor.generateTextReply(apiKey, assistantName, chatContext, message.text)
                                    }
                                } catch (replyError: Exception) {
                                    "I received your message, but could not generate a reply: ${(replyError.message ?: "Unknown error").take(180)}"
                                }
                                // Always put the result (including a useful failure explanation) in chat.
                                conversationRepository.appendMessage(chatId, answer, fromUser = false)
                                    ?.let { conversations = it }
                                val generationFailed = answer.startsWith(
                                    "I received your message, but could not generate a reply:"
                                ) || answer.startsWith(
                                    "I received your message, but Jarves has no available Gemini API key."
                                )
                                val replyEvent = org.json.JSONObject()
                                    .put("kind", if (generationFailed) "failure" else "reply")
                                    .put("message_id", message.id)
                                    .put("message", answer)
                                noorPendingReports.add(replyEvent)
                                noor.savePendingReports(noorPendingReports.toList())
                                // Do not wait for the next five-second poll to deliver the answer.
                                if (runCatching { noor.report(token, listOf(replyEvent)) }.isSuccess) {
                                    noorPendingReports.remove(replyEvent)
                                    noor.savePendingReports(noorPendingReports.toList())
                                }
                            }
                            }
                        }
                    }
                }
            }
            delay(5_000)
        }
    }

    // 0.0.109: on open, and every 30 minutes while open, quietly check for a
    // newer release. If one exists and Sojeeb has not already said no to this
    // exact version, ask him in Bengali — visibly, and by voice when a live
    // session is running. One prompt per version per open; never nag.
    LaunchedEffect(Unit) {
        val prefs = context.getSharedPreferences("jarves_update_prompt", Context.MODE_PRIVATE)
        var promptedThisOpen: String? = null
        delay(8_000)
        while (true) {
            if (!selfUpdateRunning && !updateState.isBusy && pendingUpdatePrompt == null) {
                val result = runCatching { updateManager.check() }.getOrNull()
                if (result is UpdateCheck.Available) {
                    val version = result.release.versionName
                    val dismissed = prefs.getString("dismissed_version", null)
                    if (version != dismissed && version != promptedThisOpen) {
                        promptedThisOpen = version
                        pendingUpdatePrompt = version
                        updateState = UpdateUiState.Available(result.current, result.release)
                        val ask = "একটি update এসেছে ($version), দিতে চাও কি না? হ্যাঁ বললেই আমি নামিয়ে Install-এর screen এনে দেবো, তুমি শুধু Install চাপবে।"
                        status = ask
                        val conversationId = activeConversationId
                        if (conversationId != null) {
                            conversationRepository.appendMessage(conversationId, ask, fromUser = false)
                                ?.let { conversations = it }
                        }
                        // Voice prompt when a session is already live.
                        val live = engine
                        if (live != null && connected) {
                            live.sendUserText(
                                "সজীবকে ঠিক এই কথাটা বাংলায় বলো, আর কিছু যোগ কোরো না: একটি update এসেছে, দিতে চাও কি না?"
                            )
                        }
                    }
                }
            }
            delay(30 * 60 * 1000L)
        }
    }

    val latestEngine = rememberUpdatedState(engine)
    DisposableEffect(Unit) {
        onDispose {
            // Activity leaving composition (destroy, config change, task removed): name it, then
            // make sure neither the socket nor the foreground service outlives the UI.
            latestEngine.value?.stop(CloseInitiator.LIFECYCLE)
            LiveSessionService.stop(context.applicationContext)
            networkMonitor.close()
            // 0.2.47: the app is leaving — the wake listener stops and the
            // mic goes off with it.
            wakeListener.stop()
            wakeMachine.onAppExited()
        }
    }

    val background = Brush.verticalGradient(listOf(Color(0xFF071321), Color(0xFF02060D)))
    MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFF55D9FF), background = Color(0xFF02060D))) {
        Surface(
            Modifier.fillMaxSize(),
            color = if (screen == JarvesNavigation.HOME) Color.Black else Color(0xFF02060D)
        ) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            if (screen == JarvesNavigation.HOME) {
                                Brush.verticalGradient(listOf(Color.Black, Color.Black))
                            } else {
                                background
                            }
                        )
                        // 0.2.93: when did the user last touch this screen?
                        // Every volume write that ever moved the index on this
                        // phone followed a physical tap; every hands-free voice
                        // write was refused. This records the touch so the
                        // trail can prove or kill that correlation.
                        .pointerInput(Unit) {
                            awaitPointerEventScope {
                                while (true) {
                                    awaitPointerEvent(PointerEventPass.Initial)
                                    lastTouchUptimeMillis = SystemClock.uptimeMillis()
                                }
                            }
                        }
                ) {
                    when {
                        prefs == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                        assistantName.isBlank() -> NameSetup(
                            value = assistantNameInput,
                            onChange = { assistantNameInput = it },
                            onSave = {
                                scope.launch { context.jarvesDataStore.edit { it[PrefKeys.ASSISTANT_NAME] = assistantNameInput.trim() } }
                            }
                        )
                        screen == JarvesNavigation.API_PROVIDERS -> ApiProvidersScreen(
                            repository = repository,
                            onBack = { returnFromSettingsChild() },
                            youTubeKeyStore = youTubeKeyStore,
                            onRecordsChanged = { updated ->
                                providers = updated
                                providersLoaded = true
                            }
                        )
                        screen == JarvesNavigation.CHATS -> ChatsScreen(
                            conversations = conversations,
                            selectedConversationId = selectedConversationId,
                            onSelectConversation = { id ->
                                selectedConversationId = id
                                activeConversationId = id
                            },
                            onNewChat = { startNewChat() },
                            onRenameConversation = { id, name -> renameConversation(id, name) },
                            onDeleteConversation = { id -> deleteConversation(id) },
                            // 0.2.46: continue an old chat from its history screen.
                            onContinueChat = { id -> continueChat(id) },
                            onBack = {
                                // 0.2.46: back from a chat inside a project returns
                                // to that project's chat list, not straight to Home.
                                val projectId = projectIdOfOpenChat(conversations, selectedConversationId)
                                selectedConversationId = null
                                if (projectId != null) {
                                    selectedProjectId = projectId
                                    screen = JarvesNavigation.PROJECTS
                                } else {
                                    screen = JarvesNavigation.HOME
                                }
                            }
                        )
                        screen == JarvesNavigation.PROJECTS -> ProjectsScreen(
                            projects = projects,
                            selectedProjectId = selectedProjectId,
                            conversations = conversations,
                            onSelectProject = { id -> selectedProjectId = id },
                            onNewProject = { name ->
                                scope.launch {
                                    if (projectRepository.createProject(name) != null) {
                                        projects = projectRepository.load()
                                        // 0.2.45: stay on the Projects list after
                                        // creating — the new project is seen at the
                                        // top of the list below the New Project
                                        // button; tapping it opens it.
                                    }
                                }
                            },
                            onDeleteProject = { id -> deleteProjectWithChats(id) },
                            onRenameProject = { id, name -> renameProject(id, name) },
                            // 0.2.46: chats inside a project get the same long-press
                            // Edit / Delete as general chats.
                            onRenameConversation = { id, name -> renameConversation(id, name) },
                            onDeleteConversation = { id -> deleteConversation(id) },
                            onOpenChat = { id ->
                                selectedConversationId = id
                                activeConversationId = id
                                screen = JarvesNavigation.CHATS
                            },
                            onNewChatInProject = {
                                selectedProjectId?.let { startNewChat(it) }
                            },
                            onBack = {
                                if (selectedProjectId != null) selectedProjectId = null
                                else returnFromSettingsChild()
                            },
                            createDialogOpen = projectCreateDialogOpen,
                            onCreateDialogChange = { projectCreateDialogOpen = it }
                        )
                        screen == JarvesNavigation.PLUGINS -> PluginsScreen(
                            plugins = PluginRegistry.allPlugins(),
                            enabledIds = enabledPluginIds,
                            onTogglePlugin = { id, checked ->
                                val next = if (checked) enabledPluginIds + id else enabledPluginIds - id
                                enabledPluginIds = next
                                scope.launch {
                                    context.jarvesDataStore.edit { it[PrefKeys.PLUGIN_ENABLED_IDS] = next.joinToString(",") }
                                }
                            },
                            connectedIds = connectedPluginIds,
                            onConnected = { ids -> connectedPluginIds = connectedPluginIds + ids },
                            onBack = { returnFromSettingsChild() }
                        )
                        screen == JarvesNavigation.SKILLS -> SkillsScreen(
                            skills = SkillRegistry.allSkills(),
                            enabledSkillIds = enabledSkillIds,
                            onToggleSkill = { id, checked ->
                                val next = if (checked) enabledSkillIds + id else enabledSkillIds - id
                                enabledSkillIds = next
                                scope.launch {
                                    context.jarvesDataStore.edit { it[PrefKeys.SKILL_ENABLED_IDS] = next.joinToString(",") }
                                }
                            },
                            onBack = { returnFromSettingsChild() }
                        )
                        screen == JarvesNavigation.MEMORY -> MemoryScreen(
                            conversations = conversations,
                            projects = projects,
                            onOpenChat = { id -> continueChat(id) },
                            onBack = { screen = JarvesNavigation.HOME },
                            onNewChat = { startNewChat() }
                        )
                        screen == JarvesNavigation.SETTINGS -> SettingsScreen(
                            assistantName = assistantNameInput.ifBlank { assistantName },
                            appVersionName = appVersionName,
                            updateState = updateState,
                            onCheckUpdate = {
                                if (!updateState.isBusy) {
                                    scope.launch {
                                        updateState = UpdateUiState.Checking
                                        updateState = when (val result = updateManager.check()) {
                                            is UpdateCheck.UpToDate -> UpdateUiState.UpToDate(
                                                result.current,
                                                result.latestName
                                            )
                                            is UpdateCheck.Available -> UpdateUiState.Available(
                                                result.current,
                                                result.release
                                            )
                                            is UpdateCheck.Failed -> UpdateUiState.Failed(
                                                result.failure,
                                                result.detail
                                            )
                                        }
                                    }
                                }
                            },
                            onDownloadUpdate = {
                                val available = updateState as? UpdateUiState.Available
                                if (available != null) {
                                    scope.launch {
                                        val release = available.release
                                        updateState = UpdateUiState.Downloading(release, 0f)
                                        updateState = when (
                                            val downloaded = updateManager.downloadAndVerify(release) { progress ->
                                                updateState = UpdateUiState.Downloading(release, progress)
                                            }
                                        ) {
                                            is UpdateDownload.Ready -> UpdateUiState.ReadyToInstall(
                                                release,
                                                downloaded.path
                                            )
                                            is UpdateDownload.Failed -> UpdateUiState.Failed(
                                                downloaded.failure,
                                                downloaded.detail
                                            )
                                        }
                                    }
                                }
                            },
                            onInstallUpdate = {
                                val ready = updateState as? UpdateUiState.ReadyToInstall
                                if (ready != null) {
                                    when (val outcome = installer.install(java.io.File(ready.path))) {
                                        InstallOutcome.NeedsPermission -> {
                                            installer.openInstallPermissionSettings()
                                            updateState = UpdateUiState.Message(
                                                "Allow app installs, then tap \"Install Update\" again."
                                            )
                                        }
                                        is InstallOutcome.Failed -> updateState =
                                            UpdateUiState.Message("Installation failed: ${outcome.message}")
                                        else -> Unit // Started: InstallResultBus reports the truth.
                                    }
                                }
                            },
                            status = status,
                            providersLoaded = providersLoaded,
                            providerCount = providers.size,
                            enabledProviderCount = providers.count { it.enabled },
                            onBack = { screen = JarvesNavigation.HOME },
                            onOpenApiProviders = { openSettingsChild(JarvesNavigation.API_PROVIDERS) },
                            onOpenProjects = { openSettingsChild(JarvesNavigation.PROJECTS) },
                            onOpenSkills = { openSettingsChild(JarvesNavigation.SKILLS) },
                            onOpenPlugins = { openSettingsChild(JarvesNavigation.PLUGINS) },
                            voiceMode = voiceMode,
                            liveVoice = liveVoice,
                            micSensitivity = micSensitivity,
                            onSelectMicSensitivity = { chosen ->
                                micSensitivity = chosen
                                micSettings.save(chosen)
                            },
                            pingSeconds = pingSeconds,
                            onSelectPingSeconds = { chosen ->
                                pingSeconds = chosen
                                pingSettings.save(chosen)
                            },
                            lastAutoTrace = engine?.lastAutoSearchTrace() ?: "none",
                            lastEndDiagnostics = engine?.endDiagnostics() ?: lastEndDiagnostics,
                            lastCrash = lastCrash,
                            avatarDiagnostics = avatarDiagnosticsText(
                                avatar3dState, avatar3dModel, avatar3dError,
                                avatar3dController.pageDetail
                            ),
                            // 0.2.55: the beep-mute status line — a snapshot
                            // taken when Settings is composed, not live.
                            beepMuteDiagnostics = wakeListenerRef?.beepMuteStatus()
                                ?: "beep mute: n/a",
                            onSelectMode = { chosen ->
                                voiceMode = chosen
                                modeSettings.save(chosen)
                                status = "Voice and search mode: ${chosen.label} — পরের সেশন থেকে কার্যকর"
                            },
                            onSelectVoice = { chosen ->
                                liveVoice = chosen
                                voiceSettings.save(chosen)
                                status = "Voice: ${chosen.voiceName} — পরের সেশন থেকে কার্যকর"
                            },
                            onSaveName = { newName ->
                                scope.launch {
                                    context.jarvesDataStore.edit { it[PrefKeys.ASSISTANT_NAME] = newName }
                                    assistantNameInput = newName
                                    status = "Assistant-এর নাম সংরক্ষণ হয়েছে"
                                }
                            }
                        )
                        else -> Box(modifier = Modifier.fillMaxSize()) {
                            JarvesHomeScreen(
                            geminiEnabled = geminiEnabled,
                            hasKey = hasKey,
                            connected = connected,
                            connecting = connecting,
                            status = status,
                            // 0.2.86: the volume trail — drawn above the
                            // avatar's own status text, blank when idle.
                            volumeReport = volumeReport,
                            // 0.2.89: the plain one-call volume test (the
                            // comparison app's exact write), tap-able with the
                            // Live session off and on.
                            // 0.2.91: the button runs the SAME function the
                            // voice command runs, so a tap and a voice command
                            // can only differ in conditions, never in code —
                            // and both trails carry the same diagnostics.
                            // 0.2.93: the reference tap keeps the single
                            // proven write (voiceRoutes = false), so the two
                            // trails stay directly comparable.
                            wakeState = wakeState,
                            wakeListenerAvailable = wakeListenerAvailable && micPermissionGranted,
                            // 0.2.49: the 3D avatar — its load state, the
                            // WebView controller, the live voice level and
                            // voice state, and the Your World items for the
                            // Visual Hub tab. onAvatar3dReady records which
                            // model rendered (rpm = realistic woman, jogger
                            // = low-poly woman) — the phone test should say
                            // which one appears.
                            avatar3dState = avatar3dState,
                            avatar3dController = avatar3dController,
                            onAvatar3dReady = { model ->
                                avatar3dModel = model
                                avatar3dState = Avatar3dLoadState.READY
                            },
                            onAvatar3dError = { message ->
                                // 0.2.50: keep the reason — Home shows it
                                // and Diagnostics records it.
                                avatar3dError = message
                                avatar3dState = Avatar3dLoadState.FAILED
                            },
                            avatar3dError = avatar3dError,
                            onRetryAvatar3d = {
                                // 0.2.50: back to LOADING recomposes the
                                // WebView (a fresh page load) and restarts
                                // the 30 s outer timeout above.
                                avatar3dError = ""
                                avatar3dState = Avatar3dLoadState.LOADING
                            },
                            avatarGesture = avatarGesture,
                            talkLevel = talkLevel,
                            voiceState = avatarVoice,
                            yourWorldItems = demoYourWorldItems(),
                            onGesture = { name ->
                                avatar3dController.sendGesture(name)
                                avatarGesture = name
                            },
                            onVoiceClick = { coreHomeClick() },
                            onOpenMemory = { screen = JarvesNavigation.MEMORY },
                            onOpenSkills = {
                                settingsChildReturnToSettings = false
                                screen = JarvesNavigation.SKILLS
                            },
                            // 0.2.49: PROJECTS sits directly below SKILLS in
                            // the SYSTEM MODULES box — no separate nav box.
                            onOpenProjects = {
                                settingsChildReturnToSettings = false
                                screen = JarvesNavigation.PROJECTS
                            },
                            onOpenSettings = { handleHomeCommand(HomeCommand.OPEN_SETTINGS) },
                            onOpenChat = { handleHomeCommand(HomeCommand.OPEN_CHAT) },
                            onOpenYourWorld = { homePopup = HomePopup.YOUR_WORLD },
                            sleepRequested = homeSleepRequested,
                            assistantName = assistantNameInput.ifBlank { assistantName },
                            busy = searchBusy || attachmentBusy || selfUpdateRunning || updateState.isBusy,
                            onLiveActiveClick = { liveActiveHome() },
                            onCoreClick = { coreHomeClick() },
                            onSleepClick = { handleHomeCommand(HomeCommand.SLEEP) }
                            )
                        }
                    }
                    // ---- 0.2.47: home-page popups — only one opens at a time.
                    when (homePopup) {
                        HomePopup.YOUR_WORLD -> YourWorldDialog(
                            items = demoYourWorldItems(),
                            onDismiss = { homePopup = HomePopup.NONE }
                        )
                        HomePopup.CHAT -> ChatPopupDialog(
                            messages = popupMessages(conversations, activeConversationId),
                            liveConnected = connected,
                            assistantName = assistantNameInput.ifBlank { assistantName },
                            onSend = { text -> sendChatText(text) },
                            onAttach = { uri, caption -> sendChatAttachment(uri, caption) },
                            onOpenLink = { url -> openBrowserPage(url) },
                            onDismiss = {
                                // 0.2.48: dismissing mid-dictation hands the
                                // mic back to the wake listener.
                                chatMicActive = false
                                homePopup = HomePopup.NONE
                            },
                            // 0.2.48: New Chat inside the popup — a fresh
                            // conversation, old chats stay saved in MEMORY.
                            onNewChat = { startNewChat() },
                            onChatMicStart = {
                                wakeListener.stop()
                                chatMicActive = true
                            },
                            onChatMicEnd = { chatMicActive = false },
                            // 0.2.57: the chat mic listens in the picked
                            // language; the choice is saved like the name.
                            micLanguage = chatMicLanguage,
                            onMicLanguageChange = { language ->
                                chatMicLanguage = language
                                scope.launch { context.jarvesDataStore.edit { it[PrefKeys.CHAT_MIC_LANGUAGE] = language.tag } }
                            }
                        )
                        HomePopup.NONE -> Unit
                    }
                    // ---- 0.2.20: the version list ("কোনটা শুনবেন?") floats
                    // above every screen; a tap opens the browser player.
                    versionChoices?.let { videos ->
                        YouTubeVersionPicker(
                            videos = videos,
                            onPick = { video -> playYouTubeVideo(video) },
                            onClose = { versionChoices = null }
                        )
                    }
                    youTubeIssue?.let { issue ->
                        YouTubePlaybackFailureDialog(issue, onDismiss = { youTubeIssue = null })
                    }
                    // 0.2.35: the browser player, opened when the own player
                    // could not play the video. 0.2.38: a general page opens here too.
                    // 0.2.39: the small-window state is owned by the activity
                    // now, so voice minimize/maximize drive it too.
                    if (browserVideoId != null || browserPageUrl != null) {
                        YouTubeBrowserPlayer(
                            videoId = browserVideoId,
                            pageUrl = browserPageUrl,
                            controller = youTubeBrowserController,
                            small = browserSmall,
                            onToggleSmall = { setBrowserSmall(!browserSmall) },
                            onClose = { closeYouTubePlayer() }
                        )
                    }
                }
        }
    }
}

@Composable
private fun YouTubePlaybackFailureDialog(issue: YouTubePlaybackIssue, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val watchUrl = officialYouTubeWatchUrl(issue.videoId)
    var appUnavailable by remember(issue) { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(issue.message) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(issue.diagnostic)
                if (appUnavailable) Text("এই ডিভাইসে অফিসিয়াল YouTube অ্যাপ খোলা যায়নি।")
            }
        },
        confirmButton = {
            if (watchUrl != null) {
                TextButton(onClick = {
                    try {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(watchUrl))
                            .setPackage("com.google.android.youtube"))
                        onDismiss()
                    } catch (_: ActivityNotFoundException) {
                        appUnavailable = true
                    } catch (_: SecurityException) {
                        appUnavailable = true
                    }
                }) { Text("YouTube অ্যাপে খুলুন") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("বন্ধ করুন") } }
    )
}

@Composable
private fun NameSetup(value: String, onChange: (String) -> Unit, onSave: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Give your assistant a name", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        Text("এই নামটি অ্যাপের ভেতরে Assistant-এর পরিচয় হবে।", color = Color(0xFFB8C9D8))
        Spacer(Modifier.height(20.dp))
        JarvesTextField(
            value = value,
            onValueChange = onChange,
            placeholder = "Assistant name",
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(16.dp))
        Button(onClick = onSave, enabled = value.trim().isNotEmpty(), modifier = Modifier.fillMaxWidth()) { Text("Continue") }
    }
}

private val SettingsUiBackground = MuseColors.Background
private val SettingsUiCard = MuseColors.Card
private val SettingsUiText = MuseColors.TextPrimary
private val SettingsUiSubtitle = MuseColors.TextSecondary
private val SettingsUiMuted = MuseColors.TextMuted
private val SettingsUiBorder = MuseColors.Border

/** Shared grouped list surface used by Settings and the About page. */
@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
    MuseCard { content() }
}

@Composable
private fun SettingsSectionLabel(text: String) {
    MuseSectionLabel(text)
}

/** Compact Settings row; all navigation and trailing callbacks use the shared Muse row. */
@Composable
private fun SettingsRow(
    icon: ImageVector,
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: String? = null,
    onTrailingClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    showChevron: Boolean = true,
    divider: Boolean = false
) {
    MuseRow(
        title = title,
        onClick = onClick,
        modifier = modifier,
        icon = icon,
        trailing = trailing,
        trailingColor = SettingsUiMuted,
        onTrailingClick = onTrailingClick,
        enabled = enabled,
        showChevron = showChevron,
        divider = divider
    )
}

@Composable
private fun SettingsScreen(
    assistantName: String,
    appVersionName: String = "",
    updateState: UpdateUiState = UpdateUiState.Idle,
    onCheckUpdate: () -> Unit = {},
    onDownloadUpdate: () -> Unit = {},
    onInstallUpdate: () -> Unit = {},
    status: String,
    providersLoaded: Boolean,
    providerCount: Int,
    enabledProviderCount: Int,
    onBack: () -> Unit,
    onOpenApiProviders: () -> Unit,
    onOpenProjects: () -> Unit = {},
    onOpenSkills: () -> Unit = {},
    onOpenPlugins: () -> Unit = {},
    onSaveName: (String) -> Unit,
    voiceMode: VoiceSearchMode = VoiceSearchMode.DEFAULT,
    onSelectMode: (VoiceSearchMode) -> Unit = {},
    // 0.2.28: the chosen Live voice; default Aoede.
    liveVoice: LiveVoice = LiveVoice.DEFAULT,
    onSelectVoice: (LiveVoice) -> Unit = {},
    micSensitivity: MicSensitivity = MicSensitivity.DEFAULT,
    onSelectMicSensitivity: (MicSensitivity) -> Unit = {},
    // 0.2.13 (task 3): the hidden ping experiment, 0 = off.
    pingSeconds: Int = LivePingSetting.DEFAULT_SECONDS,
    onSelectPingSeconds: (Int) -> Unit = {},
    lastAutoTrace: String = "none",
    lastEndDiagnostics: String = "none",
    // 0.2.34: the last crash (read at startup, "none" when absent).
    lastCrash: String = "none",
    // 0.2.50: the 3D avatar diagnostics line (state, figure, exact failure
    // reason) — the only place a failed avatar explains itself.
    avatarDiagnostics: String = "3D avatar: unknown",
    // 0.2.55: the beep-mute status line (held/released + whether each
    // stream actually muted) from WakeWordListener.
    beepMuteDiagnostics: String = "beep mute: n/a"
) {
    var editingName by remember(assistantName) { mutableStateOf(assistantName.isBlank()) }
    var draftName by remember(assistantName) { mutableStateOf(assistantName) }
    // Developer tools remain hidden behind three quick taps on the version.
    var developerPopupOpen by remember { mutableStateOf(false) }
    var aboutOpen by remember { mutableStateOf(false) }
    var versionTapCount by remember { mutableStateOf(0) }
    var lastVersionTapAt by remember { mutableStateOf(0L) }
    var voiceSearchExpanded by remember { mutableStateOf(false) }
    var voiceExpanded by remember { mutableStateOf(false) }
    var diagnosticsExpanded by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val displayVersion = appVersionName.ifBlank { BuildConfig.VERSION_NAME }
    val onVersionTap: () -> Unit = {
        val now = android.os.SystemClock.elapsedRealtime()
        versionTapCount = if (now - lastVersionTapAt > 900L) 1 else versionTapCount + 1
        lastVersionTapAt = now
        if (versionTapCount >= 3) {
            aboutOpen = false
            developerPopupOpen = true
            versionTapCount = 0
            lastVersionTapAt = 0L
        }
    }
    val diagnostics = buildString {
        append("Jarves $displayVersion").append('\n')
        append("mode=").append(voiceMode.label).append(" | mic=").append(micSensitivity.label)
            .append(" | voice=").append(liveVoice.voiceName).append('\n')
        append(lastAutoTrace).append('\n')
        append(avatarDiagnostics).append('\n')
        append(beepMuteDiagnostics).append('\n')
        append("--- Last session ---").append('\n')
        append(lastEndDiagnostics).append('\n')
        if (lastCrash != "none") append("Last crash: ").append(lastCrash).append('\n')
        if (status.isNotBlank()) append(status)
    }
    // Keep active updater feedback available without adding a subtitle to the row.
    val showUpdateStatus = updateState !is UpdateUiState.Idle && updateState !is UpdateUiState.UpToDate
    val updateAction: () -> Unit = when (updateState) {
        is UpdateUiState.Available -> onDownloadUpdate
        is UpdateUiState.ReadyToInstall -> onInstallUpdate
        else -> onCheckUpdate
    }
    val availableRelease = (updateState as? UpdateUiState.Available)?.release

    BackHandler(enabled = !developerPopupOpen) {
        if (aboutOpen) aboutOpen = false else onBack()
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(SettingsUiBackground)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = MuseDimens.ScreenPadding)
    ) {
        Spacer(Modifier.height(8.dp))
        MuseTopBar(
            title = if (aboutOpen) "About" else "Settings",
            onBack = { if (aboutOpen) aboutOpen = false else onBack() }
        )
        if (aboutOpen) {
            SettingsAboutContent(
                modifier = Modifier.weight(1f).padding(top = 20.dp),
                versionName = displayVersion,
                onOpenDeveloper = {
                    aboutOpen = false
                    developerPopupOpen = true
                },
                onVersionTap = onVersionTap
            )
        } else {
            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(top = 20.dp)
            ) {
                SettingsSectionLabel("WORKSPACE")
                SettingsCard {
                    if (editingName) {
                        Column(Modifier.padding(16.dp)) {
                            Text(
                                text = "Assistant Name",
                                color = SettingsUiText,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(Modifier.height(10.dp))
                            OutlinedTextField(
                                value = draftName,
                                onValueChange = { draftName = it },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                placeholder = { Text("Assistant name", color = SettingsUiMuted) },
                                shape = RoundedCornerShape(10.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = SettingsUiText,
                                    unfocusedTextColor = SettingsUiText,
                                    focusedContainerColor = SettingsUiCard,
                                    unfocusedContainerColor = SettingsUiCard,
                                    cursorColor = SettingsUiText,
                                    focusedBorderColor = SettingsUiText,
                                    unfocusedBorderColor = SettingsUiBorder,
                                    focusedPlaceholderColor = SettingsUiMuted,
                                    unfocusedPlaceholderColor = SettingsUiMuted
                                )
                            )
                            Spacer(Modifier.height(8.dp))
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                if (assistantName.isNotBlank()) {
                                    TextButton(onClick = {
                                        draftName = assistantName
                                        editingName = false
                                    }) {
                                        Text("Cancel", color = SettingsUiSubtitle)
                                    }
                                }
                                TextButton(
                                    onClick = {
                                        onSaveName(draftName.trim())
                                        editingName = false
                                    },
                                    enabled = draftName.trim().isNotEmpty()
                                ) {
                                    Text("Save", color = SettingsUiText)
                                }
                            }
                        }
                    } else {
                        SettingsRow(
                            icon = JarvesIcons.User,
                            title = "Assistant Name",
                            trailing = assistantName.ifBlank { "Maya" },
                            onClick = {
                                draftName = assistantName
                                editingName = true
                            },
                            divider = true
                        )
                        SettingsRow(
                            icon = JarvesIcons.Folder,
                            title = "Projects",
                            onClick = onOpenProjects,
                            divider = true
                        )
                        SettingsRow(
                            icon = JarvesIcons.Sparkles,
                            title = "Skills",
                            onClick = onOpenSkills,
                            divider = true
                        )
                        SettingsRow(
                            icon = JarvesIcons.Puzzle,
                            title = "Plugins",
                            onClick = onOpenPlugins,
                            divider = true
                        )
                        SettingsRow(
                            icon = JarvesIcons.KeyRound,
                            title = "API Keys",
                            onClick = onOpenApiProviders
                        )
                    }
                }

                Spacer(Modifier.height(28.dp))
                SettingsSectionLabel("APP")
                SettingsCard {
                    SettingsRow(
                        icon = JarvesIcons.Link,
                        title = "Check for Updates",
                        onClick = updateAction,
                        trailing = displayVersion,
                        onTrailingClick = onVersionTap,
                        enabled = !updateState.isBusy,
                        divider = true
                    )
                    if (availableRelease != null && availableRelease.notes.isNotBlank()) {
                        Text(
                            text = availableRelease.notes.take(600),
                            color = SettingsUiSubtitle,
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                        )
                    }
                    if (showUpdateStatus) {
                        Text(
                            text = updateState.resultLine(),
                            color = SettingsUiSubtitle,
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                        )
                    }
                    SettingsRow(
                        icon = JarvesIcons.Info,
                        title = "About",
                        onClick = { aboutOpen = true }
                    )
                }
                Spacer(Modifier.height(24.dp))
            }
            Text(
                text = "Jarves $displayVersion",
                color = SettingsUiMuted,
                fontSize = 13.sp,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .clickable(onClickLabel = "Open developer options", onClick = onVersionTap)
            )
            Spacer(Modifier.height(18.dp))
        }
    }

    if (developerPopupOpen) {
        AlertDialog(
            onDismissRequest = { developerPopupOpen = false },
            title = { Text("Developer Options", color = JarvesColors.TextPrimary) },
            text = {
                Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState())) {
                    Row(
                        Modifier.fillMaxWidth().clickable { voiceSearchExpanded = !voiceSearchExpanded }
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Voice & Search Mode", color = JarvesColors.TextPrimary,
                            fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f))
                        Text(if (voiceSearchExpanded) "−" else "+", color = JarvesColors.Accent)
                    }
                    if (voiceSearchExpanded) {
                        VoiceSearchMode.entries.forEach { entry ->
                            VoiceModeRow(mode = entry, selected = entry == voiceMode,
                                onSelect = { onSelectMode(entry) })
                        }
                    }
                    Spacer(Modifier.fillMaxWidth().height(1.dp).background(JarvesColors.Border))
                    Row(
                        Modifier.fillMaxWidth().clickable { voiceExpanded = !voiceExpanded }
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Voice", color = JarvesColors.TextPrimary,
                            fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f))
                        Text(if (voiceExpanded) "−" else "+", color = JarvesColors.Accent)
                    }
                    if (voiceExpanded) {
                        LiveVoice.entries.forEach { entry ->
                            LiveVoiceRow(voice = entry, selected = entry == liveVoice,
                                onSelect = { onSelectVoice(entry) })
                        }
                    }
                    Spacer(Modifier.fillMaxWidth().height(1.dp).background(JarvesColors.Border))
                    Row(
                        Modifier.fillMaxWidth().clickable { diagnosticsExpanded = !diagnosticsExpanded }
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Advanced Diagnostics", color = JarvesColors.TextPrimary,
                            fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f))
                        Text(if (diagnosticsExpanded) "−" else "+", color = JarvesColors.Accent)
                    }
                    if (diagnosticsExpanded) {
                        SectionLabel("Mic sensitivity")
                        Spacer(Modifier.height(4.dp))
                        MicSensitivity.entries.forEach { option ->
                            MicSensitivityRow(option = option, selected = option == micSensitivity,
                                onSelect = { onSelectMicSensitivity(option) })
                        }
                        Spacer(Modifier.height(8.dp))
                        SectionLabel("Ping experiment (half-open test)")
                        Spacer(Modifier.height(4.dp))
                        LivePingSetting.OPTIONS.forEach { seconds ->
                            MicSensitivityRow(label = LivePingSetting.label(seconds),
                                selected = seconds == pingSeconds,
                                onClickLabel = "Ping " + LivePingSetting.label(seconds),
                                onSelect = { onSelectPingSeconds(seconds) })
                        }
                        Spacer(Modifier.height(8.dp))
                        JarvesTextAction(text = "Copy diagnostics",
                            onClick = { copyToClipboard(context, "Jarves diagnostics", diagnostics) })
                        Spacer(Modifier.height(8.dp))
                        SelectionContainer {
                            Text(text = diagnostics, color = JarvesColors.TextMuted,
                                fontSize = 10.5.sp, lineHeight = 14.sp)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { developerPopupOpen = false }) { Text("Close") }
            }
        )
    }
}

/** About content keeps the existing version, battery and developer controls in the dark style. */
@Composable
private fun SettingsAboutContent(
    versionName: String,
    onOpenDeveloper: () -> Unit,
    onVersionTap: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
    ) {
        SettingsCard {
            SettingsRow(
                icon = JarvesIcons.Settings,
                title = "Version",
                trailing = versionName,
                onClick = onVersionTap,
                showChevron = false,
                divider = true
            )
            TextButton(
                onClick = onOpenDeveloper,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)
            ) {
                Text("Developer Options", color = SettingsUiText, fontSize = 15.sp)
            }
        }
        Spacer(Modifier.height(24.dp))
        BatteryOptimizationOption(light = true, forceShow = true)
        Spacer(Modifier.height(32.dp))
    }
}

/** Never launched automatically. This is for the core, user-started screen-off voice feature. */
@Composable
private fun BatteryOptimizationOption(light: Boolean = false, forceShow: Boolean = false) {
    val context = LocalContext.current
    val prefs = remember(context) {
        context.getSharedPreferences("battery_optimization_prompt", Context.MODE_PRIVATE)
    }
    var asked by remember(prefs) { mutableStateOf(prefs.getBoolean("asked", false)) }
    var exempt by remember(context) { mutableStateOf(SystemChecks.isIgnoringBatteryOptimizations(context) == true) }
    var unavailable by remember { mutableStateOf(false) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        exempt = SystemChecks.isIgnoringBatteryOptimizations(context) == true
    }
    if (!forceShow && (exempt || (asked && !unavailable))) return

    val requestExemption: () -> Unit = {
        // https://developer.android.com/reference/android/provider/Settings#ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS
        runCatching {
            request.launch(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                Uri.fromParts("package", context.packageName, null)))
            prefs.edit().putBoolean("asked", true).apply()
            asked = true
        }.onFailure { unavailable = true }
        Unit
    }
    val primaryText = if (light) SettingsUiText else JarvesColors.TextPrimary
    val secondaryText = if (light) SettingsUiSubtitle else JarvesColors.TextSecondary
    val mutedText = if (light) SettingsUiMuted else JarvesColors.TextMuted

    Spacer(Modifier.height(JarvesDimens.SectionGap))
    if (light) {
        SettingsSectionLabel("BATTERY OPTIMIZATION")
    } else {
        SectionLabel("ব্যাটারি অপ্টিমাইজেশন")
    }
    Spacer(Modifier.height(8.dp))
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(if (light) MuseDimens.CardRadius else JarvesDimens.CardRadius))
            .background(if (light) SettingsUiCard else JarvesColors.Surface)
            .border(
                1.dp,
                if (light) SettingsUiBorder else JarvesColors.Border,
                RoundedCornerShape(if (light) MuseDimens.CardRadius else JarvesDimens.CardRadius)
            )
    ) {
        Column(Modifier.padding(JarvesDimens.CardPadding)) {
            Text(
                "ছাড় দিলে স্ক্রিন বন্ধেও ভয়েস সংযোগ সচল থাকতে পারে, তবে ব্যাটারি বেশি খরচ হতে পারে।",
                color = secondaryText,
                fontSize = 12.sp
            )
            if (unavailable) {
                Text("ছাড় দিতে ফোনের ব্যাটারি সেটিংস খুলুন।", color = mutedText, fontSize = 12.sp)
            } else if (light) {
                TextButton(onClick = requestExemption, modifier = Modifier.fillMaxWidth()) {
                    Text("Allow battery optimization", color = primaryText, fontSize = 14.sp)
                }
            } else {
                JarvesTextAction(text = "ছাড় চাই (ঐচ্ছিক)", onClick = requestExemption)
            }
        }
    }
}

/** One mic-sensitivity option: a radio dot, the label and a short Bengali explanation. */
@Composable
private fun MicSensitivityRow(
    option: MicSensitivity,
    selected: Boolean,
    onSelect: () -> Unit
) = MicSensitivityRow(
    label = option.label,
    selected = selected,
    onClickLabel = "Select ${option.label}",
    onSelect = onSelect,
    detail = option.detail
)

/** Same radio row, driven by a plain label so 0.2.13 can reuse it for the ping experiment. */
@Composable
private fun MicSensitivityRow(
    label: String,
    selected: Boolean,
    onClickLabel: String,
    onSelect: () -> Unit,
    detail: String? = null
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = JarvesDimens.TouchTarget)
            .clickable(onClickLabel = onClickLabel, onClick = onSelect)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(16.dp)
                .clip(CircleShape)
                .border(
                    1.5.dp,
                    if (selected) JarvesColors.Accent else JarvesColors.Border,
                    CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            if (selected) {
                Box(
                    Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(JarvesColors.Accent)
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = label,
                color = JarvesColors.TextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
            if (detail != null) {
                Text(
                    text = detail,
                    color = JarvesColors.TextMuted,
                    fontSize = 10.5.sp,
                    lineHeight = 14.sp
                )
            }
        }
    }
}

/** Navigation row to the single place where providers and credentials are managed. */
@Composable
private fun ApiProvidersRow(
    providerCount: Int,
    enabledCount: Int,
    loaded: Boolean,
    onClick: () -> Unit
) {
    val trailing = when {
        !loaded -> "Loading…"
        providerCount == 0 -> "No providers"
        else -> "$providerCount saved · $enabledCount enabled"
    }
    MuseRow(
        title = "API Providers",
        icon = JarvesIcons.KeyRound,
        onClick = onClick,
        trailing = trailing
    )
}

/**
 * Puts [text] on the system clipboard. Used by the diagnostic line so the user can send the exact
 * on-device numbers without retyping them. The API key never reaches this text: everything that
 * arrives here has already been scrubbed by the search client.
 */
private fun copyToClipboard(context: android.content.Context, label: String, text: String) {
    runCatching {
        val manager = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE)
            as? android.content.ClipboardManager ?: return
        manager.setPrimaryClip(android.content.ClipData.newPlainText(label, text))
    }
}

/**
 * One selectable voice/search mode. Radio-style: the dot shows which mode the next session uses,
 * and the model ID is printed underneath so the choice is auditable from the screen.
 */
@Composable
private fun VoiceModeRow(
    mode: VoiceSearchMode,
    selected: Boolean,
    onSelect: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = JarvesDimens.TouchTarget)
            .clickable(onClickLabel = "Select ${mode.label} mode", onClick = onSelect)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(16.dp)
                .clip(androidx.compose.foundation.shape.CircleShape)
                .border(
                    1.5.dp,
                    if (selected) JarvesColors.Accent else JarvesColors.Border,
                    androidx.compose.foundation.shape.CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            if (selected) {
                Box(
                    Modifier
                        .size(8.dp)
                        .clip(androidx.compose.foundation.shape.CircleShape)
                        .background(JarvesColors.Accent)
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(mode.label, color = JarvesColors.TextPrimary, fontSize = 13.5.sp)
            Text(mode.detail, color = JarvesColors.TextMuted, fontSize = 10.5.sp, lineHeight = 14.sp)
            Text(mode.model, color = JarvesColors.TextMuted, fontSize = 10.sp)
        }
    }
}

/**
 * 0.2.28: one selectable Live voice. Radio-style, like [VoiceModeRow]: the dot shows
 * which voice the next session uses.
 */
@Composable
private fun LiveVoiceRow(
    voice: LiveVoice,
    selected: Boolean,
    onSelect: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = JarvesDimens.TouchTarget)
            .clickable(onClickLabel = "Select ${voice.voiceName} voice", onClick = onSelect)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(16.dp)
                .clip(androidx.compose.foundation.shape.CircleShape)
                .border(
                    1.5.dp,
                    if (selected) JarvesColors.Accent else JarvesColors.Border,
                    androidx.compose.foundation.shape.CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            if (selected) {
                Box(
                    Modifier
                        .size(8.dp)
                        .clip(androidx.compose.foundation.shape.CircleShape)
                        .background(JarvesColors.Accent)
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(voice.voiceName, color = JarvesColors.TextPrimary, fontSize = 13.5.sp)
            Text(voice.detail, color = JarvesColors.TextMuted, fontSize = 10.5.sp, lineHeight = 14.sp)
        }
    }
}

/**
 * 0.2.46: Back from an open chat — the project the open chat belongs to, if any.
 * Back returns to that project's chat list; a general chat (or no open chat)
 * has no project, so Back goes Home (in-app back) or just closes the chat
 * (system back). Kept as a pure top-level function so it is unit-testable.
 */
internal fun projectIdOfOpenChat(
    conversations: List<Conversation>,
    conversationId: String?
): String? =
    conversationId?.let { id -> conversations.firstOrNull { it.id == id }?.projectId }


/**
 * 0.2.85: the phone's real media-stream volume, read from AudioManager.
 *
 * 0.2.79–0.2.84 passed a percent around and could not tell a real change from
 * a rounding artifact, nor a muted stream from a quiet one. [MusicVolumeState]
 * carries the raw index, the stream max and the mute flag, so the tool result
 * reports what this phone actually did.
 */
internal fun musicVolumeState(context: Context): MusicVolumeState? {
    val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return null
    val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
    val index = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
    return MusicVolumeState(
        percent = MusicVolumeMath.percentForIndex(index, max),
        index = index,
        max = max,
        muted = runCatching { audio.isStreamMute(AudioManager.STREAM_MUSIC) }.getOrDefault(false),
        writable = hasVolumePermission(context)
    )
}

/**
 * 0.2.86: does this app hold MODIFY_AUDIO_SETTINGS?
 *
 * This is the 0.2.85 phone-test root cause, made visible. Without the
 * permission AudioService's setStreamVolume()/adjustStreamVolume() drop the
 * request and return normally (no exception, no change), while the
 * permission-free getStreamVolume() keeps reporting the old index — which is
 * exactly what the phone showed: "did not move", every direction, every time.
 * It is a normal permission, so it is granted at install; this check only
 * proves the merged manifest really carries it.
 */
internal fun hasVolumePermission(context: Context): Boolean =
    context.checkSelfPermission(Manifest.permission.MODIFY_AUDIO_SETTINGS) ==
        PackageManager.PERMISSION_GRANTED

/** The media volume percent, for callers that only need the number. */
internal fun musicVolumePercent(context: Context): Int? = musicVolumeState(context)?.percent

/**
 * 0.2.87: what one volume command really did — the state before and after,
 * which mechanism moved it, whether the permission was there, any error, and
 * the phone state that decides whether Android accepts a write at all.
 * [MusicVolumeReport] turns this into the two lines Home shows.
 */
internal data class VolumeAttempt(
    val before: MusicVolumeState?,
    val after: MusicVolumeState?,
    val mechanism: String,
    val permitted: Boolean,
    val error: String? = null,
    val environment: String = "",
    /**
     * 0.2.91: the facts that can make the SAME binder call behave differently
     * on two different taps — thread, audio mode, media activity, this
     * process's importance, the app-op verdict at write time, and the index
     * sampled after the write. The 0.2.90 phone test showed the tap moving the
     * index while the voice command did not, with the same call and the same
     * thread, so these are what is left to compare.
     */
    val diagnostics: String = ""
)

/**
 * 0.2.93: applies one volume command, and for the hands-free voice path tries
 * every route the phone might accept, each one named on the trail.
 *
 * Where it stands: on this phone every volume write that ever moved the index
 * followed a physical tap (the VOLUME TEST button, and AGI's mic button before
 * its voice command); every hands-free voice write is refused with the music
 * stream unmuted, the process in the foreground, the app-op note allowed, no
 * media playing, no audio mode set, and the index flat for 800 ms. Tap and
 * voice already run the same function. So the voice path now tries, in order,
 * and stops at the first route that moves the index:
 *  1. `plain`    — setStreamVolume(STREAM_MUSIC, target, FLAG_SHOW_UI), the
 *                  call the button proves works, plus one identical repeat;
 *  2. `flags0`   — the same write with flags 0: a panel-showing write may be
 *                  gesture-gated on this ROM, and the trail is what tells us;
 *  3. `adjust0`  — adjustStreamVolume(STREAM_MUSIC, raise/lower, 0), the
 *                  platform's own step without the panel;
 *  4. `mediakey` — dispatchMediaKeyEvent(KEYCODE_VOLUME_UP/DOWN), the media
 *                  button channel, never tried in this app before;
 *  5. `defer`    — wait for the audio to go audibly idle (nothing on the music
 *                  stream for a moment), then repeat the plain write, bounded
 *                  and timestamped. Every failed voice write so far happened
 *                  mid-turn while reply audio was starting.
 * The busy wait of route 5 is a coroutine `delay`, so a deferred write never
 * blocks the UI thread.
 */
@Suppress("DEPRECATION") // adjustStreamVolume()/noteOpNoThrow(): still the app API.
internal suspend fun applyMusicVolume(
    context: Context,
    action: String,
    wakeListening: Boolean? = null,
    voiceRoutes: Boolean = false
): VolumeAttempt {
    val permitted = hasVolumePermission(context)
    val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        ?: return VolumeAttempt(null, null, "no AudioManager", permitted)
    val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
    val beforeIndex = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
    val before = MusicVolumeState(
        percent = MusicVolumeMath.percentForIndex(beforeIndex, max),
        index = beforeIndex,
        max = max,
        muted = runCatching { audio.isStreamMute(AudioManager.STREAM_MUSIC) }
            .getOrDefault(false),
        writable = permitted
    )
    val target: Int = when {
        action == "volume_up" -> MusicVolumeMath.steppedIndex(beforeIndex, max, +5)
        action == "volume_down" -> MusicVolumeMath.steppedIndex(beforeIndex, max, -5)
        action.startsWith("volume_set:") -> {
            val percent = action.removePrefix("volume_set:").trim().toIntOrNull()
                ?: return VolumeAttempt(
                    before, musicVolumeState(context), "not a percent", permitted,
                    environment = volumeEnvironment(context)
                )
            MusicVolumeMath.indexForPercent(percent, max)
        }
        else -> return VolumeAttempt(
            before, musicVolumeState(context), "not a volume action", permitted,
            environment = volumeEnvironment(context)
        )
    }
    val mechanisms = mutableListOf<String>()
    var error: String? = null
    fun music(): Int = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
    fun done(): Boolean = music() != beforeIndex

    // The conditions AT WRITE TIME, before anything is sent.
    val threadName = Thread.currentThread().name
    val modeAtWrite = runCatching { audio.mode }.getOrNull()
    val mediaAtWrite = runCatching { audio.isMusicActive }.getOrNull()
    val importance = myProcessImportance()
    val noteVerdict = appOpNoteVerdict(context, "android:audio_media_volume")
    val mutedAtWrite = runCatching { audio.isStreamMute(AudioManager.STREAM_MUSIC) }.getOrNull()

    val trace = mutableListOf<Int>()
    val mediaTrace = mutableListOf<Boolean>()
    fun sample() {
        trace += music()
        mediaTrace += runCatching { audio.isMusicActive }.getOrDefault(false)
    }

    val direction =
        if (target > beforeIndex) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER

    if (target == beforeIndex) {
        mechanisms += "already at target $beforeIndex/$max"
        sample()
    } else {
        // 0.2.96 (Noor): phone-proven on 0.2.95 — a hands-free voice write is
        // refused until a touch event reaches the window (7% -> 100% once
        // touchwrite ran). So for voice commands, dispatch the corner touch
        // FIRST, then make the proven plain write immediately.
        if (voiceRoutes) {
            mechanisms += "touchfirst"
            try {
                val decor = (context as? Activity)?.window?.decorView
                if (decor != null) {
                    val now = SystemClock.uptimeMillis()
                    val down = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, 4f, 4f, 0)
                    val up = MotionEvent.obtain(now, now + 50, MotionEvent.ACTION_UP, 4f, 4f, 0)
                    decor.dispatchTouchEvent(down)
                    decor.dispatchTouchEvent(up)
                    down.recycle()
                    up.recycle()
                }
                kotlinx.coroutines.delay(120)
            } catch (exception: Exception) {
                error = describeVolumeError(exception)
            }
        }
        // 1. The proven call: same stream, same flags, same thread as the button.
        mechanisms += "plain $beforeIndex→$target"
        try {
            if (before.muted) {
                audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, 0)
            }
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, target, AudioManager.FLAG_SHOW_UI)
        } catch (exception: Exception) {
            error = describeVolumeError(exception)
        }
        sample()
        // One identical repeat after a short pause — same call, nothing new.
        if (!done()) {
            kotlinx.coroutines.delay(VOLUME_REPEAT_DELAY_MILLIS)
            try {
                audio.setStreamVolume(AudioManager.STREAM_MUSIC, target, AudioManager.FLAG_SHOW_UI)
            } catch (exception: Exception) {
                error = describeVolumeError(exception)
            }
            mechanisms += "repeat"
            sample()
        }
        if (voiceRoutes && !done()) {
            // 2. The same write with flags 0 (no volume panel).
            mechanisms += "flags0"
            try {
                audio.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
            } catch (exception: Exception) {
                error = describeVolumeError(exception)
            }
            sample()
        }
        if (voiceRoutes && !done()) {
            // 3. The platform step, no flags.
            var steps = 0
            while (steps < 3 && !done()) {
                val was = music()
                try {
                    audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, 0)
                } catch (exception: Exception) {
                    error = describeVolumeError(exception)
                    break
                }
                steps++
                if (music() == was) break
            }
            mechanisms += "adjust0×$steps"
            sample()
        }
        if (voiceRoutes && !done()) {
            // 4. The key channel: a media button event, as the phone's own
            //    volume keys would arrive at the media session.
            mechanisms += "mediakey"
            val keyCode = if (target > beforeIndex) {
                KeyEvent.KEYCODE_VOLUME_UP
            } else {
                KeyEvent.KEYCODE_VOLUME_DOWN
            }
            try {
                audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
                audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
            } catch (exception: Exception) {
                error = describeVolumeError(exception)
            }
            sample()
        }
        if (voiceRoutes && !done()) {
            // 0.2.94 (Noor): every write that ever moved the index followed a
            // physical tap; hands-free voice writes are refused with all
            // gates clear (touch:70s on the failing trail). So reproduce the
            // tap condition inside the app: dispatch a real touch event to
            // the window, then make the proven plain write immediately.
            mechanisms += "touchwrite"
            try {
                val activity = context as? Activity
                val decor = activity?.window?.decorView
                if (decor != null) {
                    val now = SystemClock.uptimeMillis()
                    // Top-left corner: a centre touch lands on the avatar
                    // and toggles Live off (seen on the 0.2.94 phone test).
                    val x = 4f
                    val y = 4f
                    val down = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, x, y, 0)
                    val up = MotionEvent.obtain(now, now + 50, MotionEvent.ACTION_UP, x, y, 0)
                    decor.dispatchTouchEvent(down)
                    decor.dispatchTouchEvent(up)
                    down.recycle()
                    up.recycle()
                }
                kotlinx.coroutines.delay(120)
                audio.setStreamVolume(AudioManager.STREAM_MUSIC, target, AudioManager.FLAG_SHOW_UI)
            } catch (exception: Exception) {
                error = describeVolumeError(exception)
            }
            sample()
        }
        if (voiceRoutes && !done()) {
            // 0.2.94 (Noor): the activity's own key dispatch, as if the
            // hardware volume key was pressed while Jarves is foreground.
            mechanisms += "actkey"
            try {
                val activity = context as? Activity
                val keyCode = if (target > beforeIndex) {
                    KeyEvent.KEYCODE_VOLUME_UP
                } else {
                    KeyEvent.KEYCODE_VOLUME_DOWN
                }
                activity?.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
                activity?.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
            } catch (exception: Exception) {
                error = describeVolumeError(exception)
            }
            sample()
        }
        if (voiceRoutes && !done()) {
            // 5. Wait for audible idle, then write again — bounded, timestamped.
            //    Mid-turn reply audio is the one condition every failed voice
            //    write had in common.
            val started = SystemClock.uptimeMillis()
            var attempts = 0
            while (attempts < VOLUME_DEFER_ATTEMPTS && !done()) {
                var waited = 0L
                while (waited < VOLUME_DEFER_MAX_WAIT_MILLIS &&
                    runCatching { audio.isMusicActive }.getOrDefault(false)
                ) {
                    kotlinx.coroutines.delay(VOLUME_DEFER_POLL_MILLIS)
                    waited += VOLUME_DEFER_POLL_MILLIS
                }
                kotlinx.coroutines.delay(VOLUME_DEFER_QUIET_MILLIS)
                attempts++
                mechanisms += "defer$attempts@" +
                    (SystemClock.uptimeMillis() - started) + "ms"
                try {
                    audio.setStreamVolume(
                        AudioManager.STREAM_MUSIC,
                        target,
                        AudioManager.FLAG_SHOW_UI
                    )
                } catch (exception: Exception) {
                    error = describeVolumeError(exception)
                }
                sample()
            }
        }
        // Settle: a write applied on the service's handler thread, or undone by
        // another writer, shows up here.
        var waited = 0L
        for (step in VOLUME_TRACE_STEPS_MILLIS) {
            kotlinx.coroutines.delay(step - waited)
            waited = step
            sample()
        }
    }
    val touchAge = lastTouchAgeSeconds()
    val diagnostics = buildString {
        append("thr:").append(threadName)
        append(" mode:").append(modeAtWrite ?: "?")
        append(" media:").append(
            when (mediaAtWrite) {
                true -> "yes"
                false -> "no"
                null -> "?"
            }
        )
        append(" imp:").append(importance ?: "?")
        append(" mute:").append(
            when (mutedAtWrite) {
                true -> "YES"
                false -> "no"
                null -> "?"
            }
        )
        append(" wake:").append(
            when (wakeListening) {
                true -> "on"
                false -> "off"
                null -> "?"
            }
        )
        append(" note:").append(noteVerdict ?: "?")
        append(" touch:").append(touchAge?.let { "${it}s" } ?: "-")
        append(" trace:").append(trace.joinToString(","))
        append(" mtrace:").append(mediaTrace.joinToString("") { if (it) "1" else "0" })
    }
    return VolumeAttempt(
        before = before,
        after = musicVolumeState(context),
        mechanism = mechanisms.joinToString(" + "),
        permitted = permitted,
        error = error,
        environment = volumeEnvironment(context),
        diagnostics = diagnostics
    )
}

/**
 * 0.2.93: how long ago the user last touched this screen, in seconds (null when
 * they never have since the app opened). Every volume write that ever moved the
 * index on this phone followed a physical tap, so this is the fact to record.
 */
private fun lastTouchAgeSeconds(): Long? {
    val at = lastTouchUptimeMillis
    if (at <= 0L) return null
    return (SystemClock.uptimeMillis() - at) / 1000L
}

/**
 * 0.2.91: what AudioService's own `checkNoteAppOp()` would get right now.
 *
 * `unsafeCheckOpNoThrow` (the env line) turns a foreground-only app-op into
 * "allowed", but `noteOp` — which is what AudioService calls before it writes
 * the volume — can still return IGNORED for the very same app-op when the
 * process is not considered foreground. This records the note verdict, so a
 * tap and a voice command can be compared on the exact decision that matters.
 */
@Suppress("DEPRECATION")
private fun appOpNoteVerdict(context: Context, op: String): String? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
    return runCatching {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager
            ?: return null
        MusicVolumeReport.opToken(
            appOps.noteOpNoThrow(op, android.os.Process.myUid(), context.packageName)
        )
    }.getOrNull()
}

/**
 * 0.2.91: this process's importance (100 = foreground, 200 = visible,
 * 300 = service, 400 = cached), read from public API. A visible activity is
 * what makes a foreground-only app-op answer "allowed".
 */
private fun myProcessImportance(): Int? = runCatching {
    val info = android.app.ActivityManager.RunningAppProcessInfo()
    android.app.ActivityManager.getMyMemoryState(info)
    info.importance
}.getOrNull()

/**
 * 0.2.87: the phone state that decides whether Android accepts a volume write.
 *
 * Read-only and permission-free on purpose: on the 0.2.86 phone test the write
 * was refused with no exception at all, and the only honest way to name the
 * reason is to show the inputs AudioService itself uses (fixed volume, the DND
 * interruption filter, whether any player is active on the media stream, and
 * the audio mode).
 */
internal fun volumeEnvironment(context: Context): String {
    val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    val fixed = runCatching { audio?.isVolumeFixed }.getOrNull()
    val filter = runCatching {
        (context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager)
            ?.currentInterruptionFilter
    }.getOrNull()
    // 0.2.87: isMusicActive() is public app API and needs no permission; the
    // player list (AudioPlaybackConfiguration.isActive) is @SystemApi, so it
    // cannot be used here — and it was the 0.2.87 compile error.
    val musicOnTheStream = runCatching { audio?.isMusicActive }.getOrNull()
    val mode = runCatching { audio?.mode }.getOrNull()
    // 0.2.88: the facts the 0.2.87 line could not see. On that phone every
    // AOSP gate was clear and the write was still dropped, so the refusal is
    // an app-op, a user restriction, or the ROM's own hardening — read here
    // with public API only: unsafeCheckOpNoThrow(String, uid, package) (API 29)
    // takes the op NAME, so the @hide int/SystemApi string constants are never
    // referenced, and hasUserRestriction() is public for the app's own user.
    val streamOp = appOpMode(context, "android:audio_media_volume")
    val controlOp = MusicVolumeReport.worstOp(
        appOpMode(context, "android:control_audio"),
        appOpMode(context, "android:control_audio_partial")
    )
    val restricted = runCatching {
        (context.getSystemService(Context.USER_SERVICE) as? UserManager)
            ?.hasUserRestriction("no_adjust_volume")
    }.getOrNull()
    // 0.2.89: this app's own capture — public API, and AudioService returns
    // only the caller's own configurations to an ordinary app. THE comparison
    // fact: the AGI app on the same phone changes this same stream with the
    // same call and no capture open.
    val recordings = runCatching { audio?.activeRecordingConfigurations.orEmpty() }.getOrNull()
    return MusicVolumeReport.formatEnvironment(
        fixedVolume = fixed,
        interruptionFilter = filter ?: 0,
        activePlayers = null,
        mediaPlayerActive = musicOnTheStream,
        audioMode = mode,
        streamOp = streamOp,
        controlOp = controlOp,
        adjustVolumeRestricted = restricted,
        outputKind = outputDeviceKind(audio),
        sdkInt = Build.VERSION.SDK_INT,
        recordingCount = recordings?.size,
        recordingSource = recordings?.firstOrNull()?.let { shortAudioSource(it.audioSource) }
    )
}

/** 0.2.89: a two-or-three letter name for a MediaRecorder audio source. */
private fun shortAudioSource(source: Int): String = when (source) {
    MediaRecorder.AudioSource.MIC -> "mic"
    MediaRecorder.AudioSource.VOICE_COMMUNICATION -> "vc"
    MediaRecorder.AudioSource.VOICE_RECOGNITION -> "vr"
    MediaRecorder.AudioSource.VOICE_CALL -> "call"
    MediaRecorder.AudioSource.CAMCORDER -> "cam"
    MediaRecorder.AudioSource.DEFAULT -> "def"
    else -> "src$source"
}

/**
 * 0.2.88: the app-op mode for this app, or null when the op does not exist on
 * this ROM (an unknown op name throws) or the API is too old to ask.
 */
private fun appOpMode(context: Context, op: String): Int? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
    return runCatching {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager
        appOps?.unsafeCheckOpNoThrow(op, android.os.Process.myUid(), context.packageName)
    }.getOrNull()
}

/**
 * 0.2.88: `spk` / `headset` / `bt`, from the outputs the phone reports right
 * now. Only headsets (wired, USB, BLE/A2DP) are under the safe-media-volume
 * gate, so this says whether that gate can even apply on this run.
 */
private fun outputDeviceKind(audio: AudioManager?): String? = runCatching {
    val devices = audio?.getDevices(AudioManager.GET_DEVICES_OUTPUTS).orEmpty()
    var headset = false
    var wireless = false
    devices.forEach { device ->
        when (device.type) {
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_USB_DEVICE -> headset = true
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
            AudioDeviceInfo.TYPE_BLE_HEADSET -> wireless = true
        }
    }
    when {
        headset && wireless -> "headset+bt"
        headset -> "headset"
        wireless -> "bt"
        else -> "spk"
    }
}.getOrNull()


/**
 * 0.2.91: when the index is sampled after a write. A write that lands late, or
 * is undone by another writer, looks different from a refused one only if the
 * index is watched afterwards.
 */
private val VOLUME_TRACE_STEPS_MILLIS = longArrayOf(60L, 160L, 320L, 800L)

/** 0.2.91: pause before the one identical repeat of the same write. */
private const val VOLUME_REPEAT_DELAY_MILLIS = 40L

/**
 * 0.2.93: the deferred route — how long to wait for the music stream to fall
 * silent, then how long to keep trying. Bounded so a volume command always
 * answers quickly, and suspending so it never blocks the UI thread.
 */
private const val VOLUME_DEFER_ATTEMPTS = 2
private const val VOLUME_DEFER_MAX_WAIT_MILLIS = 800L
private const val VOLUME_DEFER_POLL_MILLIS = 100L
private const val VOLUME_DEFER_QUIET_MILLIS = 250L

/**
 * 0.2.93: when the user last touched this screen (uptime millis, 0 = never).
 * Recorded on the root pointer pass; read by the volume trail.
 */
@Volatile
private var lastTouchUptimeMillis = 0L

/** "SecurityException: MODIFY_AUDIO_SETTINGS" — short enough for one line. */
private fun describeVolumeError(exception: Exception): String {
    val message = exception.message?.takeIf { it.isNotBlank() }
    return if (message == null) {
        exception.javaClass.simpleName
    } else {
        exception.javaClass.simpleName + ": " + message
    }
}

/**
 * 0.2.85: how recently Jarves' own voice counted as "still talking".
 *
 * The music-stream activity flag (`AudioManager.isMusicActive()`, which is
 * `isStreamActive(STREAM_MUSIC)` — any track on the stream) is true while
 * Jarves itself is speaking, because the voice output is played as
 * USAGE_ASSISTANT on that stream. A volume command answered while Jarves was
 * still finishing a sentence was therefore treated as "a song is playing" and
 * stayed silent. Anything within this window belongs to Jarves, not to a song.
 */
private const val ASSISTANT_SPEECH_WINDOW_MILLIS = 700L
