package com.minillm.keyboard.engine

/**
 * Unicode-aware helpers for Thai text.
 *
 * Everything works on Unicode code points (not raw UTF-16 units), so surrogate
 * pairs, combining marks and Thai mark ordering are handled correctly.
 */
object ThaiTextEngine {

    const val SARA_AM = 0x0E33
    const val MAI_HAN_AKAT = 0x0E31

    /** A planned edit when a combining mark must be re-ordered into canonical Thai order. */
    class MarkEdit(@JvmField val deleteCount: Int, @JvmField val insertText: String)

    fun isThaiConsonant(cp: Int): Boolean = cp in 0x0E01..0x0E2E

    fun isThaiLeadingVowel(cp: Int): Boolean = cp in 0x0E40..0x0E44

    fun isThaiFollowingVowel(cp: Int): Boolean = cp in 0x0E30..0x0E3A

    /** Thai combining marks: above/below vowels, phinthu, tone marks, karan, nikhahit, maitaikhu. */
    fun isThaiCombiningMark(cp: Int): Boolean =
        cp == 0x0E31 || cp in 0x0E34..0x0E3A || cp in 0x0E47..0x0E4E

    fun isThaiDigit(cp: Int): Boolean = cp in 0x0E50..0x0E59

    fun isThaiToneMark(cp: Int): Boolean = cp in 0x0E48..0x0E4B

    /** Characters that can be part of a Thai word token (letters, vowels and marks). */
    fun isThaiWordChar(cp: Int): Boolean =
        cp in 0x0E01..0x0E3A || cp in 0x0E40..0x0E4E

    fun isEnglishWordChar(cp: Int): Boolean =
        cp in 0x41..0x5A || cp in 0x61..0x7A || cp == 0x27

    /**
     * Canonical ordering rank (WTT-style) for Thai marks that follow a base consonant:
     * above/below vowels -> tone marks -> karan -> nikhahit -> maitaikhu -> thanthakhat.
     */
    fun markRank(cp: Int): Int = when (cp) {
        0x0E31, 0x0E34, 0x0E35, 0x0E36, 0x0E37, 0x0E38, 0x0E39, 0x0E3A -> 1
        0x0E48, 0x0E49, 0x0E4A, 0x0E4B -> 2
        0x0E4C -> 3
        0x0E4D -> 4
        0x0E47 -> 5
        0x0E4E -> 6
        else -> 7
    }

    /** Stable sort of a run of Thai combining marks into canonical display order. */
    fun sortMarks(marks: String): String {
        if (marks.length < 2) return marks
        val chars = marks.toCharArray()
        for (i in 1 until chars.size) {
            val c = chars[i]
            val rank = markRank(c.code)
            var j = i - 1
            while (j >= 0 && markRank(chars[j].code) > rank) {
                chars[j + 1] = chars[j]
                j--
            }
            chars[j + 1] = c
        }
        return String(chars)
    }

    /**
     * Decide how to insert a Thai combining mark so that marks stay in canonical order.
     * Returns null when simply committing the mark at the cursor is already correct.
     */
    fun planMarkInsertion(textBefore: CharSequence, markCodePoint: Int): MarkEdit? {
        if (!isThaiCombiningMark(markCodePoint)) return null
        val end = textBefore.length
        if (end == 0) return null
        var marksStart = end
        while (marksStart > 0) {
            val cp = Character.codePointBefore(textBefore, marksStart)
            if (isThaiCombiningMark(cp)) {
                marksStart -= Character.charCount(cp)
            } else {
                break
            }
        }
        if (marksStart == end) return null // no trailing marks: plain append is fine
        if (marksStart == 0) return null
        val base = Character.codePointBefore(textBefore, marksStart)
        if (!isThaiConsonant(base)) return null

        val existing = textBefore.subSequence(marksStart, end).toString()
        val combined = existing + String(Character.toChars(markCodePoint))
        val sorted = sortMarks(combined)
        if (sorted == combined) return null
        return MarkEdit(existing.length, sorted)
    }

    /** True for code points that extend a grapheme cluster (marks, variation selectors, ZWJ, emoji modifiers). */
    fun isExtender(cp: Int): Boolean {
        if (isThaiCombiningMark(cp)) return true
        if (cp in 0xFE00..0xFE0F) return true
        if (cp == 0x200D) return true
        if (cp in 0x1F3FB..0x1F3FF) return true
        if (cp == 0x20E3) return true
        return when (Character.getType(cp)) {
            Character.NON_SPACING_MARK.toInt(),
            Character.ENCLOSING_MARK.toInt(),
            Character.COMBINING_SPACING_MARK.toInt() -> true
            else -> false
        }
    }

    private fun isRegionalIndicator(cp: Int): Boolean = cp in 0x1F1E6..0x1F1FF

    /**
     * Start index (UTF-16) of the last user-perceived character cluster in [text] ending at [end].
     * A cluster is a base code point plus following combining marks / extenders, joined by ZWJ.
     * Regional indicator pairs (flags) and CRLF are kept together.
     */
    fun lastClusterStart(text: CharSequence, end: Int = text.length): Int {
        if (end <= 0) return 0
        var i = end
        var regionalCount = 0
        while (i > 0) {
            val cp = Character.codePointBefore(text, i)
            val len = Character.charCount(cp)
            val start = i - len
            if (isExtender(cp)) {
                i = start
                continue
            }
            if (isRegionalIndicator(cp)) {
                regionalCount++
                i = start
                if (regionalCount == 2) break
                continue
            }
            if (cp == 0x0A && start > 0 && text[start - 1] == '\r') {
                // CRLF counts as one cluster
                i = start
                continue
            }
            if (regionalCount == 1) {
                // Lone regional indicator: include it as the base of this cluster.
                break
            }
            // Plain base code point.
            i = start
            // A base preceded by ZWJ belongs to the same (emoji ZWJ) cluster.
            if (i > 0 && Character.codePointBefore(text, i) == 0x200D) continue
            break
        }
        return i
    }

    /** UTF-16 length of the last grapheme cluster, e.g. for deleteSurroundingText. */
    fun lastClusterLength(text: CharSequence): Int = text.length - lastClusterStart(text)

    /** Start index of the trailing word token (Thai or English). */
    fun trailingTokenStart(text: CharSequence, thai: Boolean): Int {
        var i = text.length
        while (i > 0) {
            val cp = Character.codePointBefore(text, i)
            val ok = if (thai) isThaiWordChar(cp) else isEnglishWordChar(cp)
            if (!ok) break
            i -= Character.charCount(cp)
        }
        return i
    }

    fun trailingToken(text: CharSequence, thai: Boolean): String {
        val start = trailingTokenStart(text, thai)
        if (start >= text.length) return ""
        return text.subSequence(start, text.length).toString()
    }

    /** Count code points in a string (not UTF-16 units). */
    fun codePointCount(text: CharSequence): Int = Character.codePointCount(text, 0, text.length)

    /** Normalize a Thai word for dictionary comparison without changing its meaning. */
    fun normalizeWord(word: String): String {
        val trimmed = word.trim()
        if (trimmed.isEmpty()) return ""
        val sb = StringBuilder(trimmed.length)
        var i = 0
        while (i < trimmed.length) {
            val cp = Character.codePointAt(trimmed, i)
            // Strip zero-width characters that sometimes sneak into word lists.
            if (cp != 0x200B && cp != 0xFEFF && cp != 0x200E && cp != 0x200F) {
                sb.appendCodePoint(cp)
            }
            i += Character.charCount(cp)
        }
        return sb.toString().trim()
    }
}
