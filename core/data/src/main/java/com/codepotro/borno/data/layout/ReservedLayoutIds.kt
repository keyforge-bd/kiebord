package com.codepotro.borno.data.layout

/**
 * Layout ids owned by the app / official packs. A custom layout or
 * an unconfirmed third-party .bornolang pack must never claim one:
 * custom files are checked before bundled assets, so a file named
 * bn_unijoy.json / tr_q.json / ar_arabic.json / borno_math.json /
 * symbols_1.json / num_phone.json silently hijacked the real
 * layout (audit 2026-12-11). Official packs ship some of these
 * ids, so pack install allows them only after explicit user
 * confirmation (or for bundled/catalog packs); custom layout
 * import never allows them.
 */
object ReservedLayoutIds {

    val EXACT: Set<String> = setOf(
        "en_qwerty",
        "bn_borno", "bn_avro", "bn_probhat", "bn_national",
        "bn_national_2004", "bn_easy", "bn_unijoy", "bn_akkhor",
        "bn_inscript", "bn_inscript_borno",
        "bn_khipro_classic", "bn_khipro_dark",
        "tr_q", "tr_f", "tr_q_compact",
        "ar_arabic",
        "borno_math",
        "symbols_1", "symbols_2",
        "num_extended", "num_normal", "num_datetime",
        "num_phone", "num_password",
        "bn_borno_symbols", "bn_easy_symbols", "bn_easy_symbols_more"
    )

    fun isReserved(layoutId: String): Boolean {
        val id = layoutId.trim()
        if (id in EXACT) return true
        // Structural families: symbols/number layouts and any
        // layout's symbols companion are resolved by id pattern.
        return id == "symbols" || id.startsWith("symbols_") ||
            id.startsWith("num_") ||
            id.endsWith("_symbols") || id.endsWith("_symbols_more")
    }

    /** Safe single-segment layout id (also its filename stem). */
    fun isSafeLayoutId(layoutId: String): Boolean =
        Regex("^[A-Za-z0-9][A-Za-z0-9_-]{0,63}$").matches(layoutId)
}
