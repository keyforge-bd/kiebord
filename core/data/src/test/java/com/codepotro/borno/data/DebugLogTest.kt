package com.codepotro.borno.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DebugLogTest {

    @Test
    fun `consecutive repeats collapse with count, timestamp ignored`() {
        val raw = """
            12-11 02:06:10 panel=keyboard translator=false tools=false
            12-11 02:06:11 panel=keyboard translator=false tools=false
            12-11 02:06:12 panel=keyboard translator=false tools=false
            12-11 02:06:13 panel=emoji translator=false tools=false
            12-11 02:06:14 panel=keyboard translator=false tools=false
        """.trimIndent()
        val out = DebugLog.collapseForUpload(raw)
        assertEquals(
            "12-11 02:06:10 panel=keyboard translator=false tools=false (x3)\n" +
                "12-11 02:06:13 panel=emoji translator=false tools=false\n" +
                "12-11 02:06:14 panel=keyboard translator=false tools=false",
            out
        )
    }

    @Test
    fun `crash lines survive and tail cap does not cut mid-line`() {
        val lines = (1..400).map { "12-11 02:06:10 event number $it padding padding" } +
            listOf(
                "12-11 02:07:00 CRASH java.lang.RuntimeException: boom",
                "12-11 02:07:00   at com.example.Foo.bar(Foo.kt:42)"
            )
        val out = DebugLog.collapseForUpload(lines.joinToString("\n"), maxChars = 500)
        assertTrue(out.length <= 500)
        assertTrue(out.contains("CRASH java.lang.RuntimeException: boom"))
        assertTrue(out.endsWith("at com.example.Foo.bar(Foo.kt:42)"))
        assertTrue(out.lineSequence().first().startsWith("12-11 "))
    }

    @Test
    fun `blank lines dropped, empty stays empty`() {
        assertEquals("", DebugLog.collapseForUpload("\n\n"))
        assertEquals(
            "12-11 02:06:10 service onCreate",
            DebugLog.collapseForUpload("\n12-11 02:06:10 service onCreate\n")
        )
    }
}
