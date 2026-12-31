package com.unreel.app

import android.content.Context
import java.time.LocalDate

object Prefs {
    private const val FILE = "unreel"
    const val HIDE_TAB = "hide_tab"
    const val BLOCK_VIEWER = "block_viewer"
    const val BLOCK_TIKTOK = "block_tiktok"
    const val BLOCK_SHORTS = "block_shorts"
    const val BLOCK_EXPLORE = "block_explore"
    const val ALLOW_SENT = "allow_sent"
    const val BLOCK_FB_REELS = "block_fb_reels"
    const val BLOCK_SPOTLIGHT = "block_spotlight"

    const val WEB_IG_REELS = "web_ig_reels"
    const val WEB_IG_SUGGESTED = "web_ig_suggested"
    const val WEB_IG_EXPLORE = "web_ig_explore"
    const val WEB_IG_FEED = "web_ig_feed"
    const val WEB_YT_SHORTS = "web_yt_shorts"
    const val WEB_YT_HOME = "web_yt_home"
    const val WEB_YT_RELATED = "web_yt_related"

    const val SETUP_DONE = "setup_done"
    const val ACCESS_AGREED = "access_agreed"
    const val SLEEP_ON = "sleep_on"

    private const val BEDTIME = "sleep_bedtime"
    private const val WAKE = "sleep_wake"
    private const val WIND_DOWN = "sleep_wind_down"
    private const val MORNING = "sleep_morning"
    private const val ESSENTIALS = "sleep_essentials"
    private const val USAGE = "usage|"

    /** Everything else is on until switched off. */
    private val OFF_BY_DEFAULT = setOf(
        BLOCK_EXPLORE, WEB_IG_FEED, WEB_YT_HOME, WEB_YT_RELATED, SETUP_DONE, ACCESS_AGREED, SLEEP_ON,
    )

    private fun prefs(context: Context) = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun get(context: Context, key: String): Boolean =
        prefs(context).getBoolean(key, key !in OFF_BY_DEFAULT && !key.startsWith("whole_"))

    fun set(context: Context, key: String, value: Boolean) {
        prefs(context).edit().putBoolean(key, value).apply()
    }

    // --- Daily allowance and time spent ------------------------------------------------------

    /** Minutes per day, or 0 for no limit. */
    fun allowance(context: Context, app: SocialApp): Int = prefs(context).getInt("allowance_${app.id}", 0)

    fun setAllowance(context: Context, app: SocialApp, minutes: Int) {
        prefs(context).edit().putInt("allowance_${app.id}", minutes).apply()
    }

    fun usedToday(context: Context, app: SocialApp): Long =
        prefs(context).getLong("$USAGE${LocalDate.now()}|${app.id}", 0)

    fun addUsage(context: Context, app: SocialApp, millis: Long) {
        val today = "$USAGE${LocalDate.now()}|"
        val prefs = prefs(context)
        val edit = prefs.edit().putLong(today + app.id, usedToday(context, app) + millis)
        prefs.all.keys.filter { it.startsWith(USAGE) && !it.startsWith(today) }.forEach(edit::remove)
        edit.apply()
    }

    // --- Post Mode ---------------------------------------------------------------------------

    /** Wall-clock time until which [app] is fully unlocked. */
    fun postModeUntil(context: Context, app: SocialApp): Long = prefs(context).getLong("post_${app.id}", 0)

    fun startPostMode(context: Context, app: SocialApp, minutes: Int) {
        val until = if (minutes == 0) 0 else System.currentTimeMillis() + minutes * 60_000L
        prefs(context).edit().putLong("post_${app.id}", until).apply()
    }

    // --- Sleep Mode --------------------------------------------------------------------------

    fun sleepSchedule(context: Context): SleepSchedule = prefs(context).run {
        SleepSchedule(
            enabled = getBoolean(SLEEP_ON, false),
            bedtime = getInt(BEDTIME, 23 * 60),
            wake = getInt(WAKE, 7 * 60),
            windDown = getInt(WIND_DOWN, 60),
            morning = getInt(MORNING, 30),
        )
    }

    fun setSleepSchedule(context: Context, schedule: SleepSchedule) {
        prefs(context).edit()
            .putBoolean(SLEEP_ON, schedule.enabled)
            .putInt(BEDTIME, schedule.bedtime)
            .putInt(WAKE, schedule.wake)
            .putInt(WIND_DOWN, schedule.windDown)
            .putInt(MORNING, schedule.morning)
            .apply()
    }

    /** Packages that stay usable overnight, on top of [Essentials.alwaysAllowed]. */
    fun essentials(context: Context): Set<String> =
        prefs(context).getStringSet(ESSENTIALS, null)?.toSet() ?: emptySet()

    fun setEssentials(context: Context, packages: Set<String>) {
        prefs(context).edit().putStringSet(ESSENTIALS, packages).apply()
    }

    // --- Accounts in Unreel's own version ----------------------------------------------------

    fun account(context: Context, app: SocialApp): Int = prefs(context).getInt("account_${app.id}", 1)

    fun accountCount(context: Context, app: SocialApp): Int = prefs(context).getInt("accounts_${app.id}", 1)

    fun setAccount(context: Context, app: SocialApp, number: Int) {
        prefs(context).edit()
            .putInt("account_${app.id}", number)
            .putInt("accounts_${app.id}", maxOf(number, accountCount(context, app)))
            .apply()
    }

    fun resetAccounts(context: Context) {
        val edit = prefs(context).edit()
        SocialApp.entries.forEach { edit.remove("account_${it.id}").remove("accounts_${it.id}") }
        edit.apply()
    }
}
