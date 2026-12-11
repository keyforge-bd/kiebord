package com.codepotro.borno.feature.ime.translit

import java.util.regex.Matcher
import java.util.regex.Pattern

/**
 * BSTI engine that implements Bengali National typing rules:
 * - Traditional mode: pre-kar reordering, dual-kar composition, pre-kar conjunct continuation,
 *   ZWSP parking, phala-after-kar reordering, chandrabindu reordering, and reph reordering.
 * - Modern mode: standard direct Unicode entry while preserving Hasanta + Kar -> Independent Vowels,
 *   double-hasanta -> standalone hasanta, and অ + া -> আ.
 *   derived from Borno Keyboard BSTI Engine by Jayed Ahsan.
 */
object BengaliBstiEngine {

    const val BENGALI_HASANTA = 0x09CD // ্
    const val BENGALI_NUKTA = 0x09BC   // ়
    const val BENGALI_RA = 0x09B0      // র
    const val BENGALI_YA = 0x09AF      // য
    const val BENGALI_YAA = 0x09DF     // য়
    const val BENGALI_KHANDA_TA = 0x09CE // ৎ
    const val BENGALI_CHANDRABINDU = 0x0981 // ঁ
    const val BENGALI_A = 0x0985        // অ
    const val BENGALI_AA = 0x0986       // আ
    const val BENGALI_ZWNJ = 0x200C     // ZWNJ
    const val BENGALI_ZWSP = 0x200B     // ZWSP

    const val BENGALI_KAR_AA = 0x09BE  // া
    const val BENGALI_KAR_I = 0x09BF   // ি
    const val BENGALI_KAR_II = 0x09C0  // ী
    const val BENGALI_KAR_U = 0x09C1   // ু
    const val BENGALI_KAR_UU = 0x09C2  // ূ
    const val BENGALI_KAR_RRI = 0x09C3 // ৃ
    const val BENGALI_KAR_E = 0x09C7   // ে
    const val BENGALI_KAR_AI = 0x09C8  // ৈ
    const val BENGALI_KAR_O = 0x09CB   // ো
    const val BENGALI_KAR_AU = 0x09CC  // ৌ
    const val BENGALI_AU_LENGTH_MARK = 0x09D7 // ৗ

    // Precompiled regex patterns for BSTI / Bijoy typing rules
    // Consonants, each optionally followed by nukta: decomposed ড়/ঢ়/য়/ব়
    // (ড+়) must count as one consonant like precomposed ড়, or cluster
    // rules (manual reph, pre-kar jump) break on them - the alone-nukta
    // key added in v0.3.37 makes decomposed forms common.
    private const val C = "(?:[\\u0995-\\u09B9\\u09DC-\\u09DF\\u09CE]\\u09BC?)"
    private const val CLUSTER = "(?:$C(?:\\u09CD$C)*+)" // Consonant cluster
    private const val ALL_KARS = "[\\u09BE-\\u09CC\\u09D7]" // All kars
    private const val PRE_KARS = "[\\u09BF\\u09C7\\u09C8\\u09CB\\u09CC]" // Pre-kars

    private val PATTERN_RA_PRE_KAR_JA_PHALA = Pattern.compile("\\u09B0\\u09CD($PRE_KARS)\\u09AF$")
    private val PATTERN_CHANDRABINDU_PHALA = Pattern.compile("(\\u0981)(\\u09CD[\\u09B0\\u09AF]|\\u09BC?\\u09CD[\\u09B0\\u09AF])$")
    // Only non-pre kars swap after chandrabindu (ঁ + া -> া + ঁ). A pre-kar
    // (ি/ে/ৈ/ো/ৌ) typed after ঁ belongs to the NEXT consonant (চাঁ + ে + দ
    // = চাঁদের); swapping it before ঁ corrupts the word (চােঁদর).
    private val PATTERN_CHANDRABINDU_KAR = Pattern.compile("(\\u0981)([\\u09BE\\u09C0-\\u09C3\\u09D7])$")
    // Pre-kar typed right after chandrabindu parks with ZWSP and jumps over
    // the next cluster (চাঁ + ে + দ -> চাঁদের, তাঁ + ে + দ -> তাঁদের).
    private val PATTERN_INSERT_ZWSP_AFTER_CHANDRABINDU = Pattern.compile("(\\u0981)($PRE_KARS)$")
    private val PATTERN_DUAL_KAR_O = Pattern.compile("($CLUSTER)\\u09C7\\u09BE$")
    // ৌ (09CC) is a dedicated key in BSTI — only the Au Length Mark ৗ (09D7) completes the dual-kar
    private val PATTERN_DUAL_KAR_AU = Pattern.compile("($CLUSTER)\\u09C7\\u09D7$")
    private val PATTERN_REPH = Pattern.compile("($CLUSTER$ALL_KARS*+\\u0981*+)\\u09B0\\u09CD$")
    private val PATTERN_PHALA_AFTER_KAR = Pattern.compile("($ALL_KARS)(\\u09CD[\\u09B0\\u09AF]|\\u09BC?\\u09CD[\\u09B0\\u09AF])$")
    private val PATTERN_DUAL_KAR_AI = Pattern.compile("($CLUSTER)\\u09C7\\u09BF$")
    private val PATTERN_PRE_KAR_CONJUNCT = Pattern.compile("($CLUSTER)($PRE_KARS)(\\u09CD$C)$")
    private val PATTERN_PRE_KAR_SINGLE = Pattern.compile("(^|[^\\u0995-\\u09B9\\u09DC-\\u09DF\\u09CE])($PRE_KARS)($CLUSTER)$")
    private val PATTERN_INSERT_ZWSP = Pattern.compile("($CLUSTER)($PRE_KARS)$")
    // Fires when a new pre-kar is typed after a cluster that already has a kar attached
    // e.g. কে + ি → কে​ি (parks ি for the next consonant, preventing dual-kar collapse)
    private val PATTERN_INSERT_ZWSP_AFTER_KAR = Pattern.compile("($CLUSTER$ALL_KARS++)($PRE_KARS)$")
    private val PATTERN_PRE_KAR_WITH_ZWSP = Pattern.compile("\\u200B($PRE_KARS)($CLUSTER)$")
    private val PATTERN_CLEANUP_ZWSP = Pattern.compile("\\u200B(?![$PRE_KARS]$)")
    // Nukta typed after a kar (বা+ি+ড+়: the ি already jumped after ড,
    // then ় lands after the kar -> বাডি়). Nukta binds the consonant,
    // never the kar, so swap it before the kar (বাড়ি).
    private val PATTERN_KAR_NUKTA = Pattern.compile(
        "([\\u0995-\\u09B9\\u09DC-\\u09DF\\u09CE])($ALL_KARS)\\u09BC$"
    )

    fun isBengaliKar(codePoint: Int): Boolean {
        return (codePoint in BENGALI_KAR_AA..BENGALI_KAR_AU) || codePoint == BENGALI_AU_LENGTH_MARK
    }

    fun isBengaliPreKar(codePoint: Int): Boolean {
        return codePoint == BENGALI_KAR_I ||  // ি
               codePoint == BENGALI_KAR_E ||  // ে
               codePoint == BENGALI_KAR_AI || // ৈ
               codePoint == BENGALI_KAR_O ||  // ো
               codePoint == BENGALI_KAR_AU    // ৌ
    }

    fun isBengaliConsonant(codePoint: Int): Boolean {
        return (codePoint in 0x0995..0x09A8)
                || (codePoint in 0x09AA..0x09B0)
                || codePoint == 0x09B2
                || (codePoint in 0x09B6..0x09B9)
                || codePoint == 0x09DC
                || codePoint == 0x09DD
                || codePoint == 0x09DF
                || codePoint == BENGALI_KHANDA_TA
    }

    fun getBengaliVowelForKar(karCodePoint: Int): Int {
        return when (karCodePoint) {
            BENGALI_KAR_AA -> 0x0986  // া -> আ
            BENGALI_KAR_I -> 0x0987   // ি -> ই
            BENGALI_KAR_II -> 0x0988  // ী -> ঈ
            BENGALI_KAR_U -> 0x0989   // ু -> উ
            BENGALI_KAR_UU -> 0x098A  // ূ -> ঊ
            BENGALI_KAR_RRI -> 0x098B // ৃ -> ঋ
            BENGALI_KAR_E -> 0x098F   // ে -> এ
            BENGALI_KAR_AI -> 0x0990  // ৈ -> ঐ
            BENGALI_KAR_O -> 0x0993   // ো -> ও
            BENGALI_KAR_AU -> 0x0994  // ৌ -> ঔ
            BENGALI_AU_LENGTH_MARK -> 0x0994 // ৗ -> ঔ
            else -> karCodePoint
        }
    }

    /**
     * Applies Bijoy / BSTI typing rules with configurable Traditional Mode.
     * Hasanta + Kar -> Independent Vowels applies to both modes.
     * Pre-kar and sequence reordering apply only in Traditional Mode.
     *
     * @param text The current composing text after key entry.
     * @param primaryCode The codePoint of the most recent key event.
     * @param isTraditionalMode If true, applies pre-kar and Bijoy sequence reordering.
     * @param isFromMacro If true, indicates multi-character entry such as a Phala key.
     * @return The transformed Unicode text.
     */
    fun applyBstiRules(
        text: String,
        primaryCode: Int,
        isTraditionalMode: Boolean = false,
        isFromMacro: Boolean = false
    ): String {
        if (text.length < 2) {
            return text
        }

        // 1. Hasanta + Kar -> Independent Vowel (Both Traditional and Modern)
        if (isBengaliKar(primaryCode)) {
            val len = text.length
            val karLen = Character.charCount(primaryCode)
            if (len >= karLen + 1) {
                val prevCode = text.codePointBefore(len - karLen)
                if (prevCode == BENGALI_HASANTA) {
                    val vowel = getBengaliVowelForKar(primaryCode)
                    return text.substring(0, len - karLen - 1) + String(Character.toChars(vowel))
                }
            }
        }

        // 1b. Hasanta + Au Length Mark (্ + ৗ) -> ঔ (Both modes)
        if (text.endsWith("\u09CD\u09D7")) {
            return text.substring(0, text.length - 2) + "\u0994"
        }

        // 2. gg (্ + ্) -> ্‌ (Standalone Hasanta U+09CD U+200C) (Both modes)
        if (text.endsWith("\u09CD\u09CD")) {
            return text.substring(0, text.length - 2) + "\u09CD\u200C"
        }

        // 3. Ff (অ + া) -> আ (Both modes)
        if (text.endsWith("\u0985\u09BE")) {
            return text.substring(0, text.length - 2) + "\u0986"
        }

        // 4. Ra + Ja-Phala (র + ্য) -> ব়্য (Both modes to prevent rendering as Reph র্য)
        if (primaryCode != BENGALI_YA || isFromMacro) {
            if (text.endsWith("\u09B0\u09CD\u09AF")) {
                return text.substring(0, text.length - 3) + "\u09AC\u09BC\u09CD\u09AF"
            }
            if (text.endsWith("\u09B0\u0981\u09CD\u09AF")) {
                return text.substring(0, text.length - 4) + "\u09AC\u09BC\u09CD\u09AF\u0981"
            }
        }

        // Nukta after kar -> before kar (both modes; see PATTERN_KAR_NUKTA).
        if (primaryCode == BENGALI_NUKTA) {
            val mNukta = PATTERN_KAR_NUKTA.matcher(text)
            if (mNukta.find()) {
                return mNukta.replaceFirst("$1\\u09BC$2")
            }
        }

        var result = text
        var m: Matcher

        // 4b. Manual reph (cluster + র + ্ as separate keys) reorders like
        // the dedicated র্ key in BOTH modes (Facebook report 2026-12-11:
        // Unijoy defaults to modern mode, so gating this on Traditional
        // made Bijoy-order reph impossible there). Pack layouts (অক্ষর /
        // InScript / Unijoy) have no র্ macro key, so Bijoy-order reph was
        // impossible there: কর্ম typed ক+ম+র+্ came out কমর্. Guards keep
        // logical-order typing intact where it is distinguishable:
        // - a non-pre kar on a SINGLE-consonant cluster (কার্, সূর্) means
        //   the র্ belongs to the NEXT consonant (কার্য, সূর্য
        //   logical-first) — no reorder. A pre-kar (কির্, কের্) only
        //   occurs in Bijoy order — reorder. A kar on a MULTI-consonant
        //   cluster (শমা+র্, দুগা+র্) is Bijoy full-cluster-before-reph
        //   (শর্মা, দুর্গা were untypable manually) — reorder.
        // - a single bare consonant at word start (কর্) is the logical
        //   start of কর্ম/বর্ণ — no reorder. (Word-initial র্ক alone stays
        //   কর্ manually; the র্ macro key still produces it.)
        if (primaryCode == BENGALI_HASANTA && result.endsWith("\u09B0\u09CD")) {
            m = PATTERN_REPH.matcher(result)
            if (m.find()) {
                val cluster = m.group(1)
                // The regex cluster is only the LAST consonant+kar
                // (মা in শমা+র্); Bijoy full-cluster-before-reph is
                // recognised by a syllable right before it (শ before
                // মা, দু before গা). Word-initial কার্ / vowel-initial
                // অকার্ keep the logical-order guard.
                val before = result.substring(0, m.start(1))
                val precededBySyllable = before.isNotEmpty() &&
                    (isBengaliConsonant(before.last().code) ||
                        (isBengaliKar(before.last().code) && before.length >= 2 &&
                            isBengaliConsonant(before[before.lastIndex - 1].code)))
                val hasNonPreKar = !precededBySyllable && cluster.any { ch ->
                    val cp = ch.code
                    isBengaliKar(cp) && !isBengaliPreKar(cp)
                }
                val isWordInitialSingleConsonant = m.start(1) == 0 &&
                    !cluster.contains('\u09CD') &&
                    cluster.none { isBengaliKar(it.code) }
                // Modern mode is logical-order by default, so a manual
                // র+্ there is ambiguous: স্বর্ণ/স্পর্শ/ঐশ্বর্য (conjunct
                // cluster + র্ + consonant), যুক্তবর্ণ (bare ব after a
                // long prefix) and কীবোর্ড (pre-kar cluster বো) are
                // logical typing and must NOT flip. Only reorder the
                // unambiguous Bijoy shapes in modern mode:
                // - kar-cluster: non-pre kar on the cluster with a
                //   syllable before it (শমা+র্ শর্মা, দুগা+র্ দুর্গা), or
                // - bare single-consonant cluster after one short
                //   syllable (ক+ম+র্ কর্ম, অ+থ+র্ অর্থ, সূ+য+র্ সূর্য).
                // Traditional mode keeps the full Bijoy reading.
                val modernGuardOk = if (isTraditionalMode) {
                    true
                } else {
                    val clusterHasKar = cluster.any { isBengaliKar(it.code) }
                    val clusterHasPreKar = cluster.any { isBengaliPreKar(it.code) }
                    val clusterConsonants = cluster.count { isBengaliConsonant(it.code) }
                    val karCluster = clusterHasKar && !clusterHasPreKar &&
                        precededBySyllable
                    val beforeIsShortSyllable =
                        (before.length == 1 &&
                            (isBengaliConsonant(before[0].code) ||
                                before[0].code in 0x0985..0x0994)) ||
                        (before.length == 2 &&
                            isBengaliConsonant(before[0].code) &&
                            (isBengaliKar(before[1].code) ||
                                before[1].code == BENGALI_NUKTA)) ||
                        (before.length == 3 &&
                            isBengaliConsonant(before[0].code) &&
                            before[1].code == BENGALI_NUKTA &&
                            isBengaliKar(before[2].code))
                    val bareAfterShortSyllable = !clusterHasKar &&
                        !cluster.contains('\u09CD') &&
                        clusterConsonants == 1 && beforeIsShortSyllable
                    karCluster || bareAfterShortSyllable
                }
                if (!hasNonPreKar && !isWordInitialSingleConsonant && modernGuardOk) {
                    result = applyRephReordering(result)
                }
            }
        }

        // If not in Traditional Mode, skip pre-kar, dual-kar, phala reordering
        if (!isTraditionalMode) {
            return result
        }

        if (isBengaliPreKar(primaryCode)) {
            // Dual-kar ৈ: ে + cluster + ি is ONE syllable in Bijoy order
            // (ে + ব + ি = বৈ, বৈঠক). Parking this ি for the next consonant
            // broke it (বেঠিক), so let PATTERN_DUAL_KAR_AI collapse it below.
            val isDualKarAi = primaryCode == BENGALI_KAR_I &&
                PATTERN_DUAL_KAR_AI.matcher(result).find()
            if (!isDualKarAi) {
                m = PATTERN_INSERT_ZWSP_AFTER_CHANDRABINDU.matcher(result)
                if (m.find()) {
                    result = m.replaceFirst("$1\u200B$2")
                } else {
                    m = PATTERN_INSERT_ZWSP.matcher(result)
                    if (m.find()) {
                        result = m.replaceFirst("$1\u200B$2")
                    } else {
                        // New pre-kar typed after a cluster+kar block (e.g. কা + ি):
                        // park it with ZWSP so it jumps over the next consonant.
                        m = PATTERN_INSERT_ZWSP_AFTER_KAR.matcher(result)
                        if (m.find()) {
                            result = m.replaceFirst("$1\u200B$2")
                        }
                    }
                }
            }
        }

        // 5. Ra + Pre-Kar + Ja-Phala (র্ + [ে/ি/ৈ/ো/ৌ] + য) -> ব়্য + Pre-Kar (e.g. ব়্যে)
        if (primaryCode != BENGALI_YA || isFromMacro) {
            m = PATTERN_RA_PRE_KAR_JA_PHALA.matcher(result)
            if (m.find()) {
                result = m.replaceFirst("\u09AC\u09BC\u09CD\u09AF$1")
            }
        }

        // 6. Chandrabindu fix (ঁ + ্য -> ্য + ঁ, ঁ + া -> া + ঁ)
        m = PATTERN_CHANDRABINDU_PHALA.matcher(result)
        if (m.find()) {
            result = m.replaceFirst("$2$1")
        }
        m = PATTERN_CHANDRABINDU_KAR.matcher(result)
        if (m.find()) {
            result = m.replaceFirst("$2$1")
        }

        // 7. Dual Kar (ে + া -> ো, ে + ৌ/ৗ -> ৌ)
        m = PATTERN_DUAL_KAR_O.matcher(result)
        if (m.find()) {
            result = m.replaceFirst("$1\u09CB")
        }
        m = PATTERN_DUAL_KAR_AU.matcher(result)
        if (m.find()) {
            result = m.replaceFirst("$1\u09CC")
        }
        m = PATTERN_DUAL_KAR_AI.matcher(result)
        if (m.find()) {
            result = m.replaceFirst("$1\u09C8")
        }

        // 9. Ra/Ja Phala typed after Kar -> move Phala before Kar
        m = PATTERN_PHALA_AFTER_KAR.matcher(result)
        if (m.find()) {
            result = m.replaceFirst("$2$1")
        }

        // 10. Pre-Kar conjunct continuation (ক + ি + ্ + ল -> ক + ্ল + ি)
        m = PATTERN_PRE_KAR_CONJUNCT.matcher(result)
        if (m.find()) {
            result = m.replaceFirst("$1$3$2")
        }

        // 12. Pre-Kar + Consonant/Cluster reordering (ি + ক -> ক + ি)
        m = PATTERN_PRE_KAR_SINGLE.matcher(result)
        if (m.find()) {
            result = m.replaceFirst("$1$3$2")
        }

        // 13. Pre-Kar (marked with ZWSP) jumping over newly typed cluster
        m = PATTERN_PRE_KAR_WITH_ZWSP.matcher(result)
        if (m.find()) {
            result = m.replaceFirst("$2$1")
        }

        // 14. Cleanup: Remove any ZWSP that is no longer actively waiting for the next keystroke.
        // A ZWSP is only active if it is immediately followed by a PRE_KAR at the very end of the string.
        m = PATTERN_CLEANUP_ZWSP.matcher(result)
        if (m.find()) {
            result = m.replaceAll("")
        }

        return result
    }

    /**
     * Reorders Reph (র + ্) to appear before the cluster.
     * This should be called explicitly when the Reph key is pressed in Traditional Mode.
     */
    fun applyRephReordering(text: String): String {
        if (text.length < 2) {
            return text
        }
        val m = PATTERN_REPH.matcher(text)
        if (m.find()) {
            return m.replaceFirst("\u09B0\u09CD$1")
        }
        return text
    }

    /**
     * Removes any pending zero-width space characters (e.g. When finishing composing).
     */
    fun cleanPending(text: String): String {
        // Drop the pending marker, plus a word-final ZWNJ/ZWJ (e.g. Borno
        // Easy kar-row ZWNJ key tapped then space): an invisible joiner at
        // the end of a committed word only breaks search/matching. A
        // mid-word ZWNJ (ক‌ক) is intentional and stays, and so does the
        // ZWNJ of a standalone hasanta (্‌ from ্+্, or explicit ক্‌):
        // stripping it committed a bare hasanta and broke the
        // double-hasanta test.
        var out = text.replace("\u200B", "")
        while (out.isNotEmpty() && (out.last() == '\u200C' || out.last() == '\u200D')) {
            // Same guard for ZWJ: ক্‍ typed deliberately (ZWNJ key
            // long-press) asks for the half-form rendering and
            // must not be stripped on commit either.
            if (out.length >= 2 &&
                out[out.lastIndex - 1].code == BENGALI_HASANTA
            ) break
            out = out.dropLast(1)
        }
        return out
    }
}
