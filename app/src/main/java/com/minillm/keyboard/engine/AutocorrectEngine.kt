package com.minillm.keyboard.engine

import com.minillm.keyboard.vocabulary.VocabularyIndex
import java.util.Locale

/**
 * Pure, allocation-light suggestion and autocorrect logic. No Android APIs are
 * used here so it can be unit tested on the JVM.
 */
object AutocorrectEngine {

    /** High-frequency English typing mistakes (real corrections, not demo data). */
    private val ENGLISH_TYPOS: Map<String, String> = hashMapOf(
        "teh" to "the", "hte" to "the", "adn" to "and", "nad" to "and", "taht" to "that",
        "thta" to "that", "waht" to "what", "whst" to "what", "yuo" to "you", "yuor" to "your",
        "fo" to "of", "ot" to "to", "thier" to "their", "recieve" to "receive", "beleive" to "believe",
        "seperate" to "separate", "definately" to "definitely", "occured" to "occurred",
        "untill" to "until", "wich" to "which", "becuase" to "because", "beacuse" to "because",
        "freind" to "friend", "wierd" to "weird", "acheive" to "achieve", "tommorow" to "tomorrow",
        "tommorrow" to "tomorrow", "alot" to "a lot", "dont" to "don't", "cant" to "can't",
        "wont" to "won't", "im" to "I'm", "ive" to "I've", "doesnt" to "doesn't", "didnt" to "didn't",
        "isnt" to "isn't", "wasnt" to "wasn't", "werent" to "weren't", "couldnt" to "couldn't",
        "shouldnt" to "shouldn't", "wouldnt" to "wouldn't", "havent" to "haven't", "hasnt" to "hasn't",
        "youre" to "you're", "theyre" to "they're", "thats" to "that's", "whats" to "what's",
        "lets" to "let's", "does'nt" to "doesn't", "did'nt" to "didn't", "is'nt" to "isn't",
        "you'r" to "you're", "writting" to "writing", "begining" to "beginning", "comming" to "coming",
        "havng" to "having", "liek" to "like", "knwo" to "know", "nkow" to "know", "goign" to "going",
        "somthing" to "something", "everythign" to "everything", "gratefull" to "grateful",
        "enviroment" to "environment", "goverment" to "government", "neccessary" to "necessary",
        "necesary" to "necessary", "succesful" to "successful", "sucessful" to "successful",
        "accross" to "across", "agressive" to "aggressive", "apparant" to "apparent",
        "basicly" to "basically", "begginer" to "beginner", "calender" to "calendar",
        "catagory" to "category", "changable" to "changeable", "collegue" to "colleague",
        "comittee" to "committee", "concensus" to "consensus", "curiousity" to "curiosity",
        "dilemna" to "dilemma", "embarass" to "embarrass", "existance" to "existence",
        "familar" to "familiar", "finaly" to "finally", "foriegn" to "foreign", "fourty" to "forty",
        "guarentee" to "guarantee", "harrass" to "harass", "immediatly" to "immediately",
        "independant" to "independent", "knowlege" to "knowledge", "liason" to "liaison",
        "maintainance" to "maintenance", "millenium" to "millennium", "noticable" to "noticeable",
        "occassion" to "occasion", "priviledge" to "privilege", "publically" to "publicly",
        "reccomend" to "recommend", "refered" to "referred", "relevent" to "relevant",
        "religous" to "religious", "remeber" to "remember", "resistence" to "resistance",
        "rythm" to "rhythm", "sincerly" to "sincerely", "succedeed" to "succeeded",
        "supercede" to "supersede", "tendancy" to "tendency", "therefor" to "therefore",
        "threshhold" to "threshold", "truely" to "truly", "unneccessary" to "unnecessary",
        "vaccuum" to "vacuum", "vehical" to "vehicle", "whereever" to "wherever"
    )

    /**
     * Thai has no spaces between words, so the text before the cursor is often
     * a whole run of Thai characters. Pick the longest suffix of [run] that is
     * a prefix of at least one dictionary word (the best guess for the word
     * currently being typed). Returns "" when nothing matches.
     */
    fun thaiMatchToken(run: String, index: VocabularyIndex?): String {
        if (run.isEmpty() || index == null || index.isEmpty) return ""
        // Bound the lookback so each lookup stays O(1) dictionary probes.
        var start = 0
        var codePoints = 0
        var scan = run.length
        while (scan > 0 && codePoints < MAX_THAI_LOOKBACK) {
            scan -= Character.charCount(Character.codePointBefore(run, scan))
            codePoints++
        }
        start = scan
        while (start < run.length) {
            val suffix = run.substring(start)
            if (index.hasPrefix(suffix)) return suffix
            start += Character.charCount(Character.codePointAt(run, start))
        }
        return ""
    }

    /** Thai suggestions for an already matched token: prefix matches from the Thai vocabulary. */
    fun thaiSuggestions(prefix: String, limit: Int, index: VocabularyIndex?): List<String> {
        if (prefix.isEmpty() || index == null || index.isEmpty) return emptyList()
        return index.suggestions(prefix, limit)
    }

    private const val MAX_THAI_LOOKBACK = 24

    /**
     * English suggestions: prefix completion from the dictionary, plus a known
     * typo correction placed first when the whole token is a known misspelling.
     */
    fun englishSuggestions(prefix: String, limit: Int, index: VocabularyIndex?): List<String> {
        if (prefix.isEmpty() || limit <= 0) return emptyList()
        val lower = prefix.lowercase(Locale.ROOT)
        val out = ArrayList<String>(limit)
        val typo = ENGLISH_TYPOS[lower]
        if (typo != null && (prefix.length >= 2)) {
            out.add(applyCase(prefix, typo))
        }
        if (index != null && !index.isEmpty) {
            for (word in index.suggestions(lower, limit)) {
                val cased = applyCase(prefix, word)
                if (out.size < limit && out.none { it == cased }) out.add(cased)
            }
        }
        return out
    }

    /**
     * Returns a confident replacement for [token] (typed just before a space or
     * punctuation), or null when no correction should be made.
     */
    fun autoCorrectEnglish(token: String, index: VocabularyIndex?): String? {
        if (token.isEmpty() || token.length > 24) return null
        if (!token.all { it in 'a'..'z' || it in 'A'..'Z' || it == '\'' }) return null
        val lower = token.lowercase(Locale.ROOT)
        if (lower.length < 2) return null

        ENGLISH_TYPOS[lower]?.let { return applyCase(token, it) }

        val dict = index ?: return null
        if (dict.isEmpty || dict.contains(lower)) return null

        // Adjacent transposition ("hte" -> "the", "freind" -> "friend").
        if (lower.length >= 3) {
            val chars = lower.toCharArray()
            for (i in 0 until chars.size - 1) {
                if (chars[i] == chars[i + 1]) continue
                val tmp = chars[i]
                chars[i] = chars[i + 1]
                chars[i + 1] = tmp
                val candidate = String(chars)
                if (dict.contains(candidate)) return applyCase(token, candidate)
                chars[i + 1] = chars[i]
                chars[i] = tmp
            }
        }
        return null
    }

    /** Apply the capitalisation style of [original] to a lowercase correction. */
    private fun applyCase(original: String, corrected: String): String {
        // Corrections that carry their own casing (e.g. "I'm", "a lot") stay as authored.
        if (corrected.any { it.isUpperCase() } || corrected.contains(' ')) return corrected
        if (original.length > 1 && original.all { it.isUpperCase() }) return corrected.uppercase(Locale.ROOT)
        if (original[0].isUpperCase()) {
            return corrected.replaceFirstChar { ch -> ch.uppercaseChar() }
        }
        return corrected
    }
}
