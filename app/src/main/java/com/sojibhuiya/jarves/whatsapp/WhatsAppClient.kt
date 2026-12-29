package com.sojibhuiya.jarves.whatsapp

import android.content.Context
import android.util.Base64
import androidx.datastore.preferences.core.edit
import com.sojibhuiya.jarves.apiproviders.ApiProviderResult
import com.sojibhuiya.jarves.apiproviders.CredentialResult
import org.json.JSONObject
import com.sojibhuiya.jarves.storage.ApiProvidersModule
import com.sojibhuiya.jarves.storage.PrefKeys
import com.sojibhuiya.jarves.storage.jarvesDataStore
import java.net.HttpURLConnection
import java.net.URL
import java.security.SecureRandom
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/**
 * 0.0.132 — WhatsApp plugin client.
 *
 * Talks to Sojeeb's own Baileys server on Render. The app generates a device
 * secret itself and stores it only as Keystore ciphertext; the server uses
 * it to encrypt the WhatsApp session before it reaches Cloudflare KV.
 * Pairing is the 8-digit code route (same phone, no QR). Sends happen only
 * from the tool runner, i.e. only when Sojeeb tells Maya to send.
 * Voice notes use Cartesia (key from API Keys, name "Cartesia") and only
 * for the note itself.
 */
class WhatsAppClient(private val context: Context) {

    companion object {
        const val SERVER_URL = "https://jarves-whatsapp.onrender.com"
        // Default Cartesia library voice; Sojeeb can change it in the connect dialog.
        const val DEFAULT_CARTESIA_VOICE_ID = "db6b0ed5-d5d3-463d-ae85-518a07d3c2b4"
    }

    private val cipher = ApiProvidersModule.credentialCipher()

    suspend fun deviceSecret(): String {
        val prefs = context.jarvesDataStore.data.first()
        prefs[PrefKeys.WHATSAPP_SECRET_ENCRYPTED]?.takeIf { it.isNotBlank() }?.let { stored ->
            runCatching { cipher.decrypt(stored) }.getOrNull()
                ?.takeIf { it.length >= 32 }?.let { return it }
        }
        val bytes = ByteArray(32)
        SecureRandom().nextBytes(bytes)
        val secret = Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        context.jarvesDataStore.edit {
            it[PrefKeys.WHATSAPP_SECRET_ENCRYPTED] = cipher.encrypt(secret)
        }
        return secret
    }

    private suspend fun request(
        method: String,
        path: String,
        body: Map<String, Any?>? = null,
        timeoutMs: Int = 90_000
    ): Map<*, *> = withContext(Dispatchers.IO) {
        val secret = deviceSecret()
        val conn = URL(SERVER_URL + path).openConnection() as HttpURLConnection
        conn.requestMethod = method
        conn.connectTimeout = timeoutMs
        conn.readTimeout = timeoutMs
        conn.setRequestProperty("Authorization", "Bearer $secret")
        conn.setRequestProperty("Content-Type", "application/json")
        if (body != null) {
            conn.doOutput = true
            conn.outputStream.use { it.write(JSONObject(body).toString().toByteArray(Charsets.UTF_8)) }
        }
        val code = conn.responseCode
        val text = (if (code in 200..299) conn.inputStream else conn.errorStream)
            ?.bufferedReader()?.readText().orEmpty()
        val json = runCatching { JSONObject(text) }.getOrNull()
            ?: throw IllegalStateException("server-এর জবাব বোঝা যায়নি ($code)")
        if (code !in 200..299) {
            throw IllegalStateException(json.optString("error").ifBlank { "server error $code" })
        }
        json.keys().asSequence().associateWith { key ->
            when (val v = json.opt(key)) {
                is org.json.JSONArray -> (0 until v.length()).map { i ->
                    val item = v.optJSONObject(i)
                    item?.keys()?.asSequence()?.associateWith { k -> item.opt(k) } ?: v.opt(i)
                }
                else -> v
            }
        }
    }

    /** Returns the 8-digit pairing code to type into WhatsApp Linked Devices. */
    suspend fun pair(phone: String): String {
        val result = request("POST", "/pair", mapOf("phone" to phone.filter { it.isDigit() }))
        if (result["alreadyConnected"] == true) return ""
        return result["code"]?.toString() ?: throw IllegalStateException("pairing code আসেনি")
    }

    suspend fun status(): Map<*, *> = request("GET", "/status")

    suspend fun markConnected(phone: String) {
        context.jarvesDataStore.edit {
            it[PrefKeys.WHATSAPP_CONNECTED] = true
            it[PrefKeys.WHATSAPP_PHONE] = phone.filter { ch -> ch.isDigit() }
        }
    }

    suspend fun disconnect() {
        runCatching { request("POST", "/disconnect", emptyMap()) }
        context.jarvesDataStore.edit { it[PrefKeys.WHATSAPP_CONNECTED] = false }
    }

    /**
     * 0.0.136: find a number by name from his existing WhatsApp chats
     * (server directory built from history sync). Empty when not found.
     */
    suspend fun lookupByName(recipient: String): List<WhatsAppContactMatch> {
        val result = request(
            "POST", "/lookup",
            mapOf(
                "name" to recipient,
                "variants" to WhatsAppNameMatching.variants(recipient)
            ),
            timeoutMs = 60_000
        )
        val matches = result["matches"] as? List<*> ?: return emptyList()
        return matches.mapNotNull { item ->
            val map = item as? Map<*, *> ?: return@mapNotNull null
            val number = WhatsAppNameMatching.normalizePhone(
                map["number"]?.toString().orEmpty()
            ) ?: return@mapNotNull null
            WhatsAppContactMatch(map["name"]?.toString().orEmpty(), number)
        }.distinctBy { it.number }
    }

    /** 0.0.137: chat list in WhatsApp order; empty + synced=false when
     *  history sync has not delivered chats yet. */
    suspend fun chatList(): Pair<Boolean, List<String>> {
        val result = request("GET", "/chats", timeoutMs = 60_000)
        val chats = result["chats"] as? List<*> ?: emptyList<Any>()
        val names = chats.mapNotNull { item ->
            (item as? Map<*, *>)?.get("name")?.toString()?.takeIf { it.isNotBlank() }
        }
        return (result["synced"] == true) to names
    }

    suspend fun sendMessage(to: String, text: String) {
        request("POST", "/send", mapOf("to" to to, "text" to text))
    }

    suspend fun incoming(): List<Map<*, *>> {
        val result = request("GET", "/incoming")
        @Suppress("UNCHECKED_CAST")
        return (result["messages"] as? List<Map<*, *>>) ?: emptyList()
    }

    /** Cartesia key saved in API Keys under the name Cartesia; null if absent. */
    suspend fun cartesiaKey(): String? {
        val repo = ApiProvidersModule.repository(context)
        val loaded = repo.load() as? ApiProviderResult.Success ?: return null
        val record = loaded.records.firstOrNull {
            it.enabled && (it.name.equals("Cartesia", ignoreCase = true) ||
                it.providerId.equals("cartesia", ignoreCase = true))
        } ?: return null
        return (repo.decrypt(record) as? CredentialResult.Success)?.apiKey
    }

    suspend fun cartesiaVoiceId(): String {
        val prefs = context.jarvesDataStore.data.first()
        return prefs[PrefKeys.CARTESIA_VOICE_ID]?.takeIf { it.isNotBlank() }
            ?: DEFAULT_CARTESIA_VOICE_ID
    }

    /** Generates the voice note with Cartesia, then sends it as a WhatsApp PTT. */
    suspend fun sendVoiceNote(to: String, text: String) {
        val key = cartesiaKey()
            ?: throw IllegalStateException(
                "Cartesia key নেই। API Keys-এ Cartesia নামে key বসাও, তারপর voice note যাবে।"
            )
        val audio = withContext(Dispatchers.IO) {
            val conn = URL("https://api.cartesia.ai/tts/bytes").openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            conn.connectTimeout = 30_000
            conn.readTimeout = 60_000
            conn.setRequestProperty("Authorization", "Bearer $key")
            conn.setRequestProperty("Cartesia-Version", "2026-03-01")
            conn.setRequestProperty("Content-Type", "application/json")
            conn.doOutput = true
            val body = JSONObject(
                mapOf(
                    "model_id" to "sonic-latest",
                    "transcript" to text,
                    "voice" to mapOf("id" to cartesiaVoiceId()),
                    "output_format" to mapOf(
                        "container" to "mp3",
                        "encoding" to "mp3",
                        "sample_rate" to 44100
                    ),
                    "language" to "bn"
                )
            )
            conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            if (code !in 200..299) {
                val err = conn.errorStream?.bufferedReader()?.readText().orEmpty()
                throw IllegalStateException("Cartesia voice হয়নি ($code): ${err.take(160)}")
            }
            conn.inputStream.readBytes()
        }
        request(
            "POST", "/send-voice",
            mapOf(
                "to" to to,
                "audioBase64" to Base64.encodeToString(audio, Base64.NO_WRAP),
                "mimetype" to "audio/mpeg"
            )
        )
    }
}

/** Voice-tool runner for WhatsApp: real sends, honest Bengali results. */
object WhatsAppToolRunner {
    suspend fun run(context: Context, toolName: String, args: Map<*, *>?): String {
        val client = WhatsAppClient(context)
        fun arg(name: String): String = args?.get(name)?.toString()?.trim().orEmpty()
        return try {
            when (toolName) {
                "whatsapp_send_message" -> {
                    val to = arg("to"); val text = arg("text")
                    if (to.isBlank() || text.isBlank()) {
                        "কার কাছে, কি মেসেজ পাঠাবো সেটা পরিষ্কার না। নম্বর আর মেসেজটা বলো।"
                    } else {
                        client.sendMessage(to, text)
                        "WhatsApp-এ মেসেজ পাঠিয়ে দিয়েছি।"
                    }
                }
                "whatsapp_send_voice_note" -> {
                    val to = arg("to"); val text = arg("text")
                    if (to.isBlank() || text.isBlank()) {
                        "কার কাছে, কি বলবো সেটা পরিষ্কার না। নম্বর আর কথাটা বলো।"
                    } else {
                        client.sendVoiceNote(to, text)
                        "WhatsApp-এ voice note পাঠিয়ে দিয়েছি।"
                    }
                }
                "whatsapp_check_messages" -> {
                    val messages = client.incoming()
                    if (messages.isEmpty()) {
                        "WhatsApp-এ নতুন মেসেজ নেই।"
                    } else {
                        messages.joinToString("\n") { m ->
                            val who = (m["name"]?.toString()?.takeIf { it.isNotBlank() }
                                ?: m["from"]?.toString().orEmpty())
                            "$who: ${m["text"]}"
                        }
                    }
                }
                "whatsapp_chat_list" -> {
                    val (synced, names) = client.chatList()
                    when {
                        names.isNotEmpty() ->
                            "WhatsApp মেসেজের লিস্টে সবার উপরে ${names.first()}। " +
                                "পরপর আছে: ${names.take(10).joinToString(", ")}।"
                        synced -> "WhatsApp চ্যাট লিস্ট এখনো খালি দেখাচ্ছে।"
                        else -> "WhatsApp-এর চ্যাট লিস্ট এখনো আমার কাছে sync হয়নি, " +
                            "তাই উপরে কার নাম আছে বলতে পারছি না। একটু পরে আবার জিজ্ঞেস করো।"
                    }
                }
                else -> "এই WhatsApp টুলটা আমি চিনি না।"
            }
        } catch (e: Exception) {
            "WhatsApp-এ কাজটা হয়নি: ${e.message ?: "অজানা সমস্যা"}. " +
                "Server ঘুমিয়ে থাকলে জাগতে প্রায় এক মিনিট লাগতে পারে, আরেকবার বলো।"
        }
    }
}
