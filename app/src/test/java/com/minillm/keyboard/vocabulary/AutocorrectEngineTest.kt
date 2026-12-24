package com.minillm.keyboard.vocabulary

import com.minillm.keyboard.engine.AutocorrectEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AutocorrectEngineTest {

    private val english = VocabularyIndex.fromWords(
        listOf("the", "their", "them", "theme", "there", "from", "form", "friend", "receive", "hello", "help", "world", "word", "work"),
        VocabularyLanguage.ENGLISH
    )
    private val thai = VocabularyIndex.fromWords(
        listOf("สวัสดี", "สวัสดีครับ", "สวัสดีค่ะ", "สวย", "สวน", "ไป", "ไปมา", "ผม", "ผมไป"),
        VocabularyLanguage.THAI
    )

    @Test
    fun fixesKnownTyposWithCapitalisation() {
        assertEquals("the", AutocorrectEngine.autoCorrectEnglish("teh", english))
        assertEquals("The", AutocorrectEngine.autoCorrectEnglish("Teh", english))
        assertEquals("THE", AutocorrectEngine.autoCorrectEnglish("TEH", english))
        assertEquals("I'm", AutocorrectEngine.autoCorrectEnglish("im", english))
        assertEquals("don't", AutocorrectEngine.autoCorrectEnglish("dont", english))
        assertNull(AutocorrectEngine.autoCorrectEnglish("the", english))
        assertNull(AutocorrectEngine.autoCorrectEnglish("hello", english))
        assertNull(AutocorrectEngine.autoCorrectEnglish("", english))
        assertNull(AutocorrectEngine.autoCorrectEnglish("a", english))
    }

    @Test
    fun worksWithoutDictionaryForKnownTypos() {
        assertEquals("because", AutocorrectEngine.autoCorrectEnglish("becuase", null))
        assertNull(AutocorrectEngine.autoCorrectEnglish("freind", null))
    }

    @Test
    fun transpositionUsesDictionary() {
        assertEquals("friend", AutocorrectEngine.autoCorrectEnglish("freind", english))
        assertEquals("from", AutocorrectEngine.autoCorrectEnglish("from", english))
        assertNull(AutocorrectEngine.autoCorrectEnglish("form", english))
        assertNull(AutocorrectEngine.autoCorrectEnglish("world", english))
    }

    @Test
    fun englishSuggestionsIncludeTypoAndCompletions() {
        val typo = AutocorrectEngine.englishSuggestions("teh", 5, english)
        assertEquals("the", typo.first())
        val prefix = AutocorrectEngine.englishSuggestions("th", 5, english)
        assertEquals(5, prefix.size)
        assertTrue(prefix.contains("the"))
        assertTrue(prefix.all { it.lowercase().startsWith("th") })
        val capitalised = AutocorrectEngine.englishSuggestions("Th", 5, english)
        assertTrue(capitalised.contains("The"))
        assertTrue(AutocorrectEngine.englishSuggestions("", 5, english).isEmpty())
        assertEquals(listOf("the"), AutocorrectEngine.englishSuggestions("teh", 5, null))
        assertTrue(AutocorrectEngine.englishSuggestions("th", 5, null).isEmpty())
    }

    @Test
    fun thaiTokenMatchingFindsLongestDictionarySuffix() {
        assertEquals("สวัสดี", AutocorrectEngine.thaiMatchToken("สวัสดี", thai))
        assertEquals("สวัสดีครับ", AutocorrectEngine.thaiMatchToken("เขาสวัสดีครับ", thai))
        assertEquals("ไป", AutocorrectEngine.thaiMatchToken("เขาไป", thai))
        assertEquals("ผมไป", AutocorrectEngine.thaiMatchToken("ผมไป", thai))
        assertEquals("สวย", AutocorrectEngine.thaiMatchToken("าสวย", thai))
        assertEquals("", AutocorrectEngine.thaiMatchToken("xyz", thai))
        assertEquals("", AutocorrectEngine.thaiMatchToken("", thai))
        assertEquals("", AutocorrectEngine.thaiMatchToken("สวัสดี", null))
    }

    @Test
    fun thaiSuggestionsArePrefixMatchesFromTheDictionary() {
        assertEquals(
            listOf("สวัสดี", "สวัสดีครับ", "สวัสดีค่ะ"),
            AutocorrectEngine.thaiSuggestions("สวัสดี", 5, thai)
        )
        assertTrue(AutocorrectEngine.thaiSuggestions("ไม่พบ", 5, thai).isEmpty())
        assertTrue(AutocorrectEngine.thaiSuggestions("", 5, thai).isEmpty())
    }
}
