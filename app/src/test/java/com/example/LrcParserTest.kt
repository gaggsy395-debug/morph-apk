package com.example

import com.example.data.lyrics.LrcParser
import com.example.domain.models.LyricLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LrcParserTest {

    @Test
    fun parsesStandardAndMultiTimestampLinesIgnoringMetadata() {
        val raw = """
            [ti:Midnight Echo]
            [ar:Test Artist]
            [al:Night Sessions]
            [offset:0]
            [00:05.50]First line here
            [00:12.250][01:02.00]Chorus repeats
            [00:20]No fraction line
            Malformed line without timestamp
            [00:75.00]Invalid seconds ignored
            [00:30.00]
        """.trimIndent()

        val lines = LrcParser.parse(raw)
        assertEquals(4, lines.size)
        assertEquals(LyricLine(5_500L, "First line here"), lines[0])
        assertEquals(LyricLine(12_250L, "Chorus repeats"), lines[1])
        assertEquals(LyricLine(20_000L, "No fraction line"), lines[2])
        assertEquals(LyricLine(62_000L, "Chorus repeats"), lines[3])
    }

    @Test
    fun preservesMultilingualScripts() {
        val raw = """
            [00:01.00]മലയാളം വരികൾ
            [00:04.20]தமிழ் பாடல்
            [00:08.50]日本語の歌詞
        """.trimIndent()

        val lines = LrcParser.parse(raw)
        assertEquals(3, lines.size)
        assertEquals("മലയാളം വരികൾ", lines[0].text)
        assertEquals("தமிழ் பாடல்", lines[1].text)
        assertEquals("日本語の歌詞", lines[2].text)
    }

    @Test
    fun findsActiveLineIndexWithBinarySearch() {
        val lines = listOf(
            LyricLine(5_000L, "One"),
            LyricLine(10_000L, "Two"),
            LyricLine(20_000L, "Three")
        )
        assertEquals(-1, LrcParser.findActiveLineIndex(lines, 0L))
        assertEquals(-1, LrcParser.findActiveLineIndex(lines, 4_999L))
        assertEquals(0, LrcParser.findActiveLineIndex(lines, 5_000L))
        assertEquals(0, LrcParser.findActiveLineIndex(lines, 9_999L))
        assertEquals(1, LrcParser.findActiveLineIndex(lines, 10_000L))
        assertEquals(2, LrcParser.findActiveLineIndex(lines, 25_000L))
        assertEquals(-1, LrcParser.findActiveLineIndex(emptyList(), 5_000L))
    }

    @Test
    fun returnsEmptyForBlankOrNull() {
        assertTrue(LrcParser.parse(null).isEmpty())
        assertTrue(LrcParser.parse("   \n  ").isEmpty())
    }
}
