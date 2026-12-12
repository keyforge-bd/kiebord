package com.codepotro.borno.data.layout

import android.content.Context
import com.codepotro.borno.common.model.KeyboardLayoutDef
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.ConcurrentHashMap

data class LayoutItemMeta(
    val id: String,
    val name: String,
    val displayName: String = name,
    val language: String,
    val direction: String,
    val isCustom: Boolean,
    val hasExtraRows: Boolean,
    val description: String? = null,
    val author: String? = null,
    val credit: String? = null,
    val license: String? = null,
    val source: String? = null
)

class LayoutRepository private constructor(private val context: Context) {

    private val cache = ConcurrentHashMap<String, KeyboardLayoutDef>()
    @Volatile
    private var cachedAvailableLayouts: List<LayoutItemMeta>? = null
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
    }

    private val customLayoutsDir: File
        get() = File(context.filesDir, "layouts").apply { if (!exists()) mkdirs() }

    private val bundledAssetIds: List<String> by lazy {
        try {
            (context.assets.list("layouts") ?: emptyArray()).filter { it.endsWith(".json") }.map { it.removeSuffix(".json") }
        } catch (_: Exception) {
            emptyList()
        }
    }

    init {
        for (layout in PredefinedLayouts.allPredefined) {
            cache[layout.id] = layout
        }
        PredefinedLayouts.customLayoutResolver = { id ->
            cache[id]?.displayName ?: cache[id]?.name ?: runCatching { getLayout(id).displayName ?: getLayout(id).name }.getOrNull()
        }
    }

    fun invalidateCache() {
        cachedAvailableLayouts = null
        val predefinedById = PredefinedLayouts.allPredefined.associateBy { it.id }
        for (key in cache.keys) {
            if (key !in predefinedById) {
                cache.remove(key)
            }
        }
        for ((id, layout) in predefinedById) {
            cache[id] = layout
        }
    }

    fun preload() {
        runCatching {
            com.codepotro.borno.data.langpack.LanguagePackRepository.getInstance(context).installBundledExtensionsIfNeeded(context)
        }
        for (id in bundledAssetIds) {
            getLayout(id)
        }
        getAvailableLayouts()
    }

    fun getCachedLayout(id: String): KeyboardLayoutDef? = cache[id]

    fun getCachedAvailableLayouts(): List<LayoutItemMeta>? = cachedAvailableLayouts

    private val predefinedIds: Set<String> by lazy {
        PredefinedLayouts.allPredefined.map { it.id }.toSet()
    }

    // Layout ids become filenames (custom layouts, pack layouts): only a
    // single safe segment may ever reach File()/assets paths.
    private fun isSafeLayoutId(id: String): Boolean =
        ReservedLayoutIds.isSafeLayoutId(id)

    private fun isReservedId(id: String): Boolean =
        id in predefinedIds || ReservedLayoutIds.isReserved(id)

    private fun cacheIfNotPredefined(key: String, layout: KeyboardLayoutDef) {
        if (key !in predefinedIds) cache[key] = layout
    }

    fun getLayout(id: String): KeyboardLayoutDef {
        cache[id]?.let { return it }

        val candidates = listOf(
            id,
            id.removePrefix("bn_"),
            "bn_$id"
        ).distinct().filter { isSafeLayoutId(it) }

        // 1. Check user custom files
        for (name in candidates) {
            val customFile = File(customLayoutsDir, "$name.json")
            if (customFile.exists()) {
                try {
                    val layout = json.decodeFromString<KeyboardLayoutDef>(customFile.readText(Charsets.UTF_8))
                    // Filename must equal the internal id: a file
                    // anything.json claiming id bn_unijoy/tr_q must
                    // not be served under either name.
                    if (layout.id != name) continue
                    // A custom/pack file must not hijack a predefined
                    // layout in cache via a mismatched internal id
                    // (file anything.json with id "en_qwerty").
                    cacheIfNotPredefined(id, layout)
                    if (layout.id == name) cacheIfNotPredefined(layout.id, layout)
                    // A companion claiming the layout's own id
                    // must not overwrite it in cache (pack files
                    // reach here without importLayout validation).
                    layout.effectiveSymbolsLayout()?.let {
                        if (it.id != layout.id) cacheIfNotPredefined(it.id, it)
                    }
                    layout.effectiveMoreSymbolsLayout()?.let {
                        if (it.id != layout.id) cacheIfNotPredefined(it.id, it)
                    }
                    return layout
                } catch (_: Exception) {}
            }
        }

        // 2. Check bundled assets
        for (name in candidates) {
            try {
                val assetPath = "layouts/$name.json"
                context.assets.open(assetPath).use { stream ->
                    val content = stream.bufferedReader(Charsets.UTF_8).readText()
                    val layout = json.decodeFromString<KeyboardLayoutDef>(content)
                    cacheIfNotPredefined(id, layout)
                    if (layout.id == name) cacheIfNotPredefined(layout.id, layout)
                    cacheIfNotPredefined(name, layout)
                    layout.effectiveSymbolsLayout()?.let { cacheIfNotPredefined(it.id, it) }
                    layout.effectiveMoreSymbolsLayout()?.let { cacheIfNotPredefined(it.id, it) }
                    return layout
                }
            } catch (_: Exception) {}
        }

        // 3. Fallback to PredefinedLayouts
        val fallback = PredefinedLayouts.fromId(id)
        cache[id] = fallback
        return fallback
    }

    fun getAvailableLayouts(): List<LayoutItemMeta> {
        cachedAvailableLayouts?.let { return it }
        val result = mutableListOf<LayoutItemMeta>()
        val seenIds = mutableSetOf<String>()

        // Predefined
        for (layout in PredefinedLayouts.allPredefined) {
            if (seenIds.add(layout.id)) {
                result.add(
                    LayoutItemMeta(
                        id = layout.id,
                        name = layout.name,
                        displayName = layout.displayName ?: PredefinedLayouts.displayName(layout.id),
                        language = layout.language,
                        direction = layout.direction,
                        isCustom = false,
                        hasExtraRows = layout.extraRows.isNotEmpty(),
                        description = layout.description,
                        author = layout.author,
                        credit = layout.credit,
                        license = layout.license,
                        source = layout.source
                    )
                )
            }
        }

        // Bundled assets
        for (id in bundledAssetIds) {
            if (id !in seenIds) {
                try {
                    val layout = getLayout(id)
                    if (seenIds.add(layout.id)) {
                        result.add(
                            LayoutItemMeta(
                                id = layout.id,
                                name = layout.name,
                                displayName = layout.displayName ?: layout.name,
                                language = layout.language,
                                direction = layout.direction,
                                isCustom = false,
                                hasExtraRows = layout.extraRows.isNotEmpty(),
                                description = layout.description,
                                author = layout.author,
                                credit = layout.credit,
                                license = layout.license,
                                source = layout.source
                            )
                        )
                    }
                } catch (_: Exception) {}
            }
        }

        // Custom imported files
        try {
            val files = customLayoutsDir.listFiles { _, name -> name.endsWith(".json") } ?: emptyArray()
            for (file in files) {
                val id = file.name.removeSuffix(".json")
                if (id !in seenIds) {
                    try {
                        val layout = getLayout(id)
                        if (seenIds.add(layout.id)) {
                            result.add(
                                LayoutItemMeta(
                                    id = layout.id,
                                    name = layout.name,
                                    displayName = layout.displayName ?: layout.name,
                                    language = layout.language,
                                    direction = layout.direction,
                                    isCustom = true,
                                    hasExtraRows = layout.extraRows.isNotEmpty(),
                                    description = layout.description,
                                    author = layout.author,
                                    credit = layout.credit,
                                    license = layout.license,
                                    source = layout.source
                                )
                            )
                        }
                    } catch (_: Exception) {}
                }
            }
        } catch (_: Exception) {}

        cachedAvailableLayouts = result
        return result
    }

    fun importLayout(jsonContent: String): Result<KeyboardLayoutDef> {
        return runCatching {
            val layout = json.decodeFromString<KeyboardLayoutDef>(jsonContent)
            require(isSafeLayoutId(layout.id)) { "Invalid layout id: ${layout.id}" }
            require(!isReservedId(layout.id)) { "Layout id is reserved: ${layout.id}" }
            // Symbols companions must not claim reserved ids either
            // (a custom layout whose symbolsLayout.id is symbols_1
            // hijacked the real symbols layout in cache).
            // The layout's own "<id>_symbols" companion is the
            // legitimate form; any other reserved companion id
            // (symbols_1, bn_unijoy_symbols, ...) is a hijack.
            layout.effectiveSymbolsLayout()?.let { sym ->
                // sym.id == layout.id passed the reserved check
                // (own id is non-reserved) and then overwrote
                // cache[layout.id] with the symbols layout.
                require(sym.id != layout.id && isSafeLayoutId(sym.id) &&
                    (sym.id == "${layout.id}_symbols" || !isReservedId(sym.id))) {
                    "Symbols layout id is reserved: ${sym.id}"
                }
            }
            layout.effectiveMoreSymbolsLayout()?.let { sym ->
                require(sym.id != layout.id && isSafeLayoutId(sym.id) &&
                    (sym.id == "${layout.id}_symbols_more" || !isReservedId(sym.id))) {
                    "Symbols layout id is reserved: ${sym.id}"
                }
            }
            require(layout.rows.isNotEmpty()) { "Layout must contain at least one row" }
            val file = File(customLayoutsDir, "${layout.id}.json")
            file.writeText(jsonContent, Charsets.UTF_8)
            cache[layout.id] = layout
            layout.effectiveSymbolsLayout()?.let { cacheIfNotPredefined(it.id, it) }
            layout.effectiveMoreSymbolsLayout()?.let { cacheIfNotPredefined(it.id, it) }
            cachedAvailableLayouts = null
            layout
        }
    }

    fun deleteCustomLayout(id: String): Boolean {
        if (!isSafeLayoutId(id)) return false
        val file = File(customLayoutsDir, "$id.json")
        val deleted = file.delete()
        if (deleted) {
            if (id !in predefinedIds) {
                val removed = cache.remove(id)
                removed?.effectiveSymbolsLayout()?.let {
                    if (it.id !in predefinedIds) cache.remove(it.id)
                }
                removed?.effectiveMoreSymbolsLayout()?.let {
                    if (it.id !in predefinedIds) cache.remove(it.id)
                }
            }
            cachedAvailableLayouts = null
        }
        return deleted
    }

    companion object {
        @Volatile
        private var instance: LayoutRepository? = null

        fun getInstance(context: Context): LayoutRepository {
            return instance ?: synchronized(this) {
                instance ?: LayoutRepository(context.applicationContext ?: context).also { instance = it }
            }
        }
    }
}
