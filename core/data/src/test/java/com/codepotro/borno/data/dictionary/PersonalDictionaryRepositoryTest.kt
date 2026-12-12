package com.codepotro.borno.data.dictionary

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets

class PersonalDictionaryRepositoryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun testAddAndQueryExactShortcut() {
        val repo = PersonalDictionaryRepository(tempFolder.root)

        // Add Bengali shortcut: asm -> আসসালামু আলাইকুম
        val bnEntry = repo.addOrUpdate(
            word = "আসসালামু আলাইকুম",
            shortcut = "asm",
            language = PersonalDictionaryEntry.LANG_BN
        )

        // Query with matching language
        val bnMatches = repo.getShortcutMatches("asm", "bn")
        assertEquals(1, bnMatches.size)
        assertEquals("আসসালামু আলাইকুম", bnMatches[0].word)

        // Query with English layout -> shouldn't match bn-only entry
        val enMatches = repo.getShortcutMatches("asm", "en")
        assertTrue(enMatches.isEmpty())

        // Query with "all" layout
        val allMatches = repo.getShortcutMatches("asm", "all")
        assertEquals(1, allMatches.size)
    }

    @Test
    fun testUniversalAllLanguagesShortcut() {
        val repo = PersonalDictionaryRepository(tempFolder.root)

        // Universal shortcut (All languages)
        repo.addOrUpdate(
            word = "আসসালামু আলাইকুম",
            shortcut = "asm",
            language = PersonalDictionaryEntry.LANG_ALL
        )

        // Universal shortcut matches in both bn and en layouts
        val bnMatches = repo.getShortcutMatches("asm", "bn")
        assertEquals(1, bnMatches.size)
        assertEquals("আসসালামু আলাইকুম", bnMatches[0].word)

        val enMatches = repo.getShortcutMatches("asm", "en")
        assertEquals(1, enMatches.size)
        assertEquals("আসসালামু আলাইকুম", enMatches[0].word)

        // Word prefix lookup with "all" language for English layout
        repo.addOrUpdate(word = "UniversalWord", shortcut = null, language = PersonalDictionaryEntry.LANG_ALL)
        val enPrefixMatches = repo.getPrefixMatches("Univ", "en")
        assertEquals(1, enPrefixMatches.size)
        assertEquals("UniversalWord", enPrefixMatches[0].word)
    }

    @Test
    fun testPrefixMatches() {
        val repo = PersonalDictionaryRepository(tempFolder.root)

        repo.addOrUpdate(word = "আসসালামু আলাইকুম", shortcut = "asm", language = "all")
        repo.addOrUpdate(word = "আমাদের বিদ্যালয়", shortcut = null, language = "bn")
        repo.addOrUpdate(word = "Antigravity", shortcut = "ag", language = "en")
        repo.addOrUpdate(word = "Hello World Extra", shortcut = "helloworld", language = "en")

        // 1. Shorter shortcuts (length 2-4) require full shortcut typing:
        // Typing "a" or "as" must NOT trigger "asm"
        val prefixSingleChar = repo.getPrefixMatches("a", "bn")
        assertFalse(prefixSingleChar.any { it.word == "আসসালামু আলাইকুম" })

        val prefixPartial = repo.getPrefixMatches("as", "bn")
        assertFalse(prefixPartial.any { it.word == "আসসালামু আলাইকুম" })

        // Typing full shortcut "asm" triggers it
        val fullShortcut = repo.getPrefixMatches("asm", "bn")
        assertTrue(fullShortcut.any { it.word == "আসসালামু আলাইকুম" })

        // 2. Word prefix lookup "আম" -> suggests আমাদের বিদ্যালয়
        val prefixWord = repo.getPrefixMatches("আম", "bn")
        assertTrue(prefixWord.any { it.word == "আমাদের বিদ্যালয়" })

        // 3. English word prefix "Anti" -> suggests Antigravity
        val prefixEn = repo.getPrefixMatches("Anti", "en")
        assertTrue(prefixEn.any { it.word == "Antigravity" })

        // 4. Longer shortcuts (> 4 chars): typing 4+ characters matches as prefix
        val prefixLong = repo.getPrefixMatches("hell", "en")
        assertTrue(prefixLong.any { it.word == "Hello World Extra" })
    }

    @Test
    fun testUpdateAndDelete() {
        val repo = PersonalDictionaryRepository(tempFolder.root)

        val entry = repo.addOrUpdate(word = "Hello", shortcut = "hl", language = "en")
        assertEquals("Hello", repo.getShortcutMatches("hl", "en").first().word)

        // Update word and shortcut
        repo.update(entry.copy(word = "Hello World", shortcut = "hw"))
        assertTrue(repo.getShortcutMatches("hl", "en").isEmpty())
        assertEquals("Hello World", repo.getShortcutMatches("hw", "en").first().word)

        // Delete
        val deleted = repo.delete(entry.id)
        assertTrue(deleted)
        assertTrue(repo.getShortcutMatches("hw", "en").isEmpty())
        assertTrue(repo.getAllEntries().isEmpty())
    }

    @Test
    fun testSearchFiltering() {
        val repo = PersonalDictionaryRepository(tempFolder.root)

        repo.addOrUpdate(word = "আসসালামু আলাইকুম", shortcut = "asm", language = "bn")
        repo.addOrUpdate(word = "শুভ সকাল", shortcut = "ss", language = "bn")
        repo.addOrUpdate(word = "Good Morning", shortcut = "gm", language = "en")
        repo.addOrUpdate(word = "Universal Note", shortcut = "un", language = "all")

        // Search by word query
        val queryResult = repo.searchEntries("শুভ")
        assertEquals(1, queryResult.size)
        assertEquals("শুভ সকাল", queryResult[0].word)

        // Search by shortcut query
        val shortcutResult = repo.searchEntries("gm")
        assertEquals(1, shortcutResult.size)
        assertEquals("Good Morning", shortcutResult[0].word)

        // Filter by language: bn
        val bnOnly = repo.searchEntries("", languageFilter = "bn")
        assertEquals(2, bnOnly.size)

        // Filter by language: en
        val enOnly = repo.searchEntries("", languageFilter = "en")
        assertEquals(1, enOnly.size)

        // Filter by language: all (returns all)
        val all = repo.searchEntries("", languageFilter = "all")
        assertEquals(4, all.size)
    }

    @Test
    fun testExportAndImportJsonRoundTrip() = runBlocking {
        val repo = PersonalDictionaryRepository(tempFolder.root)

        repo.addOrUpdate(word = "আসসালামু আলাইকুম", shortcut = "asm", language = "bn")
        repo.addOrUpdate(word = "On my way", shortcut = "omw", language = "en")
        repo.addOrUpdate(word = "Thank you", shortcut = "ty", language = "all")

        val out = ByteArrayOutputStream()
        val exportResult = repo.exportToJson(out)
        assertTrue(exportResult.isSuccess)
        assertEquals(3, exportResult.getOrNull())

        // Create new clean repository in a second folder
        val folder2 = tempFolder.newFolder("repo2")
        val repo2 = PersonalDictionaryRepository(folder2)
        assertTrue(repo2.getAllEntries().isEmpty())

        // Import the exported stream into repo2
        val inStream = ByteArrayInputStream(out.toByteArray())
        val importResult = repo2.importFromJson(inStream)
        assertTrue(importResult.isSuccess)

        val res = importResult.getOrNull()!!
        assertEquals(3, res.totalFound)
        assertEquals(3, res.importedCount)
        assertEquals(0, res.skippedDuplicates)

        val entries = repo2.getAllEntries()
        assertEquals(3, entries.size)
        assertTrue(entries.any { it.word == "আসসালামু আলাইকুম" && it.shortcut == "asm" && it.language == "bn" })
        assertTrue(entries.any { it.word == "On my way" && it.shortcut == "omw" && it.language == "en" })
        assertTrue(entries.any { it.word == "Thank you" && it.shortcut == "ty" && it.language == "all" })

        // Re-importing same stream without replaceExisting should skip duplicates
        val inStream2 = ByteArrayInputStream(out.toByteArray())
        val importResult2 = repo2.importFromJson(inStream2, replaceExisting = false)
        val res2 = importResult2.getOrNull()!!
        assertEquals(3, res2.totalFound)
        assertEquals(0, res2.importedCount)
        assertEquals(3, res2.skippedDuplicates)
    }

    @Test
    fun testImportTsvFormat() = runBlocking {
        val repo = PersonalDictionaryRepository(tempFolder.root)

        val tsv = """
            আসসালামু আলাইকুম	asm	bn
            On my way	omw	en
            Cheers	ch	all
        """.trimIndent()

        val inStream = ByteArrayInputStream(tsv.toByteArray(StandardCharsets.UTF_8))
        val importResult = repo.importFromJson(inStream)
        assertTrue(importResult.isSuccess)

        val res = importResult.getOrNull()!!
        assertEquals(3, res.totalFound)
        assertEquals(3, res.importedCount)

        val entries = repo.getAllEntries()
        assertEquals(3, entries.size)
        assertEquals(1, repo.getShortcutMatches("asm", "bn").size)
        assertEquals(1, repo.getShortcutMatches("omw", "en").size)
    }

    @Test
    fun testExportToBornopdbFormatFields() = runBlocking {
        val repo = PersonalDictionaryRepository(tempFolder.root)
        repo.addOrUpdate(word = "আসসালামু আলাইকুম", shortcut = "asm", language = "bn")
        repo.addOrUpdate(word = "Good day", shortcut = "gd", language = "en")

        val out = ByteArrayOutputStream()
        val result = repo.exportToBornopdb(out)
        assertTrue(result.isSuccess)
        assertEquals(2, result.getOrNull())

        val jsonStr = out.toString(StandardCharsets.UTF_8.name())
        val root = Json.parseToJsonElement(jsonStr) as JsonObject
        assertEquals("bornopdb", root["format"]?.jsonPrimitive?.content)
        assertEquals(1, root["schemaVersion"]?.jsonPrimitive?.int)
        assertEquals("personal_dictionary", root["type"]?.jsonPrimitive?.content)
        assertEquals("kiebord", root["generator"]?.jsonPrimitive?.content)
        assertEquals(2, root["count"]?.jsonPrimitive?.int)
        assertNotNull(root["db"])
        assertNotNull(root["entries"])
    }

    @Test
    fun testImportSelectiveBackupBundle() = runBlocking {
        val repo = PersonalDictionaryRepository(tempFolder.root)

        val bundleJson = """
            {
              "bundleFormat": "bornobackup",
              "bundleVersion": 1,
              "exportedAt": 1730821234567,
              "modules": {
                "personal_dictionary": {
                  "format": "bornopdb",
                  "schemaVersion": 1,
                  "type": "personal_dictionary",
                  "generator": "kiebord",
                  "count": 2,
                  "db": {
                    "version": 1,
                    "data": [
                      { "word": "ব্যান্ডেল", "shortcut": "bdl", "language": "bn" },
                      { "word": "Bundled Word", "shortcut": "bw", "language": "en" }
                    ]
                  }
                },
                "clipboard": {
                  "db": { "version": 6, "data": [] }
                }
              }
            }
        """.trimIndent()

        val inStream = ByteArrayInputStream(bundleJson.toByteArray(StandardCharsets.UTF_8))
        val result = repo.importFromJson(inStream)
        assertTrue(result.isSuccess)

        val importRes = result.getOrNull()!!
        assertEquals(2, importRes.totalFound)
        assertEquals(2, importRes.importedCount)

        assertEquals("ব্যান্ডেল", repo.getShortcutMatches("bdl", "bn").first().word)
        assertEquals("Bundled Word", repo.getShortcutMatches("bw", "en").first().word)
    }

    @Test
    fun testImportLegacyJsonFormat() = runBlocking {
        val repo = PersonalDictionaryRepository(tempFolder.root)

        val legacyJson = """
            {
              "version": 1,
              "exportTime": 1730000000000,
              "entries": [
                { "word": "Legacy Item", "shortcut": "leg", "language": "en" }
              ]
            }
        """.trimIndent()

        val inStream = ByteArrayInputStream(legacyJson.toByteArray(StandardCharsets.UTF_8))
        val result = repo.importFromJson(inStream)
        assertTrue(result.isSuccess)
        assertEquals(1, result.getOrNull()!!.importedCount)
        assertEquals("Legacy Item", repo.getShortcutMatches("leg", "en").first().word)
    }

    @Test
    fun testImportSkipsOverlongWord() = runBlocking {
        val repo = PersonalDictionaryRepository(tempFolder.root)
        val huge = "x".repeat(5000)
        val tsv = "$huge\thuge\ten\nhello\thi\ten\n"
        val result = repo.importFromJson(ByteArrayInputStream(tsv.toByteArray(StandardCharsets.UTF_8)))
        assertTrue(result.isSuccess)
        assertEquals(1, result.getOrThrow().importedCount)
        assertTrue(repo.getShortcutMatches("huge", "en").isEmpty())
        assertEquals(1, repo.getShortcutMatches("hi", "en").size)
    }

    @Test
    fun testImportSkipsOverlongLanguage() = runBlocking {
        val repo = PersonalDictionaryRepository(tempFolder.root)
        val hugeLang = "x".repeat(5000)
        val tsv = "hello\thi\t$hugeLang\nworld\two\ten\n"
        val result = repo.importFromJson(ByteArrayInputStream(tsv.toByteArray(StandardCharsets.UTF_8)))
        assertTrue(result.isSuccess)
        assertEquals(1, result.getOrThrow().importedCount)
        assertEquals(1, repo.getShortcutMatches("wo", "en").size)
    }

    @Test
    fun testOwnExportRoundTripOver10kEntries() = runBlocking {
        // Own backup writes every entry twice (db.data + entries);
        // the pre-parse "word"-key cap used to reject >10k entries,
        // so a 10,001-entry dictionary could not re-import its own
        // export and loaded empty on restart.
        val repo = PersonalDictionaryRepository(tempFolder.newFolder("a"))
        val json = (1..10_001).joinToString(",", "[", "]") {
            "{\"word\":\"w$it\",\"language\":\"en\"}"
        }
        val imported = repo.importFromJson(
            ByteArrayInputStream(json.toByteArray(StandardCharsets.UTF_8))
        )
        assertTrue(imported.isSuccess)
        assertEquals(10_001, imported.getOrThrow().importedCount)

        val out = ByteArrayOutputStream()
        assertTrue(repo.exportToBornopdb(out).isSuccess)

        val repo2 = PersonalDictionaryRepository(tempFolder.newFolder("b"))
        val reimported = repo2.importFromJson(ByteArrayInputStream(out.toByteArray()))
        assertTrue(reimported.isSuccess)
        assertEquals(10_001, reimported.getOrThrow().importedCount)
    }

    @Test
    fun testOverLongPhraseCappedAtAddNotDroppedOnLoad() {
        // Manual add had no cap while load drops >2000 chars:
        // "Word added" then the entry vanished on restart.
        val repo = PersonalDictionaryRepository(tempFolder.root)
        val entry = repo.addOrUpdate(word = "x".repeat(2500), shortcut = "y".repeat(200))
        assertEquals(2000, entry.word.length)
        assertEquals(null, entry.shortcut)
    }

    @Test
    fun testImportRejectsTooManyEntries() = runBlocking {
        val repo = PersonalDictionaryRepository(tempFolder.root)
        val tsv = (1..20_001).joinToString("\n") { "word$it\ts$it\ten" }
        val result = repo.importFromJson(ByteArrayInputStream(tsv.toByteArray(StandardCharsets.UTF_8)))
        assertTrue(result.isFailure)
    }
}
