package com.unreel.app

import android.app.Activity
import android.app.AlertDialog
import android.app.TimePickerDialog
import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import android.text.format.DateFormat
import android.view.Gravity
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.util.Calendar

/** Home, Sleep and Settings, with a bar at the bottom to switch between them. */
class MainActivity : Activity() {

    private enum class Tab(val title: Int, val icon: Int) {
        HOME(R.string.tab_home, R.drawable.ic_home),
        SLEEP(R.string.tab_sleep, R.drawable.ic_sleep),
        SETTINGS(R.string.tab_settings, R.drawable.ic_settings),
    }

    private var tab = Tab.HOME

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        savedInstanceState?.getString(TAB)?.let { tab = Tab.valueOf(it) }
        if (savedInstanceState == null && !Prefs.get(this, Prefs.SETUP_DONE)) {
            startActivity(Intent(this, SetupActivity::class.java))
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(TAB, tab.name)
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    private fun render() {
        val (scroll, column) = page()
        when (tab) {
            Tab.HOME -> column.home()
            Tab.SLEEP -> column.sleep()
            Tab.SETTINGS -> column.settings()
        }
        show(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(scroll, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
            addView(bottomBar(), LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        })
    }

    private fun bottomBar() = LinearLayout(this).apply {
        setBackgroundColor(getColor(R.color.card))
        for (item in Tab.entries) {
            val color = getColor(if (item == tab) R.color.accent else R.color.text_muted)
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(0, dp(8), 0, dp(8))
                isSelected = item == tab
                addView(ImageView(context).apply {
                    setImageResource(item.icon)
                    imageTintList = ColorStateList.valueOf(color)
                }, dp(24), dp(24))
                text(getString(item.title), 12f).apply {
                    gravity = Gravity.CENTER
                    setTextColor(color)
                }
                setOnClickListener {
                    tab = item
                    render()
                }
            }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        }
    }

    // --- Home --------------------------------------------------------------------------------

    private fun ViewGroup.home() {
        title(getString(R.string.app_name))
        if (!isServiceEnabled()) card {
            text(getString(R.string.status_off), 16f, bold = true)
            button(getString(R.string.finish_setup)) { openSetup(SetupActivity.STEP_ENABLE) }
        }
        space(16)
        val total = SocialApp.entries.sumOf { Prefs.usedToday(context, it) }
        val orbit = OrbitLayout(context).apply {
            addView(column(ImageView(context).apply { setImageResource(R.mipmap.ic_launcher) }, 72, duration(total), getString(R.string.today)))
            for (app in SocialApp.entries) {
                val view = column(iconView(app), 56, app.label, status(app))
                view.setOnClickListener { startActivity(AppActivity.intent(context, app)) }
                addView(view)
            }
        }
        addView(orbit, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { gravity = Gravity.CENTER_HORIZONTAL })
        space(12)
        text(getString(R.string.home_hint), muted = true).gravity = Gravity.CENTER

        for (app in SocialApp.entries.filter { it.webUrl != null }) {
            button(getString(R.string.open_in_unreel, app.label), primary = app == SocialApp.INSTAGRAM) {
                startActivity(BrowserActivity.intent(context, app))
            }
        }
    }

    private fun status(app: SocialApp): String {
        val limit = Prefs.allowance(this, app)
        val used = Prefs.usedToday(this, app)
        return when {
            Locks.inPostMode(this, app) -> getString(R.string.post_mode)
            limit > 0 -> getString(R.string.used_of, (used / 60_000).toInt(), limit)
            else -> duration(used)
        }
    }

    private fun column(icon: android.view.View, size: Int, name: String, detail: String) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        addView(icon, dp(size), dp(size))
        for ((value, muted) in listOf(name to false, detail to true)) {
            text(value, 13f, muted, bold = !muted).apply {
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT)
            }
        }
    }

    // --- Sleep -------------------------------------------------------------------------------

    private fun ViewGroup.sleep() {
        val schedule = Prefs.sleepSchedule(context)
        fun save(changed: SleepSchedule) {
            Prefs.setSleepSchedule(context, changed)
            render()
        }

        title(getString(R.string.sleep_mode))
        space(4)
        text(getString(R.string.sleep_body), muted = true)
        card {
            switch(getString(R.string.sleep_on), schedule.enabled) { save(schedule.copy(enabled = it)) }
        }
        card {
            valueRow(getString(R.string.bedtime), clock(schedule.bedtime)) {
                pickTime(schedule.bedtime) { save(schedule.copy(bedtime = it)) }
            }
            valueRow(getString(R.string.wake_time), clock(schedule.wake)) {
                pickTime(schedule.wake) { save(schedule.copy(wake = it)) }
            }
        }
        card {
            valueRow(getString(R.string.wind_down), minutesOrOff(schedule.windDown)) {
                pickMinutes(R.string.wind_down, DURATIONS, R.string.off) { save(schedule.copy(windDown = it)) }
            }
            text(getString(R.string.wind_down_body), 13f, muted = true)
            valueRow(getString(R.string.morning), minutesOrOff(schedule.morning)) {
                pickMinutes(R.string.morning, DURATIONS, R.string.off) { save(schedule.copy(morning = it)) }
            }
            text(getString(R.string.morning_body), 13f, muted = true)
        }
        card {
            valueRow(getString(R.string.essentials), Prefs.essentials(context).size.toString()) { pickEssentials() }
            text(getString(R.string.essentials_body), 13f, muted = true)
        }
    }

    private fun minutesOrOff(minutes: Int) =
        if (minutes == 0) getString(R.string.off) else duration(minutes * 60_000L)

    private fun clock(minutes: Int): String = DateFormat.getTimeFormat(this).format(
        Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, minutes / 60)
            set(Calendar.MINUTE, minutes % 60)
        }.time
    )

    private fun pickTime(current: Int, onPick: (Int) -> Unit) {
        TimePickerDialog(
            this, { _, hour, minute -> onPick(hour * 60 + minute) },
            current / 60, current % 60, DateFormat.is24HourFormat(this),
        ).show()
    }

    private fun pickEssentials() {
        val always = Essentials.alwaysAllowed(this)
        val launchers = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = packageManager.queryIntentActivities(launchers, 0)
            .map { it.activityInfo.applicationInfo }
            .distinctBy { it.packageName }
            .filter { it.packageName !in always }
            .map { it.packageName to it.loadLabel(packageManager).toString() }
            .sortedBy { it.second.lowercase() }
        val chosen = Prefs.essentials(this).toMutableSet()
        AlertDialog.Builder(this)
            .setTitle(R.string.essentials)
            .setMultiChoiceItems(
                apps.map { it.second }.toTypedArray(),
                apps.map { it.first in chosen }.toBooleanArray(),
            ) { _, i, checked -> if (checked) chosen += apps[i].first else chosen -= apps[i].first }
            .setPositiveButton(R.string.save) { _, _ ->
                Prefs.setEssentials(this, chosen)
                render()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    // --- Settings ----------------------------------------------------------------------------

    private fun ViewGroup.settings() {
        title(getString(R.string.tab_settings))
        val enabled = isServiceEnabled()
        val battery = isIgnoringBatteryOptimizations()
        card {
            text(getString(if (enabled) R.string.status_on else R.string.status_off), 16f, bold = true)
            if (!enabled) text(getString(R.string.turned_off_hint), muted = true)
            button(getString(R.string.setup_again), primary = !enabled) { openSetup(0) }
        }
        card {
            text(getString(if (battery) R.string.battery_ok else R.string.step_battery_title), 16f, bold = true)
            if (!battery) {
                text(getString(R.string.step_battery_body), muted = true)
                button(getString(R.string.allow_battery)) { askBattery() }
            }
        }
        card {
            text(getString(R.string.clear_data), 16f, bold = true)
            text(getString(R.string.clear_data_body), muted = true)
            button(getString(R.string.clear_data), primary = false) {
                AlertDialog.Builder(context)
                    .setTitle(R.string.clear_data)
                    .setMessage(R.string.clear_data_body)
                    .setPositiveButton(R.string.clear_data) { _, _ ->
                        WebAccounts.clearAll(context)
                        Toast.makeText(context, R.string.cleared, Toast.LENGTH_SHORT).show()
                    }
                    .setNegativeButton(android.R.string.cancel, null)
                    .show()
            }
        }
        card {
            text(getString(R.string.privacy_title), 16f, bold = true)
            text(getString(R.string.privacy), muted = true)
        }
        space(12)
        val version = packageManager.getPackageInfo(packageName, 0).versionName
        text(getString(R.string.version, version), 13f, muted = true)
    }

    private fun openSetup(step: Int) {
        startActivity(Intent(this, SetupActivity::class.java).putExtra(SetupActivity.STEP, step))
    }

    companion object {
        private const val TAB = "tab"
        private val DURATIONS = listOf(0, 15, 30, 45, 60, 90, 120)
    }
}
