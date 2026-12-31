package com.unreel.app

import android.app.Activity
import android.content.Intent
import android.os.Build
import android.os.Bundle

/** First start: agree to the access Unreel needs, choose what to block, then grant it step by step. */
class SetupActivity : Activity() {

    private var step = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        step = savedInstanceState?.getInt(STEP) ?: intent.getIntExtra(STEP, 0)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(STEP, step)
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (step > 0) go(step - 1) else @Suppress("DEPRECATION") super.onBackPressed()
    }

    private fun go(to: Int) {
        step = to
        render()
    }

    private fun render() {
        val (scroll, column) = page()
        with(column) {
            text(getString(R.string.setup_progress, step + 1, STEPS), muted = true)
            when (step) {
                0 -> {
                    title(getString(R.string.setup_access_title))
                    space(8)
                    text(getString(R.string.setup_access_body))
                    card { text(getString(R.string.setup_access_privacy), muted = true) }
                    space(8)
                    button(getString(R.string.agree)) {
                        Prefs.set(this@SetupActivity, Prefs.ACCESS_AGREED, true)
                        go(1)
                    }
                }
                1 -> {
                    title(getString(R.string.setup_choose_title))
                    space(8)
                    text(getString(R.string.setup_choose_body), muted = true)
                    for (app in SocialApp.entries) card {
                        text(if (app.beta) getString(R.string.beta_name, app.label) else app.label, 17f, bold = true)
                        app.options.forEach { prefSwitch(it) }
                        prefSwitch(Option(app.wholePref, R.string.block_whole))
                    }
                    space(8)
                    button(getString(R.string.next)) { go(2) }
                }
                2 -> {
                    title(getString(R.string.setup_enable_title))
                    val enabled = isServiceEnabled()
                    if (enabled) card { text(getString(R.string.status_on), 17f, bold = true) } else enableSteps()
                    space(8)
                    button(getString(if (enabled) R.string.next else R.string.later), primary = enabled) { go(3) }
                }
                else -> {
                    title(getString(R.string.step_battery_title))
                    space(8)
                    text(getString(R.string.step_battery_body))
                    val done = isIgnoringBatteryOptimizations()
                    if (done) card { text(getString(R.string.battery_ok), bold = true) }
                    else button(getString(R.string.allow_battery)) { askBattery() }
                    text(getString(R.string.battery_brands), muted = true)
                    space(8)
                    button(getString(R.string.finish), primary = done) {
                        Prefs.set(this@SetupActivity, Prefs.SETUP_DONE, true)
                        startActivity(
                            Intent(this@SetupActivity, MainActivity::class.java)
                                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                        )
                        finish()
                    }
                }
            }
        }
        show(scroll)
    }

    private fun android.view.ViewGroup.enableSteps() {
        var number = 0
        fun step(title: Int, body: Int, button: Int, action: () -> Unit) = card {
            text("${++number}. ${getString(title)}", 17f, bold = true)
            text(getString(body), muted = true)
            button(getString(button)) { action() }
        }
        // Restricted settings only exist on Android 13+.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            step(R.string.step_try_title, R.string.step_try_body, R.string.open_accessibility) { openAccessibilitySettings() }
            step(R.string.step_allow_title, R.string.step_allow_body, R.string.open_app_info) { openAppInfo() }
        }
        step(R.string.step_enable_title, R.string.step_enable_body, R.string.open_accessibility) { openAccessibilitySettings() }
    }

    companion object {
        const val STEP = "step"
        const val STEP_ENABLE = 2
        private const val STEPS = 4
    }
}
