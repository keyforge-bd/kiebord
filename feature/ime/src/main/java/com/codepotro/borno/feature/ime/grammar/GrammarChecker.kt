package com.codepotro.borno.feature.ime.grammar

/**
 * On-device, rule-based grammar cleanup for English, Bangla and
 * mixed text. Pure Kotlin: no Android types, no I/O, no logging.
 *
 * Deliberately conservative. It fixes spacing, sentence
 * capitalization and a small set of high-confidence common
 * mistakes (contractions, a/an, pronoun/verb agreement,
 * doubled words, common misspellings, Bangla dari spacing).
 * It does NOT add terminal punctuation, translate, reorder
 * words or guess at meaning, so fragments stay fragments and
 * the user can review the result before applying it.
 *
 * Leading/trailing whitespace is preserved (the text may be a
 * selection inside a larger field). URLs and email addresses
 * are left byte-for-byte untouched.
 */
object GrammarChecker {

    /** One correction span in the source text, for underlining
     * the wrong word and showing its suggestion on tap
     * (user 2026-12-12, like other grammar checkers). A pure
     * insertion has start == end and an empty [original]. */
    data class Change(
        val start: Int,
        val end: Int,
        val original: String,
        val suggestion: String
    )

    /**
     * Word-level diff between [source] and its [corrected]
     * version: changed/deleted source spans with the text that
     * replaces them. Works for on-device and cloud results.
     */
    fun changes(source: String, corrected: String): List<Change> {
        if (source == corrected) return emptyList()
        val tokenPattern = Regex("\\s+|[A-Za-z']+|[\\u0980-\\u09FF]+|[^\\s]")
        fun tokens(text: String) = tokenPattern.findAll(text)
            .map { Triple(it.value, it.range.first, it.range.last + 1) }.toList()
        val a = tokens(source)
        val b = tokens(corrected)
        if (a.size > 600 || b.size > 600) return emptyList()
        // LCS lengths, suffix DP.
        val dp = Array(a.size + 1) { IntArray(b.size + 1) }
        for (i in a.size - 1 downTo 0) {
            for (j in b.size - 1 downTo 0) {
                dp[i][j] = if (a[i].first == b[j].first) dp[i + 1][j + 1] + 1
                else maxOf(dp[i + 1][j], dp[i][j + 1])
            }
        }
        val out = mutableListOf<Change>()
        var i = 0; var j = 0
        while (i < a.size || j < b.size) {
            if (i < a.size && j < b.size && a[i].first == b[j].first) { i++; j++; continue }
            val delStart = i; val insStart = j
            while (i < a.size || j < b.size) {
                if (i < a.size && j < b.size && a[i].first == b[j].first) break
                when {
                    j >= b.size -> i++
                    i >= a.size -> j++
                    dp[i + 1][j] >= dp[i][j + 1] -> i++
                    else -> j++
                }
            }
            val deleted = a.subList(delStart, i)
                .dropWhile { it.first.isBlank() }
                .dropLastWhile { it.first.isBlank() }
            val suggestion = b.subList(insStart, j)
                .joinToString("") { it.first }.trim()
            val original = deleted.joinToString("") { it.first }.trim()
            if (original.isEmpty() && suggestion.isEmpty()) continue
            if (original == suggestion) continue
            val start = deleted.firstOrNull()?.second
                ?: a.getOrNull(delStart)?.second ?: source.length
            val end = deleted.lastOrNull()?.third ?: start
            out.add(Change(start, end, original, suggestion))
        }
        return out
    }

    /**
     * Distance guard for cloud results (report 2026-12-12):
     * a cloud model sometimes swaps a misspelled word for a
     * completely different word (বাস্থব -> বাধ্যতামূলক instead
     * of বাস্তব). Every word change is measured; a far swap is
     * rejected and the original word restored, while the rest
     * of the correction (close spelling, agreement, spacing,
     * insertions, deletions) stays. Grammar function-word
     * swaps (is/are, has/have, a/an...) and verb inflections
     * sharing a stem are always accepted.
     */
    fun guardFarWords(source: String, corrected: String): String {
        val changes = changes(source, corrected)
        if (changes.isEmpty()) return corrected
        val out = StringBuilder()
        var cursor = 0
        for (change in changes) {
            if (change.start < cursor) continue
            out.append(source, cursor, change.start)
            val accepted = isCloseChange(change.original, change.suggestion)
            out.append(if (accepted) change.suggestion else change.original)
            cursor = change.end
            if (accepted && change.original.isEmpty() &&
                change.suggestion.isNotEmpty() &&
                cursor < source.length &&
                !source[cursor].isWhitespace() &&
                source[cursor] !in ".,!?;:।%)]}"
            ) {
                // Insertion span sits at the next word's start;
                // the trimmed suggestion needs its trailing space
                // ("I am" + "going", not "amgoing").
                out.append(' ')
            }
            if (accepted && change.suggestion.isEmpty() &&
                cursor < source.length && source[cursor] == ' ' &&
                out.isNotEmpty() && out.last() == ' '
            ) {
                cursor++
            }
        }
        out.append(source, cursor, source.length)
        return out.toString()
    }

    private fun isCloseChange(original: String, suggestion: String): Boolean {
        if (original.isEmpty() || suggestion.isEmpty()) return true
        val aWords = original.split(Regex("\\s+")).filter { it.isNotEmpty() }
        val bWords = suggestion.split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (aWords.size > 1 || bWords.size > 1) {
            // Phrase edit: accept when at least one word pair is
            // close or identical (could of -> could have,
            // alot -> a lot); a wholesale phrase rewrite is far.
            val squashedA = aWords.joinToString("").lowercase()
            val squashedB = bWords.joinToString("").lowercase()
            if (isCloseWord(squashedA, squashedB)) return true
            return aWords.any { a -> bWords.any { b -> isCloseWord(a, b) } }
        }
        return isCloseWord(aWords[0], bWords[0])
    }

    private val functionWords = setOf(
        "is", "are", "was", "were", "am", "be", "been", "being",
        "has", "have", "had", "do", "does", "did", "a", "an", "the",
        "this", "that", "these", "those", "i", "you", "he", "she",
        "it", "we", "they", "me", "him", "her", "us", "them", "my",
        "his", "its", "our", "your", "their", "in", "on", "at",
        "to", "of", "for", "with", "than", "then", "there"
    )

    private fun isCloseWord(originalRaw: String, suggestionRaw: String): Boolean {
        val original = originalRaw.trim { !it.isLetterOrDigit() }
        val suggestion = suggestionRaw.trim { !it.isLetterOrDigit() }
        if (original.isEmpty() || suggestion.isEmpty()) return true
        if (original.equals(suggestion, ignoreCase = true)) return true
        // Numbers, codes, URLs: never let cloud rewrite them.
        if (original.any { it.isDigit() } || suggestion.any { it.isDigit() }) {
            return original == suggestion
        }
        val a = original.lowercase()
        val b = suggestion.lowercase()
        if (a in functionWords && b in functionWords) return true
        // Verb inflection / বিভক্তি: shared stem prefix.
        val aClusters = graphemeClusters(foldPhonetic(a))
        val bClusters = graphemeClusters(foldPhonetic(b))
        val commonPrefix = aClusters.zip(bClusters)
            .takeWhile { (x, y) -> x == y }.size
        if (commonPrefix >= 2 &&
            kotlin.math.abs(aClusters.size - bClusters.size) <= 3 &&
            commonPrefix >= minOf(aClusters.size, bClusters.size) - 1
        ) {
            return true
        }
        val distance = clusterDistance(aClusters, bClusters)
        val maxLen = maxOf(aClusters.size, bClusters.size)
        return when {
            distance <= 1 -> true
            distance == 2 -> maxLen >= 5
            distance == 3 -> maxLen >= 8
            else -> false
        }
    }

    /**
     * Bangla sound-alike letters fold to one form so the
     * common spelling-error swaps (শ/ষ/স, ণ/ন, ি/ী, ু/ূ,
     * ড়/র, য়/য) cost almost nothing in the distance.
     */
    private fun foldPhonetic(word: String): String {
        val out = StringBuilder(word.length)
        var i = 0
        while (i < word.length) {
            val c = word[i]
            val next = word.getOrNull(i + 1)
            when {
                c == 'ড' && next == '়' -> { out.append('র'); i += 2 }
                c == 'ঢ' && next == '়' -> { out.append('র'); i += 2 }
                c == 'য' && next == '়' -> { out.append('য'); i += 2 }
                c == 'শ' || c == 'ষ' -> { out.append('স'); i++ }
                c == 'ণ' -> { out.append('ন'); i++ }
                c == 'ঈ' -> { out.append('ই'); i++ }
                c == 'ঊ' -> { out.append('উ'); i++ }
                c == 'ী' -> { out.append('ি'); i++ }
                c == 'ূ' -> { out.append('ু'); i++ }
                c == 'ং' -> { out.append('ঙ'); i++ }
                else -> { out.append(c); i++ }
            }
        }
        return out.toString()
    }

    /**
     * Grapheme-ish clusters: a base letter plus its combining
     * marks; a virama (্) pulls the next letter into the same
     * cluster so যুক্তাক্ষর (স্থ, স্ত) counts as one unit.
     */
    private fun graphemeClusters(word: String): List<String> {
        val clusters = mutableListOf<StringBuilder>()
        var joinNext = false
        for (c in word) {
            val type = Character.getType(c)
            val combining = type == Character.NON_SPACING_MARK.toInt() ||
                type == Character.COMBINING_SPACING_MARK.toInt() ||
                type == Character.ENCLOSING_MARK.toInt()
            if (clusters.isEmpty() || (!combining && !joinNext)) {
                clusters.add(StringBuilder())
            }
            clusters.last().append(c)
            joinNext = c == '্'
        }
        return clusters.map { it.toString() }
    }

    private fun clusterDistance(a: List<String>, b: List<String>): Int {
        var prev = IntArray(b.size + 1) { it }
        var prevPrev: IntArray? = null
        for (i in 1..a.size) {
            val cur = IntArray(b.size + 1); cur[0] = i
            for (j in 1..b.size) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + cost)
                if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) {
                    cur[j] = minOf(cur[j], (prevPrev?.get(j - 2) ?: Int.MAX_VALUE - 1) + 1)
                }
            }
            prevPrev = prev; prev = cur
        }
        return prev[b.size]
    }

    fun correct(text: String): String = correct(text, null)

    /**
     * [wordFreq] = downloaded English spelling pack (word ->
     * frequency). Unknown lowercase English words get the
     * closest pack word within edit distance 2 (1 for short
     * words), highest frequency wins. Capitalized words are
     * left alone (names), as are words already in the pack.
     */
    fun correct(text: String, wordFreq: Map<String, Int>?): String {
        if (text.isBlank()) return text
        val leading = text.takeWhile { it.isWhitespace() }
        val trailing = text.takeLastWhile { it.isWhitespace() }
        var result = text.trim()

        val protectedSpans = mutableListOf<String>()
        result = protectUrlsAndEmails(result, protectedSpans)

        result = normalizeSpacing(result)
        result = applyPhraseFixes(result)
        result = applyWordFixes(result)
        if (!wordFreq.isNullOrEmpty()) result = fixSpelling(result, wordFreq)
        result = fixArticles(result)
        result = fixVerbAgreement(result)
        result = removeDoubledWords(result)
        result = capitalizeSentences(result)
        // Phrase/word fixes can reintroduce a space before
        // punctuation only via replacements that contain none,
        // but a second spacing pass is cheap and keeps the
        // invariant if the rule tables grow.
        result = normalizeSpacing(result)

        protectedSpans.forEachIndexed { index, span ->
            result = result.replace(placeholder(index), span)
        }
        return leading + result + trailing
    }

    private fun fixSpelling(text: String, wordFreq: Map<String, Int>): String {
        // Spelling-correction guard CLOSED (user 2026-12-12):
        // the roman-Bangla marker guard blocked spelling fixes
        // for any text with 2+ marker words; removed at his
        // direction, spelling now always runs.
        // Length buckets + per-word memo: scanning all 80k pack
        // words for every unknown word made a paragraph check
        // take seconds (bug hunt 2026-12-12).
        val byLength = wordFreq.entries.groupBy { it.key.length }
        val memo = mutableMapOf<String, String>()
        return Regex("[A-Za-z']+").replace(text) { m ->
            val w = m.value
            val lower = w.lowercase()
            when {
                // Apostrophe words are contractions/possessives:
                // the pack has none, so "don't" -> "donut",
                // "isn't" -> "init", "we've" -> "weave" (bug hunt
                // 2026-12-12). Word fixes already made them right.
                w.length < 2 || w.any { it.isUpperCase() } || '\'' in w -> w
                lower in wordFreq -> w
                else -> memo.getOrPut(lower) {
                    val maxDist = if (w.length <= 4) 1 else 2
                    var best: String? = null
                    // Pack frequencies are 27..222, so every real
                    // score (freq - d*1000) is negative: starting
                    // at -1 meant no candidate ever won and the
                    // pack corrected nothing (bug hunt 2026-12-12).
                    var bestScore = Int.MIN_VALUE
                    for (len in (w.length - maxDist)..(w.length + maxDist)) {
                        for ((cand, freq) in byLength[len].orEmpty()) {
                            val d = editDistance(lower, cand, maxDist)
                            if (d > maxDist) continue
                            val score = freq - d * 1000
                            if (score > bestScore) { bestScore = score; best = cand }
                        }
                    }
                    best ?: w
                }
            }
        }
    }

    private fun editDistance(a: String, b: String, max: Int): Int {
        var prev = IntArray(b.length + 1) { it }
        var prevPrev: IntArray? = null
        for (i in 1..a.length) {
            val cur = IntArray(b.length + 1); cur[0] = i
            var rowMin = cur[0]
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + cost)
                // Adjacent transposition (yuo -> you).
                if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) {
                    cur[j] = minOf(cur[j], (prevPrev?.get(j - 2) ?: Int.MAX_VALUE - 1) + 1)
                }
                rowMin = minOf(rowMin, cur[j])
            }
            if (rowMin > max) return max + 1
            prevPrev = prev; prev = cur
        }
        return prev[b.length]
    }

    // ------------------------------------------------ spacing

    private fun normalizeSpacing(text: String): String {
        var result = text
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .replace('\t', ' ')
        // Collapse runs of spaces; keep paragraph breaks.
        result = Regex(" {2,}").replace(result, " ")
        result = Regex(" *\n *").replace(result, "\n")
        result = Regex("\n{3,}").replace(result, "\n\n")
        // Repeated punctuation: ",," ";;" "।।" ".." (but keep "...").
        result = Regex("([,;:।])\\1+").replace(result, "$1")
        result = Regex("(?<!\\.)\\.{2}(?!\\.)").replace(result, ".")
        result = Regex("\\?{2,}").replace(result, "?")
        // No space before closing punctuation / brackets / %.
        result = Regex(" +([,.!?;:।%)\\]}])").replace(result, "$1")
        // No space just inside opening brackets.
        result = Regex("([(\\[{]) +").replace(result, "$1")
        // Space after , ; : । ? ! when a word follows. Digits are
        // excluded so 1,000 and 12:30 survive. \uE000 is the
        // start of a protected URL/email placeholder.
        result = Regex("([,;:।!?])(?=[A-Za-z\u0980-\u09FF\uE000])")
            .replace(result, "$1 ")
        // Space after a closing bracket when a word follows.
        result = Regex("([)\\]}])(?=[A-Za-z\u0980-\u09FF])")
            .replace(result, "$1 ")
        // Sentence glued to the next one: "hello.World".
        // Lowercase-before / Capitalized-after keeps file names
        // and abbreviations like e.g. mostly intact.
        result = Regex("(?<=[a-z])\\.(?=[A-Z][a-z])").replace(result, ". ")
        result = Regex("(?<=[A-Za-z])\\.(?=[\u0980-\u09FF])").replace(result, ". ")
        // Bangla and Latin words glued together get a space.
        result = Regex("(?<=[\u0980-\u09FF])(?=[A-Za-z])").replace(result, " ")
        result = Regex("(?<=[A-Za-z])(?=[\u0980-\u09FF])").replace(result, " ")
        return result
    }

    // ------------------------------------------------ phrases

    private val phraseFixes: List<Pair<String, String>> = listOf(
        // could of -> could have
        "could of" to "could have",
        "should of" to "should have",
        "would of" to "would have",
        "must of" to "must have",
        "might of" to "might have",
        "could not of" to "could not have",
        "should not of" to "should not have",
        "would not of" to "would not have",
        // your / its / their confusions with a clear signal word
        "your welcome" to "you're welcome",
        "its a" to "it's a",
        "its an" to "it's an",
        "its the" to "it's the",
        "its very" to "it's very",
        "its not" to "it's not",
        "its going" to "it's going",
        "its been" to "it's been",
        "their is" to "there is",
        "their are" to "there are",
        "their was" to "there was",
        "their were" to "there were",
        // there is/are agreement with a clear quantity signal
        "there is many" to "there are many",
        "there is several" to "there are several",
        "there is two" to "there are two",
        "there is three" to "there are three",
        "there is four" to "there are four",
        "there is five" to "there are five",
        "there is six" to "there are six",
        "there is seven" to "there are seven",
        "there is eight" to "there are eight",
        "there is nine" to "there are nine",
        "there is ten" to "there are ten",
        "there are a" to "there is a",
        "there are an" to "there is an",
        "there are one" to "there is one",
        // pronoun + be/have/do agreement ("if I were" and
        // "if he were" are correct subjunctive: not touched)
        "i is" to "I am",
        "i are" to "I am",
        "you is" to "you are",
        "you was" to "you were",
        "he are" to "he is",
        "she are" to "she is",
        "it are" to "it is",
        "we is" to "we are",
        "they is" to "they are",
        "we was" to "we were",
        "they was" to "they were",
        "he don't" to "he doesn't",
        "she don't" to "she doesn't",
        "it don't" to "it doesn't",
        "i doesn't" to "I don't",
        "you doesn't" to "you don't",
        "we doesn't" to "we don't",
        "they doesn't" to "they don't",
        // "it have/do" is handled in fixVerbAgreement, which
        // can see a causative before it ("let it have/do").
        "he have" to "he has",
        "she have" to "she has",
        "i has" to "I have",
        "you has" to "you have",
        "we has" to "we have",
        "they has" to "they have",
        "he do" to "he does",
        "she do" to "she does",
        // double comparatives / superlatives
        "more better" to "better",
        "more worse" to "worse",
        "more easier" to "easier",
        "more faster" to "faster",
        "more bigger" to "bigger",
        "more smaller" to "smaller",
        "more happier" to "happier",
        "most easiest" to "easiest",
        "most fastest" to "fastest",
        "most biggest" to "biggest",
        "most smallest" to "smallest",
        "most happiest" to "happiest",
        "lets go" to "let's go",
        // Bangla: negative না is written as its own word
        "যাবনা" to "যাব না",
        "করবনা" to "করব না",
        "খাবনা" to "খাব না",
        "দেখবনা" to "দেখব না",
        "আসবনা" to "আসব না",
        "পারবনা" to "পারব না",
        "চাইনা" to "চাই না",
        "জানিনা" to "জানি না",
        "বুঝিনা" to "বুঝি না",
        "হবেনা" to "হবে না",
        "করেনা" to "করে না",
        "যায়না" to "যায় না"
    )

    private fun applyPhraseFixes(text: String): String {
        var result = text
        for ((phrase, replacement) in phraseFixes) {
            result = replacePhrase(result, phrase, replacement)
        }
        // Object pronoun used as the subject at a sentence start:
        // "Him is my friend." -> "He is my friend."
        val subjectFixes = mapOf(
            "him" to "he", "her" to "she", "them" to "they", "us" to "we"
        )
        result = Regex(
            "(^|[.!?।]\\s+|\\n\\s*)(him|her|them|us)(\\s+)(is|are|was|were)(?![A-Za-z'])",
            RegexOption.IGNORE_CASE
        ).replace(result) { match ->
            val pronoun = match.groupValues[2]
            val fixed = subjectFixes.getValue(pronoun.lowercase())
            match.groupValues[1] + matchCase(pronoun, fixed) +
                match.groupValues[3] + match.groupValues[4]
        }
        return result
    }

    // ------------------------------------------------ words

    private val wordFixes: Map<String, String> = mapOf(
        // missing apostrophes
        "dont" to "don't", "cant" to "can't", "wont" to "won't",
        "isnt" to "isn't", "arent" to "aren't", "didnt" to "didn't",
        "doesnt" to "doesn't", "havent" to "haven't",
        "hasnt" to "hasn't", "hadnt" to "hadn't",
        "couldnt" to "couldn't", "shouldnt" to "shouldn't",
        "wouldnt" to "wouldn't", "thats" to "that's",
        "whats" to "what's", "heres" to "here's",
        "theres" to "there's", "im" to "I'm", "ive" to "I've",
        "youre" to "you're", "theyre" to "they're",
        "weve" to "we've", "youve" to "you've",
        "theyve" to "they've", "wouldve" to "would've",
        "couldve" to "could've", "shouldve" to "should've",
        "mustve" to "must've",
        // common misspellings
        "teh" to "the", "recieve" to "receive",
        "adress" to "address", "seperate" to "separate",
        "definately" to "definitely", "occured" to "occurred",
        "untill" to "until", "wich" to "which",
        "thier" to "their", "freind" to "friend",
        "beleive" to "believe", "acheive" to "achieve",
        "enviroment" to "environment", "goverment" to "government",
        "independant" to "independent", "neccessary" to "necessary",
        "occassion" to "occasion", "publically" to "publicly",
        "realy" to "really", "writen" to "written",
        "langauge" to "language", "grammer" to "grammar",
        "tommorow" to "tomorrow", "tomarrow" to "tomorrow",
        "happyness" to "happiness", "beautifull" to "beautiful",
        "carefull" to "careful", "usefull" to "useful",
        "helpfull" to "helpful", "successfull" to "successful",
        "succesful" to "successful", "finaly" to "finally",
        "basicly" to "basically", "generaly" to "generally",
        "usualy" to "usually", "truely" to "truly",
        "arguement" to "argument", "begginer" to "beginner",
        "calender" to "calendar", "comming" to "coming",
        "completly" to "completely", "embarass" to "embarrass",
        "experiance" to "experience", "foriegn" to "foreign",
        "fourty" to "forty", "happend" to "happened",
        "immediatly" to "immediately", "knowlege" to "knowledge",
        "libary" to "library", "noticable" to "noticeable",
        "peice" to "piece", "reccomend" to "recommend",
        "refering" to "referring", "relevent" to "relevant",
        "requirment" to "requirement", "secretery" to "secretary",
        "sieze" to "seize", "similiar" to "similar",
        "speach" to "speech", "tendancy" to "tendency",
        "tounge" to "tongue", "wierd" to "weird",
        "writting" to "writing", "alot" to "a lot",
        // proper nouns that are not ordinary words in lowercase
        // (may/march/august are skipped: they are common words)
        "monday" to "Monday", "tuesday" to "Tuesday",
        "wednesday" to "Wednesday", "thursday" to "Thursday",
        "friday" to "Friday", "saturday" to "Saturday",
        "sunday" to "Sunday",
        "january" to "January", "february" to "February",
        "april" to "April", "june" to "June", "july" to "July",
        "september" to "September", "october" to "October",
        "november" to "November", "december" to "December",
        "english" to "English", "bangla" to "Bangla",
        "bengali" to "Bengali",
        // ("ms" is skipped: it is also milliseconds)
        "mr" to "Mr", "mrs" to "Mrs",
        "dr" to "Dr", "prof" to "Prof"
    )

    private fun applyWordFixes(text: String): String {
        var result = text
        for ((word, replacement) in wordFixes) {
            result = replacePhrase(result, word, replacement)
        }
        // Standalone "i" is the pronoun.
        result = Regex("(?<![A-Za-z'])i(?![A-Za-z'])").replace(result, "I")
        return result
    }

    // ------------------------------------------------ a / an

    private val anExceptions = setOf(
        "hour", "hours", "honest", "honestly", "honour", "honor",
        "heir", "heirs", "herb", "herbs"
    )
    private val aExceptions = setOf(
        "university", "universities", "unicorn", "unicorns",
        "unique", "unit", "units", "union", "unions", "united",
        "unify", "uniform", "uniforms", "user", "users", "useful",
        "useless", "utensil", "utensils", "european", "europeans",
        "eulogy", "eulogies", "euphemism", "euphemisms",
        "one", "once", "ouija"
    )

    private fun fixArticles(text: String): String =
        Regex("(?<![A-Za-z'])(a|an)(\\s+)([A-Za-z][A-Za-z'-]*)", RegexOption.IGNORE_CASE)
            .replace(text) { match ->
                val article = match.groupValues[1]
                val next = match.groupValues[3]
                val lower = next.lowercase()
                val wantAn = when {
                    lower in anExceptions -> true
                    lower in aExceptions -> false
                    // Short acronyms are read letter by letter:
                    // an MBA, a USB. Longer ones (NASA) are words.
                    next.length in 2..3 && next.all { it.isUpperCase() } ->
                        next.first() in "AEFHILMNORSX"
                    else -> lower.first() in "aeiou"
                }
                val fixed = if (wantAn) "an" else "a"
                matchCase(article, fixed) + match.groupValues[2] + next
            }

    // ------------------------------------------------ verbs

    private val baseToThirdPerson: Map<String, String> = mapOf(
        "go" to "goes", "do" to "does", "play" to "plays",
        "like" to "likes", "want" to "wants", "need" to "needs",
        "work" to "works", "live" to "lives", "come" to "comes",
        "make" to "makes", "take" to "takes", "know" to "knows",
        "think" to "thinks", "see" to "sees", "look" to "looks",
        "use" to "uses", "find" to "finds", "give" to "gives",
        "tell" to "tells", "write" to "writes", "run" to "runs",
        // ("read" is skipped: "she read yesterday" is past tense)
        "speak" to "speaks", "buy" to "buys", "have" to "has",
        "choose" to "chooses", "say" to "says", "try" to "tries",
        "watch" to "watches", "study" to "studies",
        "teach" to "teaches", "help" to "helps", "love" to "loves",
        "eat" to "eats", "drink" to "drinks", "sleep" to "sleeps",
        "sing" to "sings", "drive" to "drives", "bring" to "brings",
        "keep" to "keeps", "feel" to "feels", "leave" to "leaves",
        "meet" to "meets", "pay" to "pays", "sit" to "sits",
        "stand" to "stands", "hear" to "hears", "grow" to "grows",
        "send" to "sends", "build" to "builds", "draw" to "draws",
        "spend" to "spends", "wear" to "wears", "win" to "wins",
        "lose" to "loses", "fall" to "falls", "begin" to "begins",
        "understand" to "understands", "remember" to "remembers",
        "happen" to "happens", "seem" to "seems", "show" to "shows"
    )

    private val causativeVerbs = setOf(
        "let", "make", "help", "watch", "see", "hear", "feel",
        "notice", "observe"
    )

    private val pastToBase: Map<String, String> = mapOf(
        "went" to "go", "saw" to "see", "came" to "come",
        "took" to "take", "gave" to "give", "wrote" to "write",
        "spoke" to "speak", "broke" to "break", "chose" to "choose",
        "drove" to "drive", "ate" to "eat", "fell" to "fall",
        "felt" to "feel", "found" to "find", "got" to "get",
        "had" to "have", "knew" to "know", "left" to "leave",
        "lost" to "lose", "made" to "make", "paid" to "pay",
        "ran" to "run", "said" to "say", "sent" to "send",
        "sat" to "sit", "stood" to "stand", "taught" to "teach",
        "thought" to "think", "told" to "tell",
        "understood" to "understand", "wore" to "wear",
        "won" to "win", "bought" to "buy", "brought" to "bring",
        "built" to "build", "caught" to "catch", "kept" to "keep",
        "met" to "meet", "slept" to "sleep", "spent" to "spend",
        "grew" to "grow", "drew" to "draw", "began" to "begin",
        "drank" to "drink", "sang" to "sing", "swam" to "swim",
        "forgot" to "forget", "hid" to "hide", "rode" to "ride",
        "rose" to "rise", "shook" to "shake", "stole" to "steal",
        "threw" to "throw", "woke" to "wake", "heard" to "hear",
        "held" to "hold", "became" to "become"
    )

    private fun fixVerbAgreement(text: String): String {
        var result = text
        // he/she/it + base verb -> third person ("he go" -> "he goes")
        for ((base, third) in baseToThirdPerson) {
            val input = result
            result = Regex(
                "(?<![A-Za-z'])(he|she|it)(\\s+)($base)(?![A-Za-z'])",
                RegexOption.IGNORE_CASE
            ).replace(input) { match ->
                // Causative/perception verbs take "it" + base
                // verb correctly: "let it go", "make it work",
                // "watch it fall" must not become "it goes" etc.
                val previousWord = input
                    .substring(0, match.range.first)
                    .trimEnd()
                    .takeLastWhile { it.isLetter() }
                    .lowercase()
                if (match.groupValues[1].lowercase() == "it" &&
                    previousWord in causativeVerbs
                ) {
                    match.value
                } else {
                    match.groupValues[1] + match.groupValues[2] +
                        matchCase(match.groupValues[3], third)
                }
            }
            // I/you/we/they + third person -> base ("they goes" -> "they go")
            result = Regex(
                "(?<![A-Za-z'])(i|you|we|they)(\\s+)($third)(?![A-Za-z'])",
                RegexOption.IGNORE_CASE
            ).replace(result) { match ->
                match.groupValues[1] + match.groupValues[2] +
                    matchCase(match.groupValues[3], base)
            }
        }
        // did / didn't + past tense -> base ("did went" -> "did go")
        for ((past, base) in pastToBase) {
            result = Regex(
                "(?<![A-Za-z'])(did|didn't)(\\s+(?:not\\s+)?)($past)(?![A-Za-z'])",
                RegexOption.IGNORE_CASE
            ).replace(result) { match ->
                match.groupValues[1] + match.groupValues[2] +
                    matchCase(match.groupValues[3], base)
            }
        }
        return result
    }

    // ------------------------------------------------ doubled words

    private val doubledWordExclusions = setOf(
        // Legitimate or expressive repeats.
        "had", "that", "very", "so", "ha", "no", "yes"
    )

    private fun removeDoubledWords(text: String): String {
        val pattern = Regex(
            "(?<![A-Za-z\u0980-\u09FF'])" +
                "([A-Za-z]+|[\u0980-\u09FF]+)(\\s+)\\1" +
                "(?![A-Za-z\u0980-\u09FF'])",
            RegexOption.IGNORE_CASE
        )
        var result = text
        // Repeat so "the the the" collapses fully.
        while (true) {
            val next = pattern.replace(result) { match ->
                val word = match.groupValues[1]
                val second = match.value.substringAfterLast(' ', match.value)
                    .substringAfterLast('\n')
                when {
                    word.lowercase() in doubledWordExclusions -> match.value
                    // "John John" may be a name; only collapse a
                    // capitalized repeat when it is a common word
                    // shape (second copy lowercase).
                    word.first().isUpperCase() &&
                        second.firstOrNull()?.isUpperCase() == true &&
                        word.lowercase() !in setOf("the", "a", "an") ->
                        match.value
                    else -> word
                }
            }
            if (next == result) return result
            result = next
        }
    }

    // ------------------------------------------------ capitalization

    private val abbreviations = setOf(
        "mr", "mrs", "ms", "dr", "prof", "sr", "jr", "vs", "st",
        "approx", "dept", "fig", "no"
    )

    private fun capitalizeSentences(text: String): String {
        val pattern = Regex(
            "(^|\\n[ ]*|[.!?।][ ]+)([\"'“‘(\\[]*)([a-z])"
        )
        return pattern.replace(text) { match ->
            val prefix = match.groupValues[1]
            // "e.g. this" / "Mr. smith" / "J. rowling": a period
            // after an abbreviation or a single letter does not
            // start a new sentence.
            if (prefix.startsWith(".")) {
                val before = text.substring(0, match.range.first)
                // Ellipsis: "wait... then" continues lowercase.
                if (before.endsWith("..")) return@replace match.value
                val previousWord = before.takeLastWhile { it.isLetter() }
                if (previousWord.length == 1 ||
                    previousWord.lowercase() in abbreviations
                ) {
                    return@replace match.value
                }
            }
            prefix + match.groupValues[2] +
                match.groupValues[3].uppercase()
        }
    }

    // ------------------------------------------------ helpers

    private fun placeholder(index: Int): String = "\uE000$index\uE001"

    private fun protectUrlsAndEmails(
        text: String,
        spans: MutableList<String>
    ): String {
        val pattern = Regex(
            "(?i)(?:https?://|www\\.)\\S+" +
                "|[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}"
        )
        return pattern.replace(text) { match ->
            var span = match.value
            var suffix = ""
            // Sentence punctuation after a URL/email is not part
            // of it: keep it outside the placeholder so spacing
            // and capitalization rules can still see it.
            while (span.isNotEmpty() && span.last() in ".,!?;:।") {
                suffix = span.last() + suffix
                span = span.dropLast(1)
            }
            if (span.endsWith(")") && !span.contains("(")) {
                suffix = ")" + suffix
                span = span.dropLast(1)
            }
            spans.add(span)
            placeholder(spans.lastIndex) + suffix
        }
    }

    /**
     * Whole-phrase replacement with word boundaries on both
     * sides (Bangla phrases use Bangla boundaries) and the
     * match's capitalization carried over to the replacement.
     */
    private fun replacePhrase(
        text: String,
        phrase: String,
        replacement: String
    ): String {
        val isBangla = phrase.any { it in '\u0980'..'\u09FF' }
        val boundary = if (isBangla) "[\u0980-\u09FF]" else "[A-Za-z']"
        val body = phrase.split(' ')
            .joinToString("\\s+") { Regex.escape(it) }
        val pattern = Regex(
            "(?<!$boundary)$body(?!$boundary)",
            RegexOption.IGNORE_CASE
        )
        return pattern.replace(text) { match ->
            matchCase(match.value, replacement)
        }
    }

    private fun matchCase(matched: String, replacement: String): String {
        val letters = matched.filter { it.isLetter() }
        return when {
            letters.length > 1 && letters.all { it.isUpperCase() } ->
                replacement.uppercase()
            matched.firstOrNull()?.isUpperCase() == true ->
                replacement.replaceFirstChar { it.uppercase() }
            else -> replacement
        }
    }
}
