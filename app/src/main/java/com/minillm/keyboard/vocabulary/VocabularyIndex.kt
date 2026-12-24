package com.minillm.keyboard.vocabulary

/**
 * Immutable, thread-safe prefix index over a deduplicated, sorted word array.
 *
 * Lookup is O(log n) binary search followed by a linear scan of the matching
 * prefix range, which keeps memory small (one String per word) and makes
 * suggestion lookups allocation-light. Instances are published via a volatile
 * field, so readers never block.
 */
class VocabularyIndex private constructor(
    private val words: Array<String>,
    @JvmField val language: VocabularyLanguage
) {
    val size: Int get() = words.size
    val isEmpty: Boolean get() = words.isEmpty()

    /** Exact dictionary lookup. */
    fun contains(word: String): Boolean = binarySearch(word) >= 0

    /** True when at least one dictionary word starts with [prefix]. Runs in O(log n). */
    fun hasPrefix(prefix: String): Boolean {
        if (prefix.isEmpty() || words.isEmpty()) return false
        val idx = binarySearch(prefix)
        if (idx >= 0) return true
        val insertion = -idx - 1
        return insertion < words.size && words[insertion].startsWith(prefix)
    }

    /** Up to [limit] words that start with [prefix], in lexicographic order. */
    fun suggestions(prefix: String, limit: Int): List<String> {
        if (prefix.isEmpty() || limit <= 0 || words.isEmpty()) return emptyList()
        var idx = binarySearch(prefix)
        if (idx < 0) idx = -idx - 1
        val out = ArrayList<String>(minOf(limit, 8))
        var i = idx
        while (i < words.size && out.size < limit) {
            val word = words[i]
            if (!word.startsWith(prefix)) break
            out.add(word)
            i++
        }
        return out
    }

    /** First word equal to or greater than [key]. */
    fun lowerBound(key: String): Int {
        var lo = 0
        var hi = words.size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (words[mid] < key) lo = mid + 1 else hi = mid
        }
        return lo
    }

    private fun binarySearch(key: String): Int {
        var lo = 0
        var hi = words.size - 1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            val cmp = words[mid].compareTo(key)
            if (cmp < 0) lo = mid + 1 else if (cmp > 0) hi = mid - 1 else return mid
        }
        return -(lo + 1)
    }

    companion object {
        val EMPTY_TH = VocabularyIndex(emptyArray(), VocabularyLanguage.THAI)
        val EMPTY_EN = VocabularyIndex(emptyArray(), VocabularyLanguage.ENGLISH)

        fun empty(language: VocabularyLanguage): VocabularyIndex =
            if (language == VocabularyLanguage.THAI) EMPTY_TH else EMPTY_EN

        /**
         * Build an index from raw lines: UTF-8 text, one word per line.
         * Empty lines, lines starting with '#' and duplicates are removed.
         */
        fun fromLines(lines: Sequence<String>, language: VocabularyLanguage, maxWordLength: Int = 48): VocabularyIndex {
            val unique = HashSet<String>(1024)
            for (raw in lines) {
                val word = sanitize(raw, maxWordLength)
                if (word.isNotEmpty()) unique.add(word)
            }
            if (unique.isEmpty()) return empty(language)
            val sorted = unique.toTypedArray()
            sorted.sort()
            return VocabularyIndex(sorted, language)
        }

        fun fromWords(words: Collection<String>, language: VocabularyLanguage, maxWordLength: Int = 48): VocabularyIndex {
            val unique = HashSet<String>(words.size * 2)
            for (raw in words) {
                val word = sanitize(raw, maxWordLength)
                if (word.isNotEmpty()) unique.add(word)
            }
            if (unique.isEmpty()) return empty(language)
            val sorted = unique.toTypedArray()
            sorted.sort()
            return VocabularyIndex(sorted, language)
        }

        private fun sanitize(raw: String, maxWordLength: Int): String {
            val word = raw.trim()
            if (word.isEmpty() || word[0] == '#') return ""
            // Strip a UTF-8 BOM that may appear on the first line.
            val cleaned = if (word[0] == '\uFEFF') word.substring(1).trim() else word
            if (cleaned.isEmpty()) return ""
            val count = cleaned.codePointCount(0, cleaned.length)
            if (count > maxWordLength) return ""
            // Drop control characters, keep printable text and marks.
            for (i in cleaned.indices) {
                val c = cleaned[i]
                if (c.code < 0x20 || c.code == 0x7F) return ""
            }
            return cleaned
        }
    }
}
