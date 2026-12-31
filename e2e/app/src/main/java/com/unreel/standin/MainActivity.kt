package com.unreel.standin

import android.app.Activity
import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView

/**
 * Stand-in for Instagram with a feed, a chat and a Reels viewer. Buttons fill fixed fifths of
 * the screen so the test can tap them, and every screen change is logged.
 */
class MainActivity : Activity() {
    private var screen = "feed"
    private var cameFrom = "feed"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        go("feed")
    }

    private fun go(to: String) {
        if (to == "viewer") cameFrom = screen
        screen = to
        Log.i("StandIn", "screen=$to")
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFF0D1014.toInt())
            when (to) {
                "viewer" -> row(ListView(context).apply {
                    id = R.id.clips_viewer_view_pager
                    adapter = ArrayAdapter(context, android.R.layout.simple_list_item_1, (1..60).map { "reel $it" })
                }, 4f)
                "chat" -> {
                    row(EditText(context).apply { id = R.id.row_thread_composer_edittext; isFocusable = false }, 2f)
                    row(button("sent reel", "viewer"), 2f)
                }
                else -> {
                    row(button("open chat", "chat"), 2f)
                    row(button("reel in feed", "viewer"), 2f)
                }
            }
            row(LinearLayout(context).apply {
                addView(button("Home", "feed", R.id.feed_tab), LinearLayout.LayoutParams(0, 160, 1f))
                addView(button("Reels", "viewer", R.id.clips_tab), LinearLayout.LayoutParams(0, 160, 1f))
                addView(button("Search", "feed", R.id.search_tab), LinearLayout.LayoutParams(0, 160, 1f))
                gravity = android.view.Gravity.BOTTOM
                setPadding(0, 0, 0, 140)
            }, 1f)
        })
    }

    private fun LinearLayout.row(view: View, weight: Float) =
        addView(view, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, weight))

    private fun button(label: String, to: String, viewId: Int = View.NO_ID) = Button(this).apply {
        id = viewId
        text = label
        setOnClickListener { go(to) }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (screen == "feed") finish() else go(if (screen == "viewer") cameFrom else "feed")
    }
}
