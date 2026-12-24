package com.minillm.keyboard.ui

import android.content.res.Configuration

/** Immutable colour palette for one keyboard theme. */
class KeyboardColors(
    @JvmField val background: Int,
    @JvmField val keyBackground: Int,
    @JvmField val keyPressed: Int,
    @JvmField val keySpecial: Int,
    @JvmField val keySpecialPressed: Int,
    @JvmField val keyAccent: Int,
    @JvmField val keyAccentPressed: Int,
    @JvmField val textPrimary: Int,
    @JvmField val textSecondary: Int,
    @JvmField val textAccent: Int,
    @JvmField val suggestionText: Int,
    @JvmField val barBackground: Int,
    @JvmField val divider: Int,
    @JvmField val popupBackground: Int,
    @JvmField val popupSelected: Int,
    @JvmField val toolbarIcon: Int,
    @JvmField val toolbarActive: Int,
    @JvmField val keyShadow: Int,
    @JvmField val panelBackground: Int,
    @JvmField val cardBackground: Int,
    @JvmField val cardPressed: Int
)

/**
 * One UI-inspired palettes. Light: soft grey canvas, white keys, blue accent.
 * Dark: near-black canvas, elevated charcoal keys, brighter blue accent.
 */
object KeyboardTheme {

    val LIGHT = KeyboardColors(
        background = 0xFFF1F3F6.toInt(),
        keyBackground = 0xFFFFFFFF.toInt(),
        keyPressed = 0xFFD9E3F4.toInt(),
        keySpecial = 0xFFE2E6EE.toInt(),
        keySpecialPressed = 0xFFC9D2E2.toInt(),
        keyAccent = 0xFF2C7BF6.toInt(),
        keyAccentPressed = 0xFF1B63D6.toInt(),
        textPrimary = 0xFF14171C.toInt(),
        textSecondary = 0xFF6A7280.toInt(),
        textAccent = 0xFFFFFFFF.toInt(),
        suggestionText = 0xFF1E2530.toInt(),
        barBackground = 0xFFF1F3F6.toInt(),
        divider = 0x1F000000,
        popupBackground = 0xFFFFFFFF.toInt(),
        popupSelected = 0xFF2C7BF6.toInt(),
        toolbarIcon = 0xFF4A5260.toInt(),
        toolbarActive = 0xFF2C7BF6.toInt(),
        keyShadow = 0x16000000,
        panelBackground = 0xFFF1F3F6.toInt(),
        cardBackground = 0xFFFFFFFF.toInt(),
        cardPressed = 0xFFE4EAF4.toInt()
    )

    val DARK = KeyboardColors(
        background = 0xFF0D0E11.toInt(),
        keyBackground = 0xFF2A2C33.toInt(),
        keyPressed = 0xFF474C59.toInt(),
        keySpecial = 0xFF1B1C21.toInt(),
        keySpecialPressed = 0xFF353842.toInt(),
        keyAccent = 0xFF4C8DFF.toInt(),
        keyAccentPressed = 0xFF3572E0.toInt(),
        textPrimary = 0xFFF2F4F8.toInt(),
        textSecondary = 0xFF9AA3B2.toInt(),
        textAccent = 0xFFFFFFFF.toInt(),
        suggestionText = 0xFFE8EBF2.toInt(),
        barBackground = 0xFF0D0E11.toInt(),
        divider = 0x24FFFFFF,
        popupBackground = 0xFF2A2C33.toInt(),
        popupSelected = 0xFF4C8DFF.toInt(),
        toolbarIcon = 0xFFB8C0CE.toInt(),
        toolbarActive = 0xFF6FA8FF.toInt(),
        keyShadow = 0x40000000,
        panelBackground = 0xFF0D0E11.toInt(),
        cardBackground = 0xFF23252B.toInt(),
        cardPressed = 0xFF353944.toInt()
    )

    /** Resolve the effective theme: 0 = follow system, 1 = light, 2 = dark. */
    @JvmStatic
    fun isDark(themeMode: Int, config: Configuration): Boolean = when (themeMode) {
        1 -> false
        2 -> true
        else -> (config.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    }

    @JvmStatic
    fun colors(dark: Boolean): KeyboardColors = if (dark) DARK else LIGHT
}
