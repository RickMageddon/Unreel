package com.unreel.app

/** Decides which links stay inside Unreel's own version of an app. */
object WebHosts {
    // The sites themselves, and the pages they use to sign you in.
    private val DOMAINS = listOf("instagram.com", "youtube.com", "youtu.be", "facebook.com", "meta.com")
    private val HOSTS = setOf("accounts.google.com", "myaccount.google.com", "consent.google.com")

    fun staysInside(scheme: String?, host: String?): Boolean {
        if (scheme != "https" || host == null) return false
        val name = host.lowercase()
        return name in HOSTS || DOMAINS.any { name == it || name.endsWith(".$it") }
    }
}
