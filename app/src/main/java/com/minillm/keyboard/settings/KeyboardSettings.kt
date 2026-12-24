package com.minillm.keyboard.settings

import android.content.Context
import android.content.SharedPreferences

/**
 * Single source of truth for user preferences (stored in private SharedPreferences).
 * The IME service observes changes and updates its views live.
 */
class KeyboardSettings(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var themeMode: Int
        get() = prefs.getInt(KEY_THEME, THEME_SYSTEM).coerceIn(THEME_SYSTEM, THEME_DARK)
        set(value) = prefs.edit().putInt(KEY_THEME, value.coerceIn(THEME_SYSTEM, THEME_DARK)).apply()

    /** Total keyboard height in dp (suggestion bar + toolbar + keys). */
    var keyboardHeightDp: Int
        get() = prefs.getInt(KEY_HEIGHT, DEFAULT_HEIGHT_DP).coerceIn(MIN_HEIGHT_DP, MAX_HEIGHT_DP)
        set(value) = prefs.edit().putInt(KEY_HEIGHT, value.coerceIn(MIN_HEIGHT_DP, MAX_HEIGHT_DP)).apply()

    var hapticEnabled: Boolean
        get() = prefs.getBoolean(KEY_HAPTIC, true)
        set(value) = prefs.edit().putBoolean(KEY_HAPTIC, value).apply()

    var suggestionsEnabled: Boolean
        get() = prefs.getBoolean(KEY_SUGGESTIONS, true)
        set(value) = prefs.edit().putBoolean(KEY_SUGGESTIONS, value).apply()

    var autocorrectEnabled: Boolean
        get() = prefs.getBoolean(KEY_AUTOCORRECT, true)
        set(value) = prefs.edit().putBoolean(KEY_AUTOCORRECT, value).apply()

    var longPressEnabled: Boolean
        get() = prefs.getBoolean(KEY_LONG_PRESS, true)
        set(value) = prefs.edit().putBoolean(KEY_LONG_PRESS, value).apply()

    var clipboardHistoryEnabled: Boolean
        get() = prefs.getBoolean(KEY_CLIPBOARD_HISTORY, true)
        set(value) = prefs.edit().putBoolean(KEY_CLIPBOARD_HISTORY, value).apply()

    /** "th" or "en": the letter layout used when the keyboard starts. */
    var lastLanguage: String
        get() = if (prefs.getString(KEY_LANGUAGE, LANG_TH) == LANG_EN) LANG_EN else LANG_TH
        set(value) = prefs.edit().putString(KEY_LANGUAGE, if (value == LANG_EN) LANG_EN else LANG_TH).apply()

    fun registerListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs.registerOnSharedPreferenceChangeListener(listener)
    }

    fun unregisterListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs.unregisterOnSharedPreferenceChangeListener(listener)
    }

    /** Ask any running keyboard process to reload vocabulary files from disk. */
    fun bumpVocabularyRevision() {
        val next = prefs.getInt(KEY_VOCAB_REVISION, 0) + 1
        prefs.edit().putInt(KEY_VOCAB_REVISION, next).apply()
    }

    companion object {
        const val PREFS_NAME = "minikeyboard_settings"

        const val THEME_SYSTEM = 0
        const val THEME_LIGHT = 1
        const val THEME_DARK = 2

        const val MIN_HEIGHT_DP = 220
        const val MAX_HEIGHT_DP = 420
        const val DEFAULT_HEIGHT_DP = 290

        const val LANG_TH = "th"
        const val LANG_EN = "en"

        const val KEY_THEME = "theme_mode"
        const val KEY_HEIGHT = "keyboard_height_dp"
        const val KEY_HAPTIC = "haptic_enabled"
        const val KEY_SUGGESTIONS = "suggestions_enabled"
        const val KEY_AUTOCORRECT = "autocorrect_enabled"
        const val KEY_LONG_PRESS = "long_press_enabled"
        const val KEY_CLIPBOARD_HISTORY = "clipboard_history_enabled"
        const val KEY_LANGUAGE = "last_language"
        const val KEY_VOCAB_REVISION = "vocab_revision"
    }
}
