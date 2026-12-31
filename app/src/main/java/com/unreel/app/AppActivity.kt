package com.unreel.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.text.format.DateFormat
import android.view.Gravity
import android.widget.LinearLayout
import java.util.Date

/** Everything Unreel can do for one social app. */
class AppActivity : Activity() {

    private lateinit var app: SocialApp

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        app = SocialApp.byId(intent.getStringExtra(APP)) ?: return finish()
    }

    override fun onResume() {
        super.onResume()
        if (!isFinishing) render()
    }

    private fun render() {
        val (scroll, column) = page()
        with(column) {
            addView(LinearLayout(context).apply {
                gravity = Gravity.CENTER_VERTICAL
                addView(iconView(app), dp(56), dp(56))
                addView(LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(14), 0, 0, 0)
                    title(app.label)
                    text(getString(R.string.time_today, duration(Prefs.usedToday(context, app))), muted = true)
                })
            })
            if (app.beta) card { text(getString(R.string.beta_body), muted = true) }

            if (app.webUrl != null) {
                space(6)
                button(getString(R.string.open_in_unreel, app.label)) {
                    startActivity(BrowserActivity.intent(context, app))
                }
            }

            postMode()

            card {
                text(getString(R.string.in_real_app, app.label), 17f, bold = true)
                app.options.forEach { prefSwitch(it) }
                prefSwitch(Option(app.wholePref, R.string.block_whole))
                if (app.webUrl != null) text(getString(R.string.block_whole_body), 13f, muted = true)
            }
            if (app.webOptions.isNotEmpty()) card {
                text(getString(R.string.in_unreel, app.label), 17f, bold = true)
                app.webOptions.forEach { prefSwitch(it) }
            }
            card {
                val limit = Prefs.allowance(context, app)
                valueRow(
                    getString(R.string.allowance),
                    if (limit == 0) getString(R.string.no_limit) else duration(limit * 60_000L),
                ) {
                    pickMinutes(R.string.allowance, ALLOWANCES, R.string.no_limit) {
                        Prefs.setAllowance(context, app, it)
                        render()
                    }
                }
                text(getString(R.string.allowance_body), 13f, muted = true)
            }
        }
        show(scroll)
    }

    private fun LinearLayout.postMode() = card {
        text(getString(R.string.post_mode), 17f, bold = true)
        if (Locks.inPostMode(context, app)) {
            val until = DateFormat.getTimeFormat(context).format(Date(Prefs.postModeUntil(context, app)))
            text(getString(R.string.post_mode_until, app.label, until), muted = true)
            button(getString(R.string.post_mode_stop)) {
                Prefs.startPostMode(context, app, 0)
                render()
            }
        } else {
            text(getString(R.string.post_mode_body, app.label), muted = true)
            button(getString(R.string.post_mode_start), primary = false) {
                pickMinutes(R.string.post_mode, POST_MODE_MINUTES, null) {
                    Prefs.startPostMode(context, app, it)
                    render()
                }
            }
        }
    }

    companion object {
        private const val APP = "app"
        private val ALLOWANCES = listOf(0, 5, 10, 15, 30, 45, 60, 90, 120)

        fun intent(context: Context, app: SocialApp): Intent =
            Intent(context, AppActivity::class.java).putExtra(APP, app.id)
    }
}
