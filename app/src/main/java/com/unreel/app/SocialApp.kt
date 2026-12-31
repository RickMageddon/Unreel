package com.unreel.app

import android.graphics.Color

/** A tab with a feed Unreel can take away, and the viewer that feed opens in. */
class Feed(
    /** Setting that covers the tab button. */
    val hidePref: String,
    /** Setting that closes the feed when it opens anyway. */
    val blockPref: String,
    val tabIds: List<String> = emptyList(),
    /** Exact text or description of the tab, used when no [tabIds] match. */
    val tabLabel: String? = null,
    val viewerIds: List<String> = emptyList(),
)

/** A switch on an app's own page. */
class Option(val pref: String, val title: Int)

/** A social app Unreel knows, and how to find its feeds on screen. */
enum class SocialApp(
    val id: String,
    val label: String,
    val packages: List<String>,
    val feeds: List<Feed> = emptyList(),
    /** Switches for the real app. */
    val options: List<Option> = emptyList(),
    /** Start page of Unreel's own version, or null when there is none. */
    val webUrl: String? = null,
    /** Switches for Unreel's own version. */
    val webOptions: List<Option> = emptyList(),
    /** Tab to switch to when on a blocked tab itself, where "back" might close the app. */
    val homeTabId: String? = null,
    /** Screens on which a video someone sent you may be opened. */
    val chatIds: List<String> = emptyList(),
    /** Exact bottom-bar colour in dark mode, if known; otherwise it is read from the screen. */
    val darkBarColor: Int? = null,
    /** Detection is a best guess that hasn't been confirmed on a phone. */
    val beta: Boolean = false,
) {
    INSTAGRAM(
        id = "instagram",
        label = "Instagram",
        packages = listOf("com.instagram.android"),
        feeds = listOf(
            Feed(
                hidePref = Prefs.HIDE_TAB,
                blockPref = Prefs.BLOCK_VIEWER,
                tabIds = listOf("com.instagram.android:id/clips_tab"),
                tabLabel = "Reels",
                viewerIds = listOf(
                    "com.instagram.android:id/clips_viewer_view_pager",
                    "com.instagram.android:id/clips_viewer_container",
                ),
            ),
            Feed(
                hidePref = Prefs.BLOCK_EXPLORE,
                blockPref = Prefs.BLOCK_EXPLORE,
                tabIds = listOf("com.instagram.android:id/search_tab"),
            ),
        ),
        options = listOf(
            Option(Prefs.HIDE_TAB, R.string.hide_tab),
            Option(Prefs.BLOCK_VIEWER, R.string.block_viewer),
            Option(Prefs.ALLOW_SENT, R.string.allow_sent),
            Option(Prefs.BLOCK_EXPLORE, R.string.block_explore),
        ),
        webUrl = "https://www.instagram.com/",
        webOptions = listOf(
            Option(Prefs.WEB_IG_REELS, R.string.web_ig_reels),
            Option(Prefs.WEB_IG_SUGGESTED, R.string.web_ig_suggested),
            Option(Prefs.WEB_IG_EXPLORE, R.string.web_ig_explore),
            Option(Prefs.WEB_IG_FEED, R.string.web_ig_feed),
        ),
        homeTabId = "com.instagram.android:id/feed_tab",
        chatIds = listOf(
            "com.instagram.android:id/row_thread_composer_edittext",
            "com.instagram.android:id/direct_thread_header",
            "com.instagram.android:id/thread_fragment_container",
        ),
        darkBarColor = Color.rgb(0x0D, 0x10, 0x14),
    ),
    YOUTUBE(
        id = "youtube",
        label = "YouTube",
        packages = listOf("com.google.android.youtube"),
        feeds = listOf(
            Feed(
                hidePref = Prefs.BLOCK_SHORTS,
                blockPref = Prefs.BLOCK_SHORTS,
                tabLabel = "Shorts",
                viewerIds = listOf(
                    "com.google.android.youtube:id/reel_recycler",
                    "com.google.android.youtube:id/reel_player_page_container",
                    "com.google.android.youtube:id/reel_watch_player",
                ),
            ),
        ),
        options = listOf(Option(Prefs.BLOCK_SHORTS, R.string.block_shorts)),
        webUrl = "https://m.youtube.com/",
        webOptions = listOf(
            Option(Prefs.WEB_YT_SHORTS, R.string.web_yt_shorts),
            Option(Prefs.WEB_YT_HOME, R.string.web_yt_home),
            Option(Prefs.WEB_YT_RELATED, R.string.web_yt_related),
        ),
    ),
    TIKTOK(
        id = "tiktok",
        label = "TikTok",
        packages = listOf(
            "com.zhiliaoapp.musically", // Most countries
            "com.ss.android.ugc.trill", // Some Asian markets
            "com.zhiliaoapp.musically.go", // TikTok Lite
            "com.ss.android.ugc.tiktok.lite", // TikTok Lite (newer builds)
        ),
    ),
    FACEBOOK(
        id = "facebook",
        label = "Facebook",
        packages = listOf("com.facebook.katana"),
        feeds = listOf(
            Feed(hidePref = Prefs.BLOCK_FB_REELS, blockPref = Prefs.BLOCK_FB_REELS, tabLabel = "Reels"),
        ),
        options = listOf(Option(Prefs.BLOCK_FB_REELS, R.string.block_fb_reels)),
        beta = true,
    ),
    SNAPCHAT(
        id = "snapchat",
        label = "Snapchat",
        packages = listOf("com.snapchat.android"),
        feeds = listOf(
            Feed(hidePref = Prefs.BLOCK_SPOTLIGHT, blockPref = Prefs.BLOCK_SPOTLIGHT, tabLabel = "Spotlight"),
        ),
        options = listOf(Option(Prefs.BLOCK_SPOTLIGHT, R.string.block_spotlight)),
        beta = true,
    );

    /** Setting that locks the whole app. TikTok keeps the key it had before other apps got one. */
    val wholePref: String get() = if (this == TIKTOK) Prefs.BLOCK_TIKTOK else "whole_$id"

    companion object {
        fun byPackage(name: String?): SocialApp? = entries.firstOrNull { name in it.packages }

        fun byId(id: String?): SocialApp? = entries.firstOrNull { it.id == id }
    }
}
