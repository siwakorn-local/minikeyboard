package com.minillm.keyboard.ime

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.res.Configuration
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.inputmethodservice.InputMethodService
import android.widget.FrameLayout
import android.widget.LinearLayout
import com.minillm.keyboard.data.ClipboardRepository
import com.minillm.keyboard.engine.AutocorrectEngine
import com.minillm.keyboard.engine.ThaiTextEngine
import com.minillm.keyboard.settings.KeyboardSettings
import com.minillm.keyboard.settings.SettingsActivity
import com.minillm.keyboard.ui.ClipboardPanelView
import com.minillm.keyboard.ui.EmojiPanelView
import com.minillm.keyboard.ui.Key
import com.minillm.keyboard.ui.KeyType
import com.minillm.keyboard.ui.KeyboardColors
import com.minillm.keyboard.ui.KeyboardMode
import com.minillm.keyboard.ui.KeyboardTheme
import com.minillm.keyboard.ui.KeyboardView
import com.minillm.keyboard.ui.ShiftState
import com.minillm.keyboard.ui.SuggestionBarView
import com.minillm.keyboard.ui.ToolbarAction
import com.minillm.keyboard.ui.ToolbarView
import com.minillm.keyboard.vocabulary.VocabularyLanguage
import com.minillm.keyboard.vocabulary.VocabularyRepository
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * The InputMethodService. It owns the view hierarchy (suggestion bar, toolbar,
 * key area, emoji/clipboard panels), translates key events into editor
 * commands and schedules vocabulary lookups off the main thread.
 */
class MiniKeyboardService : InputMethodService(),
    KeyboardView.Listener,
    ToolbarView.Listener,
    SuggestionBarView.Listener,
    EmojiPanelView.Listener,
    ClipboardPanelView.Listener,
    SharedPreferences.OnSharedPreferenceChangeListener {

    private enum class Panel { NONE, EMOJI, CLIPBOARD }

    private lateinit var settings: KeyboardSettings
    private lateinit var vocabulary: VocabularyRepository
    private lateinit var clipboardRepository: ClipboardRepository
    private var clipboardManager: ClipboardManager? = null

    private val handler = Handler(Looper.getMainLooper())
    private val worker: ExecutorService = Executors.newSingleThreadExecutor { r ->
        Thread(r, "minikeyboard-suggest").apply { isDaemon = true }
    }

    // Views
    private var rootView: LinearLayout? = null
    private var suggestionBar: SuggestionBarView? = null
    private var toolbar: ToolbarView? = null
    private var keyboardArea: FrameLayout? = null
    private var keyboardView: KeyboardView? = null
    private var emojiPanel: EmojiPanelView? = null
    private var clipboardPanel: ClipboardPanelView? = null

    // State
    private var mode = KeyboardMode.THAI
    private var lastLetterMode = KeyboardMode.THAI
    private var shift = ShiftState.OFF
    private var panel = Panel.NONE
    private var darkTheme = false
    private var colors: KeyboardColors = KeyboardTheme.LIGHT

    private var lastShiftTapTime = 0L
    private var shiftUsedSinceTap = true

    private var suggestGeneration = 0
    private val suggestionList = ArrayList<String>(SuggestionBarView.MAX_SUGGESTIONS)
    private var suggestionToken = ""
    private var suggestRunnable: Runnable? = null

    private var repeatingBackspace = false
    private val backspaceRepeat = object : Runnable {
        override fun run() {
            if (!repeatingBackspace) return
            deleteOnce()
            handler.postDelayed(this, BACKSPACE_REPEAT_MS)
        }
    }

    private var currentClip: String? = null
    private val clipListener = ClipboardManager.OnPrimaryClipChangedListener { onClipboardChanged() }

    // --------------------------------------------------------------------- lifecycle

    override fun onCreate() {
        super.onCreate()
        settings = KeyboardSettings(this)
        vocabulary = VocabularyRepository(this)
        clipboardRepository = ClipboardRepository(this)
        clipboardManager = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        try {
            clipboardManager?.addPrimaryClipChangedListener(clipListener)
        } catch (_: Throwable) {
        }
        settings.registerListener(this)
        mode = if (settings.lastLanguage == KeyboardSettings.LANG_EN) KeyboardMode.ENGLISH else KeyboardMode.THAI
        lastLetterMode = mode
        darkTheme = KeyboardTheme.isDark(settings.themeMode, resources.configuration)
        colors = KeyboardTheme.colors(darkTheme)
        vocabulary.ensureLoaded(VocabularyLanguage.THAI) { requestSuggestionsNow(0) }
        vocabulary.ensureLoaded(VocabularyLanguage.ENGLISH) { requestSuggestionsNow(0) }
    }

    override fun onDestroy() {
        repeatingBackspace = false
        handler.removeCallbacksAndMessages(null)
        settings.unregisterListener(this)
        try {
            clipboardManager?.removePrimaryClipChangedListener(clipListener)
        } catch (_: Throwable) {
        }
        worker.shutdownNow()
        vocabulary.shutdown()
        super.onDestroy()
    }

    override fun onEvaluateFullscreenMode(): Boolean = false

    override fun onCreateInputView(): View {
        val totalPx = dp(settings.keyboardHeightDp.toFloat())
        val barsPx = dp(SUGGESTION_BAR_DP + TOOLBAR_DP)
        val keysPx = (totalPx - barsPx).coerceAtLeast(dp(MIN_KEYS_DP))
        darkTheme = KeyboardTheme.isDark(settings.themeMode, resources.configuration)
        colors = KeyboardTheme.colors(darkTheme)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(colors.background)
        }
        val bar = SuggestionBarView(this).apply {
            applyTheme(colors)
            listener = this@MiniKeyboardService
        }
        val tb = ToolbarView(this).apply {
            applyTheme(colors)
            listener = this@MiniKeyboardService
        }
        val area = FrameLayout(this)
        val kv = KeyboardView(this).apply {
            applyTheme(colors)
            listener = this@MiniKeyboardService
            hapticEnabled = settings.hapticEnabled
            longPressEnabled = settings.longPressEnabled
        }
        val emoji = EmojiPanelView(this).apply {
            applyTheme(colors)
            listener = this@MiniKeyboardService
            visibility = View.GONE
        }
        val clip = ClipboardPanelView(this).apply {
            applyTheme(colors)
            listener = this@MiniKeyboardService
            visibility = View.GONE
        }
        val match = ViewGroup.LayoutParams.MATCH_PARENT
        area.addView(kv, FrameLayout.LayoutParams(match, match))
        area.addView(emoji, FrameLayout.LayoutParams(match, match))
        area.addView(clip, FrameLayout.LayoutParams(match, match))
        root.addView(bar, LinearLayout.LayoutParams(match, dp(SUGGESTION_BAR_DP)))
        root.addView(tb, LinearLayout.LayoutParams(match, dp(TOOLBAR_DP)))
        root.addView(area, LinearLayout.LayoutParams(match, keysPx))

        // Keep the keys clear of the gesture bar / cutout on edge-to-edge displays.
        root.setOnApplyWindowInsetsListener { v, insets ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val i = insets.getInsets(WindowInsets.Type.navigationBars() or WindowInsets.Type.displayCutout())
                v.setPadding(i.left, 0, i.right, i.bottom)
            } else {
                @Suppress("DEPRECATION")
                v.setPadding(insets.systemWindowInsetLeft, 0, insets.systemWindowInsetRight, insets.systemWindowInsetBottom)
            }
            insets
        }

        rootView = root
        suggestionBar = bar
        toolbar = tb
        keyboardArea = area
        keyboardView = kv
        emojiPanel = emoji
        clipboardPanel = clip
        panel = Panel.NONE
        refreshKeyboardUi()
        updateKeyboardHeight()
        return root
    }

    override fun onStartInput(attribute: EditorInfo?, restarting: Boolean) {
        super.onStartInput(attribute, restarting)
        cancelBackspaceRepeat()
        if (!restarting) {
            panel = Panel.NONE
            shift = ShiftState.OFF
            lastShiftTapTime = 0L
            shiftUsedSinceTap = true
            mode = if (settings.lastLanguage == KeyboardSettings.LANG_EN) KeyboardMode.ENGLISH else KeyboardMode.THAI
            lastLetterMode = mode
            suggestionToken = ""
            suggestionList.clear()
            suggestionBar?.clear()
            suggestGeneration++
        }
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        cancelBackspaceRepeat()
        panel = Panel.NONE
        shift = ShiftState.OFF
        lastShiftTapTime = 0L
        shiftUsedSinceTap = true
        val startMode = if (settings.lastLanguage == KeyboardSettings.LANG_EN) KeyboardMode.ENGLISH else KeyboardMode.THAI
        mode = startMode
        lastLetterMode = startMode
        applyPreferences()
        refreshKeyboardUi()
        requestSuggestionsNow(24)
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        cancelBackspaceRepeat()
        keyboardView?.cancelPress()
        super.onFinishInputView(finishingInput)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        updateThemeIfNeeded(newConfig)
        updateKeyboardHeight()
    }

    override fun onUpdateSelection(
        oldSelStart: Int, oldSelEnd: Int, newSelStart: Int, newSelEnd: Int,
        candidatesStart: Int, candidatesEnd: Int
    ) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        if (newSelStart >= 0 && newSelStart == newSelEnd) scheduleSuggestions(24)
    }

    // --------------------------------------------------------------------- preferences

    override fun onSharedPreferenceChanged(prefs: SharedPreferences?, key: String?) {
        handler.post { handlePreferenceChange(key) }
    }

    private fun handlePreferenceChange(key: String?) {
        when (key) {
            KeyboardSettings.KEY_THEME -> {
                updateThemeIfNeeded(resources.configuration)
                applyPreferences()
            }
            KeyboardSettings.KEY_HEIGHT -> updateKeyboardHeight()
            KeyboardSettings.KEY_HAPTIC, KeyboardSettings.KEY_LONG_PRESS -> applyPreferences()
            KeyboardSettings.KEY_SUGGESTIONS -> {
                applyPreferences()
                requestSuggestionsNow(0)
            }
            KeyboardSettings.KEY_VOCAB_REVISION -> vocabulary.reloadAll { requestSuggestionsNow(0) }
            KeyboardSettings.KEY_CLIPBOARD_HISTORY -> {
                if (!settings.clipboardHistoryEnabled) clipboardRepository.clear()
                if (panel == Panel.CLIPBOARD) refreshClipboardPanel()
            }
            else -> Unit
        }
    }

    private fun applyPreferences() {
        keyboardView?.let {
            it.hapticEnabled = settings.hapticEnabled
            it.longPressEnabled = settings.longPressEnabled
        }
        if (!settings.suggestionsEnabled) {
            suggestGeneration++
            suggestionToken = ""
            suggestionList.clear()
            suggestionBar?.clear()
        }
    }

    private fun updateThemeIfNeeded(config: Configuration) {
        val newDark = KeyboardTheme.isDark(settings.themeMode, config)
        if (newDark == darkTheme && rootView != null && colors === KeyboardTheme.colors(newDark)) return
        if (newDark != darkTheme) {
            darkTheme = newDark
            colors = KeyboardTheme.colors(darkTheme)
            rootView?.setBackgroundColor(colors.background)
            suggestionBar?.applyTheme(colors)
            toolbar?.applyTheme(colors)
            keyboardView?.applyTheme(colors)
            emojiPanel?.applyTheme(colors)
            clipboardPanel?.applyTheme(colors)
        }
    }

    private fun updateKeyboardHeight() {
        val area = keyboardArea ?: return
        val density = resources.displayMetrics.density
        val bars = (SUGGESTION_BAR_DP + TOOLBAR_DP) * density
        val desired = settings.keyboardHeightDp * density - bars
        val maxKeys = (resources.displayMetrics.heightPixels - bars - 96f * density).coerceAtLeast(MIN_KEYS_DP * density)
        val keys = desired.coerceIn(MIN_KEYS_DP * density, maxKeys)
        val lp = area.layoutParams
        if (lp != null && lp.height != keys.toInt()) {
            lp.height = keys.toInt()
            area.layoutParams = lp
        }
    }

    private fun dp(value: Float): Int = (value * resources.displayMetrics.density + 0.5f).toInt()

    // --------------------------------------------------------------------- UI state

    private fun refreshKeyboardUi() {
        val kv = keyboardView ?: return
        kv.enterLabel = computeEnterLabel()
        kv.setKeyboard(mode, shift)
        kv.visibility = if (panel == Panel.NONE) View.VISIBLE else View.INVISIBLE
        emojiPanel?.visibility = if (panel == Panel.EMOJI) View.VISIBLE else View.GONE
        clipboardPanel?.visibility = if (panel == Panel.CLIPBOARD) View.VISIBLE else View.GONE
        toolbar?.activeAction = when (panel) {
            Panel.EMOJI -> ToolbarAction.EMOJI
            Panel.CLIPBOARD -> ToolbarAction.CLIPBOARD
            Panel.NONE -> null
        }
    }

    private fun computeEnterLabel(): String? {
        val info = currentInputEditorInfo ?: return null
        val options = info.imeOptions
        if ((options and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0) return null
        return when (options and EditorInfo.IME_MASK_ACTION) {
            EditorInfo.IME_ACTION_GO -> "Go"
            EditorInfo.IME_ACTION_SEARCH -> "Search"
            EditorInfo.IME_ACTION_SEND -> "Send"
            EditorInfo.IME_ACTION_NEXT -> "Next"
            EditorInfo.IME_ACTION_DONE -> "Done"
            EditorInfo.IME_ACTION_PREVIOUS -> "Prev"
            else -> null
        }
    }

    private fun setMode(newMode: KeyboardMode) {
        panel = Panel.NONE
        if (newMode == KeyboardMode.THAI || newMode == KeyboardMode.ENGLISH) {
            lastLetterMode = newMode
            settings.lastLanguage = if (newMode == KeyboardMode.THAI) KeyboardSettings.LANG_TH else KeyboardSettings.LANG_EN
        }
        mode = newMode
        shift = ShiftState.OFF
        lastShiftTapTime = 0L
        shiftUsedSinceTap = true
        refreshKeyboardUi()
        requestSuggestionsNow(0)
    }

    private fun togglePanel(target: Panel) {
        cancelBackspaceRepeat()
        keyboardView?.cancelPress()
        if (panel == target) {
            closePanel()
            return
        }
        panel = target
        if (target == Panel.CLIPBOARD) {
            readClipboard(force = true)
            refreshClipboardPanel()
        } else if (target == Panel.EMOJI) {
            emojiPanel?.reset()
        }
        suggestGeneration++
        suggestionToken = ""
        suggestionList.clear()
        suggestionBar?.clear()
        refreshKeyboardUi()
    }

    private fun closePanel() {
        if (panel == Panel.NONE) return
        panel = Panel.NONE
        refreshKeyboardUi()
        requestSuggestionsNow(0)
    }

    // --------------------------------------------------------------------- keyboard callbacks

    override fun onKeyDown(key: Key) {
        if (key.type == KeyType.BACKSPACE) {
            repeatingBackspace = true
            handler.removeCallbacks(backspaceRepeat)
            deleteOnce()
            handler.postDelayed(backspaceRepeat, BACKSPACE_INITIAL_MS)
        }
    }

    override fun onKeyUp(key: Key) {
        if (key.type == KeyType.BACKSPACE) cancelBackspaceRepeat()
    }

    private fun cancelBackspaceRepeat() {
        repeatingBackspace = false
        handler.removeCallbacks(backspaceRepeat)
    }

    override fun onKeyTap(key: Key) {
        when (key.type) {
            KeyType.CHARACTER -> typeCharacter(key.label)
            KeyType.SPACE -> handleSpace()
            KeyType.ENTER -> handleEnter()
            KeyType.SHIFT -> handleShift()
            KeyType.BACKSPACE -> Unit // handled on key down + repeat
            KeyType.LANGUAGE -> setMode(
                if (lastLetterMode == KeyboardMode.THAI) KeyboardMode.ENGLISH else KeyboardMode.THAI
            )
            KeyType.NUMBERS -> setMode(KeyboardMode.NUMBERS)
            KeyType.SYMBOLS -> setMode(KeyboardMode.SYMBOLS)
            KeyType.LETTERS -> setMode(lastLetterMode)
        }
    }

    override fun onAlternateChosen(alternate: String) {
        typeCharacter(alternate)
    }

    private fun afterCharacterTyped() {
        if (shift == ShiftState.ON) {
            shift = ShiftState.OFF
            refreshKeyboardUi()
        }
        lastShiftTapTime = 0L
        shiftUsedSinceTap = true
        scheduleSuggestions(20)
    }

    private fun typeCharacter(text: String) {
        val ic = currentInputConnection ?: return
        try {
            if (text.length == 1) {
                val cp = text[0].code
                if (ThaiTextEngine.isThaiCombiningMark(cp)) {
                    val before = ic.getTextBeforeCursor(16, 0)
                    val edit = if (before != null) ThaiTextEngine.planMarkInsertion(before, cp) else null
                    if (edit != null) {
                        ic.deleteSurroundingText(edit.deleteCount, 0)
                        ic.commitText(edit.insertText, 1)
                    } else {
                        ic.commitText(text, 1)
                    }
                } else {
                    ic.commitText(text, 1)
                }
            } else {
                ic.commitText(text, 1)
            }
        } catch (_: Throwable) {
        }
        afterCharacterTyped()
    }

    private fun handleShift() {
        val now = SystemClock.uptimeMillis()
        if (!shiftUsedSinceTap && now - lastShiftTapTime <= SHIFT_DOUBLE_TAP_MS) {
            shift = if (shift == ShiftState.LOCKED) ShiftState.OFF else ShiftState.LOCKED
            lastShiftTapTime = 0L
            shiftUsedSinceTap = true
        } else {
            shift = if (shift == ShiftState.OFF) ShiftState.ON else ShiftState.OFF
            lastShiftTapTime = if (shift == ShiftState.ON) now else 0L
            shiftUsedSinceTap = false
        }
        refreshKeyboardUi()
    }

    private fun handleSpace() {
        val ic = currentInputConnection ?: return
        if (lastLetterMode == KeyboardMode.ENGLISH && settings.autocorrectEnabled) {
            try {
                val before = ic.getTextBeforeCursor(64, 0)
                if (before != null) {
                    val start = ThaiTextEngine.trailingTokenStart(before, false)
                    if (start < before.length) {
                        val token = before.subSequence(start, before.length).toString()
                        val replacement = AutocorrectEngine.autoCorrectEnglish(token, vocabulary.get(VocabularyLanguage.ENGLISH))
                        if (replacement != null) {
                            ic.deleteSurroundingText(token.length, 0)
                            ic.commitText("$replacement ", 1)
                            lastShiftTapTime = 0L
                            shiftUsedSinceTap = true
                            scheduleSuggestions(16)
                            return
                        }
                    }
                }
            } catch (_: Throwable) {
            }
        }
        try {
            ic.commitText(" ", 1)
        } catch (_: Throwable) {
        }
        scheduleSuggestions(16)
    }

    private fun handleEnter() {
        val ic = currentInputConnection ?: return
        val info = currentInputEditorInfo
        val options = info?.imeOptions ?: 0
        val actionId = options and EditorInfo.IME_MASK_ACTION
        val noEnterAction = (options and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0
        val hasAction = actionId != EditorInfo.IME_ACTION_NONE && actionId != EditorInfo.IME_ACTION_UNSPECIFIED
        try {
            if (!hasAction || noEnterAction) {
                ic.commitText("\n", 1)
                scheduleSuggestions(16)
            } else if (!sendDefaultEditorAction(true)) {
                ic.performEditorAction(actionId)
            }
        } catch (_: Throwable) {
        }
    }

    private fun deleteOnce() {
        val ic = currentInputConnection ?: return
        try {
            if (!ic.getSelectedText(0).isNullOrEmpty()) {
                ic.commitText("", 1)
                scheduleSuggestions(16)
                return
            }
            val before = ic.getTextBeforeCursor(64, 0)
            if (before.isNullOrEmpty()) {
                ic.deleteSurroundingText(1, 0)
            } else {
                val length = ThaiTextEngine.lastClusterLength(before)
                ic.deleteSurroundingText(if (length > 0) length else 1, 0)
            }
        } catch (_: Throwable) {
        }
        scheduleSuggestions(16)
    }

    // --------------------------------------------------------------------- suggestions

    private fun scheduleSuggestions(delayMs: Long) {
        val runnable = suggestRunnable ?: Runnable { performSuggestionRequest() }.also { suggestRunnable = it }
        handler.removeCallbacks(runnable)
        handler.postDelayed(runnable, delayMs)
    }

    private fun requestSuggestionsNow(delayMs: Long) {
        val runnable = suggestRunnable ?: Runnable { performSuggestionRequest() }.also { suggestRunnable = it }
        handler.removeCallbacks(runnable)
        if (delayMs <= 0L) performSuggestionRequest() else handler.postDelayed(runnable, delayMs)
    }

    private fun performSuggestionRequest() {
        val bar = suggestionBar ?: return
        if (panel != Panel.NONE) return
        if (!settings.suggestionsEnabled) {
            suggestGeneration++
            suggestionToken = ""
            suggestionList.clear()
            bar.clear()
            return
        }
        val thai = lastLetterMode == KeyboardMode.THAI
        val before = try {
            currentInputConnection?.getTextBeforeCursor(96, 0)
        } catch (_: Throwable) {
            null
        }
        val run = if (before.isNullOrEmpty()) "" else ThaiTextEngine.trailingToken(before, thai)
        val generation = ++suggestGeneration
        if (run.isEmpty()) {
            suggestionToken = ""
            suggestionList.clear()
            bar.clear()
            return
        }
        val language = if (thai) VocabularyLanguage.THAI else VocabularyLanguage.ENGLISH
        worker.execute {
            val index = vocabulary.get(language)
            val token: String
            val result: List<String>
            if (thai) {
                token = AutocorrectEngine.thaiMatchToken(run, index)
                result = AutocorrectEngine.thaiSuggestions(token, SuggestionBarView.MAX_SUGGESTIONS, index)
            } else {
                token = run
                result = AutocorrectEngine.englishSuggestions(run, SuggestionBarView.MAX_SUGGESTIONS, index)
            }
            val snapshot = ArrayList(result)
            handler.post {
                if (generation != suggestGeneration || panel != Panel.NONE) return@post
                suggestionToken = token
                suggestionList.clear()
                suggestionList.addAll(snapshot)
                suggestionBar?.setSuggestions(snapshot)
            }
        }
    }

    override fun onSuggestionSelected(index: Int) {
        val suggestion = suggestionList.getOrNull(index) ?: return
        val ic = currentInputConnection ?: return
        val thai = lastLetterMode == KeyboardMode.THAI
        try {
            val tokenLength = suggestionToken.length
            if (tokenLength > 0) ic.deleteSurroundingText(tokenLength, 0)
            ic.commitText(if (thai) suggestion else "$suggestion ", 1)
        } catch (_: Throwable) {
            return
        }
        suggestionToken = ""
        suggestionList.clear()
        suggestionBar?.clear()
        if (shift == ShiftState.ON) {
            shift = ShiftState.OFF
            refreshKeyboardUi()
        }
        lastShiftTapTime = 0L
        shiftUsedSinceTap = true
        scheduleSuggestions(16)
    }

    // --------------------------------------------------------------------- toolbar / panels

    override fun onToolbarAction(action: ToolbarAction) {
        when (action) {
            ToolbarAction.SETTINGS -> openSettings()
            ToolbarAction.CLIPBOARD -> togglePanel(Panel.CLIPBOARD)
            ToolbarAction.EMOJI -> togglePanel(Panel.EMOJI)
            ToolbarAction.HIDE -> requestHideSelf(0)
        }
    }

    private fun openSettings() {
        try {
            val intent = Intent(this, SettingsActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            startActivity(intent)
        } catch (_: Throwable) {
        }
    }

    override fun onEmojiSelected(emoji: String) {
        try {
            currentInputConnection?.commitText(emoji, 1)
        } catch (_: Throwable) {
        }
        scheduleSuggestions(16)
    }

    override fun onEmojiBackspace() {
        deleteOnce()
    }

    override fun onEmojiBackToLetters() {
        closePanel()
    }

    override fun onClipboardPaste(text: String) {
        try {
            currentInputConnection?.commitText(text, 1)
        } catch (_: Throwable) {
        }
        closePanel()
        scheduleSuggestions(16)
    }

    override fun onClipboardBack() {
        closePanel()
    }

    override fun onClipboardClear() {
        clipboardRepository.clear()
        currentClip = null
        refreshClipboardPanel()
    }

    private fun refreshClipboardPanel() {
        val list: List<String> = if (settings.clipboardHistoryEnabled) {
            clipboardRepository.snapshot()
        } else {
            val c = currentClip
            if (c.isNullOrEmpty()) emptyList() else listOf(c)
        }
        clipboardPanel?.setItems(list)
    }

    private fun onClipboardChanged() {
        readClipboard(force = panel == Panel.CLIPBOARD)
    }

    /** Reads the system clipboard; stores it in history unless the user disabled history. */
    private fun readClipboard(force: Boolean) {
        val cm = clipboardManager ?: return
        if (!settings.clipboardHistoryEnabled && !force) return
        try {
            val clip: ClipData? = cm.primaryClip
            if (clip != null && clip.itemCount > 0) {
                val text = clip.getItemAt(0).coerceToText(this)?.toString()
                if (!text.isNullOrBlank()) {
                    currentClip = text
                    if (settings.clipboardHistoryEnabled) clipboardRepository.add(text)
                    if (panel == Panel.CLIPBOARD) refreshClipboardPanel()
                }
            }
        } catch (_: Throwable) {
            // Clipboard access can be denied while another app is in the foreground.
        }
    }

    companion object {
        private const val SUGGESTION_BAR_DP = 42f
        private const val TOOLBAR_DP = 44f
        private const val MIN_KEYS_DP = 110f
        private const val BACKSPACE_INITIAL_MS = 420L
        private const val BACKSPACE_REPEAT_MS = 55L
        private const val SHIFT_DOUBLE_TAP_MS = 320L
    }
}
