package com.sojibhuiya.jarves.plugins

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 0.2.42 — the Connect flow builds real provider URLs and reads real replies. */
class PluginConnectTest {

    @Test
    fun `facebook authorize url carries the app id scopes and state`() {
        val url = PluginConnect.facebookAuthorizeUrl("123456789", "state-1")
        assertTrue(url.startsWith("https://www.facebook.com/"))
        assertTrue(url.contains("client_id=123456789"))
        assertTrue(url.contains("response_type=token"))
        assertTrue(url.contains("state=state-1"))
        assertTrue(url.contains("pages_messaging"))
        assertTrue(url.contains("login_success"))
    }

    @Test
    fun `facebook redirect with a token parses`() {
        val url = PluginConnect.FACEBOOK_REDIRECT_URI +
            "#access_token=USERTOKEN&token_type=bearer&state=state-1"
        val result = PluginConnect.parseFacebookRedirect(url, "state-1")
        assertEquals(PluginConnect.FacebookRedirect.AccessToken("USERTOKEN"), result)
    }

    @Test
    fun `facebook redirect with an error parses`() {
        val url = PluginConnect.FACEBOOK_REDIRECT_URI +
            "#error=access_denied&error_description=The+user+denied+access"
        val result = PluginConnect.parseFacebookRedirect(url, "state-1")
        assertTrue(result is PluginConnect.FacebookRedirect.Error)
    }

    @Test
    fun `facebook redirect with the wrong state is refused`() {
        val url = PluginConnect.FACEBOOK_REDIRECT_URI +
            "#access_token=USERTOKEN&state=someone-else"
        val result = PluginConnect.parseFacebookRedirect(url, "state-1")
        assertTrue(result is PluginConnect.FacebookRedirect.Error)
    }

    @Test
    fun `a plain page is not a facebook redirect`() {
        val result = PluginConnect.parseFacebookRedirect("https://www.facebook.com/", "state-1")
        assertEquals(PluginConnect.FacebookRedirect.NotRedirect, result)
    }

    @Test
    fun `shopify authorize url carries the shop and client id`() {
        val url = PluginConnect.shopifyAuthorizeUrl("myshop", "client-9", "state-2")
        assertTrue(url.startsWith("https://myshop.myshopify.com/admin/oauth/authorize"))
        assertTrue(url.contains("client_id=client-9"))
        assertTrue(url.contains("state=state-2"))
        assertTrue(url.contains("read_orders"))
    }

    @Test
    fun `shopify redirect with a code parses`() {
        val url = PluginConnect.SHOPIFY_REDIRECT_URI + "?code=AUTHCODE&state=state-2"
        val result = PluginConnect.parseShopifyRedirect(url, "state-2")
        assertEquals(PluginConnect.ShopifyRedirect.Code("AUTHCODE"), result)
    }

    @Test
    fun `shopify redirect with an error parses`() {
        val url = PluginConnect.SHOPIFY_REDIRECT_URI + "?error=access_denied"
        val result = PluginConnect.parseShopifyRedirect(url, "state-2")
        assertTrue(result is PluginConnect.ShopifyRedirect.Error)
    }

    @Test
    fun `shop domain is normalized`() {
        assertEquals("myshop.myshopify.com", PluginConnect.normalizeShopDomain("myshop"))
        assertEquals("myshop.myshopify.com", PluginConnect.normalizeShopDomain("myshop.myshopify.com"))
        assertEquals("my-shop.myshopify.com", PluginConnect.normalizeShopDomain("https://my-shop.myshopify.com/"))
        assertNull(PluginConnect.normalizeShopDomain(""))
        assertNull(PluginConnect.normalizeShopDomain("not a shop"))
    }

    @Test
    fun `pages response parses into pages`() {
        val json = "{\"data\":[" +
            "{\"id\":\"111\",\"name\":\"My Saree Shop\",\"access_token\":\"PAGETOKEN1\"}," +
            "{\"id\":\"222\",\"name\":\"Second Page\",\"access_token\":\"PAGETOKEN2\"}]}"
        val pages = PluginConnect.parsePagesResponse(json)
        assertEquals(2, pages.size)
        assertEquals(PluginConnect.FacebookPage("111", "My Saree Shop", "PAGETOKEN1"), pages[0])
        assertEquals("222", pages[1].id)
    }

    @Test
    fun `pages response with no pages is empty`() {
        assertTrue(PluginConnect.parsePagesResponse("{\"data\":[]}").isEmpty())
        assertTrue(PluginConnect.parsePagesResponse("not json").isEmpty())
        assertTrue(PluginConnect.parsePagesResponse("{\"data\":[{\"id\":\"1\"}]}").isEmpty())
    }
}
