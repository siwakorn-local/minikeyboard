package com.minillm.keyboard.settings

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import com.minillm.keyboard.R
import com.minillm.keyboard.ui.KeyboardColors
import com.minillm.keyboard.ui.KeyboardTheme
import com.minillm.keyboard.vocabulary.VocabularyLanguage
import com.minillm.keyboard.vocabulary.VocabularyRepository
import kotlin.math.roundToInt

/**
 * Single screen for onboarding and all settings. Built with platform views and
 * theme-aware colours so the IME module stays free of AndroidX dependencies.
 */
class SettingsActivity : Activity() {

    private lateinit var settings: KeyboardSettings
    private lateinit var vocabulary: VocabularyRepository
    private lateinit var colors: KeyboardColors
    private var dark = false

    private lateinit var statusView: TextView
    private lateinit var heightLabel: TextView
    private lateinit var vocabStatus: TextView
    private lateinit var vocabLocation: TextView
    private lateinit var languageButtons: Array<Button>
    private lateinit var themeButtons: Array<Button>

    private var thaiCount = -1
    private var englishCount = -1

    override fun onCreate(savedInstanceState: Bundle?) {
        settings = KeyboardSettings(this)
        dark = KeyboardTheme.isDark(settings.themeMode, resources.configuration)
        setTheme(if (dark) R.style.Theme_MiniKeyboard_Dark else R.style.Theme_MiniKeyboard_Light)
        super.onCreate(savedInstanceState)
        colors = KeyboardTheme.colors(dark)
        vocabulary = VocabularyRepository(this)
        configureSystemBars()
        setContentView(buildContent())
        refreshVocabStatus()
        vocabulary.ensureLoaded(VocabularyLanguage.THAI) {
            thaiCount = vocabulary.get(VocabularyLanguage.THAI)?.size ?: 0
            refreshVocabStatus()
        }
        vocabulary.ensureLoaded(VocabularyLanguage.ENGLISH) {
            englishCount = vocabulary.get(VocabularyLanguage.ENGLISH)?.size ?: 0
            refreshVocabStatus()
        }
    }

    override fun onResume() {
        super.onResume()
        updateKeyboardStatus()
        refreshVocabStatus()
    }

    override fun onDestroy() {
        vocabulary.shutdown()
        super.onDestroy()
    }

    // ------------------------------------------------------------------ window / styling

    private fun configureSystemBars() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            window.setDecorFitsSystemWindows(false)
            window.statusBarColor = Color.TRANSPARENT
            window.navigationBarColor = Color.TRANSPARENT
        } else {
            window.statusBarColor = colors.background
            window.navigationBarColor = colors.background
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            window.insetsController?.setSystemBarsAppearance(if (dark) 0 else mask, mask)
        } else {
            var flags = window.decorView.systemUiVisibility
            val light = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
            flags = if (dark) flags and light.inv() else flags or light
            window.decorView.systemUiVisibility = flags
        }
    }

    private fun dp(value: Float): Int = (value * resources.displayMetrics.density + 0.5f).toInt()

    private fun rounded(color: Int, radiusDp: Float): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(radiusDp).toFloat()
            setColor(color)
        }

    private fun textView(text: String, sizeSp: Float, color: Int = colors.textPrimary, bold: Boolean = false): TextView =
        TextView(this).apply {
            this.text = text
            textSize = sizeSp
            setTextColor(color)
            if (bold) typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setLineSpacing(0f, 1.12f)
        }

    private fun makeButton(label: String, primary: Boolean): Button =
        Button(this).apply {
            text = label
            isAllCaps = false
            textSize = 14f
            includeFontPadding = false
            minHeight = dp(44f)
            minimumHeight = dp(44f)
            setPadding(dp(12f), dp(8f), dp(12f), dp(8f))
            stateListAnimator = null
            elevation = 0f
            background = rounded(if (primary) colors.keyAccent else colors.keySpecial, 13f)
            setTextColor(if (primary) colors.textAccent else colors.textPrimary)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }

    private fun setChoiceStyle(button: Button, selected: Boolean) {
        button.background = rounded(if (selected) colors.keyAccent else colors.keySpecial, 13f)
        button.setTextColor(if (selected) colors.textAccent else colors.textPrimary)
    }

    private fun horizontalButtonRow(buttons: List<Button>) {
        // Caller adds buttons into a LinearLayout; this helper only exists for readability.
    }

    private fun newButtonRow(): LinearLayout =
        LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }

    private fun addWeighted(row: LinearLayout, button: Button, weight: Float = 1f, endMarginDp: Float = 0f) {
        val lp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, weight)
        lp.marginEnd = dp(endMarginDp)
        row.addView(button, lp)
    }

    private fun newCard(title: String): LinearLayout {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(colors.cardBackground, 20f)
            setPadding(dp(16f), dp(14f), dp(16f), dp(16f))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(14f)
            }
        }
        card.addView(textView(title, 17f, colors.textPrimary, true))
        return card
    }

    private fun addTopGap(parent: LinearLayout, dpValue: Float) {
        parent.addView(View(this), LinearLayout.LayoutParams(1, dp(dpValue)))
    }

    private fun addSwitchRow(
        parent: LinearLayout,
        title: String,
        subtitle: String,
        initial: Boolean,
        onChange: (Boolean) -> Unit
    ) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(9f), 0, dp(9f))
        }
        val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        texts.addView(textView(title, 15f, colors.textPrimary))
        if (subtitle.isNotEmpty()) texts.addView(textView(subtitle, 12f, colors.textSecondary))
        row.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val toggle = Switch(this).apply {
            isChecked = initial
            setOnCheckedChangeListener { _, checked -> onChange(checked) }
        }
        row.addView(toggle)
        parent.addView(row)
    }

    // ------------------------------------------------------------------ content

    private fun buildContent(): View {
        val scroll = ScrollView(this).apply {
            setBackgroundColor(colors.background)
            isFillViewport = true
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18f), dp(14f), dp(18f), dp(28f))
        }

        // Header
        content.addView(textView("MiniKeyboard", 28f, colors.textPrimary, true))
        content.addView(textView("A compact Thai + English keyboard  ·  v1.0.0", 13f, colors.textSecondary))
        addTopGap(content, 6f)

        // Keyboard status card
        val statusCard = newCard("Keyboard status")
        statusView = textView("", 14f, colors.textPrimary).apply {
            setPadding(0, dp(8f), 0, dp(10f))
        }
        statusCard.addView(statusView)
        val statusButtons = newButtonRow()
        val enableButton = makeButton("Enable keyboard", true).apply {
            setOnClickListener {
                try {
                    startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
                } catch (_: Throwable) {
                    toast("Open Android Settings → System → Languages & input → On-screen keyboard")
                }
            }
        }
        val chooseButton = makeButton("Choose keyboard", false).apply {
            setOnClickListener {
                try {
                    val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
                    imm.showInputMethodPicker()
                } catch (_: Throwable) {
                    toast("Open Settings → System → Languages & input → On-screen keyboard")
                }
            }
        }
        addWeighted(statusButtons, enableButton, 1f, 8f)
        addWeighted(statusButtons, chooseButton, 1f, 0f)
        statusCard.addView(statusButtons)
        statusCard.addView(
            textView(
                "On Samsung devices: Settings → General management → Keyboard list and default. " +
                    "Enable MiniKeyboard, then choose it as the default keyboard.",
                12f, colors.textSecondary
            ).apply { setPadding(0, dp(10f), 0, 0) }
        )
        content.addView(statusCard)

        // Language card
        val languageCard = newCard("Default language")
        languageCard.addView(
            textView("The letter layout used when the keyboard opens. You can switch anytime with the language key.", 12f, colors.textSecondary)
                .apply { setPadding(0, dp(6f), 0, dp(10f)) }
        )
        val languageRow = newButtonRow()
        val thaiButton = makeButton("ไทย", false)
        val englishButton = makeButton("English", false)
        languageButtons = arrayOf(thaiButton, englishButton)
        thaiButton.setOnClickListener {
            settings.lastLanguage = KeyboardSettings.LANG_TH
            refreshLanguageButtons()
        }
        englishButton.setOnClickListener {
            settings.lastLanguage = KeyboardSettings.LANG_EN
            refreshLanguageButtons()
        }
        addWeighted(languageRow, thaiButton, 1f, 8f)
        addWeighted(languageRow, englishButton, 1f, 0f)
        languageCard.addView(languageRow)
        content.addView(languageCard)

        // Appearance card
        val appearanceCard = newCard("Appearance")
        appearanceCard.addView(
            textView("Keyboard theme. Follow system uses the device light/dark mode.", 12f, colors.textSecondary)
                .apply { setPadding(0, dp(6f), 0, dp(10f)) }
        )
        val themeRow = newButtonRow()
        val systemButton = makeButton("System", false)
        val lightButton = makeButton("Light", false)
        val darkButton = makeButton("Dark", false)
        themeButtons = arrayOf(systemButton, lightButton, darkButton)
        val themeClicks = arrayOf(
            KeyboardSettings.THEME_SYSTEM,
            KeyboardSettings.THEME_LIGHT,
            KeyboardSettings.THEME_DARK
        )
        for (i in themeButtons.indices) {
            themeButtons[i].setOnClickListener {
                if (settings.themeMode != themeClicks[i]) {
                    settings.themeMode = themeClicks[i]
                    recreate()
                }
            }
            addWeighted(themeRow, themeButtons[i], 1f, if (i < 2) 6f else 0f)
        }
        appearanceCard.addView(themeRow)
        content.addView(appearanceCard)

        // Height card
        val heightCard = newCard("Keyboard height")
        val heightHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(8f), 0, 0)
        }
        heightHeader.addView(
            textView("Total height including bars", 13f, colors.textSecondary),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        )
        heightLabel = textView("", 15f, colors.textPrimary, true)
        heightHeader.addView(heightLabel)
        heightCard.addView(heightHeader)
        val seek = SeekBar(this).apply {
            max = KeyboardSettings.MAX_HEIGHT_DP - KeyboardSettings.MIN_HEIGHT_DP
            progress = settings.keyboardHeightDp - KeyboardSettings.MIN_HEIGHT_DP
            setPadding(0, dp(8f), 0, 0)
        }
        heightLabel.text = "${settings.keyboardHeightDp} dp"
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                val value = KeyboardSettings.MIN_HEIGHT_DP + progress
                heightLabel.text = "$value dp"
                if (fromUser) settings.keyboardHeightDp = value
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
        })
        heightCard.addView(seek)
        heightCard.addView(
            textView(
                "Adjusts the keyboard on phones and tablets. ${KeyboardSettings.MIN_HEIGHT_DP}–${KeyboardSettings.MAX_HEIGHT_DP} dp.",
                12f, colors.textSecondary
            )
        )
        content.addView(heightCard)

        // Typing options card
        val typingCard = newCard("Typing")
        addSwitchRow(typingCard, "Word suggestions", "Show up to 5 dictionary matches from the vocabulary file", settings.suggestionsEnabled) {
            settings.suggestionsEnabled = it
        }
        addSwitchRow(typingCard, "English autocorrect", "Fix common typos when you press space", settings.autocorrectEnabled) {
            settings.autocorrectEnabled = it
        }
        addSwitchRow(typingCard, "Haptic feedback", "Short vibration on key press", settings.hapticEnabled) {
            settings.hapticEnabled = it
        }
        addSwitchRow(typingCard, "Long-press alternates", "Hold a key to pick related Thai letters or symbols", settings.longPressEnabled) {
            settings.longPressEnabled = it
        }
        addSwitchRow(typingCard, "Clipboard history", "Remember recently copied text locally (max 12 items)", settings.clipboardHistoryEnabled) {
            settings.clipboardHistoryEnabled = it
        }
        content.addView(typingCard)

        // Vocabulary card
        val vocabCard = newCard("Vocabulary")
        vocabStatus = textView("", 14f, colors.textPrimary).apply { setPadding(0, dp(8f), 0, dp(4f)) }
        vocabCard.addView(vocabStatus)
        vocabLocation = textView("", 12f, colors.textSecondary)
        vocabCard.addView(vocabLocation)
        vocabCard.addView(
            textView(
                "Word lists live in the keyboard's internal storage. Thai words come from words_th.txt, English words from words_en.txt. " +
                    "Format: UTF-8, one word per line. Empty lines and duplicates are ignored. " +
                    "Import a larger list for better suggestions — nothing is downloaded automatically.",
                12f, colors.textSecondary
            ).apply { setPadding(0, dp(8f), 0, dp(10f)) }
        )
        val importThai = makeButton("Import words_th.txt", true).apply {
            setOnClickListener { pickFile(REQUEST_IMPORT_TH) }
        }
        val importEnglish = makeButton("Import words_en.txt", false).apply {
            setOnClickListener { pickFile(REQUEST_IMPORT_EN) }
        }
        val importRow = newButtonRow()
        addWeighted(importRow, importThai, 1f, 8f)
        addWeighted(importRow, importEnglish, 1f, 0f)
        vocabCard.addView(importRow)

        addTopGap(vocabCard, 8f)
        val resetThai = makeButton("Reset Thai to bundled", false).apply {
            setOnClickListener { resetVocabulary(VocabularyLanguage.THAI) }
        }
        val resetEnglish = makeButton("Reset English to bundled", false).apply {
            setOnClickListener { resetVocabulary(VocabularyLanguage.ENGLISH) }
        }
        val resetRow = newButtonRow()
        addWeighted(resetRow, resetThai, 1f, 8f)
        addWeighted(resetRow, resetEnglish, 1f, 0f)
        vocabCard.addView(resetRow)

        addTopGap(vocabCard, 8f)
        val reload = makeButton("Reload vocabulary files", false).apply {
            setOnClickListener {
                thaiCount = -1
                englishCount = -1
                refreshVocabStatus()
                vocabulary.reloadAll {
                    thaiCount = vocabulary.get(VocabularyLanguage.THAI)?.size ?: 0
                    englishCount = vocabulary.get(VocabularyLanguage.ENGLISH)?.size ?: 0
                    settings.bumpVocabularyRevision()
                    refreshVocabStatus()
                    toast("Vocabulary reloaded")
                }
            }
        }
        vocabCard.addView(reload, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        content.addView(vocabCard)

        // Privacy footer
        content.addView(
            textView(
                "MiniKeyboard requests no permissions and has no network access. Typed text, settings and clipboard history stay on this device.",
                12f, colors.textSecondary
            ).apply {
                gravity = Gravity.CENTER
                setPadding(dp(8f), dp(20f), dp(8f), 0)
            }
        )

        scroll.addView(content, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        scroll.setOnApplyWindowInsetsListener { v, insets ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val i = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                v.setPadding(i.left, i.top, i.right, i.bottom)
            } else {
                @Suppress("DEPRECATION")
                v.setPadding(
                    insets.systemWindowInsetLeft, insets.systemWindowInsetTop,
                    insets.systemWindowInsetRight, insets.systemWindowInsetBottom
                )
            }
            insets
        }

        refreshLanguageButtons()
        refreshThemeButtons()
        updateKeyboardStatus()
        return scroll
    }

    private fun refreshLanguageButtons() {
        val thai = settings.lastLanguage == KeyboardSettings.LANG_TH
        setChoiceStyle(languageButtons[0], thai)
        setChoiceStyle(languageButtons[1], !thai)
    }

    private fun refreshThemeButtons() {
        val mode = settings.themeMode
        setChoiceStyle(themeButtons[0], mode == KeyboardSettings.THEME_SYSTEM)
        setChoiceStyle(themeButtons[1], mode == KeyboardSettings.THEME_LIGHT)
        setChoiceStyle(themeButtons[2], mode == KeyboardSettings.THEME_DARK)
    }

    private fun updateKeyboardStatus() {
        if (!::statusView.isInitialized) return
        val enabled = isImeEnabled()
        val selected = isImeSelected()
        statusView.text = when {
            selected -> "MiniKeyboard is active as your default keyboard."
            enabled -> "MiniKeyboard is enabled. Tap “Choose keyboard” and select MiniKeyboard."
            else -> "MiniKeyboard is not enabled yet. Tap “Enable keyboard”, turn on MiniKeyboard, then select it."
        }
    }

    private fun isImeEnabled(): Boolean {
        return try {
            val enabled = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_INPUT_METHODS) ?: return false
            enabled.split(':').any { it.startsWith("$packageName/") }
        } catch (_: Throwable) {
            false
        }
    }

    private fun isImeSelected(): Boolean {
        return try {
            val current = Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD) ?: return false
            current.startsWith("$packageName/")
        } catch (_: Throwable) {
            false
        }
    }

    private fun refreshVocabStatus() {
        if (!::vocabStatus.isInitialized) return
        val thaiText = if (thaiCount < 0) "Thai: loading…" else "Thai: $thaiCount words"
        val englishText = if (englishCount < 0) "English: loading…" else "English: $englishCount words"
        vocabStatus.text = "$thaiText   ·   $englishText"
        vocabLocation.text =
            "words_th.txt → ${vocabulary.fileFor(VocabularyLanguage.THAI).absolutePath}\n" +
                "words_en.txt → ${vocabulary.fileFor(VocabularyLanguage.ENGLISH).absolutePath}"
    }

    private fun pickFile(requestCode: Int) {
        try {
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "*/*"
                putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("text/plain", "text/*", "application/octet-stream"))
            }
            startActivityForResult(intent, requestCode)
        } catch (_: Throwable) {
            toast("No file picker is available on this device")
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK) return
        val language = when (requestCode) {
            REQUEST_IMPORT_TH -> VocabularyLanguage.THAI
            REQUEST_IMPORT_EN -> VocabularyLanguage.ENGLISH
            else -> return
        }
        val uri = data?.data ?: return
        val input = try {
            contentResolver.openInputStream(uri)
        } catch (_: Throwable) {
            null
        }
        if (input == null) {
            toast("Cannot open the selected file")
            return
        }
        toast("Importing ${language.fileName}…")
        vocabulary.importWords(language, input) { result ->
            if (result.success) settings.bumpVocabularyRevision()
            updateCountAfterImport(language)
            toast(result.message)
        }
    }

    private fun updateCountAfterImport(language: VocabularyLanguage) {
        // importWords already rebuilt the index for this language; fetch the count.
        thaiCount = vocabulary.get(VocabularyLanguage.THAI)?.size ?: thaiCount
        englishCount = vocabulary.get(VocabularyLanguage.ENGLISH)?.size ?: englishCount
        if (language == VocabularyLanguage.THAI) thaiCount = vocabulary.get(VocabularyLanguage.THAI)?.size ?: 0
        if (language == VocabularyLanguage.ENGLISH) englishCount = vocabulary.get(VocabularyLanguage.ENGLISH)?.size ?: 0
        refreshVocabStatus()
    }

    private fun resetVocabulary(language: VocabularyLanguage) {
        vocabulary.resetToBundled(language) { result ->
            if (result.success) settings.bumpVocabularyRevision()
            if (language == VocabularyLanguage.THAI) thaiCount = vocabulary.get(VocabularyLanguage.THAI)?.size ?: 0
            if (language == VocabularyLanguage.ENGLISH) englishCount = vocabulary.get(VocabularyLanguage.ENGLISH)?.size ?: 0
            refreshVocabStatus()
            toast(result.message)
        }
    }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    companion object {
        private const val REQUEST_IMPORT_TH = 4101
        private const val REQUEST_IMPORT_EN = 4102
    }
}
