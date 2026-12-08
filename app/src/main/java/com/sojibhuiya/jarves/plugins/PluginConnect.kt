package com.sojibhuiya.jarves.plugins

import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.UUID

/**
 * 0.2.42 — the Connect flow: tap Connect, sign in to the service itself,
 * come back Connected. No manual token pasting, no fake success.
 *
 * This file is pure Kotlin — no Android, no WebView — so it is covered by
 * unit tests. It builds the provider authorize URLs, reads the redirect
 * the provider sends back, and reads the Facebook Page list from the Graph
 * API. It never invents a token and never marks a plugin connected on its
 * own: the token is saved only after the provider really sent it.
 *
 * What is NOT here, honestly: the Meta app ID and the Shopify app client
 * ID do not exist yet — nobody has created a Meta app or a Shopify app for
 * Jarves. Without them no authorize URL can be built, so the Connect
 * dialog says so and asks for them instead of opening a dead sign-in page.
 * The Shopify token exchange also needs a server (the client secret must
 * never live in the phone app), so even with a client ID the Shopify flow
 * stops honestly after the provider sends its code.
 */
object PluginConnect {

    /** Facebook Login returns here; the token arrives in the URL fragment. */
    const val FACEBOOK_REDIRECT_URI = "https://www.facebook.com/connect/login_success.html"

    /** Only what Jarves needs: list Pages, read posts/comments, publish, message. */
    const val FACEBOOK_SCOPES = "pages_show_list,pages_read_engagement,pages_manage_posts,pages_messaging"

    /** Intercepted inside the app browser; the page itself never has to load. */
    const val SHOPIFY_REDIRECT_URI = "https://jarves.local/oauth/shopify"

    const val SHOPIFY_SCOPES = "read_orders,read_products,write_orders"

    const val GRAPH_API_VERSION = "v21.0"

    /** One random value per sign-in, checked on the way back. */
    fun randomState(): String = UUID.randomUUID().toString()

    /** Facebook Login page for the app. Needs a Meta app ID — see the file comment. */
    fun facebookAuthorizeUrl(appId: String, state: String): String =
        "https://www.facebook.com/$GRAPH_API_VERSION/dialog/oauth" +
            "?client_id=${encode(appId)}" +
            "&redirect_uri=${encode(FACEBOOK_REDIRECT_URI)}" +
            "&scope=${encode(FACEBOOK_SCOPES)}" +
            "&response_type=token&state=${encode(state)}"

    /** Shopify install page for one store. Needs a Shopify Partner app client ID. */
    fun shopifyAuthorizeUrl(shopDomain: String, clientId: String, state: String): String =
        "https://${normalizeShopDomain(shopDomain)}/admin/oauth/authorize" +
            "?client_id=${encode(clientId)}" +
            "&scope=${encode(SHOPIFY_SCOPES)}" +
            "&redirect_uri=${encode(SHOPIFY_REDIRECT_URI)}" +
            "&state=${encode(state)}"

    /** "myshop" -> "myshop.myshopify.com"; a full address passes through; junk is refused. */
    fun normalizeShopDomain(input: String): String? {
        var host = input.trim().lowercase()
            .removePrefix("https://").removePrefix("http://")
            .substringBefore('/').substringBefore('?').trim()
        if (host.isBlank()) return null
        if (!host.endsWith(".myshopify.com")) host += ".myshopify.com"
        if (!host.matches(Regex("[a-z0-9]([a-z0-9-]*[a-z0-9])?(\\.[a-z0-9]([a-z0-9-]*[a-z0-9])?)+"))) return null
        return host
    }

    sealed interface FacebookRedirect {
        data class AccessToken(val token: String) : FacebookRedirect
        data class Error(val reason: String) : FacebookRedirect
        data object NotRedirect : FacebookRedirect
    }

    /** Reads the Facebook reply: token in the fragment, or an error. Anything else is ignored. */
    fun parseFacebookRedirect(url: String, expectedState: String): FacebookRedirect {
        if (!url.startsWith(FACEBOOK_REDIRECT_URI)) return FacebookRedirect.NotRedirect
        val params = parseParams(url.substringAfter('#', ""))
        val error = params["error"]
        if (error != null) return FacebookRedirect.Error(params["error_description"] ?: error)
        val token = params["access_token"]
            ?: return FacebookRedirect.Error("Facebook sent no access token.")
        val state = params["state"].orEmpty()
        if (state.isNotEmpty() && state != expectedState) {
            return FacebookRedirect.Error("The sign-in reply did not match this request. Try again.")
        }
        return FacebookRedirect.AccessToken(token)
    }

    sealed interface ShopifyRedirect {
        data class Code(val code: String) : ShopifyRedirect
        data class Error(val reason: String) : ShopifyRedirect
        data object NotRedirect : ShopifyRedirect
    }

    /** Reads the Shopify reply: a code in the query, or an error. Anything else is ignored. */
    fun parseShopifyRedirect(url: String, expectedState: String): ShopifyRedirect {
        if (!url.startsWith(SHOPIFY_REDIRECT_URI)) return ShopifyRedirect.NotRedirect
        val params = parseParams(url.substringAfter('?', ""))
        val error = params["error"]
        if (error != null) return ShopifyRedirect.Error(params["error_description"] ?: error)
        val code = params["code"]
            ?: return ShopifyRedirect.Error("Shopify sent no sign-in code.")
        val state = params["state"].orEmpty()
        if (state.isNotEmpty() && state != expectedState) {
            return ShopifyRedirect.Error("The sign-in reply did not match this request. Try again.")
        }
        return ShopifyRedirect.Code(code)
    }

    /** One Facebook Page from /me/accounts: its id, name and Page access token. */
    data class FacebookPage(val id: String, val name: String, val accessToken: String)

    fun graphAccountsUrl(userToken: String): String =
        "https://graph.facebook.com/$GRAPH_API_VERSION/me/accounts" +
            "?fields=id,name,access_token&limit=100&access_token=${encode(userToken)}"

    /** Pages from a /me/accounts answer. Bad or empty answers give an empty list, never a guess. */
    fun parsePagesResponse(json: String): List<FacebookPage> {
        return try {
            val data = JSONObject(json).optJSONArray("data") ?: return emptyList()
            buildList {
                for (i in 0 until data.length()) {
                    val obj = data.optJSONObject(i) ?: continue
                    val id = obj.optString("id")
                    val token = obj.optString("access_token")
                    if (id.isNotBlank() && token.isNotBlank()) {
                        add(FacebookPage(id, obj.optString("name").ifBlank { id }, token))
                    }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    /** The raw /me/accounts answer for a user token, or null when Facebook cannot be reached. */
    fun fetchPagesJson(userToken: String): String? {
        return try {
            val connection = URL(graphAccountsUrl(userToken)).openConnection() as HttpURLConnection
            connection.connectTimeout = 15_000
            connection.readTimeout = 15_000
            connection.requestMethod = "GET"
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                ?: return null
            BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
        } catch (_: Exception) {
            null
        }
    }

    private fun parseParams(text: String): Map<String, String> {
        if (text.isBlank()) return emptyMap()
        return text.split('&').mapNotNull { part ->
            val eq = part.indexOf('=')
            if (eq <= 0) null else decode(part.substring(0, eq)) to decode(part.substring(eq + 1))
        }.toMap()
    }

    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")

    private fun decode(value: String): String = runCatching {
        URLDecoder.decode(value, "UTF-8")
    }.getOrDefault(value)
}
