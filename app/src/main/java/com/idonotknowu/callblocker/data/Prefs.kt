package com.idonotknowu.callblocker.data

import android.content.Context

object Prefs {
    private const val FILE = "callblocker"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_REPEAT_BYPASS = "repeat_bypass_enabled"

    fun isEnabled(context: Context): Boolean =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean(KEY_ENABLED, false)

    fun setEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_ENABLED, enabled).apply()
    }

    fun isRepeatBypassEnabled(context: Context): Boolean =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean(KEY_REPEAT_BYPASS, true)

    fun setRepeatBypassEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_REPEAT_BYPASS, enabled).apply()
    }
}
