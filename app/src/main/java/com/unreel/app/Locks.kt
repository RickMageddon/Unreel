package com.unreel.app

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.provider.AlarmClock
import android.provider.Settings
import android.provider.Telephony
import android.telecom.TelecomManager
import android.view.inputmethod.InputMethodManager
import java.time.LocalTime

/** Applies [Rules] to the current time and settings. */
object Locks {
    fun phase(context: Context): SleepPhase {
        val now = LocalTime.now()
        return Prefs.sleepSchedule(context).phaseAt(now.hour * 60 + now.minute)
    }

    fun inPostMode(context: Context, app: SocialApp): Boolean =
        System.currentTimeMillis() < Prefs.postModeUntil(context, app)

    /** Lock on an installed app. */
    fun forPackage(context: Context, packageName: String): Lock? {
        val phase = phase(context)
        return check(
            context,
            SocialApp.byPackage(packageName),
            phase,
            lockableAtNight = phase == SleepPhase.OVERNIGHT && Essentials.isLockable(context, packageName),
            wholeAppCounts = true,
        )
    }

    /** Lock on Unreel's own version of [app], which stays open when only the real app is blocked. */
    fun forWeb(context: Context, app: SocialApp): Lock? =
        check(context, app, phase(context), lockableAtNight = true, wholeAppCounts = false)

    private fun check(
        context: Context,
        app: SocialApp?,
        phase: SleepPhase,
        lockableAtNight: Boolean,
        wholeAppCounts: Boolean,
    ) = Rules.lock(
        phase = phase,
        isSocial = app != null,
        lockableAtNight = lockableAtNight,
        postMode = app != null && inPostMode(context, app),
        wholeAppBlocked = app != null && wholeAppCounts && Prefs.get(context, app.wholePref),
        allowanceMinutes = if (app == null) 0 else Prefs.allowance(context, app),
        usedMillis = if (app == null) 0 else Prefs.usedToday(context, app),
    )
}

/** Apps that Sleep Mode leaves alone. */
object Essentials {
    private const val CACHE_MS = 60_000L
    private var cached: Set<String> = emptySet()
    private var cachedAt = -CACHE_MS

    /** Phone, text messages, alarm clock, settings, keyboard and home screen can never be locked. */
    fun alwaysAllowed(context: Context): Set<String> {
        val now = SystemClock.elapsedRealtime()
        if (now - cachedAt < CACHE_MS) return cached

        val intents = listOf(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
            Intent(Settings.ACTION_SETTINGS),
            Intent(Intent.ACTION_DIAL),
            Intent(AlarmClock.ACTION_SHOW_ALARMS),
            Intent(AlarmClock.ACTION_SET_ALARM),
        )
        val handlers = intents.flatMap { intent ->
            context.packageManager.queryIntentActivities(intent, 0).map { it.activityInfo.packageName }
        }
        val keyboards = (context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager)
            .enabledInputMethodList.map { it.packageName }
        val telecom = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
        cached = (handlers + keyboards + listOfNotNull(
            context.packageName,
            telecom?.defaultDialerPackage,
            Telephony.Sms.getDefaultSmsPackage(context),
        )).toSet()
        cachedAt = now
        return cached
    }

    /** Only apps with an icon can be locked, so system screens such as incoming calls keep working. */
    fun isLockable(context: Context, packageName: String): Boolean =
        packageName !in alwaysAllowed(context) &&
            packageName !in Prefs.essentials(context) &&
            context.packageManager.getLaunchIntentForPackage(packageName) != null
}
