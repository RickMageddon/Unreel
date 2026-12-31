package com.unreel.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout

/** Shown instead of an app that is locked as a whole. */
class BlockActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        render()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        render()
    }

    private fun render() {
        val lock = intent.getStringExtra(LOCK)?.let { Lock.valueOf(it) } ?: return finish()
        val target = intent.getStringExtra(TARGET) ?: return finish()
        val fromWeb = intent.getBooleanExtra(FROM_WEB, false)
        val app = if (fromWeb) SocialApp.byId(target) else SocialApp.byPackage(target)
        val name = app?.label ?: runCatching {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(target, 0)).toString()
        }.getOrDefault(target)

        val (scroll, column) = page()
        with(column) {
            gravity = Gravity.CENTER
            if (app != null) addView(iconView(app), dp(72), dp(72))
            space(16)
            title(
                when (lock) {
                    Lock.SLEEP -> getString(R.string.locked_sleep, name)
                    Lock.LIMIT -> getString(R.string.locked_limit, name)
                    Lock.APP -> getString(R.string.locked_app, name)
                }
            ).gravity = Gravity.CENTER
            space(8)
            text(
                getString(
                    when (lock) {
                        Lock.SLEEP -> R.string.locked_sleep_body
                        Lock.LIMIT -> R.string.locked_limit_body
                        Lock.APP -> R.string.locked_app_body
                    }
                ),
                muted = true,
            ).gravity = Gravity.CENTER
            space(16)
            if (app != null) unlockButtons(app, lock, target, fromWeb)
            button(getString(R.string.go_home), primary = app?.webUrl == null || lock != Lock.APP) { goHome() }
        }
        show(scroll)
    }

    private fun ViewGroup.unlockButtons(app: SocialApp, lock: Lock, target: String, fromWeb: Boolean) {
        if (lock == Lock.APP && app.webUrl != null) {
            button(getString(R.string.open_in_unreel, app.label)) {
                startActivity(BrowserActivity.intent(context, app).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                finish()
            }
        }
        if (lock != Lock.SLEEP) {
            button(getString(R.string.post_mode_start), primary = false) {
                pickMinutes(R.string.post_mode, POST_MODE_MINUTES, null) { minutes ->
                    Prefs.startPostMode(context, app, minutes)
                    val back = if (fromWeb) BrowserActivity.intent(context, app)
                    else packageManager.getLaunchIntentForPackage(target)
                    back?.let { startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    finish()
                }
            }
        }
    }

    /** Going back would open the locked app again. */
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() = goHome()

    private fun goHome() {
        startActivity(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        finish()
    }

    companion object {
        private const val LOCK = "lock"
        private const val TARGET = "target"
        private const val FROM_WEB = "from_web"

        fun intent(context: Context, lock: Lock, packageName: String): Intent = Intent(context, BlockActivity::class.java)
            .putExtra(LOCK, lock.name)
            .putExtra(TARGET, packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)

        fun webIntent(context: Context, lock: Lock, app: SocialApp): Intent =
            intent(context, lock, app.id).putExtra(FROM_WEB, true)
    }
}
