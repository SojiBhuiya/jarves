package com.sojibhuiya.jarves.intelligence

import com.sojibhuiya.jarves.apiproviders.MiniJson
import com.sojibhuiya.jarves.youtube.YouTubeFailure
import com.sojibhuiya.jarves.youtube.YouTubePlaybackIssue
import com.sojibhuiya.jarves.youtube.YouTubeSearchClient
import com.sojibhuiya.jarves.youtube.YouTubeSearchResult
import com.sojibhuiya.jarves.youtube.YouTubeVideo
import com.sojibhuiya.jarves.youtube.officialYouTubeWatchUrl
import java.net.URLEncoder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Runs `search_videos`, `play_video` and `control_playback` calls off the WebSocket thread.
 *
 * Same guarantees as [SearchToolRunner]: [handleSearch]/[handlePlay]/[handleControl] return
 * immediately; at most [maxConcurrent] calls run at once (a further call gets an honest
 * "too many" answer); every call gets a reply inside [timeoutMillis]; a cancelled call is
 * dropped; a callId is answered at most once.
 *
 * 0.2.37: the own player is gone — videos play in Jarves' in-app browser.
 * [handlePlay] no longer resolves anything: a picked video opens the browser at once
 * (the extraction attempts it used to run first wasted 10–20 s and never played on
 * the phone), so [onBrowserPlay] is the only play callback. The runner never touches
 * the browser itself: [onBrowserPlay] opens it and [onControl] drives the browser
 * that is already open. Both are supplied by the activity that owns the browser.
 */
class YouTubeToolRunner(
    private val searchClient: YouTubeSearchClient,
    /** Suspended because the store reads DataStore; the runner calls it from its own scope. */
    private val keyProvider: suspend () -> String?,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    private val maxConcurrent: Int = 2,
    // 0.2.22: raised from 30 s — the phone's connection is slow even on Wi-Fi (the voice
    // socket took ~5 s to open), and a search fetches two YouTube API pages.
    private val timeoutMillis: Long = 60_000L,
    /** Delivered on a background thread: (callId, functionName, resultText, scheduling). */
    private val onResult: (String, String, String, String) -> Unit,
    /** Short, secret-free status lines for the UI. */
    private val onEvent: (String) -> Unit = {},
    /** Open the picked video in the in-app browser, on the UI thread. */
    private val onBrowserPlay: suspend (YouTubeVideo) -> Unit = {},
    /** A playback control was requested: pause, resume, mute, unmute, next, previous, stop, close, minimize or maximize. */
    private val onControl: (String) -> Unit = {},
    /**
     * 0.2.39: the real playback state read back from the page after a
     * pause/resume, as the WebView's raw JSON string (or null when the page
     * did not answer). The tool result reports that state, so the model
     * cannot claim a pause or resume that did not happen.
     */
    private val onPlaybackState: suspend () -> String? = { null },
    /** 0.2.82: the real phone music volume percent, read back around a volume command. */
    private val onVolumePercent: suspend () -> Int? = { null },
    /** 0.2.38: open a web page in the in-app browser. */
    private val onBrowseOpen: (String) -> Unit = {},
    /** 0.2.38: scroll the browser page: "up" or "down". */
    private val onBrowseScroll: (String) -> Unit = {},
    /** 0.2.38: click the link or button list_links found at this index. */
    private val onBrowseClick: (Int) -> Unit = {},
    /** 0.2.38: the page's links as the WebView's raw JSON string, or null. */
    private val onListLinks: suspend () -> String? = { null },
    /** A search succeeded: the video list, so the UI can show tappable version cards. */
    private val onSearchResults: (List<YouTubeVideo>) -> Unit = {},
    /** A play failed: the issue, so the UI can show the failure dialog. */
    private val onPlayFailure: suspend (YouTubePlaybackIssue) -> Unit = {}
) {

    private val lock = Any()
    private val jobs = mutableMapOf<String, Job>()
    private var activeCount = 0

    /** How many video calls are running right now (diagnostics and tests). */
    val active: Int get() = synchronized(lock) { activeCount }

    private enum class Refusal { DUPLICATE, OVER_CAPACITY }

    fun handleSearch(call: YouTubeSearchCall) = enqueue(
        callId = call.callId,
        functionName = LiveSessionConfig.FUNCTION_SEARCH_VIDEOS,
        busyText = "Too many video searches are running. Please wait a moment and ask again."
    ) {
        onEvent("ভিডিও খোঁজা হচ্ছে: ${call.query}")
        val key = keyProvider()
        val result = if (key.isNullOrBlank()) {
            YouTubeSearchResult(failure = YouTubeFailure.NO_KEY)
        } else {
            withTimeoutOrNull(timeoutMillis) { searchClient.search(call.query, key) }
                ?: YouTubeSearchResult(failure = YouTubeFailure.NETWORK, detail = "timeout")
        }
        // 0.2.79: official first — when an official version is in the
        // results, play it at once and do not show the version card or ask.
        // Only with no official version does the user get the list to pick.
        val official = if (result.failure == null) officialPick(result.videos) else null
        if (official != null) {
            runCatching { onBrowserPlay(official) }
        } else if (result.failure == null) {
            runCatching { onSearchResults(result.videos) }
        }
        deliver(call.callId, LiveSessionConfig.FUNCTION_SEARCH_VIDEOS, formatSearchResult(call.query, result))
    }

    fun handlePlay(call: YouTubePlayCall) = enqueue(
        callId = call.callId,
        functionName = LiveSessionConfig.FUNCTION_PLAY_VIDEO,
        busyText = "Too many video actions are running. Please wait a moment and ask again."
    ) {
        onEvent("ভিডিও খোলা হচ্ছে")
        // 0.2.37: browser-first — no extraction, no waiting. The browser is
        // what plays the video, so a valid id opens it at once; only an
        // unusable id can still fail, and that shows the failure dialog.
        if (officialYouTubeWatchUrl(call.videoId) == null) {
            val issue = YouTubePlaybackIssue(call.videoId, "invalid videoId")
            try {
                onPlayFailure(issue)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // A UI callback must not keep the tool from returning the actual failure.
            }
            currentCoroutineContext().ensureActive()
            deliver(call.callId, LiveSessionConfig.FUNCTION_PLAY_VIDEO, playFailureText(issue))
            return@enqueue
        }
        runCatching { onBrowserPlay(YouTubeVideo(call.videoId, call.title, channelTitle = "")) }
        deliver(
            call.callId,
            LiveSessionConfig.FUNCTION_PLAY_VIDEO,
            "The video is opening in Jarves' in-app browser — tell the user it is playing there now. " +
                "Do not say YouTube refused it, do not retry, suggest another video, or claim the own player started."
        )
    }

    fun handleControl(call: YouTubeControlCall) = enqueue(
        callId = call.callId,
        functionName = LiveSessionConfig.FUNCTION_CONTROL_PLAYBACK,
        busyText = "Too many video actions are running. Please wait a moment and ask again."
    ) {
        val action = call.action.trim().lowercase()
        if (action !in setOf("pause", "resume", "mute", "unmute", "next", "previous", "stop", "close", "close_card", "minimize", "maximize", "volume_up", "volume_down", "volume_set")) {
            deliver(
                call.callId,
                LiveSessionConfig.FUNCTION_CONTROL_PLAYBACK,
                "Unknown playback action \"$action\". Use pause, resume, mute, unmute, next, previous, stop, close, close_card, minimize, maximize, volume_up, volume_down or volume_set."
            )
            return@enqueue
        }
        // 0.2.79: volume_set carries its percent to the activity as
        // "volume_set:<percent>" so the control callback stays one string.
        val controlAction = if (action == "volume_set") {
            "volume_set:" + call.percent.coerceIn(0, 100)
        } else {
            action
        }
        val volumeBefore = if (action.startsWith("volume_")) {
            runCatching { onVolumePercent() }.getOrNull()
        } else {
            null
        }
        runCatching { onControl(controlAction) }
        val result = when (action) {
            "pause", "resume" -> {
                // 0.2.39: the 0.2.38 phone test showed Jarves saying "I
                // paused it" while the video kept playing. The result now
                // reports the real state read back from the page, so the
                // model cannot claim a pause or resume that did not happen.
                // The half-second wait lets the player settle after the
                // pause/resume script; the read-back itself times out in 5 s.
                delay(500)
                val state = withTimeoutOrNull(5_000L) { onPlaybackState() }
                    ?.let { parsePlaybackState(it) }
                controlCheckedResult(action, state)
            }
            "minimize" -> "Browser minimized to the small floating window."
            "maximize" -> "Browser maximized to full screen."
            // 0.2.79: the version card really closes now (it did not before,
            // and the model claimed it had) — say so plainly.
            "close_card" -> "The song version card is closed."
            "volume_up", "volume_down", "volume_set" -> {
                // 0.2.82: read the real volume back — the phone test showed
                // Jarves claiming the volume changed when it had not.
                delay(300)
                val after = runCatching { onVolumePercent() }.getOrNull()
                // 0.2.83: silent only while a song is actually playing;
                // with no song, the percent is confirmed out loud.
                val state = withTimeoutOrNull(3_000L) { onPlaybackState() }
                    ?.let { parsePlaybackState(it) }
                val songPlaying = state?.first == false
                volumeResultText(volumeBefore, after, songPlaying)
            }
            else -> "Playback: $action."
        }
        deliver(call.callId, LiveSessionConfig.FUNCTION_CONTROL_PLAYBACK, result)
    }

    /**
     * 0.2.38: answers every `browse` call — scroll the page, open a web
     * page, search in the browser, list the page's links, or click one.
     * Same enqueue guarantees as the video calls: at most [maxConcurrent]
     * run at once and every call gets a reply inside [timeoutMillis].
     * `list_links` waits up to 10 s for the page to answer; the other
     * actions only drive the browser and answer at once.
     */
    fun handleBrowse(call: BrowseCall) = enqueue(
        callId = call.callId,
        functionName = LiveSessionConfig.FUNCTION_BROWSE,
        busyText = "Too many browser actions are running. Please wait a moment and ask again."
    ) {
        when (val action = call.action.trim().lowercase()) {
            "scroll_up", "scroll_down" -> {
                val direction = if (action == "scroll_up") "up" else "down"
                runCatching { onBrowseScroll(direction) }
                deliver(call.callId, LiveSessionConfig.FUNCTION_BROWSE, "Scrolled $direction in the browser.")
            }
            "open_url" -> {
                val url = normalizeBrowseUrl(call.url)
                if (url == null) {
                    deliver(
                        call.callId, LiveSessionConfig.FUNCTION_BROWSE,
                        "No web page was given to open. Ask the user which page they want."
                    )
                } else {
                    runCatching { onBrowseOpen(url) }
                    deliver(call.callId, LiveSessionConfig.FUNCTION_BROWSE, "Opened $url in the browser.")
                }
            }
            "search" -> {
                val query = call.query.trim()
                if (query.isEmpty()) {
                    deliver(
                        call.callId, LiveSessionConfig.FUNCTION_BROWSE,
                        "No search was given. Ask the user what to search for."
                    )
                } else {
                    val url = "https://www.google.com/search?q=" + URLEncoder.encode(query, "UTF-8")
                    runCatching { onBrowseOpen(url) }
                    deliver(call.callId, LiveSessionConfig.FUNCTION_BROWSE, "Searching the browser for \"$query\".")
                }
            }
            "list_links" -> {
                val raw = withTimeoutOrNull(10_000L) { onListLinks() }
                deliver(call.callId, LiveSessionConfig.FUNCTION_BROWSE, formatLinksResult(raw))
            }
            "click_link" -> {
                if (call.linkIndex < 0) {
                    deliver(
                        call.callId, LiveSessionConfig.FUNCTION_BROWSE,
                        "No link number was given. List the links first, then click one by its number."
                    )
                } else {
                    runCatching { onBrowseClick(call.linkIndex) }
                    deliver(
                        call.callId, LiveSessionConfig.FUNCTION_BROWSE,
                        "Clicked link ${call.linkIndex + 1} on the page."
                    )
                }
            }
            else -> deliver(
                call.callId,
                LiveSessionConfig.FUNCTION_BROWSE,
                "Unknown browser action \"$action\". Use scroll_up, scroll_down, open_url, search, list_links or click_link."
            )
        }
    }

    /**
     * The user interrupted the turn: drop the work and send nothing. The server has already
     * cancelled the call, so a late `toolResponse` would be an orphan.
     */
    fun cancel(callIds: List<String>) {
        val toCancel = synchronized(lock) {
            callIds.mapNotNull { id -> jobs.remove(id)?.also { activeCount = (activeCount - 1).coerceAtLeast(0) } }
        }
        toCancel.forEach { it.cancel() }
        if (toCancel.isNotEmpty()) onEvent("ভিডিও কাজ বাতিল হয়েছে")
    }

    /** Stops everything (session ended). */
    fun shutdown() {
        val running = synchronized(lock) {
            val copy = jobs.values.toList()
            jobs.clear()
            activeCount = 0
            copy
        }
        running.forEach { it.cancel() }
        scope.cancel()
    }

    private fun enqueue(callId: String, functionName: String, busyText: String, work: suspend () -> Unit) {
        // LAZY is the whole trick: `launch` hands back a Job immediately but runs nothing, so the
        // callId can be reserved in one atomic step *before* the body starts (same as SearchToolRunner).
        val job = scope.launch(start = CoroutineStart.LAZY) {
            try {
                work()
            } finally {
                synchronized(lock) {
                    if (jobs.remove(callId) != null) {
                        activeCount = (activeCount - 1).coerceAtLeast(0)
                    }
                }
            }
        }
        val refusal = synchronized(lock) {
            when {
                jobs.containsKey(callId) -> Refusal.DUPLICATE
                activeCount >= maxConcurrent -> Refusal.OVER_CAPACITY
                else -> {
                    jobs[callId] = job
                    activeCount += 1
                    null
                }
            }
        }
        if (refusal != null) {
            job.cancel()
            if (refusal == Refusal.OVER_CAPACITY) {
                onEvent("একসাথে বেশি ভিডিও কাজ — অপেক্ষা করতে বলা হচ্ছে")
                deliver(callId, functionName, busyText)
            } else {
                onEvent("একই ভিডিও কাজ আবার এসেছে — উপেক্ষা করা হচ্ছে")
            }
            return
        }
        job.start()
    }

    private fun deliver(callId: String, functionName: String, result: String) {
        runCatching { onResult(callId, functionName, result, LiveToolProtocol.SCHEDULING_WHEN_IDLE) }
    }

    companion object {
        /** Seconds → "4:12". */
        internal fun formatDuration(seconds: Long): String {
            val m = seconds / 60
            val s = seconds % 60
            return "$m:${s.toString().padStart(2, '0')}"
        }

        /** The numbered list the model presents — and asks the user to pick from. */
        internal fun formatSearchResult(query: String, result: YouTubeSearchResult): String {
            val failure = result.failure
            if (failure != null) return when (failure) {
                YouTubeFailure.NO_KEY -> "No YouTube API key is saved. Ask the user to add one in Settings, under API Providers."
                YouTubeFailure.QUOTA -> "Today's YouTube searches are used up (100 per day). Try again tomorrow."
                YouTubeFailure.EMPTY -> "No videos found for \"$query\"."
                YouTubeFailure.NETWORK -> "The video search failed: no connection."
                YouTubeFailure.AUTH -> "The YouTube API key was not accepted."
                YouTubeFailure.HTTP -> "The video search failed (HTTP ${result.statusCode})."
                YouTubeFailure.INTERNAL -> "The video search failed inside the app."
            }
            // 0.2.79: an official version plays at once — no asking.
            officialPick(result.videos)?.let { official ->
                return "Found the official version: ${official.title} — ${official.channelTitle} " +
                    "[videoId: ${official.videoId}]. It is opening in Jarves' in-app browser now. " +
                    "Tell the user the official version is playing. Do not ask which version they want."
            }
            val lines = result.videos.mapIndexed { index, video ->
                val duration = video.durationSeconds?.let { " (${formatDuration(it)})" }.orEmpty()
                "${index + 1}. ${video.title} — ${video.channelTitle}$duration [videoId: ${video.videoId}]"
            }
            return "Found ${result.videos.size} videos for \"$query\":\n" +
                lines.joinToString("\n") +
                "\nAsk the user which one they want. Do not play the first one by itself. " +
                "When they pick one, call play_video with its videoId at once — do not ask again."
        }

        /**
         * 0.2.79: the official version among search results, if any — an
         * official/VEVO/Topic channel, or "official" in the title. The
         * first match wins (search order is relevance order).
         */
        internal fun officialPick(videos: List<YouTubeVideo>): YouTubeVideo? =
            videos.firstOrNull { video ->
                val channel = video.channelTitle.lowercase()
                val title = video.title.lowercase()
                channel.contains("official") || channel.contains("vevo") ||
                    channel.endsWith("- topic") || title.contains("official")
            }

        /**
         * 0.2.82: the honest volume result. Changed (or already at the
         * limit) stays silent, as the user asked; unchanged is reported
         * plainly so the model never claims a change that did not happen.
         */
        internal fun volumeResultText(before: Int?, after: Int?, songPlaying: Boolean = true): String = when {
            after == null ->
                "The volume command was sent but the volume could not be checked. " +
                    "Do not claim it changed."
            before != null && after == before && after in 1..99 ->
                "Checked: the volume did NOT change, it is still $after percent. " +
                    "Tell the user plainly the volume did not change."
            songPlaying -> "Volume is now $after percent. Say nothing about the volume."
            else -> "Volume is now $after percent. Tell the user the volume is now $after percent."
        }

        internal fun playFailureText(issue: YouTubePlaybackIssue): String =
            "That video could not be opened (${issue.diagnostic}). Ask the user for another one."

        /**
         * 0.2.38: a bare host ("github.com") opens as https; a word with no
         * dot, or a phrase with spaces, is a search, not a page. Returns
         * null when nothing was given.
         */
        internal fun normalizeBrowseUrl(raw: String): String? {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return null
            if (trimmed.contains(' ')) {
                return "https://www.google.com/search?q=" + URLEncoder.encode(trimmed, "UTF-8")
            }
            val withScheme = if (trimmed.contains("://")) trimmed else "https://$trimmed"
            if (!withScheme.substringAfter("://").contains('.')) {
                return "https://www.google.com/search?q=" + URLEncoder.encode(trimmed, "UTF-8")
            }
            return withScheme
        }

        /** The numbered link list the model picks a click from. */
        internal fun formatLinksResult(raw: String?): String {
            // The WebView returns a JSON-encoded string; decode it once to
            // reach the JSON array, then parse the array itself.
            val decoded = raw?.let { runCatching { MiniJson.parse(it) }.getOrNull() as? String } ?: raw
            val parsed = decoded?.let { runCatching { MiniJson.parse(it) }.getOrNull() as? List<*> }
            val links = parsed.orEmpty().mapNotNull { entry ->
                val map = entry as? Map<*, *> ?: return@mapNotNull null
                val index = (map["i"] as? Number)?.toInt() ?: return@mapNotNull null
                val text = (map["t"] as? String)?.trim().orEmpty()
                val tag = (map["tag"] as? String)?.trim().orEmpty()
                if (text.isEmpty()) null else Triple(index, text, tag)
            }
            if (links.isEmpty()) return "No clickable links were found on this page."
            val lines = links.map { (index, text, tag) -> "${index + 1}. $text ($tag)" }
            return "Links on this page:\n" + lines.joinToString("\n") +
                "\nCall browse with action click_link and the number of the one to click."
        }

        /**
         * 0.2.39: parses the playback-state JSON the WebView returns for
         * the state script: {"paused":true,"muted":false}. Returns
         * (paused, muted); nulls when the page did not answer or the
         * state is unknown.
         */
        internal fun parsePlaybackState(raw: String?): Pair<Boolean?, Boolean?> {
            // The WebView returns a JSON-encoded string; decode it once to
            // reach the JSON object, then parse the object itself.
            val decoded = raw?.let { runCatching { MiniJson.parse(it) }.getOrNull() as? String } ?: raw
            val map = decoded?.let { runCatching { MiniJson.parse(it) }.getOrNull() as? Map<*, *> }
                ?: return null to null
            return (map["paused"] as? Boolean) to (map["muted"] as? Boolean)
        }

        /**
         * 0.2.39: the honest tool result for pause/resume — it reports the
         * state read back from the page, never just the request. [state] is
         * (paused, muted) from [parsePlaybackState], or null when the page
         * did not answer.
         */
        internal fun controlCheckedResult(action: String, state: Pair<Boolean?, Boolean?>?): String {
            val paused = state?.first
            return when (action) {
                "pause" -> when (paused) {
                    true -> "Paused. Checked: the video is paused."
                    false -> "Pause was requested but checked: the video is still playing. " +
                        "Tell the user the pause did not work and do not claim it paused."
                    null -> "Pause was requested but the video state could not be checked. " +
                        "Do not claim it paused; tell the user you could not confirm it."
                }
                "resume" -> when (paused) {
                    false -> "Resumed. Checked: the video is playing."
                    true -> "Resume was requested but checked: the video is still paused. " +
                        "Tell the user the resume did not work and do not claim it resumed."
                    null -> "Resume was requested but the video state could not be checked. " +
                        "Do not claim it resumed; tell the user you could not confirm it."
                }
                else -> "Playback: $action."
            }
        }
    }
}
