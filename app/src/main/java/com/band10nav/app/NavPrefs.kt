package com.band10nav.app

import android.content.Context

object NavPrefs {
    private const val PREF_NAME = "band10_nav_prefs"
    private const val KEY_ENABLED = "nav_enabled"
    private const val KEY_SMART_THROTTLE = "smart_throttle"
    private const val KEY_LAST_TITLE = "last_title"
    private const val KEY_LAST_BODY = "last_body"
    private const val KEY_LAST_TIME = "last_time"
    private const val KEY_LAST_DEBUG = "last_debug"

    const val ACTION_NAV_UPDATED = "com.band10nav.app.NAV_UPDATED"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    fun isEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_ENABLED, true)

    fun setEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_ENABLED, enabled).apply()
    }

    fun isSmartThrottle(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SMART_THROTTLE, true)

    fun setSmartThrottle(context: Context, smart: Boolean) {
        prefs(context).edit().putBoolean(KEY_SMART_THROTTLE, smart).apply()
    }

    fun saveLastNavigation(context: Context, title: String, body: String, timeText: String) {
        prefs(context).edit()
            .putString(KEY_LAST_TITLE, title)
            .putString(KEY_LAST_BODY, body)
            .putString(KEY_LAST_TIME, timeText)
            .apply()
    }

    fun saveLastDebug(context: Context, debugText: String) {
        prefs(context).edit()
            .putString(KEY_LAST_DEBUG, debugText)
            .apply()
    }

    fun getLastTitle(context: Context): String =
        prefs(context).getString(KEY_LAST_TITLE, "") ?: ""

    fun getLastBody(context: Context): String =
        prefs(context).getString(KEY_LAST_BODY, "") ?: ""

    fun getLastTime(context: Context): String =
        prefs(context).getString(KEY_LAST_TIME, "") ?: ""

    fun getLastDebug(context: Context): String =
        prefs(context).getString(KEY_LAST_DEBUG, "") ?: ""
}
