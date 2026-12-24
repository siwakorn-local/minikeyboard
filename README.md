# MiniKeyboard

A compact, offline, One UI-inspired Thai + English keyboard (IME) for Android 8.0+ (API 26+).
Built for phones and tablets such as the Samsung Galaxy Tab A9+ running Android 15.

Package: `com.minillm.keyboard` · Version: `1.0.0` · No permissions requested · No internet access.

## Download

- Latest debug APK (automated build): <https://github.com/siwakorn-local/minikeyboard/releases/download/latest/app-debug.apk>
- Checksum: <https://github.com/siwakorn-local/minikeyboard/releases/download/latest/apk.sha256>
- Every push to `main` also runs unit tests, builds the debug APK, verifies its signature, and uploads it as the `minikeyboard-debug-apk` workflow artifact.

Quick install from a computer with `adb` connected to the device:

```bash
./install.sh
```

Or download the APK manually, copy it to the device, and open it to install (allow "Install unknown apps" for the browser/file manager if prompted).

## Features

- **Thai + English layouts** — Kedmanee-based Thai keyboard and QWERTY English keyboard, switchable with the language key (`ไทย` / `EN`). Default language is configurable.
- **Real Thai text handling** — Unicode code-point aware editing, Thai combining marks (above/below vowels, tone marks, karan, etc.), automatic re-ordering of marks into canonical Thai order when typing, and grapheme-cluster-aware backspace.
- **Shift** — single tap for one uppercase/shifted character, double tap for Caps Lock (English) or the shifted Thai layer.
- **Long-press alternates** — hold a key to pick related Thai characters/symbols from a popup strip; backspace supports press-and-hold repeat.
- **Number and symbols pages** — dedicated `?123` and `=\<` layouts with long-press variants.
- **Word suggestions** — up to five real dictionary matches in the suggestion bar, computed off the main thread with a prefix index over the vocabulary files. Works for both Thai and English.
- **Basic autocorrect** — common English typo corrections and dictionary-backed transposition fixes (e.g. `teh` → `the`, `hte` → `the`) applied when pressing space, preserving capitalisation.
- **Clipboard panel** — recent copied text (up to 12 items) stored privately on-device; tap to paste, clear history, or disable history in settings.
- **Emoji panel** — 4 pages × 32 emoji with paging, backspace and return-to-letters controls.
- **Toolbar** — settings, clipboard, emoji, hide keyboard.
- **Settings screen** — keyboard status and enable/choose shortcuts, default language, theme (System / Light / Dark), adjustable keyboard height (220–420 dp), suggestions/autocorrect/haptics/long-press/clipboard-history toggles, vocabulary import/reload/reset.
- **One UI-inspired themes** — light and dark palettes with soft rounded keys, subtle shadows and a blue accent. All keyboard UI is custom-drawn with Canvas.
- **Tablet/phone responsive** — layouts use weighted rows and adapt to any width; keyboard height is adjustable and the view accounts for system bar/cutout insets.
- **Privacy** — no permissions in the manifest (no `INTERNET`), no analytics, no network calls, no bundled proprietary assets. Everything stays on the device.

## Project layout

```
app/src/main/
  java/com/minillm/keyboard/
    ime/         MiniKeyboardService (InputMethodService, input handling, suggestion scheduling)
    ui/          KeyboardView, SuggestionBarView, ToolbarView, EmojiPanelView, ClipboardPanelView,
                 KeyboardLayouts, KeyboardTheme
    engine/      ThaiTextEngine (Unicode/Thai marks, grapheme clusters), AutocorrectEngine
    vocabulary/  VocabularyIndex (immutable sorted prefix index), VocabularyRepository (background loader)
    settings/    KeyboardSettings (SharedPreferences), SettingsActivity
    data/        ClipboardRepository
  assets/        words_th.txt, words_en.txt (bundled starter dictionaries)
  res/           manifest resources, themes, adaptive icon
app/src/test/    JUnit tests for the Thai engine, vocabulary index and autocorrect engine
.github/workflows/android.yml   CI: tests → debug APK → verify → artifact → GitHub Release
```

## Building locally

Requirements: JDK 17, Android SDK with platform 35 and build-tools 35.0.0.

```bash
./gradlew testDebugUnitTest
./gradlew assembleDebug
# APK: app/build/outputs/apk/debug/app-debug.apk
```

The GitHub Actions workflow (`.github/workflows/android.yml`) installs the SDK components, runs the unit tests, builds `assembleDebug`, verifies the APK with `apksigner`/`aapt2`, uploads it as an artifact and updates the `latest` GitHub Release.

## Installing on a Samsung device (e.g. Galaxy Tab A9+, Android 15)

1. Install `app-debug.apk` on the device.
2. Open the **MiniKeyboard** app.
3. Tap **Enable keyboard** → enable **MiniKeyboard** in the system keyboard list (on Samsung: Settings → General management → Keyboard list and default → MiniKeyboard).
4. Go back and tap **Choose keyboard** (or Settings → General management → Keyboard list and default → Default keyboard) and select **MiniKeyboard**.
5. Tap any text field to show the keyboard. Use the `ไทย`/`EN` key to switch languages.

This is a debug-signed APK for sideloading/testing. It is not published on Google Play.

## Vocabulary files

The keyboard loads word lists from its private internal storage:

- `/data/data/com.minillm.keyboard/files/words_th.txt`
- `/data/data/com.minillm.keyboard/files/words_en.txt`

On first launch the bundled starter lists are copied from the APK assets to those paths. Lists use UTF-8, one word per line; empty lines, `#` comment lines and duplicate words are ignored. A new file imported from the settings screen replaces the corresponding list; "Reset" restores the bundled list. Import, parsing, de-duplication and index building run on a background thread, and the active index is swapped atomically.

`words_th.txt` is the Thai dictionary file; `words_en.txt` is the English dictionary file. Nothing is downloaded automatically. For better coverage, import a larger UTF-8 word list (one word per line, no extra columns).

## Known limitations

- The bundled starter vocabularies are intentionally small; suggestions and autocorrect improve significantly after importing larger word lists.
- Thai segmentation is dictionary-guided suffix matching (bounded lookback), not a full morphological tokenizer. Thai autocorrect is not performed; suggestions are prefix-based.
- English autocorrect covers a built-in list of common typos plus adjacent-transposition fixes; it is not a full spelling/grammar engine.
- Emoji rendering depends on the device's emoji font (recent emoji may show as boxes on older Android versions).
- Keyboard vibrancy/haptics depend on system haptic settings.
- The APK is debug-signed. For distribution, configure a release keystore and build a release variant.
- The statistics/ranking of suggestions is static (lexicographic prefix order), not frequency-learned.
