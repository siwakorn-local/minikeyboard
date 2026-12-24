package com.minillm.keyboard.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ThaiTextEngineTest {

    @Test
    fun classifiesThaiCharacters() {
        assertTrue(ThaiTextEngine.isThaiCombiningMark(0x0E31))
        assertTrue(ThaiTextEngine.isThaiCombiningMark(0x0E34))
        assertTrue(ThaiTextEngine.isThaiCombiningMark(0x0E48))
        assertTrue(ThaiTextEngine.isThaiCombiningMark(0x0E47))
        assertFalse(ThaiTextEngine.isThaiCombiningMark(0x0E01))
        assertFalse(ThaiTextEngine.isThaiCombiningMark(0x0E32))
        assertTrue(ThaiTextEngine.isThaiConsonant(0x0E01))
        assertTrue(ThaiTextEngine.isThaiLeadingVowel(0x0E40))
        assertFalse(ThaiTextEngine.isThaiLeadingVowel(0x0E01))
        assertTrue(ThaiTextEngine.isThaiToneMark(0x0E48))
        assertFalse(ThaiTextEngine.isThaiToneMark(0x0E31))
    }

    @Test
    fun markOrderingPutsVowelBeforeTone() {
        assertEquals("ั่", ThaiTextEngine.sortMarks("่ั"))
        assertEquals("ิ่", ThaiTextEngine.sortMarks("่ิ"))
        assertEquals("ุ๊", ThaiTextEngine.sortMarks("ุ๊"))
        assertEquals("ื้", ThaiTextEngine.sortMarks("ื้"))
        assertEquals("ั่", ThaiTextEngine.sortMarks("ั่"))
    }

    @Test
    fun pendingToneIsRewrittenWhenVowelArrives() {
        val edit = ThaiTextEngine.planMarkInsertion("ก่", 0x0E31)
        assertNotNull(edit)
        assertEquals(1, edit!!.deleteCount)
        assertEquals("ั่", edit.insertText)

        assertNull(ThaiTextEngine.planMarkInsertion("กิ", 0x0E48))
        assertNull(ThaiTextEngine.planMarkInsertion("ก", 0x0E48))
        assertNull(ThaiTextEngine.planMarkInsertion("", 0x0E48))
        assertNull(ThaiTextEngine.planMarkInsertion("a", 0x0E48))
        assertNull(ThaiTextEngine.planMarkInsertion("ก่", 0x0E01))
    }

    @Test
    fun clusterBackspaceHandlesThaiMarks() {
        assertEquals(3, ThaiTextEngine.lastClusterLength("กิ่"))
        assertEquals(2, ThaiTextEngine.lastClusterLength("ก่"))
        assertEquals(1, ThaiTextEngine.lastClusterLength("เก้า"))
        assertEquals(1, ThaiTextEngine.lastClusterLength("ไป"))
        assertEquals(0, ThaiTextEngine.lastClusterLength(""))
        assertEquals(1, ThaiTextEngine.lastClusterLength("เก"))
    }

    @Test
    fun clusterBackspaceHandlesSurrogatesEmojiAndZwj() {
        assertEquals(1, ThaiTextEngine.lastClusterLength("a"))
        val thumbs = "👍🏽"
        assertEquals(thumbs.length, ThaiTextEngine.lastClusterLength("ok$thumbs"))
        val family = "👨‍👩‍👧"
        assertEquals(family.length, ThaiTextEngine.lastClusterLength("hi $family"))
        val flag = "🇹🇭"
        assertEquals(flag.length, ThaiTextEngine.lastClusterLength("x$flag"))
        assertEquals(2, ThaiTextEngine.lastClusterLength("ab\r\n"))
        assertEquals(3, ThaiTextEngine.lastClusterLength("aกิ่"))
    }

    @Test
    fun trailingTokensForThaiAndEnglish() {
        assertEquals("สวัสดี", ThaiTextEngine.trailingToken("ผม สวัสดี", true))
        assertEquals("กิ่", ThaiTextEngine.trailingToken("กิ่", true))
        assertEquals("World", ThaiTextEngine.trailingToken("Hello World", false))
        assertEquals("", ThaiTextEngine.trailingToken("Hello ", false))
        assertEquals("don't", ThaiTextEngine.trailingToken("I don't", false))
        assertEquals("ผมไป", ThaiTextEngine.trailingToken("ผมไป", true))
        assertEquals("", ThaiTextEngine.trailingToken("", true))
        assertEquals("abc", ThaiTextEngine.trailingToken("abc", true))
    }

    @Test
    fun codePointCountAndNormalisation() {
        assertEquals(3, ThaiTextEngine.codePointCount("กิ่"))
        assertEquals(2, ThaiTextEngine.codePointCount("ก😀"))
        assertEquals("ก", ThaiTextEngine.normalizeWord("\uFEFF ก\u200B "))
        assertEquals("", ThaiTextEngine.normalizeWord("   "))
    }
}
