package com.sojibhuiya.jarves.youtube

import java.net.URI

/**
 * 0.2.35: the ad filter for Jarves' in-app browser player. Pure and unit-tested —
 * the WebView itself cannot run in a JVM test.
 *
 * What it blocks: requests to known ad/tracking hosts (DoubleClick, AdSense,
 * Google Analytics/Tag Manager, the IMA video-ad SDK) and YouTube's own ad
 * beacons. What it deliberately does NOT block: googlevideo.com, which serves
 * the video and its video ads from the same place — blocking it would block
 * the video too. So this cuts most ads (banners, pre-roll signalling) but
 * cannot promise zero video ads; YouTube keeps changing how ads are served.
 */
internal fun isAdRequestUrl(rawUrl: String): Boolean {
    val url = rawUrl.trim().lowercase()
    if (url.isEmpty()) return false
    val uri = try {
        URI(url)
    } catch (_: Exception) {
        return false
    }
    val host = uri.host?.lowercase() ?: return false
    if (AD_HOST_SUFFIXES.any { suffix -> host == suffix || host.endsWith(".$suffix") }) return true
    // Ad beacons served from YouTube itself.
    if ((host == "youtube.com" || host.endsWith(".youtube.com")) &&
        YOUTUBE_AD_PATHS.any { path -> uri.path?.startsWith(path) == true }
    ) return true
    return false
}

private val AD_HOST_SUFFIXES = setOf(
    "doubleclick.net",
    "googlesyndication.com",
    "googleadservices.com",
    "google-analytics.com",
    "googletagmanager.com",
    "googletagservices.com",
    "imasdk.googleapis.com",
    "adservice.google.com",
    // 0.2.79: more ad hosts.
    "adnxs.com",
    "adsrvr.org",
    "amazon-adsystem.com",
    "moatads.com",
    "doubleverify.com"
)

private val YOUTUBE_AD_PATHS = listOf(
    "/api/stats/ads",
    "/ptracking",
    "/pagead/",
    "/pcs/activeview",
    "/api/stats/atr"
)
