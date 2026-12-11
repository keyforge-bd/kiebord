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
internal object VoiceSentenceAnalysis { // indirect-kina guard: 0.3.72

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
        "হলো", "হলাম", "হলে", "হলেন",
        "যেও", "এসো", "বসো", "দিও", "নিও", "খেও", "শুনুন", "বলুন"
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
        "কিন্তু", "তবে", "অথচ", "বরং", "কারণ", "তাই", "সুতরাং",
        "নাহলে", "নইলে", "অন্যথায়", "তাহলে", "তখন", "তবুও",
        "তারপর", "এরপর"
    ).map { fold(it) }.toSet()

    // Vocative address: করিম ভাই, একটু শুনুন। Comma after the
    // address word when an imperative/request follows.
    private val VOCATIVE = setOf(
        "ভাই", "আপু", "স্যার", "ম্যাডাম", "চাচা", "খালা", "মামা", "ফুপু"
    ).map { fold(it) }.toSet()

    // List nouns (grammar: আম, জাম, কাঁঠাল ও লিচু — comma between
    // same-kind items, none before the final ও/আর/এবং). A closed
    // everyday set keeps this from comma-ing every noun pair.
    private val LIST_NOUNS = setOf(
        "চাল", "ডাল", "তেল", "লবণ", "চিনি", "আটা", "পেঁয়াজ", "রসুন",
        "আলু", "মরিচ", "আম", "জাম", "কাঁঠাল", "লিচু", "কলা", "পেয়ারা",
        "আনারস", "তরমুজ", "কমলা", "আপেল", "বই", "খাতা", "কলম",
        "নুন", "এলাচ", "তেজপাতা", "ধনিয়া", "জিরা", "হলুদ", "মসলা",
        "চা", "কফি", "দুধ", "ডিম", "মাছ", "মাংস", "সবজি", "ভাত", "রুটি"
    ).map { fold(it) }.toSet()
    private val LIST_JOINERS = setOf("ও", "আর", "এবং").map { fold(it) }.toSet()

    private val QUESTION_WORDS = setOf(
        "কি", "কী", "কেন", "কখন", "কোথায়", "কিভাবে", "কীভাবে",
        "কে", "কারা", "কার", "কাকে", "কোনটা", "কত", "কয়টা", "নাকি"
    ).map { fold(it) }.toSet()

    // Interrogative + যেন is an indefinite, not a question:
    // "তুমি এখানে দাঁড়িয়ে কি যেন করছো।" (user correction
    // 2026-12-11: present tense-e kichu ekta kortese, prosno
    // kora hoy nai), "সে কি যেন বলল।", "কি যেন একটা হয়েছে।",
    // "কে যেন এসেছে।", "কোথায় যেন রেখেছি।" The কি/কে/কোথায়
    // there means something/someone/somewhere, so the clause is
    // a statement and takes a dari. It stays a question only
    // when direct-question syntax sits outside the যেন phrase:
    // a recall question fronting it with a second-person verb
    // ("কি যেন বললে?", "কি যেন বললে তুমি?"), another question
    // word, or a direct ending (নাকি / তাই না / হবে তো).
    private val JENO_INTERROGATIVES = setOf(
        "কি", "কী", "কেন", "কখন", "কোথায়", "কিভাবে", "কীভাবে",
        "কে", "কারা", "কার", "কাকে", "কোনটা", "কোন", "কত",
        "কয়টা", "কেমন"
    ).map { fold(it) }.toSet()

    private val DIRECT_QUESTION_ENDINGS = listOf(
        "নাকি", "তাই না", "ঠিক না", "হবে তো", "ঠিক আছে তো",
        "আছো তো", "আছেন তো"
    ).map { fold(it) }

    private val SECOND_PERSON_VERB_ENDINGS = listOf(
        "ছো", "ছেন", "লে", "লেন", "বে", "বেন", "ছিস", "বি"
    ).map { fold(it) }

    /**
     * True when the clause's only question-looking word is an
     * indefinite interrogative + যেন phrase and no direct
     * question marker sits outside it (see above).
     */
    fun isIndefiniteJenoStatement(text: String): Boolean {
        val folded = words(text)
        if (folded.size < 3) return false
        val jeno = fold("যেন")
        val pairStarts = folded.indices.filter {
            folded[it] in JENO_INTERROGATIVES &&
                it + 1 < folded.size && folded[it + 1] == jeno
        }
        if (pairStarts.isEmpty()) return false
        val joined = folded.joinToString(" ")
        if (DIRECT_QUESTION_ENDINGS.any {
                joined == it || joined.endsWith(" " + it)
            }
        ) return false
        // Another interrogative outside the যেন phrase is a real
        // question ("তুমি কেন কি যেন করছো?"). The কি of the
        // "কি যেন কি হয়েছে" idiom is part of the phrase, not
        // another question word.
        val pairWords = pairStarts.flatMap { listOf(it, it + 1) }.toSet()
        val hasOtherQuestionWord = folded.indices.any { i ->
            i !in pairWords && folded[i] in QUESTION_WORDS &&
                !(folded[i] in setOf(fold("কি"), fold("কী")) &&
                    i > 0 && folded[i - 1] == jeno)
        }
        if (hasOtherQuestionWord) return false
        // Recall question: যেন phrase fronted, second-person
        // verb ("কি যেন বললে?", "কি যেন তুমি বললে?"), or the
        // listener subject trailing after the verb
        // ("কি যেন বললে তুমি?"). Subject-first order stays a
        // statement observation ("তুমি কি যেন করছো।").
        val last = folded.last()
        val secondPersonVerb = { word: String ->
            isFiniteVerb(word) &&
                SECOND_PERSON_VERB_ENDINGS.any { word.endsWith(it) }
        }
        if (pairStarts.first() == 0 && secondPersonVerb(last)) return false
        if (last in SECOND_PERSON_SUBJECTS && folded.size >= 2 &&
            secondPersonVerb(folded[folded.size - 2])
        ) return false
        return true
    }

    // Negated cognition main clause: the speaker states they do
    // not know/understand, so an embedded কি/কেন/কোথায়/কিনা
    // clause before it is reported content, not a question
    // asked of the listener (user 2026-12-11: "কোন কিছু
    // হইতেছে কিনা এটা তো আমি বুঝতে পারতেছি না।" — dari hobe,
    // ? na). Spoken variants পারতেছি/পারছি/পারলাম all count.
    private val NEGATED_COGNITION = listOf(
        "জানি না", "জানিনা", "বুঝি না", "জানা নেই", "জানা নাই",
        "বোঝা যাচ্ছে না", "বোঝা যায় না", "বোঝা যায় না",
        "বুঝতে পারছি না", "বুঝতে পারতেছি না", "বুঝতে পারলাম না",
        "বুঝতে পারি না", "বলতে পারছি না", "বলতে পারতেছি না",
        "বলতে পারলাম না", "বলতে পারি না", "ঠিক জানি না",
        "বুঝতেছি না", "বুঝছি না", "বুঝলাম না", "জানে না",
        "জানেন না", "জানি নাই", "বুঝি নাই", "বুঝতে পারছে না",
        "বুঝতে পারতেছে না", "বুঝতে পারছেন না"
    ).map { fold(it) }

    /**
     * True when the clause only LOOKS like a question because an
     * embedded/reported question sits inside a statement:
     * "কোন কিছু হইতেছে কিনা এটা তো আমি বুঝতে পারতেছি না।",
     * "কি হইতেছে আমি বুঝতে পারতেছি না।", "কেন এমন হচ্ছে
     * বুঝতে পারছি না।", "কোথায় গেছে জানি না।", "সে আসবে
     * কিনা জানি না।", "তুমি যাবে কিনা বলো।" (imperative),
     * "ট্রাই করতেছি যে ভাল হয় কিনা।" Direct questions stay
     * questions: "তুমি আসবে কিনা?", "সে আসবে কিনা তুমি
     * জানো?", tag endings (নাকি/তাই না), and a listener
     * clause after a comma ("কি হইতেছে, বুঝতে পারছো?").
     */
    fun isIndirectQuestionStatement(text: String): Boolean {
        val folded = words(text)
        if (folded.size < 3) return false
        val joined = folded.joinToString(" ")
        if (DIRECT_QUESTION_ENDINGS.any {
                joined == it || joined.endsWith(" " + it)
            }
        ) return false
        // A listener question after a comma boundary is direct.
        if (text.contains(',') &&
            isListenerQuestion(text.substringAfterLast(','))
        ) return false
        val kina = fold("কিনা")
        val kinaIndex = folded.indexOf(kina).takeIf { it >= 0 }
            ?: folded.indices.firstOrNull {
                folded[it] == fold("কি") && it + 1 < folded.size &&
                    folded[it + 1] == fold("না")
            }
        val questionIndex = folded.indices.firstOrNull {
            folded[it] in QUESTION_WORDS || folded[it] == fold("কোন") ||
                folded[it] == fold("কোনো")
        }
        if (kinaIndex == null && questionIndex == null) return false
        // Negated cognition AFTER the embedded clause closes it
        // as a statement, wherever the question word sat.
        val negIndex = NEGATED_COGNITION
            .map { joined.indexOf(it) }.filter { it >= 0 }.minOrNull()
        if (negIndex != null) {
            // Either order states the same thing: "কি হইতেছে
            // বুঝতেছি না।" and "বুঝতে পারতেছি না কি হইতেছে।"
            // are both statements (direct endings and listener
            // clauses already returned false above).
            return true
        }
        if (kinaIndex == null) return false
        val after = folded.drop(kinaIndex + 1)
        if (after.isEmpty()) {
            // "…যে ভাল হয় কিনা।" embedded under a trying/knowing
            // main clause; bare "তুমি আসবে কিনা?" stays direct.
            val before = folded.take(kinaIndex)
            return before.any {
                it == fold("যে") || it == fold("জানি") ||
                    it == fold("বুঝি")
            }
        }
        // Listener-addressed tail asks directly: "সে আসবে কিনা
        // তুমি জানো?", "…কিনা বুঝতে পারছো?"
        if (after.any { it in SECOND_PERSON_SUBJECTS } &&
            (isListenerQuestion(after.joinToString(" ")) ||
                after.last() in setOf(
                    fold("জানো"), fold("জানেন"), fold("বলো"),
                    fold("বলুন")
                ) && after.first() in SECOND_PERSON_SUBJECTS)
        ) return false
        // Imperative / cognition main clause after কিনা is a
        // statement: "তুমি যাবে কিনা বলো।", "…কিনা দেখো।",
        // "…কিনা এটা আমি জানি।"
        val statementTail = setOf(
            "বলো", "বলুন", "জানাও", "জানান", "দেখো", "দেখুন",
            "জানি", "জানতাম", "বুঝি", "বোঝা"
        ).map { fold(it) }.toSet()
        return after.any { it in statementTail }
    }

    /** A question word that is not part of an indefinite যেন phrase. */
    private fun hasDirectQuestionWord(folded: List<String>): Boolean {
        val jeno = fold("যেন")
        return folded.indices.any { i ->
            folded[i] in QUESTION_WORDS &&
                !(i + 1 < folded.size && folded[i + 1] == jeno) &&
                !(folded[i] in setOf(fold("কি"), fold("কী")) &&
                    i > 0 && folded[i - 1] == jeno)
        }
    }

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
        if (rawWords.size < 3) return trimmed
        val folded = rawWords.map { fold(it) }
        // markAfter[wordIndex] = ',' / '।' / ':' appended there.
        val markAfter = mutableMapOf<Int, Char>()
        for (i in 1 until rawWords.size) {
            val prevRaw = rawWords[i - 1]
            if (prevRaw.endsWith(',') || prevRaw.endsWith('।') ||
                prevRaw.endsWith('?') || prevRaw.endsWith('!') ||
                prevRaw.endsWith(':')
            ) continue
            val prev = folded[i - 1]
            val word = folded[i]
            val rest = folded.subList(i, folded.size)
            // Strong colon trigger only (grammar report: rare
            // marks stay off unless the trigger is unambiguous):
            // উপকরণ: চাল, ডাল, লবণ। / যথা: স্বরবর্ণ ও ব্যঞ্জনবর্ণ।
            if (prev == fold("উপকরণ") || prev == fold("যথা")) {
                markAfter[i - 1] = ':'
                continue
            }
            // List comma: চাল, ডাল আর তেল / আম, জাম, কাঁঠাল ও লিচু
            // (no comma before the final ও/আর/এবং itself).
            if (prev in LIST_NOUNS && word in LIST_NOUNS &&
                (i + 1 >= folded.size || folded[i + 1] in LIST_NOUNS ||
                    folded[i + 1] in LIST_JOINERS ||
                    isFiniteVerb(folded[i + 1]) ||
                    folded[i + 1].endsWith(fold("তে")) ||
                    folded[i + 1].endsWith(fold("য়ে")))
            ) {
                markAfter[i - 1] = ','
                continue
            }
            // Vocative: করিম ভাই, একটু শুনুন। (request follows;
            // আমার ভাই কাল আসবে is a subject, no comma.)
            if (prev in VOCATIVE && i >= 2 && rest.size >= 2 &&
                rest.any {
                    it in setOf(
                        fold("শুনুন"), fold("শোনো"), fold("দেখুন"), fold("আসুন"),
                        fold("বসো"), fold("একটু"), fold("দাঁড়ান"), fold("বলুন")
                    )
                }
            ) {
                markAfter[i - 1] = ','
                continue
            }
            if (i < 2 || rawWords.size - i < 2) continue
            // A negated clause ends in না/নি with the verb before
            // it: আমি যাব না | কারণ বৃষ্টি হচ্ছে.
            val prevClauseFinished = isFiniteVerb(prev) ||
                ((prev == fold("না") || prev == fold("নি")) && i >= 2 &&
                    isFiniteVerb(folded[i - 2]))
            when {
                // Conjunction / correlative boundary after a
                // finished clause: কিন্তু, তাহলে, তখন, তবুও, নইলে.
                word in COMMA_BEFORE && (prevClauseFinished ||
                    folded.first() in setOf(
                        fold("যদি"), fold("যখন"), fold("যদিও"), fold("যেহেতু")
                    )) ->
                    markAfter[i - 1] = ','
                // New clause with its own subject right after a
                // finished clause. Grammar segmentation: two
                // independent statements take a dari between them
                // (আমি ঢাকায় থাকি। সে চট্টগ্রামে থাকে।); a following
                // question clause keeps the user's comma
                // (আমি ঢাকায় থাকি, তুমি কোথায় থাকো?).
                word in CLAUSE_SUBJECTS && prevClauseFinished &&
                    !isEmbeddedClause(folded, i) &&
                    // "কোন কিছু হইতেছে কিনা এটা তো আমি বুঝতে
                    // পারতেছি না" — the আমি clause is the main
                    // statement of an embedded কিনা clause; no
                    // dari/comma boundary inside it.
                    !isIndirectQuestionStatement(trimmed) ->
                    markAfter[i - 1] =
                        if (hasDirectQuestionWord(rest) ||
                            isListenerQuestion(rest.joinToString(" "))
                        ) ',' else '।'
                // Reported speech: সে বলল | মা আসবে.
                prev in SPEECH_VERBS && word != fold("যে") &&
                    !(word in QUESTION_WORDS &&
                        !(i + 1 < folded.size &&
                            folded[i + 1] == fold("যেন"))) &&
                    word !in OBJECT_PRONOUNS && !isFiniteVerb(word) &&
                    !word.endsWith(fold("য়ে")) && !word.endsWith(fold("তে")) ->
                    markAfter[i - 1] = ','
            }
        }
        if (markAfter.isEmpty()) return trimmed
        return buildString {
            rawWords.forEachIndexed { index, w ->
                if (index > 0) append(' ')
                append(w)
                markAfter[index]?.let { append(it) }
            }
        }
    }

    private val OBJECT_PRONOUNS = setOf(
        "আমাকে", "তোমাকে", "তাকে", "আপনাকে", "তাদেরকে", "আমাদেরকে"
    ).map { fold(it) }.toSet()

    // "আমি জানি সে কোথায় গেছে" / "সে বলল কেন যাবে না" — the
    // following clause is embedded/reported, not independent.
    private fun isEmbeddedClause(folded: List<String>, boundary: Int): Boolean {
        val before = folded.subList(0, boundary)
        return before.any {
            it in setOf(
                fold("জানি"), fold("জানিনা"), fold("জানতাম"), fold("বুঝি"),
                fold("বুঝিনা"), fold("শুনলাম"), fold("শুনেছি"), fold("ভাবছি")
            )
        }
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


    /**
     * List / incomplete-phrase continuation across pause-final
     * chunks (user device fail 2026-12-11: "বাজার থেকে আনতে হবে
     * চাল, ডাল, নুন। এলাচ, তেজপাতা, ধনিয়া। আর হচ্ছে। জিরা।").
     * A chunk that ends inside a list must not be closed with a
     * dari: return ',' to keep the list open for the next chunk,
     * ' ' for an incomplete connector phrase ("আর হচ্ছে" + noun
     * in the next chunk), or null for a normal terminal mark.
     * A list closed by ও/আর before the last item, or presented
     * after a colon, is finished and keeps its dari.
     */
    fun listContinuationTerminal(text: String): Char? {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || trimmed.contains(':')) return null
        val folded = words(trimmed)
        if (folded.isEmpty()) return null
        val last = folded.last()
        if (last in LIST_JOINERS) return ' '
        if (folded.size >= 2 && folded[folded.size - 2] == fold("আর") &&
            last == fold("হচ্ছে")
        ) return ' '
        if (folded.size == 1 && last == fold("হচ্ছে")) return ' '
        if (last !in LIST_NOUNS) return null
        // "আর হচ্ছে জিরা" — the connector phrase plus its noun
        // closes the list; dari is correct here.
        if (folded.size >= 3 && folded[folded.size - 3] == fold("আর") &&
            folded[folded.size - 2] == fold("হচ্ছে")
        ) return null
        // Closed list: ... ও লিচু। / ... আর তেল (joiner before last)
        if (folded.size >= 2 && folded[folded.size - 2] in LIST_JOINERS) {
            return null
        }
        val commaCount = trimmed.count { it == ',' }
        val listCount = folded.count { it in LIST_NOUNS }
        val listContext = commaCount >= 1 || listCount >= 2 ||
            trimmed.contains("আনতে হবে") || trimmed.contains("লাগবে")
        return if (listContext) ',' else null
    }


    /**
     * Rolling re-analysis repair: a dari that closed a list or an
     * incomplete connector phrase mid-session becomes a comma (or
     * disappears for "আর হচ্ছে। জিরা") once later chunks show the
     * list continued. Correct sentence dari are untouched.
     */
    fun repairListDari(text: String): String {
        val rawWords = text.trim().split(' ').filter { it.isNotBlank() }
        if (rawWords.size < 2) return text.trim()
        val out = rawWords.toMutableList()
        for (i in 0 until rawWords.size - 1) {
            val w = out[i]
            if (!w.endsWith('।') && !w.endsWith('.')) continue
            val prefix = out.subList(0, i + 1).joinToString(" ")
            when (listContinuationTerminal(prefix)) {
                ',' -> out[i] = w.dropLast(1) + ","
                ' ' -> out[i] = w.dropLast(1)
                else -> Unit
            }
        }
        return out.joinToString(" ")
    }

    fun isListenerQuestion(text: String): Boolean {
        val folded = words(text)
        if (folded.isEmpty()) return false
        // "তুমি কি যেন করছো।" — listener subject + second-person
        // verb, but কি যেন is indefinite something, not a
        // question (user correction 2026-12-11).
        if (isIndefiniteJenoStatement(text)) return false
        // Embedded কিনা/wh clause + negated cognition main
        // clause is a statement, not addressed to the listener.
        if (isIndirectQuestionStatement(text)) return false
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
        // Present-tense listener forms have no ছো/বে ending:
        // "তুমি জানো?", "আপনি বোঝেন?", "তুমি চাও?" — imperatives
        // (বলো/শোনো) deliberately not in this set.
        if (last in setOf(
                "জানো", "জানেন", "পারো", "পারেন", "বোঝো",
                "বোঝেন", "চাও", "চান"
            ).map { fold(it) }.toSet()
        ) return true
        return SECOND_PERSON_ENDINGS.any { last.endsWith(it) }
    }
}
