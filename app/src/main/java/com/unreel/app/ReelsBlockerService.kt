package com.unreel.app

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityService.ScreenshotResult
import android.accessibilityservice.AccessibilityService.TakeScreenshotCallback
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Display
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Watches social apps through the accessibility tree:
 *  - feeds such as Instagram Reels and YouTube Shorts: the tab button is covered with an opaque,
 *    touch-swallowing overlay, and the full-screen viewer is left as soon as it shows up;
 *  - apps that are locked as a whole (blocked, out of time or Sleep Mode) get [BlockActivity];
 *  - time spent in each app is counted for the daily allowance.
 */
class ReelsBlockerService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())
    private lateinit var windowManager: WindowManager

    private val overlays = mutableListOf<View>()
    private val overlayBounds = mutableListOf<Rect>()

    /** Colour of each app's bottom bar, read from the screen. */
    private val sampledColors = mutableMapOf<String, Int>()

    private var scanPending = false
    private var lastLeaveAt = 0L

    /** Social app in the foreground, and up to when its time has been counted. */
    private var currentApp: SocialApp? = null
    private var countedUntil = 0L

    /** The last screen without a viewer was a chat, so a video opened from here was sent to you. */
    private var inChat = false
    private var watchingSent = false

    private val scan = Runnable {
        scanPending = false
        scanActiveWindow()
    }

    /** Counts time and catches limits that are reached while nothing on screen changes. */
    private val tick = object : Runnable {
        override fun run() {
            countTime()
            scanActiveWindow()
            handler.postDelayed(this, TICK_MS)
        }
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            handler.removeCallbacks(tick)
            if (intent.action == Intent.ACTION_SCREEN_ON) {
                countedUntil = SystemClock.uptimeMillis()
                handler.post(tick)
            } else {
                countTime()
                currentApp = null
            }
        }
    }

    override fun onServiceConnected() {
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        registerReceiver(
            screenReceiver,
            IntentFilter(Intent.ACTION_SCREEN_ON).apply { addAction(Intent.ACTION_SCREEN_OFF) },
        )
        handler.post(tick)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (watchingSent && event.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED && event.fromIndex > 0) {
            // Swiped on from the video that was sent to the endless feed behind it.
            watchingSent = false
            inChat = false
        }
        // Content-change events arrive in bursts (video playback, scrolling); coalesce them.
        if (!scanPending) {
            scanPending = true
            handler.postDelayed(scan, SCAN_DELAY_MS)
        }
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        runCatching { unregisterReceiver(screenReceiver) }
        removeOverlays()
        super.onDestroy()
    }

    private fun scanActiveWindow() {
        val root = rootInActiveWindow
        val pkg = root?.packageName?.toString()
        if (root == null || pkg == null) {
            removeOverlays()
            return
        }
        val app = SocialApp.byPackage(pkg)
        if (app != currentApp) {
            countTime()
            currentApp = app
            inChat = false
            watchingSent = false
        }

        val lock = Locks.forPackage(this, pkg)
        if (lock != null) {
            removeOverlays()
            if (cooledDown()) startActivity(BlockActivity.intent(this, lock, pkg))
            return
        }
        if (app == null || Locks.inPostMode(this, app)) {
            removeOverlays()
            return
        }

        val openFeed = app.feeds.firstOrNull { Prefs.get(this, it.blockPref) && isOpen(app, it, root) }
        if (openFeed == null) {
            watchingSent = false
            inChat = app.chatIds.any { findVisible(root, it).isNotEmpty() }
        } else if (inChat && Prefs.get(this, Prefs.ALLOW_SENT)) {
            watchingSent = true
        } else {
            leave(app, openFeed, root)
        }

        coverTabs(app, app.feeds.filter { Prefs.get(this, it.hidePref) }.flatMap { findTabs(app, it, root) })
    }

    private fun countTime() {
        val now = SystemClock.uptimeMillis()
        val app = currentApp
        // Ticks are seconds apart; anything longer means the phone was asleep in between.
        if (app != null) Prefs.addUsage(this, app, (now - countedUntil).coerceIn(0, 3 * TICK_MS))
        countedUntil = now
    }

    // --- Feeds -------------------------------------------------------------------------------

    private fun isOpen(app: SocialApp, feed: Feed, root: AccessibilityNodeInfo): Boolean =
        feed.viewerIds.any { id -> findVisible(root, id).isNotEmpty() } ||
            findTabs(app, feed, root).any { it.isSelected }

    private fun leave(app: SocialApp, feed: Feed, root: AccessibilityNodeInfo) {
        if (!cooledDown()) return

        // On the feed's own tab "back" could close the app, so switch to the home tab instead.
        if (app.homeTabId != null && findTabs(app, feed, root).any { it.isSelected }) {
            val home = findVisible(root, app.homeTabId).firstOrNull()
            if (home != null && home.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return
        }
        performGlobalAction(GLOBAL_ACTION_BACK)
    }

    // --- Tab buttons -------------------------------------------------------------------------

    private fun findTabs(app: SocialApp, feed: Feed, root: AccessibilityNodeInfo): List<AccessibilityNodeInfo> {
        val byId = feed.tabIds.flatMap { findVisible(root, it) }
        if (byId.isNotEmpty() || feed.tabLabel == null) return byId

        // A node labelled exactly like the tab, sitting in the navigation bar. The label may be
        // on a child of the tab, so cover its clickable parent (but never a large area).
        val screenHeight = resources.displayMetrics.heightPixels
        val bounds = Rect()
        return root.findAccessibilityNodeInfosByText(feed.tabLabel)
            .filter { it.isVisibleToUser && (isLabel(it.text, feed) || isLabel(it.contentDescription, feed)) }
            .map { clickableAncestor(it) }
            .filter { node ->
                node.getBoundsInScreen(bounds)
                val inBottomBar = bounds.top >= screenHeight * 0.8
                // Facebook has its tabs at the top.
                val inTopBar = app == SocialApp.FACEBOOK && bounds.bottom <= screenHeight * 0.2
                (inBottomBar || inTopBar) && bounds.height() < screenHeight * 0.15
            }
            .distinctBy { node -> Rect().also { node.getBoundsInScreen(it) } }
    }

    /** Matches "Reels", and "Reels, tab 2 of 6" as Facebook describes it. */
    private fun isLabel(text: CharSequence?, feed: Feed): Boolean =
        text?.toString()?.substringBefore(',').equals(feed.tabLabel, ignoreCase = true)

    private fun clickableAncestor(node: AccessibilityNodeInfo): AccessibilityNodeInfo {
        var current = node
        repeat(3) {
            if (current.isClickable) return current
            current = current.parent ?: return node
        }
        return if (current.isClickable) current else node
    }

    private fun coverTabs(app: SocialApp, tabs: List<AccessibilityNodeInfo>) {
        val targets = tabs
            .map { node -> Rect().also { node.getBoundsInScreen(it) } }
            .filter { !it.isEmpty }

        while (overlays.size > targets.size) removeOverlayAt(overlays.lastIndex)

        var moved = false
        targets.forEachIndexed { i, bounds ->
            if (i < overlays.size) {
                if (overlayBounds[i] != bounds) {
                    windowManager.updateViewLayout(overlays[i], overlayParams(bounds))
                    overlayBounds[i] = bounds
                    moved = true
                }
            } else {
                moved = true
                val view = View(this).apply {
                    setBackgroundColor(
                        fixedColor(app) ?: sampledColors[app.id] ?: fallbackColor()
                    )
                    // Swallow every tap so the tab can't be opened.
                    setOnTouchListener { _, _ -> true }
                }
                windowManager.addView(view, overlayParams(bounds))
                overlays.add(view)
                overlayBounds.add(bounds)
            }
        }

        if (moved && fixedColor(app) == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            sampleNavBarColor(app, targets.first())
        }
    }

    private fun overlayParams(bounds: Rect) = WindowManager.LayoutParams(
        bounds.width(),
        bounds.height(),
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.OPAQUE,
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        x = bounds.left
        y = bounds.top
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            setFitInsetsTypes(0)
        }
    }

    /**
     * Takes a screenshot and reads the bottom bar's colour just beside the tab (outside our
     * overlay), so the cover matches the app exactly in light mode, dark mode or any new theme.
     */
    private fun sampleNavBarColor(app: SocialApp, tab: Rect) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        takeScreenshot(Display.DEFAULT_DISPLAY, mainExecutor, object : TakeScreenshotCallback {
            override fun onSuccess(screenshot: ScreenshotResult) {
                val buffer = screenshot.hardwareBuffer
                val bitmap = Bitmap.wrapHardwareBuffer(buffer, screenshot.colorSpace)
                    ?.copy(Bitmap.Config.ARGB_8888, false)
                buffer.close()
                if (bitmap == null) return

                val x = if (tab.left >= SAMPLE_OFFSET_PX) tab.left - SAMPLE_OFFSET_PX
                else tab.right + SAMPLE_OFFSET_PX
                val y = tab.centerY()
                if (x in 0 until bitmap.width && y in 0 until bitmap.height) {
                    val color = bitmap.getPixel(x, y) or 0xFF000000.toInt()
                    sampledColors[app.id] = color
                    overlays.forEach { it.setBackgroundColor(color) }
                }
                bitmap.recycle()
            }

            override fun onFailure(errorCode: Int) = Unit
        })
    }

    /** Used until a screenshot has been sampled (and always on Android 10 and older). */
    private fun fallbackColor(): Int = if (isDarkMode()) DARK_BAR_COLOR else Color.WHITE

    private fun fixedColor(app: SocialApp): Int? = if (isDarkMode()) app.darkBarColor else null

    private fun isDarkMode(): Boolean =
        resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK ==
            Configuration.UI_MODE_NIGHT_YES

    private fun removeOverlayAt(index: Int) {
        runCatching { windowManager.removeView(overlays[index]) }
        overlays.removeAt(index)
        overlayBounds.removeAt(index)
    }

    private fun removeOverlays() {
        while (overlays.isNotEmpty()) removeOverlayAt(overlays.lastIndex)
    }

    // --- helpers -----------------------------------------------------------------------------

    /** Rate-limits leaving, so one detection doesn't fire "back" several times in a row. */
    private fun cooledDown(): Boolean {
        val now = SystemClock.uptimeMillis()
        if (now - lastLeaveAt < LEAVE_COOLDOWN_MS) return false
        lastLeaveAt = now
        return true
    }

    private fun findVisible(root: AccessibilityNodeInfo, id: String) =
        root.findAccessibilityNodeInfosByViewId(id).filter { it.isVisibleToUser }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // Theme may have flipped between light and dark; recreate overlays and sample again.
        sampledColors.clear()
        removeOverlays()
    }

    companion object {
        private const val SCAN_DELAY_MS = 100L
        private const val TICK_MS = 5_000L
        private const val LEAVE_COOLDOWN_MS = 800L
        private const val SAMPLE_OFFSET_PX = 3
        private val DARK_BAR_COLOR = Color.rgb(0x0C, 0x10, 0x14)
    }
}
