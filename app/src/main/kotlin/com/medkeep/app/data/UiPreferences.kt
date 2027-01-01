package com.medkeep.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object UiPreferences {
    private const val PREFS = "medkeep_ui_prefs"
    private const val KEY_COMPACT_THEME = "compact_theme"

    private val _compactTheme = MutableStateFlow(false)
    val compactTheme: StateFlow<Boolean> = _compactTheme.asStateFlow()

    fun init(context: Context) {
        _compactTheme.value = prefs(context).getBoolean(KEY_COMPACT_THEME, false)
    }

    fun isCompactTheme(context: Context): Boolean =
        prefs(context).getBoolean(KEY_COMPACT_THEME, false)

    fun setCompactTheme(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_COMPACT_THEME, enabled).apply()
        _compactTheme.value = enabled
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
