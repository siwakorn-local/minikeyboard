package com.minillm.keyboard.ui

import java.util.Locale

enum class KeyType { CHARACTER, SHIFT, BACKSPACE, ENTER, SPACE, LANGUAGE, NUMBERS, SYMBOLS, LETTERS }

enum class KeyboardMode { THAI, ENGLISH, NUMBERS, SYMBOLS }

enum class ShiftState { OFF, ON, LOCKED }

/** One key in a keyboard layout. Layout objects are immutable and reused between draws. */
class Key(
    @JvmField val label: String,
    @JvmField val type: KeyType = KeyType.CHARACTER,
    @JvmField val weight: Float = 1f,
    @JvmField val alternates: Array<String>? = null,
    @JvmField val accent: Boolean = false,
    @JvmField val special: Boolean = false
) {
    val hasAlternates: Boolean get() = alternates != null && alternates.size > 1
}

/**
 * Layout definitions: a Kedmanee-based Thai layout, QWERTY English, a number
 * pad and a symbol pad. All layouts are built once at class-load time so key
 * presses never allocate layout objects.
 */
object KeyboardLayouts {

    private fun ch(label: String, vararg alts: String): Key =
        if (alts.isEmpty()) Key(label)
        else Key(label, alternates = arrayOf(label, *alts))

    private val SHIFT = Key("", KeyType.SHIFT, 1.5f, special = true)
    private val BACKSPACE = Key("", KeyType.BACKSPACE, 1.5f, special = true)
    private val ENTER = Key("", KeyType.ENTER, 1.5f, accent = true)

    private fun numbersKey() = Key("?123", KeyType.NUMBERS, 1.3f, special = true)
    private fun symbolsKey() = Key("=\\<", KeyType.SYMBOLS, 1.3f, special = true)
    private fun lettersKey() = Key("กข", KeyType.LETTERS, 1.5f, special = true)
    private fun languageKey() = Key("ไทย", KeyType.LANGUAGE, 1.3f, special = true)
    private fun spaceThai() = Key("วรรค", KeyType.SPACE, 3.4f, special = true)
    private fun spaceEnglish() = Key("space", KeyType.SPACE, 3.4f, special = true)

    private val thaiBase: List<List<Key>> = listOf(
        listOf(
            ch("ๅ", "฿"), ch("ภ", "ฤ", "ฦ"), ch("ถ", "ฐ", "ฑ"), ch("ุ", "ู", "๊"), ch("ึ", "ื", "๋"),
            ch("ค", "ฅ", "ฆ"), ch("ต", "ฏ", "ฐ"), ch("จ", "ฉ", "ฎ"), ch("ข", "ฃ", "ฌ"), ch("ช", "ซ", "ธ", "ฬ")
        ),
        listOf(
            ch("ๆ", "ํ"), ch("ไ", "ใ"), ch("ำ", "ฤ"), ch("พ", "ภ", "ผ"), ch("ะ", "ั"), ch("ั", "็", "๋"),
            ch("ี", "ื", "ึ", "๊"), ch("ร", "ฤ", "ธ"), ch("น", "ณ", "ญ"), ch("ย", "ญ", "ฒ"),
            ch("บ", "ษ", "ศ"), ch("ล", "ฬ", "ฦ")
        ),
        listOf(
            ch("ฟ", "ศ", "ษ"), ch("ห", "ฮ", "ฆ"), ch("ก", "ฎ", "ฏ"), ch("ด", "ฎ", "ฑ"), ch("เ", "แ", "โ"),
            ch("้", "๊", "๋", "่"), ch("่", "้", "๊", "๋"), ch("า", "ำ", "๊"), ch("ส", "ซ", "ศ"),
            ch("ว", "ฮ", "ฆ"), ch("ง", "ฐ", "ฑ")
        ),
        listOf(
            SHIFT, ch("ผ", "ฝ", "พ"), ch("ป", "ฝ", "ภ"), ch("แ", "เ", "โ"), ch("อ", "ฮ", "ฤ"),
            ch("ิ", "ี", "ึ", "ื"), ch("ื", "ึ", "ี", "ิ"), ch("ท", "ธ", "ฑ", "ฒ"), ch("ม", "ฝ", "ญ"),
            ch("ใ", "ไ", "แ"), ch("ฝ", "ฟ", "พ"), BACKSPACE
        ),
        listOf(
            numbersKey(), ch(",", ";", ":", "ๆ"), languageKey(), spaceThai(),
            ch(".", "!", "?", "…"), ENTER
        )
    )

    /** Shift layer for Thai: less common consonants and marks. */
    private val THAI_SHIFT_MAP: Map<String, String> = hashMapOf(
        "ๅ" to "฿", "ภ" to "ฤ", "ถ" to "ฆ", "ุ" to "ฏ", "ึ" to "โ", "ค" to "ฌ", "ต" to "็",
        "จ" to "ฑ", "ข" to "ธ", "ช" to "์",
        "ๆ" to "ํ", "ไ" to "๊", "ำ" to "๋", "พ" to "ภ", "ะ" to "ฝ", "ั" to "ศ", "ี" to "ษ",
        "ร" to "ฮ", "น" to "ฉ", "ย" to "ฒ", "บ" to "ณ", "ล" to "ฅ",
        "ฟ" to "ฤ", "ห" to "ฦ", "ก" to "ฆ", "ด" to "ฎ", "เ" to "ฏ", "้" to "ฐ", "่" to "ฑ",
        "า" to "ฒ", "ส" to "ณ", "ว" to "ฬ", "ง" to "ฮ",
        "ผ" to "ศ", "ป" to "ษ", "แ" to "ฮ", "อ" to "ฉ", "ิ" to "์", "ื" to "๊", "ท" to "๋",
        "ม" to "ํ", "ใ" to "฿", "ฝ" to "ๆ"
    )

    val THAI: List<List<Key>> = thaiBase

    val THAI_SHIFT: List<List<Key>> = thaiBase.map { row ->
        row.map { key ->
            if (key.type != KeyType.CHARACTER) {
                key
            } else {
                val shifted = THAI_SHIFT_MAP[key.label] ?: key.label
                if (shifted == key.label) key else Key(shifted, alternates = mergeAlternates(shifted, key))
            }
        }
    }

    private val englishRow1 = "qwertyuiop".map { ch(it.toString()) }
    private val englishRow2 = "asdfghjkl".map { ch(it.toString()) }
    private val englishRow3 = listOf(
        SHIFT, ch("z"), ch("x"), ch("c"), ch("v"), ch("b"), ch("n"), ch("m"), BACKSPACE
    )
    private val englishRow4 = listOf(
        numbersKey(), ch(",", "!", ";", ":"), languageKey(), spaceEnglish(),
        ch(".", "?", "!", "…"), ENTER
    )

    val ENGLISH: List<List<Key>> = listOf(englishRow1, englishRow2, englishRow3, englishRow4)

    val ENGLISH_SHIFT: List<List<Key>> = ENGLISH.map { row ->
        row.map { key ->
            if (key.type == KeyType.CHARACTER) Key(key.label.uppercase(Locale.ROOT)) else key
        }
    }

    val NUMBERS: List<List<Key>> = listOf(
        listOf(
            ch("1", "!", "@", "#"), ch("2", "@", "#", "$"), ch("3", "#", "$", "%"), ch("4", "$", "%", "^"),
            ch("5", "%", "^", "&"), ch("6", "^", "&", "*"), ch("7", "&", "*", "("), ch("8", "*", "(", ")"),
            ch("9", "(", ")", "-"), ch("0", ")", "_", "+")
        ),
        listOf(
            ch("-", "_", "–", "—"), ch("/", "\\", "|"), ch(":", ";"), ch(";", ":"), ch("(", "[", "{"),
            ch(")", "]", "}"), ch("฿", "$", "€", "£"), ch("&", "+"), ch("@", "#"), ch("\"", "'", "“", "”")
        ),
        listOf(
            ch(".", "…"), ch(",", ";", ":"), ch("?", "¿"), ch("!", "¡"), ch("'", "‘", "’"),
            ch("=", "≠", "≈"), ch("+", "±", "×", "÷"), ch("%", "‰"), ch("_", "-"), ch("#", "№")
        ),
        listOf(lettersKey(), symbolsKey(), Key("space", KeyType.SPACE, 3.2f, special = true), BACKSPACE, ENTER)
    )

    val SYMBOLS: List<List<Key>> = listOf(
        listOf(
            ch("~", "`"), ch("`", "~"), ch("|", "\\"), ch("\\", "|"), ch("<", "«", "‹"), ch(">", "»", "›"),
            ch("^", "°"), ch("€", "£", "¥", "$"), ch("£", "€", "¥", "$"), ch("¥", "$", "€", "£")
        ),
        listOf(
            ch("!", "¡"), ch("?", "¿"), ch("#", "№"), ch("%", "‰"), ch("&", "§"), ch("*", "°", "•"),
            ch("+", "±"), ch("=", "≠", "≈"), ch("÷", "×"), ch("×", "÷")
        ),
        listOf(
            ch("_", "-"), ch("-", "_"), ch("\"", "“", "”"), ch("'", "‘", "’"), ch(":", ";"), ch(";", ":"),
            ch("(", "[", "{"), ch(")", "]", "}"), ch("[", "{", "("), ch("]", "}", ")"), ch("{", "["), ch("}", "]")
        ),
        listOf(lettersKey(), Key("?123", KeyType.NUMBERS, 1.3f, special = true), Key("space", KeyType.SPACE, 3.0f, special = true), BACKSPACE, ENTER)
    )

    private fun mergeAlternates(shifted: String, base: Key): Array<String> {
        val out = ArrayList<String>(5)
        out.add(shifted)
        out.add(base.label)
        base.alternates?.forEach { alt ->
            if (out.size < 5 && alt != shifted && !out.contains(alt)) out.add(alt)
        }
        return out.toTypedArray()
    }

    fun layoutFor(mode: KeyboardMode, shift: ShiftState): List<List<Key>> = when (mode) {
        KeyboardMode.THAI -> if (shift == ShiftState.OFF) THAI else THAI_SHIFT
        KeyboardMode.ENGLISH -> if (shift == ShiftState.OFF) ENGLISH else ENGLISH_SHIFT
        KeyboardMode.NUMBERS -> NUMBERS
        KeyboardMode.SYMBOLS -> SYMBOLS
    }
}
