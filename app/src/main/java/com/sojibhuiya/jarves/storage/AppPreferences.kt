package com.sojibhuiya.jarves.storage

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore

/**
 * Same DataStore file (`assistant_settings`) the app already shipped, so existing installs keep
 * their assistant name, Gemini switch and Gemini ciphertext.
 *
 * Note: the Gemini API key is only ever stored here as AES-GCM ciphertext (legacy
 * `gemini_key_encrypted`), and the provider list holds ciphertext only.
 */
val Context.jarvesDataStore by preferencesDataStore(name = "assistant_settings")

object PrefKeys {
    val ASSISTANT_NAME = stringPreferencesKey("assistant_name")
    val GEMINI_ENABLED = booleanPreferencesKey("gemini_enabled")

    /** Legacy Gemini ciphertext (Android Keystore alias `agi_gemini_key_v1`). */
    val GEMINI_KEY_ENCRYPTED = stringPreferencesKey("gemini_key_encrypted")

    /** YouTube Data API key, AES-GCM ciphertext — never stored or logged in plain text. */
    val YOUTUBE_API_KEY_ENCRYPTED = stringPreferencesKey("youtube_key_encrypted")

    /** Signed-in YouTube session cookies, AES-GCM ciphertext — account access, never plain. */
    val YOUTUBE_COOKIES_ENCRYPTED = stringPreferencesKey("youtube_cookies_encrypted")

    /** Serialized, encrypted API provider records. */
    val API_PROVIDERS_JSON = stringPreferencesKey("api_providers_json")

    /** Serialized chat conversations (own key — no existing preference is migrated or rewritten). */
    val CONVERSATIONS_JSON = stringPreferencesKey("conversations_json")

    /** Serialized projects (own key — chats, providers and credentials are untouched). */
    val PROJECTS_JSON = stringPreferencesKey("projects_json")

    // ---- 0.2.40: plugin system. Tokens are ciphertext only, like the keys above. ----

    /** Plugin ids the user switched on, comma-separated — e.g. "facebook,messenger". */
    val PLUGIN_ENABLED_IDS = stringPreferencesKey("plugin_enabled_ids")

    /** Skill ids the user switched on, comma-separated — e.g. "saree-seller". */
    val SKILL_ENABLED_IDS = stringPreferencesKey("skill_enabled_ids")

    /** Facebook Page access token, AES-GCM ciphertext — never stored or logged in plain text. */
    val FACEBOOK_PAGE_TOKEN_ENCRYPTED = stringPreferencesKey("facebook_page_token_encrypted")

    /** Shopify access token, AES-GCM ciphertext — never stored or logged in plain text. */
    val SHOPIFY_TOKEN_ENCRYPTED = stringPreferencesKey("shopify_token_encrypted")

    /** Shopify store address, e.g. "my-shop.myshopify.com" — no order data, no secret. */
    val SHOPIFY_STORE_URL = stringPreferencesKey("shopify_store_url")

    // ---- 0.2.42: connect flow. App/client IDs are public identifiers, not secrets. ----

    /** Meta app ID for Facebook Login — public identifier, not a secret. */
    val FACEBOOK_APP_ID = stringPreferencesKey("facebook_app_id")

    /** Shopify Partner app client ID — public identifier, not a secret. */
    val SHOPIFY_CLIENT_ID = stringPreferencesKey("shopify_client_id")

    /** AES-GCM encrypted Noor MCP bearer token; plaintext is never persisted. */
    val NOOR_TOKEN_ENCRYPTED = stringPreferencesKey("noor_token_encrypted")

    /** Locally persisted Noor inbox items not yet committed to a Jarves conversation. */
    val NOOR_PENDING_INBOX_JSON = stringPreferencesKey("noor_pending_inbox_json")
    /** Pending Noor acknowledgements/replies, retried until the worker accepts them. */
    val NOOR_PENDING_REPORTS_JSON = stringPreferencesKey("noor_pending_reports_json")

    // ---- 0.2.57: chat-mic speech language. BCP-47 tag, e.g. "bn-BD". ----

    /** Chat-mic speech language — the BCP-47 tag the recogniser listens in. */
    val CHAT_MIC_LANGUAGE = stringPreferencesKey("chat_mic_language")

    // ---- 0.0.132: WhatsApp plugin. Device secret is ciphertext only. ----
    val WHATSAPP_SECRET_ENCRYPTED = stringPreferencesKey("whatsapp_secret_encrypted")
    val WHATSAPP_CONNECTED = booleanPreferencesKey("whatsapp_connected")
    val WHATSAPP_PHONE = stringPreferencesKey("whatsapp_phone")
    /** Cartesia voice id for WhatsApp voice notes only — public identifier. */
    val CARTESIA_VOICE_ID = stringPreferencesKey("cartesia_voice_id")
}
