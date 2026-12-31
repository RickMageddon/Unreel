package com.unreel.app

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebStorage
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature

/** Keeps each account's login in its own WebView profile, stored only on this phone. */
object WebAccounts {
    const val MAX = 10

    /** Older WebViews have a single profile, so a single account. */
    val supported: Boolean get() = WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)

    /** Must be called before [webView] loads anything. The first account uses the default profile. */
    @SuppressLint("RequiresFeature")
    fun apply(webView: android.webkit.WebView, app: SocialApp) {
        val number = Prefs.account(webView.context, app)
        if (supported && number > 1) WebViewCompat.setProfile(webView, profileName(app, number))
    }

    /** Signs out everywhere. */
    @SuppressLint("RequiresFeature")
    fun clearAll(context: Context) {
        CookieManager.getInstance().removeAllCookies(null)
        CookieManager.getInstance().flush()
        WebStorage.getInstance().deleteAllData()
        if (supported) {
            val store = ProfileStore.getInstance()
            store.allProfileNames.mapNotNull { store.getProfile(it) }.forEach { profile ->
                profile.cookieManager.removeAllCookies(null)
                profile.cookieManager.flush()
                profile.webStorage.deleteAllData()
            }
        }
        Prefs.resetAccounts(context)
    }

    private fun profileName(app: SocialApp, number: Int): String {
        val name = "${app.id}-$number"
        ProfileStore.getInstance().getOrCreateProfile(name)
        return name
    }
}
