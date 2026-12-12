package com.codepotro.borno.feature.ime.grammar

import org.junit.Assert.assertEquals
import org.junit.Test

class GrammarCheckerTest {

    @Test
    fun `capitalizes sentence starts and standalone i`() {
        assertEquals("Hello world", GrammarChecker.correct("hello world"))
        assertEquals(
            "Hello. How are you? I am fine",
            GrammarChecker.correct("hello. how are you? i am fine")
        )
        assertEquals(
            "\"Hello\" she said",
            GrammarChecker.correct("\"hello\" she said")
        )
        assertEquals(
            "Hello\n\nWorld",
            GrammarChecker.correct("hello\n\nworld")
        )
    }

    @Test
    fun `fixes spacing around punctuation and preserves outer whitespace`() {
        assertEquals(
            "  Hello, world!  ",
            GrammarChecker.correct("  hello   ,world !  ")
        )
        // A Capitalized sentence glued to the previous one is
        // separated; a lowercase continuation (file names,
        // abbreviations) is left as typed.
        assertEquals(
            "Hello. World",
            GrammarChecker.correct("hello.World")
        )
        assertEquals(
            "Open file.txt now",
            GrammarChecker.correct("open file.txt now")
        )
    }

    @Test
    fun `does not add terminal punctuation to fragments`() {
        assertEquals("Hello there", GrammarChecker.correct("hello there"))
        assertEquals("", GrammarChecker.correct(""))
        assertEquals("   ", GrammarChecker.correct("   "))
    }

    @Test
    fun `fixes contractions and verb agreement`() {
        assertEquals(
            "I don't know, but he goes to school",
            GrammarChecker.correct("i dont know ,but he go to school")
        )
        assertEquals(
            "They go and he has a car. She doesn't like it",
            GrammarChecker.correct(
                "they goes and he have a car . she don't like it"
            )
        )
        assertEquals(
            "He did go there yesterday",
            GrammarChecker.correct("he did went there yesterday")
        )
        assertEquals(
            "He is my friend",
            GrammarChecker.correct("him is my friend")
        )
        assertEquals("DON'T GO", GrammarChecker.correct("DONT GO"))
    }

    @Test
    fun `fixes a and an including sound exceptions`() {
        assertEquals(
            "I saw an apple and a book at a university in an hour",
            GrammarChecker.correct(
                "i saw a apple and an book at a university in an hour"
            )
        )
        assertEquals(
            "I have an MBA and a USB",
            GrammarChecker.correct("i have an MBA and a USB")
        )
    }

    @Test
    fun `fixes common phrase mistakes`() {
        assertEquals(
            "I could have done it, you're welcome",
            GrammarChecker.correct("i could of done it , your welcome")
        )
        assertEquals(
            "It's a beautiful day",
            GrammarChecker.correct("its a beautiful day")
        )
        assertEquals(
            "There are many people and there is a dog",
            GrammarChecker.correct(
                "there is many people and there are a dog"
            )
        )
        assertEquals(
            "This is better",
            GrammarChecker.correct("this is more better")
        )
    }

    @Test
    fun `removes doubled words`() {
        assertEquals(
            "The cat is happy",
            GrammarChecker.correct("the the cat is is happy")
        )
        // Legitimate repeats stay.
        assertEquals(
            "I had had enough",
            GrammarChecker.correct("i had had enough")
        )
    }

    @Test
    fun `fixes common misspellings and proper nouns`() {
        assertEquals(
            "The friend doesn't receive grammar lessons on Monday",
            GrammarChecker.correct(
                "teh freind doesnt recieve grammer lessons on monday"
            )
        )
        assertEquals(
            "I speak English and Bangla",
            GrammarChecker.correct("i speak english and bangla")
        )
    }

    @Test
    fun `abbreviations and ellipsis do not start a sentence`() {
        assertEquals(
            "Dr. smith met Mr. rahman. They talked",
            GrammarChecker.correct("dr. smith met mr. rahman. they talked")
        )
        assertEquals(
            "Use fruit, e.g. apples are good",
            GrammarChecker.correct("use fruit, e.g. apples are good")
        )
        assertEquals(
            "Wait... then go",
            GrammarChecker.correct("wait... then go")
        )
    }

    @Test
    fun `bangla spacing doubled words and negative na`() {
        assertEquals(
            "আমি স্কুলে যাব না। তুমি কি যাবে?",
            GrammarChecker.correct("আমি আমি স্কুলে যাবনা । তুমি কি যাবে ?")
        )
        assertEquals(
            "আমি ভালো আছি। তুমি কেমন আছো",
            GrammarChecker.correct("আমি ভালো আছি।তুমি কেমন আছো")
        )
        assertEquals(
            "আমি school এ যাই",
            GrammarChecker.correct("আমি schoolএ যাই")
        )
    }

    @Test
    fun `urls emails and numbers are untouched`() {
        assertEquals(
            "Visit https://example.com/a,b?x=1, or mail me at " +
                "first.last+tag@example.co.uk.",
            GrammarChecker.correct(
                "visit https://example.com/a,b?x=1 , or mail me at " +
                    "first.last+tag@example.co.uk."
            )
        )
        assertEquals(
            "It costs 1,000 taka at 12:30",
            GrammarChecker.correct("it costs 1,000 taka at 12:30")
        )
    }

    @Test
    fun `already correct text is unchanged`() {
        val english = "The quick brown fox jumps over the lazy dog."
        assertEquals(english, GrammarChecker.correct(english))
        val bangla = "আমি স্কুলে যাই। তুমি কেমন আছো?"
        assertEquals(bangla, GrammarChecker.correct(bangla))
        assertEquals("HELLO WORLD", GrammarChecker.correct("HELLO WORLD"))
        assertEquals(
            "If I were you, I would go.",
            GrammarChecker.correct("if i were you, i would go.")
        )
        // Causative "it" + base verb and past-tense "read" are
        // already correct and must not be "fixed".
        assertEquals(
            "Let it go and make it work.",
            GrammarChecker.correct("let it go and make it work.")
        )
        assertEquals(
            "She read the book yesterday.",
            GrammarChecker.correct("she read the book yesterday.")
        )
    }

    @Test
    fun `correction is idempotent`() {
        val samples = listOf(
            "i dont know ,but he go to school",
            "আমি আমি স্কুলে যাবনা । তুমি কি যাবে ?",
            "they goes and he have a apple . she don't like it"
        )
        for (sample in samples) {
            val once = GrammarChecker.correct(sample)
            assertEquals(once, GrammarChecker.correct(once))
        }
    }
    @Test
    fun `changes underline spans with suggestions`() {
        val changes = GrammarChecker.changes(
            "Grammer chack doing.", "Grammar check doing."
        )
        assertEquals(2, changes.size)
        assertEquals("Grammer", changes[0].original)
        assertEquals("Grammar", changes[0].suggestion)
        assertEquals(0, changes[0].start)
        assertEquals(7, changes[0].end)
        assertEquals("chack", changes[1].original)
        assertEquals("check", changes[1].suggestion)
        // No changes, no underlines.
        assertEquals(
            emptyList<GrammarChecker.Change>(),
            GrammarChecker.changes("Hello world", "Hello world")
        )
        // Insertion: empty original at the insertion point.
        val added = GrammarChecker.changes(
            "I going home", "I am going home"
        )
        assertEquals(1, added.size)
        assertEquals("", added[0].original)
        assertEquals("am", added[0].suggestion)
    }

    @Test
    fun `distance guard rejects far word swaps keeps close fixes`() {
        // The reported failure: cloud swapped বাস্থব for a far
        // word; guard restores it, keeps কতা -> কথা.
        assertEquals(
            "বাস্থব কথা",
            GrammarChecker.guardFarWords("বাস্থব কতা", "বাধ্যতামূলক কথা")
        )
        // Close Bangla spelling passes.
        assertEquals(
            "বাস্তব কথা",
            GrammarChecker.guardFarWords("বাস্থব কতা", "বাস্তব কথা")
        )
        // Sound-alike letters: শ/স, ণ/ন pass.
        assertEquals(
            "সকাল বেলা",
            GrammarChecker.guardFarWords("শকাল বেলা", "সকাল বেলা")
        )
        // Close English spelling passes, far synonym rejected.
        assertEquals(
            "Grammar check doing.",
            GrammarChecker.guardFarWords(
                "Grammer chack doing.", "Grammar check doing."
            )
        )
        assertEquals(
            "Grammar check doing.",
            GrammarChecker.guardFarWords(
                "Grammer chack doing.", "Grammar verify doing."
            )
        )
        // Agreement / function-word swaps pass.
        assertEquals(
            "They are going home",
            GrammarChecker.guardFarWords(
                "They is going home", "They are going home"
            )
        )
        assertEquals(
            "He has a book",
            GrammarChecker.guardFarWords("He have a book", "He has a book")
        )
        // Verb inflection with shared stem passes.
        assertEquals(
            "He goes to school",
            GrammarChecker.guardFarWords("He go to school", "He goes to school")
        )
        // Numbers never rewritten.
        assertEquals(
            "Call 01319890984 now",
            GrammarChecker.guardFarWords(
                "Call 01319890984 now", "Call 99999999999 now"
            )
        )
        // Correct text untouched, insertion kept.
        assertEquals(
            "I am going home",
            GrammarChecker.guardFarWords("I going home", "I am going home")
        )
        assertEquals(
            "বাস্তব কথা।",
            GrammarChecker.guardFarWords("বাস্তব কথা।", "বাস্তব কথা।")
        )
    }

    @Test
    fun spellingPackFixesTypos() {
        val words = mapOf("what" to 163, "are" to 193, "you" to 171, "doing" to 164)
        assertEquals(
            "What are you doing?",
            GrammarChecker.correct("whot ar yuo doin?", words)
        )
        // Capitalized names and known words untouched.
        assertEquals("Rahim is here", GrammarChecker.correct("Rahim is here", words))
    }

    @Test
    fun spellingPackLeavesContractionsAlone() {
        // Real-pack shapes: no contractions in the pack, and
        // "donut"/"lemon" are the nearest neighbours that used
        // to mangle correct text (bug hunt 2026-12-12).
        val words = mapOf(
            "know" to 170, "donut" to 88, "lemon" to 114,
            "am" to 182, "ache" to 98, "echo" to 103, "tum" to 85
        )
        assertEquals(
            "I don't know",
            GrammarChecker.correct("i dont know", words)
        )
    }
}
