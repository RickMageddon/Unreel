package com.unreel.app

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView

/** Building blocks shared by Unreel's screens. */

fun Context.dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

fun Context.isDarkMode(): Boolean =
    resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES

/** "1 h 5 min", "1 h" or "12 min". */
fun Context.duration(millis: Long): String {
    val minutes = (millis / 60_000).toInt()
    return when {
        minutes < 60 -> getString(R.string.minutes, minutes)
        minutes % 60 == 0 -> getString(R.string.hours, minutes / 60)
        else -> getString(R.string.hours_minutes, minutes / 60, minutes % 60)
    }
}

/** The installed app's own icon, or null when it isn't installed. */
fun Context.iconOf(app: SocialApp): Drawable? = app.packages.firstNotNullOfOrNull {
    runCatching { packageManager.getApplicationIcon(it) }.getOrNull()
}

/** A scrolling page; returns the column to add content to. */
fun Activity.page(): Pair<ScrollView, LinearLayout> {
    val column = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(20), dp(20), dp(20), dp(28))
    }
    val scroll = ScrollView(this).apply {
        isFillViewport = true
        addView(column, MATCH_PARENT, WRAP_CONTENT)
    }
    return scroll to column
}

/** Shows [view] below the status bar and above the navigation bar. */
fun Activity.show(view: View) {
    view.fitsSystemWindows = true
    view.setBackgroundColor(getColor(R.color.background))
    setContentView(view)
}

fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
    setColor(color)
    cornerRadius = radius.toFloat()
}

fun ViewGroup.space(height: Int) {
    addView(View(context), LinearLayout.LayoutParams(MATCH_PARENT, context.dp(height)))
}

fun ViewGroup.text(value: CharSequence, size: Float = 15f, muted: Boolean = false, bold: Boolean = false): TextView {
    val view = TextView(context).apply {
        text = value
        textSize = size
        setTextColor(context.getColor(if (muted) R.color.text_muted else R.color.text))
        setLineSpacing(context.dp(2).toFloat(), 1f)
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }
    addView(view, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
    return view
}

fun ViewGroup.title(value: CharSequence) = text(value, size = 26f, bold = true)

fun ViewGroup.card(build: LinearLayout.() -> Unit): LinearLayout {
    val card = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        background = rounded(context.getColor(R.color.card), context.dp(18))
        setPadding(context.dp(16), context.dp(14), context.dp(16), context.dp(14))
        build()
    }
    addView(card, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = context.dp(12) })
    return card
}

fun ViewGroup.button(value: CharSequence, primary: Boolean = true, onClick: () -> Unit): TextView {
    val view = TextView(context).apply {
        text = value
        textSize = 15f
        gravity = Gravity.CENTER
        typeface = Typeface.DEFAULT_BOLD
        minHeight = context.dp(48)
        setPadding(context.dp(16), context.dp(10), context.dp(16), context.dp(10))
        setTextColor(context.getColor(if (primary) R.color.on_accent else R.color.text))
        val shape = rounded(context.getColor(if (primary) R.color.accent else R.color.button), context.dp(14))
        background = RippleDrawable(ColorStateList.valueOf(0x33888888), shape, null)
        isClickable = true
        isFocusable = true
        setOnClickListener { onClick() }
    }
    addView(view, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = context.dp(10) })
    return view
}

fun ViewGroup.switch(value: CharSequence, checked: Boolean, onChange: (Boolean) -> Unit) {
    val view = Switch(context).apply {
        text = value
        textSize = 15f
        minHeight = context.dp(52)
        setTextColor(context.getColor(R.color.text))
        isChecked = checked
        setOnCheckedChangeListener { _, now -> onChange(now) }
    }
    addView(view, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
}

fun ViewGroup.prefSwitch(option: Option) =
    switch(context.getString(option.title), Prefs.get(context, option.pref)) { Prefs.set(context, option.pref, it) }

/** A line with a name on the left and its current value on the right; tap to change it. */
fun ViewGroup.valueRow(name: CharSequence, value: CharSequence, onClick: () -> Unit) {
    val row = LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = context.dp(52)
        isClickable = true
        isFocusable = true
        background = RippleDrawable(ColorStateList.valueOf(0x33888888), null, rounded(-1, context.dp(10)))
        setOnClickListener { onClick() }
    }
    row.text(name).layoutParams = LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f)
    row.text(value, bold = true).apply {
        setTextColor(context.getColor(R.color.accent))
        layoutParams = LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT)
    }
    addView(row, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
}

/** The app's icon, or its first letter when it isn't installed. */
fun Context.iconView(app: SocialApp): View {
    val icon = iconOf(app)
    if (icon != null) return ImageView(this).apply { setImageDrawable(icon) }
    return TextView(this).apply {
        text = app.label.take(1)
        textSize = 22f
        gravity = Gravity.CENTER
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(getColor(R.color.text))
        background = rounded(getColor(R.color.button), dp(28))
    }
}

/** Lets the user pick one of [minutes]; 0 is shown as [zero]. */
fun Activity.pickMinutes(titleRes: Int, minutes: List<Int>, zero: Int?, onPick: (Int) -> Unit) {
    val names = minutes.map { if (it == 0 && zero != null) getString(zero) else duration(it * 60_000L) }
    AlertDialog.Builder(this)
        .setTitle(titleRes)
        .setItems(names.toTypedArray()) { _, i -> onPick(minutes[i]) }
        .show()
}

val POST_MODE_MINUTES = listOf(5, 10, 15, 30, 60)
