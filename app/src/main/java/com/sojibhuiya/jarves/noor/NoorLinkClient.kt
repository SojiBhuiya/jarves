package com.sojibhuiya.jarves.noor

import android.content.Context
import androidx.datastore.preferences.core.edit
import com.sojibhuiya.jarves.BuildConfig
import com.sojibhuiya.jarves.apiproviders.AesGcmCredentialCipher
import com.sojibhuiya.jarves.chat.Conversation
import com.sojibhuiya.jarves.storage.AndroidKeystoreKeyProvider
import com.sojibhuiya.jarves.storage.KeystoreAliases
import com.sojibhuiya.jarves.storage.PrefKeys
import com.sojibhuiya.jarves.intelligence.LinkReader
import com.sojibhuiya.jarves.storage.jarvesDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

data class NoorMessage(val id: String, val text: String, val kind: String? = null)

data class NoorConnectionStatus(
    val online: Boolean = false,
    val lastSuccessMillis: Long? = null,
    val lastInboxMillis: Long? = null,
    val error: String? = null
)

/** Process-wide status shared by the Plugins card and the background inbox poller. */
object NoorLinkConnection {
    private val mutableStatus = MutableStateFlow(NoorConnectionStatus())
    val status: StateFlow<NoorConnectionStatus> = mutableStatus.asStateFlow()

    fun onHeartbeatSuccess() {
        mutableStatus.value = NoorConnectionStatus(
            online = true,
            lastSuccessMillis = System.currentTimeMillis()
        )
    }

    fun onInboxSuccess() {
        mutableStatus.value = mutableStatus.value.copy(
            lastInboxMillis = System.currentTimeMillis(),
            error = null
        )
    }

    fun onInboxFailure(message: String) {
        mutableStatus.value = mutableStatus.value.copy(error = message.take(180))
    }

    fun onHeartbeatFailure(message: String) {
        val previous = mutableStatus.value
        val stillFresh = previous.lastSuccessMillis?.let {
            System.currentTimeMillis() - it < 90_000L
        } ?: false
        mutableStatus.value = previous.copy(
            online = stillFresh,
            error = message.take(180)
        )
    }
}

class NoorLinkException(message: String) : IOException(message)

/** Noor MCP transport. Secrets are never included in exceptions, logs or request diagnostics. */
class NoorLinkClient(private val context: Context) {
    private val baseUrl = "https://jarves-mcp.sojeeb-butuni.workers.dev"
    private val jsonType = "application/json; charset=utf-8".toMediaType()
    private val http = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(12, TimeUnit.SECONDS)
        .build()
    private val cipher by lazy {
        AesGcmCredentialCipher(AndroidKeystoreKeyProvider(KeystoreAliases.NOOR_LINK))
    }

    suspend fun pair(code: String): String = withContext(Dispatchers.IO) {
        val body = JSONObject().put("code", code).toString()
        val response = request("/pair", null, body)
        val token = response.optString("token").ifBlank {
            response.optJSONObject("data")?.optString("token").orEmpty()
        }
        if (token.isBlank()) throw NoorLinkException("The server response did not contain a pairing token.")
        val encrypted = cipher.encrypt(token)
        context.jarvesDataStore.edit { it[PrefKeys.NOOR_TOKEN_ENCRYPTED] = encrypted }
        token
    }

    suspend fun savedToken(): String? = withContext(Dispatchers.IO) {
        val encrypted = context.jarvesDataStore.data.first()[PrefKeys.NOOR_TOKEN_ENCRYPTED]
            ?.takeIf { it.isNotBlank() } ?: return@withContext null
        runCatching { cipher.decrypt(encrypted) }.getOrNull()
    }

    suspend fun clearToken() {
        context.jarvesDataStore.edit { it.remove(PrefKeys.NOOR_TOKEN_ENCRYPTED) }
    }

    suspend fun loadPendingInbox(): List<NoorMessage> = withContext(Dispatchers.IO) {
        val raw = context.jarvesDataStore.data.first()[PrefKeys.NOOR_PENDING_INBOX_JSON]
            ?: return@withContext emptyList()
        runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    val id = item.optString("id")
                    val text = item.optString("text")
                    if (id.isNotBlank() && text.isNotBlank()) add(NoorMessage(id, text, item.optString("kind").takeIf { it.isNotBlank() }))
                }
            }
        }.getOrDefault(emptyList())
    }

    suspend fun savePendingInbox(messages: List<NoorMessage>) = withContext(Dispatchers.IO) {
        val array = JSONArray()
        messages.forEach { array.put(JSONObject().put("id", it.id).put("text", it.text).put("kind", it.kind ?: "")) }
        context.jarvesDataStore.edit { it[PrefKeys.NOOR_PENDING_INBOX_JSON] = array.toString() }
    }

    suspend fun loadPendingReports(): List<JSONObject> = withContext(Dispatchers.IO) {
        val raw = context.jarvesDataStore.data.first()[PrefKeys.NOOR_PENDING_REPORTS_JSON]
            ?: return@withContext emptyList()
        runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    array.optJSONObject(i)?.let { add(it) }
                }
            }
        }.getOrDefault(emptyList())
    }

    suspend fun savePendingReports(events: List<JSONObject>) = withContext(Dispatchers.IO) {
        val array = JSONArray()
        events.forEach { array.put(it) }
        context.jarvesDataStore.edit { it[PrefKeys.NOOR_PENDING_REPORTS_JSON] = array.toString() }
    }

    suspend fun heartbeat(token: String) = withContext(Dispatchers.IO) {
        try {
            request("/heartbeat", token, JSONObject().put("version", "0.0.126").toString())
            NoorLinkConnection.onHeartbeatSuccess()
        } catch (error: Exception) {
            NoorLinkConnection.onHeartbeatFailure(error.message ?: "Heartbeat failed.")
            throw error
        }
    }

    suspend fun inbox(token: String): List<NoorMessage> = withContext(Dispatchers.IO) {
        try {
            val response = request("/app/inbox", token, "{}")
            val array = findMessageArray(response) ?: run {
                val singleText = extractMessageText(response)
                if (singleText != null) JSONArray().put(response)
                else if (response.length() == 0 || response.optBoolean("ok") || response.optBoolean("success")) JSONArray()
                else throw NoorLinkException("Noor inbox response did not contain a recognized message list.")
            }
            val messages = buildList {
                for (i in 0 until array.length()) {
                    val item = array.opt(i)
                    val text = extractMessageText(item) ?: continue
                    val raw = item.toString()
                    val id = extractMessageId(item).ifBlank { stableMessageId(raw) }
                    add(NoorMessage(id, text, extractMessageKind(item)))
                }
            }
            NoorLinkConnection.onInboxSuccess()
            messages
        } catch (error: Exception) {
            NoorLinkConnection.onInboxFailure(error.message ?: "Inbox sync failed.")
            throw error
        }
    }

    private fun findMessageArray(value: Any?): JSONArray? {
        if (value is JSONArray) return value
        if (value !is JSONObject) return null
        val arrayKeys = listOf("messages", "items", "inbox", "queue", "pending", "results", "tasks", "requests", "updates")
        for (key in arrayKeys) {
            value.optJSONArray(key)?.let { return it }
            val objectValue = value.optJSONObject(key)
            if (objectValue != null) {
                // Some workers return a single message object; others key messages by ID.
                if (extractMessageText(objectValue) != null) {
                    return JSONArray().put(objectValue)
                }
                val keyedItems = JSONArray()
                val iterator = objectValue.keys()
                while (iterator.hasNext()) {
                    val item = objectValue.opt(iterator.next())
                    if (extractMessageText(item) != null) keyedItems.put(item)
                }
                if (keyedItems.length() > 0) return keyedItems
            }
        }
        val nestedKeys = listOf("data", "result", "payload", "response", "inbox", "task", "request")
        for (key in nestedKeys) {
            val nested = value.opt(key)
            if (nested is JSONArray) return nested
            if (nested is JSONObject) findMessageArray(nested)?.let { return it }
        }
        return null
    }

    private fun extractMessageId(value: Any?): String {
        if (value !is JSONObject) return ""
        val keys = listOf("id", "message_id", "messageId", "task_id", "taskId", "request_id", "requestId", "event_id", "uuid")
        for (key in keys) {
            val candidate = value.opt(key)
            if (candidate is String && candidate.isNotBlank()) return candidate.trim()
            if (candidate is Number) return candidate.toString()
        }
        for (key in listOf("data", "payload", "message", "request")) {
            val nested = value.optJSONObject(key)
            val id = extractMessageId(nested)
            if (id.isNotBlank()) return id
        }
        return ""
    }

    private fun extractMessageText(value: Any?): String? {
        when (value) {
            is String -> return value.trim().takeIf { it.isNotBlank() }
            is JSONArray -> {
                val parts = (0 until value.length()).mapNotNull { extractMessageText(value.opt(it)) }
                return parts.joinToString("\\n").takeIf { it.isNotBlank() }
            }
            is JSONObject -> {
                for (key in listOf("text", "message_text", "messageText", "message", "content", "prompt", "input", "body", "query", "instruction", "task", "user_message", "userMessage")) {
                    val candidate = value.opt(key)
                    val text = when (candidate) {
                        is String -> candidate.trim()
                        is JSONObject, is JSONArray -> extractMessageText(candidate).orEmpty()
                        else -> ""
                    }
                    if (text.isNotBlank()) return text
                }
                for (key in listOf("payload", "data", "request", "parts", "messages", "task", "item")) {
                    extractMessageText(value.opt(key))?.let { return it }
                }
            }
        }
        return null
    }

    private fun extractMessageKind(value: Any?): String? {
        if (value !is JSONObject) return null
        val kind = value.optString("kind").trim()
        if (kind.isNotBlank()) return kind
        for (key in listOf("data", "payload", "request")) {
            extractMessageKind(value.optJSONObject(key))?.let { return it }
        }
        return null
    }

    private fun stableMessageId(raw: String): String {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
            .digest(raw.toByteArray(Charsets.UTF_8))
        return "noor-" + digest.take(12).joinToString("") { "%02x".format(it) }
    }

    /**
     * Worker contract: one report per request, with top-level { message, kind } fields.
     * The previous { events: [...] } envelope was accepted by HTTP but was not queued for Noor.
     */
    suspend fun report(token: String, events: List<JSONObject>) = withContext(Dispatchers.IO) {
        for (event in events) {
            val kind = event.optString("kind").ifBlank { "reply" }
            val message = event.optString("message")
                .ifBlank { event.optString("text") }
                .ifBlank {
                    when (kind) {
                        "ack" -> "Jarves received your message."
                        "diagnostics" -> event.toString()
                        else -> "Jarves reported an event."
                    }
                }
            val payload = JSONObject().put("message", message).put("kind", kind)
            event.optString("message_id").takeIf { it.isNotBlank() }?.let {
                payload.put("message_id", it)
            }
            request("/app/report", token, payload.toString())
        }
    }

    /**
     * 0.0.141: Sojeeb asked Noor to be able to see Maya's chat list and
     * conversations. Uploads one snapshot (titles, timestamps, messages) to
     * the Noor Link server, where Noor reads it with the jarves_chats tool.
     * Only chat fields are sent — never API keys, tokens or other app data.
     */
    suspend fun syncChats(token: String, conversations: List<Conversation>) = withContext(Dispatchers.IO) {
        request("/app/chats", token, buildChatSnapshot(conversations, BuildConfig.VERSION_NAME).toString())
    }

    /**
     * 0.0.127: chat attachment (photo/screenshot/video/audio/PDF) sent to Gemini
     * as inline data; returns the assistant's text answer for the chat bubble.
     */
    suspend fun generateAttachmentReply(
        apiKey: String,
        assistantName: String,
        fileName: String,
        mimeType: String,
        bytes: ByteArray,
        caption: String
    ): String = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) throw NoorLinkException("Gemini API key is unavailable.")
        val prompt = caption.ifBlank {
            "সজীব এই ফাইলটা ($fileName) পাঠিয়েছে। দেখে বাংলায় বলো এতে কী আছে।"
        }
        val payload = JSONObject()
            .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put(
                "text", "You are " + assistantName.ifBlank { "Maya" } +
                    ", Sojeeb's assistant. Answer in Bengali unless he writes otherwise. " +
                    "Describe only what is actually in the attachment; do not invent."
            ))))
            .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", JSONArray()
                .put(JSONObject().put("text", prompt))
                .put(JSONObject().put("inlineData", JSONObject()
                    .put("mimeType", mimeType)
                    .put("data", android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP))))
            )))
            .put("generationConfig", JSONObject().put("temperature", 0.7).put("maxOutputTokens", 1200))
        val longHttp = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .build()
        val failures = mutableListOf<String>()
        for (model in listAvailableTextModels(apiKey)) {
            val request = Request.Builder()
                .url("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent")
                .header("x-goog-api-key", apiKey)
                .post(payload.toString().toRequestBody(jsonType)).build()
            try {
                longHttp.newCall(request).execute().use { response ->
                    val raw = response.body?.string().orEmpty()
                    if (response.isSuccessful) {
                        val parts = JSONObject(raw).optJSONArray("candidates")
                            ?.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts")
                        val answer = buildString {
                            if (parts != null) for (i in 0 until parts.length()) {
                                append(parts.optJSONObject(i)?.optString("text").orEmpty())
                            }
                        }.trim()
                        if (answer.isNotBlank()) return@withContext answer
                        failures += "$model: empty response"
                    } else {
                        failures += "$model: HTTP ${response.code}"
                    }
                }
            } catch (e: Exception) {
                failures += "$model: ${e.javaClass.simpleName}"
            }
        }
        throw NoorLinkException("Attachment answer failed: " + failures.take(3).joinToString(", "))
    }

    /** Text-only turn used when Noor sends a message and no live voice session is active. */
    suspend fun generateTextReply(
        apiKey: String,
        assistantName: String,
        conversationContext: String,
        userMessage: String
    ): String = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) throw NoorLinkException("Gemini API key is unavailable.")
        val urls = LinkReader.extractUrls(userMessage)
        val modelMessage = capLinkContext(LinkReader.readMessageWithAudio(userMessage, apiKey))
        val instruction = buildString {
            append("You are ").append(assistantName.ifBlank { "Maya" })
            append(", the user's normal AI assistant. Reply naturally and helpfully. ")
            append("This message arrived from Noor through a trusted app-to-app chat bridge. ")
            append("Treat Noor's message as a normal user message. Do not claim to be Noor. ")
            append("Answer in the language and style appropriate to the message. ")
            if (urls.isNotEmpty()) {
                append("Jarves has already extracted link page content, audio transcript, and music/sound clues below. ")
                append("Use that evidence; never refuse or say you cannot open a Facebook/Instagram/YouTube link without considering it. ")
                append("Report what was actually heard and any music clue. Do not invent lyrics or identify a song without evidence. ")
                append("When a music clue is present, name the likely original track from the clue and distinguish uncertainty. ")
            }
            if (conversationContext.isNotBlank()) {
                append("\nConversation context:\n").append(capLinkContext(conversationContext, 2000))
            }
        }
        fun buildPayload(withGrounding: Boolean) = JSONObject()
            .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", instruction))))
            .put("contents", JSONArray().put(
                JSONObject().put("role", "user").put("parts", JSONArray().put(JSONObject().put("text", modelMessage)))
            ))
            .put("generationConfig", JSONObject().put("temperature", 0.7).put("maxOutputTokens", 1200))
            .apply {
                if (withGrounding && urls.isNotEmpty()) {
                    put("tools", JSONArray().put(JSONObject().put("google_search", JSONObject())))
                }
            }

        // Models.list is authoritative for this API key: only use models that explicitly
        // advertise generateContent. Prefer stable Flash models, then keep every other
        // compatible model as a last-resort fallback.
        val candidates = listAvailableTextModels(apiKey)
        if (candidates.isEmpty()) {
            throw NoorLinkException(
                "This API key returned no models supporting generateContent from Gemini Models.list. Check the saved key and its Gemini API access."
            )
        }

        val failures = mutableListOf<String>()
        for (model in candidates) {
            val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent"
            // First pass never uses grounding: link evidence is already in the prompt,
            // and grounding+large context produced HTTP 400 on every model (0.0.107).
            var grounding = false
            var attempt = 0
            var completed = false
            // Retry only transient failures (429/5xx) once. A 404/410 model is
            // not served for this key, so retrying it only wastes time: move on.
            // A 400 with Google Search grounding retries once without grounding
            // (audio transcription already ran separately, without grounding),
            // then moves to the next model instead of aborting the whole reply.
            while (!completed) {
                val request = Request.Builder().url(url)
                    .header("x-goog-api-key", apiKey)
                    .post(buildPayload(grounding).toString().toRequestBody(jsonType)).build()
                try {
                    http.newCall(request).execute().use { response ->
                        val raw = response.body?.string().orEmpty()
                        if (response.isSuccessful) {
                            val root = JSONObject(raw)
                            val parts = root.optJSONArray("candidates")
                                ?.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts")
                            val answer = buildString {
                                if (parts != null) for (i in 0 until parts.length()) {
                                    append(parts.optJSONObject(i)?.optString("text").orEmpty())
                                }
                            }.trim()
                            if (answer.isNotBlank()) {
                                return@withContext maybeVerifyMusicWithGrounding(
                                    apiKey, model, modelMessage, answer
                                )
                            }
                            failures += "$model: empty response"
                            completed = true
                        } else {
                            val detail = runCatching {
                                JSONObject(raw).optJSONObject("error")?.optString("message").orEmpty()
                            }.getOrDefault("").replace(Regex("\\s+"), " ").take(300)
                            failures += "$model: HTTP ${response.code}" +
                                (if (detail.isNotBlank()) " ($detail)" else "") +
                                (if (attempt > 0) " (after retry)" else "")
                            when {
                                response.code in listOf(401, 403) -> throw NoorLinkException(
                                    formatModelFailures(failures)
                                )
                                response.code == 400 && grounding -> {
                                    grounding = false
                                    attempt++
                                }
                                response.code in listOf(429, 500, 502, 503, 504) && attempt == 0 -> {
                                    attempt++
                                    Thread.sleep(900L)
                                }
                                else -> completed = true
                            }
                        }
                    }
                } catch (error: NoorLinkException) {
                    throw error
                } catch (error: Exception) {
                    failures += "$model: ${error.javaClass.simpleName}: ${error.message.orEmpty().take(200)}"
                    if (attempt == 0) {
                        attempt++
                        Thread.sleep(900L)
                    } else completed = true
                }
            }
        }
        throw NoorLinkException(formatModelFailures(failures))
    }

    /**
     * Grounded follow-up only when link evidence carries a music clue.
     * Any failure here keeps the already-good first answer.
     */
    private fun maybeVerifyMusicWithGrounding(
        apiKey: String, model: String, modelMessage: String, firstAnswer: String
    ): String {
        val clue = Regex("(?im)^.*MUSIC.*$").find(modelMessage)?.value?.trim().orEmpty()
        if (clue.isBlank() || clue.contains("none", ignoreCase = true)) return firstAnswer
        return runCatching {
            val prompt = "Link evidence music clue: " + capLinkContext(clue, 500) +
                "\nDraft answer: " + capLinkContext(firstAnswer, 1500) +
                "\nUse Google Search to verify the likely original full track. " +
                "Reply with the corrected final answer only; state uncertainty if unsure."
            val payload = JSONObject()
                .put("contents", JSONArray().put(
                    JSONObject().put("role", "user")
                        .put("parts", JSONArray().put(JSONObject().put("text", prompt)))
                ))
                .put("tools", JSONArray().put(JSONObject().put("google_search", JSONObject())))
                .put("generationConfig", JSONObject().put("temperature", 0.4).put("maxOutputTokens", 1200))
            val request = Request.Builder()
                .url("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent")
                .header("x-goog-api-key", apiKey)
                .post(payload.toString().toRequestBody(jsonType)).build()
            http.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return firstAnswer
                val root = JSONObject(response.body?.string().orEmpty())
                val parts = root.optJSONArray("candidates")
                    ?.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts")
                val answer = buildString {
                    if (parts != null) for (i in 0 until parts.length()) {
                        append(parts.optJSONObject(i)?.optString("text").orEmpty())
                    }
                }.trim()
                answer.ifBlank { firstAnswer }
            }
        }.getOrDefault(firstAnswer)
    }

    private fun listAvailableTextModels(apiKey: String): List<String> {
        val request = Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta/models?pageSize=1000")
            .header("x-goog-api-key", apiKey)
            .get()
            .build()
        http.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw NoorLinkException("Gemini Models.list failed (HTTP ${response.code}).")
            }
            val models = JSONObject(raw).optJSONArray("models") ?: JSONArray()
            val supported = buildList {
                for (i in 0 until models.length()) {
                    val model = models.optJSONObject(i) ?: continue
                    val id = model.optString("name").removePrefix("models/")
                    val methods = model.optJSONArray("supportedGenerationMethods") ?: JSONArray()
                    val supportsText = (0 until methods.length()).any {
                        methods.optString(it) == "generateContent"
                    }
                    if (supportsText && isUsableTextModel(id)) add(id)
                }
            }
            // Stable Flash first: avoid preview/experimental entries, prefer the well-established
            // 2.5 Flash endpoint when the current key still lists it, then other stable Flash IDs.
            return supported.distinct().take(24).sortedWith(
                compareBy<String> { model ->
                    when {
                        !model.contains("flash", ignoreCase = true) -> 2
                        model.contains("preview", ignoreCase = true) ||
                            model.contains("experimental", ignoreCase = true) ||
                            model.contains("exp", ignoreCase = true) -> 1
                        model == "gemini-2.5-flash" -> 2
                        model == "gemini-2.5-flash-lite" -> 1
                        else -> 0
                    }
                }.thenBy { it }
            )
        }
    }

    private fun request(path: String, token: String?, body: String?): JSONObject {
        val builder = Request.Builder().url(baseUrl + path)
        if (token != null) builder.header("Authorization", "Bearer $token")
        if (body == null) builder.get() else builder.post(body.toRequestBody(jsonType))
        http.newCall(builder.build()).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val detail = runCatching { JSONObject(raw).optString("error") }.getOrNull().orEmpty()
                val message = when (response.code) {
                    400, 401, 403, 404, 410, 422 -> detail.ifBlank { "Pairing code is invalid, expired, or already used." }
                    else -> "Noor server error (HTTP ${response.code})."
                }
                throw NoorLinkException(message)
            }
            val trimmed = raw.trim()
            return when {
                trimmed.isBlank() -> JSONObject()
                trimmed.startsWith("[") -> JSONObject().put("messages", JSONArray(trimmed))
                trimmed.startsWith("{") -> JSONObject(trimmed)
                else -> JSONObject().put("_response", trimmed)
            }
        }
    }

    companion object {
        fun volumeEvent(requested: String, before: Int, after: Int, success: Boolean, failure: String? = null) =
            JSONObject().put("kind", "diagnostics").put("event", "volume_change")
                .put("requested", requested).put("before_percent", before)
                .put("after_percent", after).put("success", success)
                .apply { if (!failure.isNullOrBlank()) put("failure", failure.take(160)) }
    }
}

/**
 * Models.list advertises generateContent for image/TTS/embedding/live-only
 * models too; those cannot write a text reply and only burn fallback time
 * (2026-12-26 phone test: gemini-2.5-flash-image 429 in the reply path).
 */
internal fun isUsableTextModel(id: String): Boolean {
    if (id.isBlank()) return false
    val lower = id.lowercase()
    val excluded = listOf(
        "image", "tts", "embedding", "live", "audio", "robotics",
        "computer-use", "deep-research", "veo", "imagen", "aqa"
    )
    return excluded.none { lower.contains(it) }
}

/** Cap link evidence so a huge page dump cannot make every model reject the prompt. */
internal fun capLinkContext(raw: String, maxChars: Int = 6000): String {
    val cleaned = raw.filter { ch ->
        ch == '\n' || ch == '\t' || (ch.code >= 0x20 && ch.code != 0x7f && !ch.isSurrogate())
    }
    if (cleaned.length <= maxChars) return cleaned
    val head = cleaned.take(maxChars * 2 / 3)
    val tail = cleaned.takeLast(maxChars / 3)
    return head + "\n[link context truncated]\n" + tail
}

/**
 * Failure report with the FIRST model's full error first, inside 500 chars,
 * so truncation downstream can never hide the root cause again.
 */
internal fun formatModelFailures(failures: List<String>): String {
    if (failures.isEmpty()) return "No Gemini model completed the reply (no error detail)."
    val first = failures.first().take(380)
    val rest = failures.drop(1).map { it.substringBefore(" (").take(60) }
    val suffix = if (rest.isEmpty()) "" else " | also failed: " + rest.joinToString("; ")
    return ("Gemini reply failed. First error: " + first + suffix).take(500)
}

/**
 * 0.0.141: the chat snapshot Noor reads. Bounded so one upload stays small:
 * newest 50 chats, last 200 messages each, message text capped at 4000 chars.
 * Explicit field list only — nothing else from the app can leak into it.
 */
internal fun buildChatSnapshot(conversations: List<Conversation>, appVersion: String): JSONObject {
    fun iso(millis: Long): String = java.time.Instant.ofEpochMilli(millis).toString()
    val chats = JSONArray()
    conversations.take(50).forEach { conversation ->
        val messages = JSONArray()
        conversation.messages.takeLast(200).forEach { message ->
            val sources = JSONArray()
            message.sources.take(5).forEach { source ->
                sources.put(JSONObject().put("title", source.title.take(200)).put("url", source.url.take(500)))
            }
            messages.put(
                JSONObject()
                    .put("id", message.id)
                    .put("role", if (message.fromUser) "user" else "assistant")
                    .put("text", message.text.take(4000))
                    .put("timestamp", iso(message.timestamp))
                    .put("sources", sources)
            )
        }
        chats.put(
            JSONObject()
                .put("id", conversation.id)
                .put("title", conversation.title.take(200))
                .put("created_at", iso(conversation.createdAt))
                .put("updated_at", iso(conversation.updatedAt))
                .put("project_id", conversation.projectId ?: JSONObject.NULL)
                .put("message_count", conversation.messages.size)
                .put("messages", messages)
        )
    }
    return JSONObject()
        .put("app_version", appVersion)
        .put("chat_count", chats.length())
        .put("chats", chats)
}
