package com.minillm.keyboard.vocabulary

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VocabularyIndexTest {

    @Test
    fun removesEmptyCommentsAndDuplicates() {
        val index = VocabularyIndex.fromLines(
            sequenceOf("", "  ", "# comment", " ก ", "ก", "ข", "ข", "ๆ", "\uFEFFผม"),
            VocabularyLanguage.THAI
        )
        assertEquals(4, index.size)
        assertTrue(index.contains("ก"))
        assertTrue(index.contains("ข"))
        assertTrue(index.contains("ๆ"))
        assertTrue(index.contains("ผม"))
        assertFalse(index.contains("comment"))
        assertFalse(index.contains(""))
        assertFalse(index.contains("# comment"))
    }

    @Test
    fun thaiPrefixLookupIsUtf8Safe() {
        val index = VocabularyIndex.fromWords(
            listOf("สวัสดี", "สวัสดีครับ", "สวัสดีค่ะ", "สวย", "สวน", "ส้ม", "ไป", "ไปมา"),
            VocabularyLanguage.THAI
        )
        assertEquals(8, index.size)
        assertEquals(
            listOf("สวัสดี", "สวัสดีครับ", "สวัสดีค่ะ"),
            index.suggestions("สวัสดี", 5)
        )
        assertEquals(listOf("สวน"), index.suggestions("ส", 1))
        val all = index.suggestions("ส", 10)
        assertEquals(6, all.size)
        assertTrue(all.all { it.startsWith("ส") })
        assertTrue(index.hasPrefix("สว"))
        assertFalse(index.hasPrefix("สวx"))
        assertFalse(index.hasPrefix(""))
        assertEquals(listOf("ไป", "ไปมา"), index.suggestions("ไป", 5))
    }

    @Test
    fun suggestionsRespectLimitAndOrdering() {
        val index = VocabularyIndex.fromWords(
            listOf("apple", "apply", "application", "app", "banana", "band"),
            VocabularyLanguage.ENGLISH
        )
        assertEquals(listOf("app", "apple", "application", "apply"), index.suggestions("app", 5))
        assertEquals(listOf("app", "apple"), index.suggestions("app", 2))
        assertTrue(index.suggestions("xyz", 5).isEmpty())
        assertEquals(listOf("banana", "band"), index.suggestions("ban", 5))
        assertEquals(0, index.suggestions("app", 0).size)
    }

    @Test
    fun emptyIndexIsSafe() {
        val empty = VocabularyIndex.empty(VocabularyLanguage.ENGLISH)
        assertTrue(empty.isEmpty)
        assertEquals(0, empty.size)
        assertFalse(empty.hasPrefix("a"))
        assertFalse(empty.contains("a"))
        assertTrue(empty.suggestions("a", 5).isEmpty())
        assertEquals(0, empty.lowerBound("a"))
    }

    @Test
    fun overlongAndControlWordsAreRejected() {
        val index = VocabularyIndex.fromWords(
            listOf("ok", "bad\u0001word", "a".repeat(100)),
            VocabularyLanguage.ENGLISH,
            maxWordLength = 48
        )
        assertEquals(1, index.size)
        assertTrue(index.contains("ok"))
    }
}
