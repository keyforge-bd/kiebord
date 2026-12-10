package com.codepotro.borno.feature.ime.voice

/**
 * Text-only emotion analysis for voice dictation punctuation
 * (user 2026-12-11: "ও মাই গড বললাম, টেক্সট দেখেও বোঝা উচিত",
 * "খারাপ খবর বললাম, টেক্সটের ধরন দেখে বোঝা যায় না?",
 * "আমি অনেক খুশি হয়েছি এটা দেখে বুঝবে না?",
 * "এগুলো অ্যানালাইসিসের সিস্টেম বানাও").
 *
 * The recognizer gives us text, not tone, so the final mark has to
 * be read off the words themselves. This is a small deterministic
 * scoring system, fully on-device, no model and no cloud:
 *
 *  - interjections and strong exclamatory phrases score 3 alone
 *    (ও মাই গড, wow, অভিনন্দন, সাবধান, বিশ্বাস হচ্ছে না…);
 *  - an emotion word scores 1 (খুশি, অবাক, মন খারাপ…) and only
 *    becomes exclamatory with an intensifier (+2: অনেক, খুব,
 *    ভীষণ, very, so…), so a plain statement stays a statement:
 *    "আমি খুশি।" but "আমি অনেক খুশি হয়েছি!";
 *  - exclamatory constructions (কী সুন্দর, কত ভালো লাগছে) score 3
 *    even though they start with a question-looking word;
 *  - negation ("আমি অনেক খুশি না") and conditionals
 *    ("যদি খুশি হও…") suppress the emotion reading;
 *  - threshold is 3: below it the caller keeps dari/period, and
 *    a real question still wins "?" over "!" in the caller.
 *
 * Sad or bad-news statements are deliberately NOT forced to "!":
 * "সে মারা গেছে।" and "একটা খারাপ খবর আছে।" stay dari; only the
 * shocked/strong forms ("হায়, সে মারা গেছে!", "খুব খারাপ খবর
 * শুনলাম!") cross the threshold. Overusing "!" on every sad
 * sentence would be worse than missing one.
 */
enum class VoiceEmotionKind {
    JOY, SURPRISE, SORROW, CELEBRATION, URGENCY, PRAISE
}

data class VoiceEmotionAnalysis(
    val score: Int,
    val kind: VoiceEmotionKind?,
    /** কী সুন্দর / কত ভালো style: wins over the question rule. */
    val exclamatoryConstruction: Boolean = false
) {
    val exclamatory: Boolean get() = score >= EXCLAMATION_THRESHOLD

    companion object {
        const val EXCLAMATION_THRESHOLD = 3
    }
}

object VoiceTextEmotion {

    // Score 3 alone: the phrase itself is an exclamation.
    private val STRONG_PHRASES: List<Pair<String, VoiceEmotionKind>> = listOf(
        // Interjections
        "ও মাই গড" to VoiceEmotionKind.SURPRISE,
        "ওহ মাই গড" to VoiceEmotionKind.SURPRISE,
        "oh my god" to VoiceEmotionKind.SURPRISE,
        "omg" to VoiceEmotionKind.SURPRISE,
        "ওয়াও" to VoiceEmotionKind.SURPRISE,
        "wow" to VoiceEmotionKind.SURPRISE,
        "হায় হায়" to VoiceEmotionKind.SORROW,
        "ইয়া আল্লাহ" to VoiceEmotionKind.SURPRISE,
        "হে আল্লাহ" to VoiceEmotionKind.SURPRISE,
        "সুবহানাল্লাহ" to VoiceEmotionKind.SURPRISE,
        "মাশাআল্লাহ" to VoiceEmotionKind.PRAISE,
        "আলহামদুলিল্লাহ" to VoiceEmotionKind.JOY,
        "হুররে" to VoiceEmotionKind.JOY,
        "ইয়াহু" to VoiceEmotionKind.JOY,
        "hurray" to VoiceEmotionKind.JOY,
        "yay" to VoiceEmotionKind.JOY,
        "বাহ বাহ" to VoiceEmotionKind.PRAISE,
        "বাহ" to VoiceEmotionKind.PRAISE,
        "আহা" to VoiceEmotionKind.JOY,
        "হায়" to VoiceEmotionKind.SORROW,
        "হায়রে" to VoiceEmotionKind.SORROW,
        "দারুণ হয়েছে" to VoiceEmotionKind.PRAISE,
        "দারুণ হলো" to VoiceEmotionKind.PRAISE,
        "দারুণ কাজ" to VoiceEmotionKind.PRAISE,
        // Celebration / greetings that are spoken as exclamations
        "অভিনন্দন" to VoiceEmotionKind.CELEBRATION,
        "congratulations" to VoiceEmotionKind.CELEBRATION,
        "শুভ জন্মদিন" to VoiceEmotionKind.CELEBRATION,
        "happy birthday" to VoiceEmotionKind.CELEBRATION,
        "ঈদ মোবারক" to VoiceEmotionKind.CELEBRATION,
        "শুভ নববর্ষ" to VoiceEmotionKind.CELEBRATION,
        "happy new year" to VoiceEmotionKind.CELEBRATION,
        // Urgency / warning
        "সাবধান" to VoiceEmotionKind.URGENCY,
        "বাঁচাও" to VoiceEmotionKind.URGENCY,
        "আগুন লেগেছে" to VoiceEmotionKind.URGENCY,
        "watch out" to VoiceEmotionKind.URGENCY,
        "help me" to VoiceEmotionKind.URGENCY,
        // Disbelief / shock
        "বিশ্বাস করতে পারছি না" to VoiceEmotionKind.SURPRISE,
        "বিশ্বাসই হচ্ছে না" to VoiceEmotionKind.SURPRISE,
        "বিশ্বাস হচ্ছে না" to VoiceEmotionKind.SURPRISE,
        "কী আশ্চর্য" to VoiceEmotionKind.SURPRISE,
        "কি আশ্চর্য" to VoiceEmotionKind.SURPRISE,
        "অবিশ্বাস্য" to VoiceEmotionKind.SURPRISE,
        "unbelievable" to VoiceEmotionKind.SURPRISE,
        "incredible" to VoiceEmotionKind.SURPRISE,
        // Strong praise
        "চমৎকার" to VoiceEmotionKind.PRAISE,
        "অসাধারণ" to VoiceEmotionKind.PRAISE,
        "দুর্দান্ত" to VoiceEmotionKind.PRAISE,
        "ফাটাফাটি" to VoiceEmotionKind.PRAISE,
        "amazing" to VoiceEmotionKind.PRAISE,
        "awesome" to VoiceEmotionKind.PRAISE,
        "fantastic" to VoiceEmotionKind.PRAISE,
        "wonderful" to VoiceEmotionKind.PRAISE,
        "excellent" to VoiceEmotionKind.PRAISE
    )

    // Score 2: strong, but needs one more signal (an intensifier,
    // another emotion word, or a second medium phrase).
    private val MEDIUM_PHRASES: List<Pair<String, VoiceEmotionKind>> = listOf(
        "দারুণ" to VoiceEmotionKind.PRAISE,
        "জোস" to VoiceEmotionKind.PRAISE,
        "দুঃসংবাদ" to VoiceEmotionKind.SORROW,
        "আনন্দে আত্মহারা" to VoiceEmotionKind.JOY,
        "মন ভরে গেছে" to VoiceEmotionKind.JOY,
        "great news" to VoiceEmotionKind.JOY,
        "bad news" to VoiceEmotionKind.SORROW
    )

    // Score 1: an emotion is named, but naming it is a statement
    // until an intensifier makes it an exclamation.
    private val EMOTION_PHRASES: List<Pair<String, VoiceEmotionKind>> = listOf(
        "খুশি" to VoiceEmotionKind.JOY,
        "আনন্দিত" to VoiceEmotionKind.JOY,
        "আনন্দ" to VoiceEmotionKind.JOY,
        "উচ্ছ্বসিত" to VoiceEmotionKind.JOY,
        "উল্লসিত" to VoiceEmotionKind.JOY,
        "গর্বিত" to VoiceEmotionKind.JOY,
        "উত্তেজিত" to VoiceEmotionKind.JOY,
        "happy" to VoiceEmotionKind.JOY,
        "glad" to VoiceEmotionKind.JOY,
        "excited" to VoiceEmotionKind.JOY,
        "অবাক" to VoiceEmotionKind.SURPRISE,
        "বিস্মিত" to VoiceEmotionKind.SURPRISE,
        "হতবাক" to VoiceEmotionKind.SURPRISE,
        "surprised" to VoiceEmotionKind.SURPRISE,
        "shocked" to VoiceEmotionKind.SURPRISE,
        "খারাপ খবর" to VoiceEmotionKind.SORROW,
        "মন খারাপ" to VoiceEmotionKind.SORROW,
        "কষ্ট পেলাম" to VoiceEmotionKind.SORROW,
        "দুঃখ পেলাম" to VoiceEmotionKind.SORROW,
        "ভয় পেয়েছি" to VoiceEmotionKind.SORROW,
        "আতঙ্কিত" to VoiceEmotionKind.SORROW,
        "sad" to VoiceEmotionKind.SORROW,
        "ভালো লাগছে" to VoiceEmotionKind.JOY,
        "মজা লাগছে" to VoiceEmotionKind.JOY,
        "সুন্দর" to VoiceEmotionKind.PRAISE
    )

    // +2, only counted when an emotion/medium phrase is present.
    private val INTENSIFIERS = setOf(
        "অনেক", "খুব", "ভীষণ", "অত্যন্ত", "সত্যিই", "সত্যি",
        "একদম", "পুরোপুরি", "দারুণভাবে", "বেশি",
        "very", "really", "extremely", "super", "so", "truly"
    )

    // কী/কত + adjective is praise, not a question:
    // "কী সুন্দর লাগছে তোমাকে!" / "কত ভালো লাগছে!"
    private val EXCLAMATORY_ADJECTIVES = setOf(
        "সুন্দর", "ভালো", "চমৎকার", "দারুণ", "মজার", "বড়",
        "ছোট্ট", "মিষ্টি", "লক্ষ্মী", "শান্ত"
    )

    // The emotion is denied, not expressed.
    private val NEGATED_EMOTIONS = listOf(
        "খুশি না", "খুশি নই", "খুশি নন", "খুশি হতে পারলাম না",
        "আনন্দিত না", "অবাক না", "অবাক হইনি", "ভালো লাগছে না",
        "মজা লাগছে না", "not happy", "not glad", "not excited",
        "not surprised"
    )

    fun analyze(text: String): VoiceEmotionAnalysis {
        val normalized = normalize(text)
        if (normalized.isEmpty()) return VoiceEmotionAnalysis(0, null)
        val padded = " $normalized "
        val words = normalized.split(' ')

        // Conditional/hypothetical emotion is not an exclamation:
        // "যদি তুমি খুশি হও তাহলে যাব।"
        if (words.firstOrNull() == "যদি" || words.firstOrNull() == "if") {
            return VoiceEmotionAnalysis(0, null)
        }
        if (NEGATED_EMOTIONS.any { padded.contains(" $it ") || normalized.endsWith(it) }) {
            return VoiceEmotionAnalysis(0, null)
        }

        // Exclamatory construction first: it must beat the
        // question rule that sees কী/কত as a question starter.
        if (words.size >= 2 && words[0] in setOf("কী", "কি", "কত", "কেমন") &&
            words[1] in EXCLAMATORY_ADJECTIVES
        ) {
            return VoiceEmotionAnalysis(
                VoiceEmotionAnalysis.EXCLAMATION_THRESHOLD,
                VoiceEmotionKind.PRAISE,
                exclamatoryConstruction = true
            )
        }

        var score = 0
        var kind: VoiceEmotionKind? = null
        var bestTier = 0

        fun hit(phrase: String, phraseKind: VoiceEmotionKind, tier: Int) {
            if (padded.contains(" $phrase ") || normalized == phrase ||
                normalized.startsWith("$phrase ") || normalized.endsWith(" $phrase")
            ) {
                score += tier
                if (tier > bestTier) {
                    bestTier = tier
                    kind = phraseKind
                }
            }
        }

        for ((phrase, phraseKind) in STRONG_PHRASES) hit(phrase, phraseKind, 3)
        // Elongated Latin interjections: "wowww", "yesss", "yayyy".
        if (words.any { w ->
                (w.startsWith("wow") && w.all { it == 'w' || it == 'o' }) ||
                    (w.startsWith("yay") && w.all { it == 'y' || it == 'a' }) ||
                    (w.startsWith("yes") && w.all { it == 'y' || it == 'e' || it == 's' } &&
                        w.length > 3)
            }
        ) {
            score += 3
            if (kind == null) kind = VoiceEmotionKind.SURPRISE
        }
        if (score >= VoiceEmotionAnalysis.EXCLAMATION_THRESHOLD) {
            return VoiceEmotionAnalysis(score, kind)
        }

        var emotionPresent = false
        for ((phrase, phraseKind) in MEDIUM_PHRASES) {
            val before = score
            hit(phrase, phraseKind, 2)
            if (score > before) emotionPresent = true
        }
        for ((phrase, phraseKind) in EMOTION_PHRASES) {
            val before = score
            hit(phrase, phraseKind, 1)
            if (score > before) emotionPresent = true
        }
        if (emotionPresent && words.any { it in INTENSIFIERS }) {
            score += 2
        }
        return VoiceEmotionAnalysis(score, kind)
    }

    private fun normalize(text: String): String =
        text.lowercase()
            // Recognizer may emit precomposed য়/ড়/ঢ় while the
            // phrase lists use the decomposed য+় form (or the
            // reverse); fold both to decomposed before matching.
            .replace("\u09DF", "\u09AF\u09BC")
            .replace("\u09DC", "\u09A1\u09BC")
            .replace("\u09DD", "\u09A2\u09BC")
            .replace(Regex("[।.?!…,;:\"'“”‘’()\\[\\]{}]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
}
