package com.codepotro.borno.feature.ime.voice

/**
 * Whole-sentence analysis for voice punctuation (user 2026-12-11:
 * "ami kono space na diyei bollam" — pause charao koma bojha lagbe;
 * "bujhte parcho te ki hobe? hya eta bujhe nite hobe"; real Bangla
 * sentence-e kothay dari/koma/?/! bose seta dekhe siddhanto).
 *
 * Deterministic on-device rules over the finished utterance, no
 * cloud and no extra model: a comma is read off the clause
 * structure of the whole sentence (a finished clause followed by a
 * new clause, a conjunction boundary, reported speech), and a
 * question is read off second-person / perception-verb forms that
 * carry no question word ("বুঝতে পারছো?", "শুনতে পাচ্ছ?",
 * "তুমি খেয়েছো?"). This complements the pause rule and the
 * YellowMIST model; it never runs in Google mode, where the user
 * chose recognizer punctuation only.
 *
 * Honest limit: text alone cannot hear tone. "তুমি যাবে" can be a
 * statement or a question; the patterns below only claim the
 * forms that are questions in ordinary spoken Bangla, and guards
 * keep embedded/reported/conditional clauses as statements.
 */
internal object VoiceSentenceAnalysis {

    // ---- word normalisation -------------------------------------
    // Recognizer output mixes precomposed (য় U+09DF) and decomposed
    // (য + ়) nukta forms; fold both to decomposed so pattern sets
    // match either. Punctuation clinging to a word is stripped.
    private fun fold(word: String): String = word
        .trim('“', '‘', '”', '’', '"', '\'', ',', '।', '.', '?', '!', ';', ':', '(', ')')
        .replace("\u09dc", "\u09a1\u09bc") // ড়
        .replace("\u09dd", "\u09a2\u09bc") // ঢ়
        .replace("\u09df", "\u09af\u09bc") // য়
        .lowercase()

    private fun words(text: String): List<String> =
        text.split(' ').filter { it.isNotBlank() }.map { fold(it) }

    // ---- finite verb recognition --------------------------------
    // A clause is finished when its last word is a finite verb.
    // Suffixes cover the regular spoken paradigms; the set covers
    // the common irregular present forms. Locative nouns (ঢাকায়)
    // and infinitives (খেতে) deliberately do not count.
    private val VERB_SUFFIXES = listOf(
        "ছিলাম", "ছিলে", "ছিলেন", "ছিল",
        "য়েছি", "য়েছো", "য়েছে", "য়েছেন", // খেয়েছি, গিয়েছো (folded য়)
        "েছি", "েছো", "েছে", "েছেন",
        "ছি", "ছো", "ছে", "ছেন", "ছিস",
        "লাম", "লেন", "লে", "লো", "লি",
        "বো", "বেন", "বে", "বি",
        "তাম", "তেন", "তে", "তো" // habitual past: যেতাম, করতো — "তে" alone is infinitive-ish, guarded below
    )
    private val VERB_FORMS = setOf(
        "থাকি", "থাকো", "থাকে", "থাকেন", "থাকিস",
        "যাই", "যাও", "যায়", "যান", "যাস",
        "আসি", "আসো", "আসে", "আসেন",
        "করি", "করো", "করে", "করেন", "করিস",
        "খাই", "খাও", "খায়", "খান",
        "বলি", "বলো", "বলে", "বলেন",
        "জানি", "জানো", "জানে", "জানেন",
        "পারি", "পারো", "পারে", "পারেন",
        "চাই", "চাও", "চায়", "চান",
        "হই", "হও", "হয়", "হন",
        "আছি", "আছো", "আছে", "আছেন", "আছিস",
        "নেই", "নাই",
        "দিই", "দাও", "দেয়", "দেন",
        "নিই", "নাও", "নেয়", "নেন",
        "দেখি", "দেখো", "দেখে", "দেখেন",
        "শুনি", "শুনো", "শোনে", "শোনেন",
        "বুঝি", "বোঝো", "বোঝে", "বোঝেন",
        "ভাবি", "ভাবো", "ভাবে",
        "রাখি", "রাখো", "রাখে",
        "পাই", "পাও", "পায়", "পান",
        "লাগে", "লাগবে", "হবে", "হবো", "হবেন", "যাব", "খাব", "পাব", "দেব", "নেব", "হব", "করব", "থাকব",
        "গেলাম", "গেলে", "গেলো", "গেলেন", "গেল", "করল", "হল",
        "এলাম", "এলে", "এলো",
        "বললাম", "বললে", "বললো", "বললেন",
        "করলাম", "করলে", "করলো", "করলেন",
        "হলো", "হলাম", "হলে", "হলেন"
    ).map { fold(it) }.toSet()

    private fun isFiniteVerb(word: String): Boolean {
        if (word in COMMA_BEFORE) return false
        if (word in VERB_FORMS) return true
        if (word.length < 3) return false
        // Infinitives / verbal nouns are not a finished clause:
        // খেতে, যেতে, করার, খাওয়ার, থাকার.
        if (word.endsWith("তে") && word !in setOf("করতে", "যেতে", "খেতে", "হতে")) {
            // করতো/যেতাম style habitual ends তো/তাম, handled by suffix;
            // plain -তে here is infinitive unless a known habitual stem.
            if (!word.endsWith("তাম") && !word.endsWith("তেন")) return false
        }
        if (word.endsWith("র") && word.length > 3 &&
            (word.endsWith("কার") || word.endsWith("বার") || word.endsWith("য়ার") ||
                word.endsWith("ার"))
        ) return false
        return VERB_SUFFIXES.any { word.endsWith(fold(it)) }
    }

    // ---- internal comma: clause structure -----------------------
    private val CLAUSE_SUBJECTS = setOf(
        "আমি", "তুমি", "সে", "তিনি", "আপনি", "তারা", "আমরা",
        "তোমরা", "ও", "ওরা", "তুই", "এটা", "সেটা", "এগুলো", "সেগুলো"
    ).map { fold(it) }.toSet()

    // Comma goes BEFORE these when the previous clause is finished:
    // "আমি যাব না, কারণ বৃষ্টি হচ্ছে", "যদি আসো, তাহলে যাব".
    private val COMMA_BEFORE = setOf(
        "কিন্তু", "তবে", "অথচ", "কারণ", "তাই", "সুতরাং",
        "নাহলে", "নইলে", "তাহলে", "তারপর", "এরপর"
    ).map { fold(it) }.toSet()

    private val SPEECH_VERBS = setOf(
        "বললাম", "বললে", "বললো", "বললেন", "বলল", "বলেছে", "বলেছেন",
        "জিজ্ঞেস", "শুধালো", "জানালো", "জানালেন"
    ).map { fold(it) }.toSet()

    /**
     * Inserts commas read off the whole sentence, pause or no
     * pause: "আমি ঢাকায় থাকি তুমি কোথায় থাকো" ->
     * "আমি ঢাকায় থাকি, তুমি কোথায় থাকো". Existing commas and
     * quoted speech are left exactly as they are.
     */
    fun addInternalCommas(text: String): String {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return trimmed
        // Quoted speech keeps the recognizer's own punctuation.
        if (trimmed.any { it in "\"“”" }) return trimmed
        val rawWords = trimmed.split(' ').filter { it.isNotBlank() }
        if (rawWords.size < 4) return trimmed
        val folded = rawWords.map { fold(it) }
        val commaBefore = mutableSetOf<Int>()
        for (i in 2 until rawWords.size) {
            // Need a real clause after the boundary too.
            if (rawWords.size - i < 2) break
            val prevRaw = rawWords[i - 1]
            if (prevRaw.endsWith(',') || prevRaw.endsWith('।') ||
                prevRaw.endsWith('?') || prevRaw.endsWith('!')
            ) continue
            val prev = folded[i - 1]
            val word = folded[i]
            // A negated clause ends in না/নি with the verb before
            // it: আমি যাব না | কারণ বৃষ্টি হচ্ছে.
            val prevClauseFinished = isFiniteVerb(prev) ||
                ((prev == fold("না") || prev == fold("নি")) && i >= 2 &&
                    isFiniteVerb(folded[i - 2]))
            val prevClauseWords = i
            when {
                // Conjunction boundary after a finished clause.
                word in COMMA_BEFORE && prevClauseFinished &&
                    prevClauseWords >= 2 -> commaBefore += i
                // New clause with its own subject right after a
                // finished clause: থাকি | তুমি, এসেছিল | সে.
                word in CLAUSE_SUBJECTS && prevClauseFinished &&
                    prevClauseWords >= 2 &&
                    !isEmbeddedClause(folded, i) -> commaBefore += i
                // Reported speech: সে বলল | মা আসবে.
                prev in SPEECH_VERBS && word != fold("যে") &&
                    word !in OBJECT_PRONOUNS && !isFiniteVerb(word) &&
                    !word.endsWith(fold("য়ে")) && !word.endsWith(fold("তে")) ->
                    commaBefore += i
            }
        }
        if (commaBefore.isEmpty()) return trimmed
        return buildString {
            rawWords.forEachIndexed { index, w ->
                if (index > 0) append(' ')
                append(w)
                if (index + 1 in commaBefore && !w.endsWith(',')) append(',')
            }
        }
    }

    private val OBJECT_PRONOUNS = setOf(
        "আমাকে", "তোমাকে", "তাকে", "আপনাকে", "তাদেরকে", "আমাদেরকে"
    ).map { fold(it) }.toSet()

    // "আমি জানি না সে কোথায় গেছে" — the সে-clause is embedded
    // under জানি না / বুঝি না, not a new independent clause.
    private fun isEmbeddedClause(folded: List<String>, boundary: Int): Boolean {
        val before = folded.subList(0, boundary).joinToString(" ")
        return before.contains(fold("জানি না")) || before.contains(fold("জানিনা")) ||
            before.contains(fold("বুঝি না")) || before.contains(fold("বুঝিনা"))
    }

    // ---- question without a question word -----------------------
    // Perception / ability phrases addressed to the listener are
    // questions in spoken Bangla even with no কি/কেন:
    // বুঝতে পারছো? শুনতে পাচ্ছ? দেখতে পাচ্ছো? বুঝলে?
    private val QUESTION_PHRASE_ENDINGS = listOf(
        "বুঝতে পারছো", "বুঝতে পারছ", "বুঝতে পারছেন", "বুঝতে পারছিস",
        "বুঝতে পেরেছো", "বুঝতে পেরেছেন", "বুঝতে পারলে",
        "শুনতে পাচ্ছ", "শুনতে পাচ্ছো", "শুনতে পাচ্ছেন", "শুনতে পেলে",
        "দেখতে পাচ্ছ", "দেখতে পাচ্ছো", "দেখতে পাচ্ছেন",
        "বুঝলে", "বুঝেছো", "বুঝেছেন", "শুনলে", "শুনেছো", "শুনেছেন",
        "দেখলে", "দেখেছো", "দেখেছেন"
    ).map { fold(it) }

    // Second-person verb endings: তুমি খেয়েছো, আপনি যাবেন,
    // তুমি যাবে, তুমি ভালো আছো — addressed to the listener with
    // no statement marker, these ask rather than tell.
    private val SECOND_PERSON_ENDINGS = listOf(
        "ছো", "ছেন", "লে", "লেন", "বে", "বেন"
    ).map { fold(it) }

    private val SECOND_PERSON_SUBJECTS = setOf("তুমি", "আপনি", "তুই", "তোমরা")
        .map { fold(it) }.toSet()

    fun isListenerQuestion(text: String): Boolean {
        val folded = words(text)
        if (folded.isEmpty()) return false
        val joined = folded.joinToString(" ")
        // Guards: conditional, reported, embedded and negated
        // statements keep their dari.
        if (folded.first() == fold("যদি")) return false
        if (joined.contains(fold("জানি না")) || joined.contains(fold("বুঝি না"))) {
            return false
        }
        if (folded.any { it in SPEECH_VERBS }) return false
        if (folded.last() == fold("না") || folded.last() == fold("নি")) return false
        // Perception phrase at the end, subject or no subject.
        if (QUESTION_PHRASE_ENDINGS.any {
                joined == it || joined.endsWith(" " + it)
            }
        ) return true
        // Explicit listener subject + second-person final verb.
        // Judge the final clause only: আমি ভালো আছি, তুমি ভালো
        // আছো? — the statement clause before the comma does not
        // cancel the question after it.
        val clause = words(text.substringAfterLast(','))
        val hasListener = clause.any { it in SECOND_PERSON_SUBJECTS }
        if (!hasListener || clause.size < 2 || clause.size > 4) return false
        val last = clause.last()
        if (!isFiniteVerb(last)) return false
        return SECOND_PERSON_ENDINGS.any { last.endsWith(it) }
    }
}
