package com.codepotro.borno.theme

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.codepotro.borno.theme.ThemeColorUtils.toCustomThemeDef
import com.codepotro.borno.theme.ThemeColorUtils.toKeyboardColorScheme
import com.codepotro.borno.theme.ThemeColorUtils.toKeyboardThemeSpec
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap

enum class ThemeCategory(val title: String) {
    ADAPTIVE("Adaptive"),
    ORIGINALS("Originals"),
    BORNO_GRADIENT("Gradients"),
    BORNO_AMOLED("Dark & AMOLED"),
    BORNO_AESTHETIC("Aesthetic"),
    BORNO_COLORS("Colors"),
    CUSTOM("Custom Themes"),
    EXCLUSIVE("Exclusive")
}

data class ThemeOptionItem(
    val id: String,
    val name: String,
    val description: String,
    val scheme: KeyboardColorScheme,
    val isCustom: Boolean = false,
    val category: ThemeCategory = ThemeCategory.BORNO_COLORS
)

data class ParsedThemeBundle(
    val definitions: List<CustomThemeDef>,
    val stagingDir: File? = null,
    /** Parsed rich specs, NOT yet committed to the repository: previewing
     *  an import must not mutate live theme state before confirm. */
    val richSpecs: Map<String, KeyboardThemeSpec> = emptyMap()
)

class ThemeRepository private constructor(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
        coerceInputValues = true
    }

    private val customThemesDir: File
        get() = File(context.filesDir, "themes").apply { if (!exists()) mkdirs() }

    private val originalThemes = linkedMapOf<String, ThemeOptionItem>(
        "default_light" to ThemeOptionItem(
            id = "default_light",
            name = "Default Light",
            description = "Crisp white floating keycaps on cool alpine grey with vibrant blue accents",
            scheme = KeyboardColorScheme.DefaultLight,
            category = ThemeCategory.ORIGINALS
        ),
        "default_dark" to ThemeOptionItem(
            id = "default_dark",
            name = "Default Dark",
            description = "Velvet graphite dark keycaps with vibrant indigo-blue accents",
            scheme = KeyboardColorScheme.DefaultDark,
            category = ThemeCategory.ORIGINALS
        ),
        "liquid_auto" to ThemeOptionItem("liquid_auto", "Liquid Auto", "Glass keys that follow system light/dark", KeyboardColorScheme.LiquidLight, category = ThemeCategory.EXCLUSIVE),
        "liquid_light" to ThemeOptionItem("liquid_light", "Liquid Light", "Clear glass keys, rounded, tint adjustable", KeyboardColorScheme.LiquidLight, category = ThemeCategory.EXCLUSIVE),
        "liquid_dark" to ThemeOptionItem("liquid_dark", "Liquid Dark", "Dark glass keys, rounded, tint adjustable", KeyboardColorScheme.LiquidDark, category = ThemeCategory.EXCLUSIVE),
        "clean_light" to ThemeOptionItem("clean_light", "Clean Light", "Soft white keys, blue accent", KeyboardColorScheme.CleanLight, category = ThemeCategory.BORNO_COLORS),
        "soft_pastel" to ThemeOptionItem("soft_pastel", "Soft Pastel", "Pink-lavender pastel, rounded keys", KeyboardColorScheme.SoftPastel, category = ThemeCategory.BORNO_COLORS),
        "amoled_black" to ThemeOptionItem("amoled_black", "AMOLED Black", "True black, battery friendly", KeyboardColorScheme.AmoledBlack, category = ThemeCategory.BORNO_COLORS),
        "midnight_gradient" to ThemeOptionItem("midnight_gradient", "Midnight Violet", "Deep violet night with gradient accent", KeyboardColorScheme.MidnightGradient, category = ThemeCategory.BORNO_COLORS),
        "rounded_mint" to ThemeOptionItem("rounded_mint", "Rounded Mint", "Fresh mint, extra rounded keys", KeyboardColorScheme.RoundedMint, category = ThemeCategory.BORNO_COLORS),
        "rgb_wave" to ThemeOptionItem("rgb_wave", "RGB Wave", "Neon pink/cyan on deep indigo", KeyboardColorScheme.RgbWave, category = ThemeCategory.EXCLUSIVE),
        "rgb_amoled" to ThemeOptionItem("rgb_amoled", "RGB AMOLED", "Neon accents on true black", KeyboardColorScheme.RgbAmoled, category = ThemeCategory.EXCLUSIVE),
        "tap_wave_light" to ThemeOptionItem("tap_wave_light", "Tap Wave Light", "Light keys, blue press wave", KeyboardColorScheme.TapWaveLight, category = ThemeCategory.EXCLUSIVE),
        "tap_wave_dark" to ThemeOptionItem("tap_wave_dark", "Tap Wave Dark", "Dark keys, blue press wave", KeyboardColorScheme.TapWaveDark, category = ThemeCategory.EXCLUSIVE),
        "kiebord_trail" to ThemeOptionItem("kiebord_trail", "Kiebord Trail", "Violet trail accent", KeyboardColorScheme.KiebordTrail, category = ThemeCategory.EXCLUSIVE),
        "kiebord_aurora" to ThemeOptionItem("kiebord_aurora", "Kiebord Aurora", "Aurora green on deep teal", KeyboardColorScheme.KiebordAurora, category = ThemeCategory.EXCLUSIVE),
        "kiebord_trace" to ThemeOptionItem("kiebord_trace", "Kiebord Trace", "Amber trace on graphite", KeyboardColorScheme.KiebordTrace, category = ThemeCategory.EXCLUSIVE),
        "kiebord_flame" to ThemeOptionItem("kiebord_flame", "Kiebord Flame", "Flame orange on warm dark", KeyboardColorScheme.KiebordFlame, category = ThemeCategory.EXCLUSIVE),
        "reactive_stroke_dark" to ThemeOptionItem("reactive_stroke_dark", "Reactive Stroke Dark", "Glowing cyan key stroke", KeyboardColorScheme.ReactiveStrokeDark, category = ThemeCategory.EXCLUSIVE),
        "reactive_stroke_light" to ThemeOptionItem("reactive_stroke_light", "Reactive Stroke Light", "Blue key stroke on white", KeyboardColorScheme.ReactiveStrokeLight, category = ThemeCategory.EXCLUSIVE)
    )

    private val bundledThemes = ConcurrentHashMap<String, CustomThemeDef>()
    private val customThemes = ConcurrentHashMap<String, CustomThemeDef>()
    private val richThemes = ConcurrentHashMap<String, KeyboardThemeSpec>()
    private val schemeCache = ConcurrentHashMap<String, KeyboardColorScheme>()

    init {
        loadBundledThemes()
        loadCustomThemes()
    }

    /**
     * Theme ids come from the imported pack's own theme.json, so they are
     * untrusted: an id like ".." would make import/delete deleteRecursively()
     * the whole files/ dir. Only allow direct children of customThemesDir.
     */
    private fun safeThemeChild(name: String): File? {
        if (name.isBlank()) return null
        val dest = File(customThemesDir, name)
        return dest.takeIf { it.canonicalFile.parentFile == customThemesDir.canonicalFile }
    }

    /**
     * One theme id can exist as <id>.bornotheme, <id>.bornothemepack
     * or a <id>/ package dir. Re-importing in a different format
     * left the stale representation behind and loadCustomThemes
     * (unsorted listFiles, last wins) could resurrect the OLD
     * version on restart. After a successful import, remove the
     * other representations (bug hunt 2026-12-12).
     */
    private fun removeOtherRepresentations(id: String, keepName: String) {
        for (name in listOf("$id.bornotheme", "$id.bornothemepack", id)) {
            if (name == keepName) continue
            val f = safeThemeChild(name) ?: continue
            try {
                if (f.isDirectory) f.deleteRecursively() else if (f.exists()) f.delete()
            } catch (_: Exception) {}
        }
    }

    private fun canonicalId(id: String): String {
        if (id == "dynamic_adaptive_light_keys") return DynamicKeyboardTheme.THEME_ADAPTIVE_ID
        return if (id.isNotEmpty() && id.all { it.isDigit() }) "borno_$id" else id
    }

    private fun loadBundledThemes() {
        try {
            val assetStream = context.assets.open("themes/borno_themes.json")
            val content = assetStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val bornoFile = json.decodeFromString<BornoThemeFile>(content)
            for (group in bornoFile.themes) {
                for (colorTheme in group.colors) {
                    val customDef = colorTheme.toCustomThemeDef()
                    val richSpec = colorTheme.toKeyboardThemeSpec()
                    val key = canonicalId(customDef.id)
                    bundledThemes[key] = customDef
                    richThemes[key] = richSpec
                }
            }
        } catch (_: Exception) {}
    }

    private fun loadCustomThemes() {
        try {
            val items = customThemesDir.listFiles() ?: emptyArray()
            for (item in items) {
                try {
                    if (item.isDirectory) {
                        val spec = ThemeZipUtils.discoverAndNormalizeThemePackage(item, json)
                        val def = spec.toCustomThemeDef()
                        customThemes[def.id] = def
                        richThemes[def.id] = spec
                    } else if (item.isFile) {
                        if (item.name.endsWith(".json") || item.name.endsWith(".kbtheme") || item.name.endsWith(".bornotheme") || item.name.endsWith(".bornothemepack")) {
                            val bytes = item.readBytes()
                            if (ThemeZipUtils.isZipBytes(bytes)) {
                                val targetDir = File(customThemesDir, item.nameWithoutExtension)
                                ThemeZipUtils.extractZipSafe(bytes, targetDir)
                                val spec = ThemeZipUtils.discoverAndNormalizeThemePackage(targetDir, json)
                                val def = spec.toCustomThemeDef()
                                customThemes[def.id] = def
                                richThemes[def.id] = spec
                            } else {
                                val content = bytes.toString(Charsets.UTF_8)
                                parseThemeFile(content).onSuccess { list ->
                                    list.forEach { def ->
                                        customThemes[def.id] = def
                                    }
                                }
                            }
                        }
                    }
                } catch (_: Exception) {}
            }
        } catch (_: Exception) {}
    }

    fun isAdaptiveSupported(): Boolean = DynamicKeyboardTheme.isSupported()

    fun getColorScheme(id: String, context: Context? = null, isDark: Boolean? = null, tintAmount: Float = 0.5f, keyRoundnessDp: Float? = null): KeyboardColorScheme {
        val scheme = resolveColorScheme(id, context, isDark, tintAmount)
        return if (keyRoundnessDp != null) scheme.withKeyRoundness(keyRoundnessDp) else scheme
    }

    private fun resolveColorScheme(id: String, context: Context? = null, isDark: Boolean? = null, tintAmount: Float = 0.5f): KeyboardColorScheme {
        val cid = canonicalId(id)
        if (cid == DynamicKeyboardTheme.THEME_ADAPTIVE_ID) {
            val targetContext = context ?: this.context
            val dark = isDark ?: DynamicKeyboardTheme.isSystemDarkTheme(targetContext)
            return DynamicKeyboardTheme.createColorScheme(targetContext, dark, isStroked = false)
        }
        if (cid == DynamicKeyboardTheme.THEME_ADAPTIVE_STROKED_ID) {
            val targetContext = context ?: this.context
            val dark = isDark ?: DynamicKeyboardTheme.isSystemDarkTheme(targetContext)
            return DynamicKeyboardTheme.createColorScheme(targetContext, dark, isStroked = true)
        }
        if (cid == "liquid_auto") {
            val dark = isDark ?: DynamicKeyboardTheme.isSystemDarkTheme(context ?: this.context)
            return (if (dark) KeyboardColorScheme.LiquidDark else KeyboardColorScheme.LiquidLight).withLiquidTint(tintAmount)
        }
        originalThemes[cid]?.let { return it.scheme.withLiquidTint(tintAmount) }
        schemeCache[cid]?.let { return it }
        val resolved = richThemes[cid]?.toKeyboardColorScheme()
            ?: bundledThemes[cid]?.toKeyboardColorScheme()
            ?: customThemes[cid]?.toKeyboardColorScheme()
        if (resolved != null) {
            schemeCache[cid] = resolved
            return resolved
        }
        return KeyboardColorScheme.DefaultDark
    }

    fun getRichTheme(id: String): KeyboardThemeSpec? {
        val cid = canonicalId(id)
        richThemes[cid]?.let { return it }
        bundledThemes[cid]?.let { return it.toKeyboardThemeSpec() }
        customThemes[cid]?.let { return it.toKeyboardThemeSpec() }
        return null
    }

    fun getThemeOption(id: String, context: Context? = null, isDark: Boolean? = null): ThemeOptionItem {
        val cid = canonicalId(id)
        if (cid == DynamicKeyboardTheme.THEME_ADAPTIVE_ID) {
            val targetContext = context ?: this.context
            return ThemeOptionItem(
                id = DynamicKeyboardTheme.THEME_ADAPTIVE_ID,
                name = "Dynamic Color",
                description = "Adapts to device wallpaper and system light/dark theme",
                scheme = getColorScheme(cid, targetContext, isDark),
                isCustom = false,
                category = ThemeCategory.ADAPTIVE
            )
        }
        if (cid == DynamicKeyboardTheme.THEME_ADAPTIVE_STROKED_ID) {
            val targetContext = context ?: this.context
            return ThemeOptionItem(
                id = DynamicKeyboardTheme.THEME_ADAPTIVE_STROKED_ID,
                name = "Dynamic Color (Stroked)",
                description = "Adaptive theme with keycap borders",
                scheme = getColorScheme(cid, targetContext, isDark),
                isCustom = false,
                category = ThemeCategory.ADAPTIVE
            )
        }
        originalThemes[cid]?.let { return it }
        richThemes[cid]?.let { spec ->
            val isCustomTheme = customThemes.containsKey(spec.id) || !spec.id.startsWith("borno_")
            val versionTag = if (spec.schemaVersion == 2) "v2" else "v1"
            val desc = if (isCustomTheme) {
                "Custom Borno theme ($versionTag)"
            } else {
                "Rich theme (${spec.background.gradient?.type?.name?.lowercase() ?: if (spec.background.image != null) "image" else "solid"})"
            }
            return ThemeOptionItem(
                id = spec.id,
                name = spec.name,
                description = desc,
                scheme = getColorScheme(cid, context),
                isCustom = isCustomTheme,
                category = if (isCustomTheme) ThemeCategory.CUSTOM else categorizeBornoTheme(spec.id)
            )
        }
        customThemes[cid]?.let { def ->
            return ThemeOptionItem(
                id = def.id,
                name = def.name,
                description = "Imported custom theme",
                scheme = getColorScheme(cid, context),
                isCustom = true,
                category = ThemeCategory.CUSTOM
            )
        }
        bundledThemes[cid]?.let { def ->
            val cat = categorizeBornoTheme(def.id)
            return ThemeOptionItem(
                id = def.id,
                name = def.name,
                description = "Borno color theme",
                scheme = getColorScheme(cid, context),
                isCustom = false,
                category = cat
            )
        }
        return originalThemes["default_dark"]!!
    }

    fun getAvailableThemes(context: Context? = null, isDark: Boolean? = null): List<ThemeOptionItem> {
        val result = mutableListOf<ThemeOptionItem>()
        val seenIds = mutableSetOf<String>()

        val targetContext = context ?: this.context
        if (DynamicKeyboardTheme.isSupported()) {
            if (seenIds.add(DynamicKeyboardTheme.THEME_ADAPTIVE_ID)) {
                result.add(
                    ThemeOptionItem(
                        id = DynamicKeyboardTheme.THEME_ADAPTIVE_ID,
                        name = "Dynamic Color",
                        description = "Adapts to device wallpaper and system light/dark theme",
                        scheme = getColorScheme(DynamicKeyboardTheme.THEME_ADAPTIVE_ID, targetContext, isDark),
                        isCustom = false,
                        category = ThemeCategory.ADAPTIVE
                    )
                )
            }
            if (seenIds.add(DynamicKeyboardTheme.THEME_ADAPTIVE_STROKED_ID)) {
                result.add(
                    ThemeOptionItem(
                        id = DynamicKeyboardTheme.THEME_ADAPTIVE_STROKED_ID,
                        name = "Dynamic Color (Stroked)",
                        description = "Adaptive theme with keycap borders",
                        scheme = getColorScheme(DynamicKeyboardTheme.THEME_ADAPTIVE_STROKED_ID, targetContext, isDark),
                        isCustom = false,
                        category = ThemeCategory.ADAPTIVE
                    )
                )
            }
        }

        for (item in originalThemes.values) {
            if (seenIds.add(item.id)) {
                result.add(item)
            }
        }

        val orderedBornoIds = (1..42).toList()

        for (numId in orderedBornoIds) {
            val key = "borno_$numId"
            bundledThemes[key]?.let { def ->
                if (seenIds.add(def.id)) {
                    val cat = categorizeBornoTheme(def.id)
                    val richSpec = richThemes[def.id]
                    val scheme = richSpec?.toKeyboardColorScheme() ?: def.toKeyboardColorScheme()
                    result.add(
                        ThemeOptionItem(
                            id = def.id,
                            name = def.name,
                            description = if (cat == ThemeCategory.BORNO_GRADIENT) "Gradient theme with translucent keys" else "Borno color theme",
                            scheme = scheme,
                            isCustom = false,
                            category = cat
                        )
                    )
                }
            }
        }

        for (def in customThemes.values) {
            if (seenIds.add(def.id)) {
                val richSpec = richThemes[def.id]
                val scheme = richSpec?.toKeyboardColorScheme() ?: def.toKeyboardColorScheme()
                result.add(
                    ThemeOptionItem(
                        id = def.id,
                        name = def.name,
                        description = "Custom imported theme",
                        scheme = scheme,
                        isCustom = true,
                        category = ThemeCategory.CUSTOM
                    )
                )
            }
        }

        return result
    }

    private fun categorizeBornoTheme(id: String): ThemeCategory {
        val rich = richThemes[id]
        if (rich?.background?.gradient != null) {
            return ThemeCategory.BORNO_GRADIENT
        }
        val numId = id.removePrefix("borno_").toIntOrNull()
        if (numId != null && numId in 1..12) {
            return ThemeCategory.BORNO_GRADIENT
        }
        return ThemeCategory.BORNO_COLORS
    }

    private fun saveBackgroundImage(ctx: Context?, base64: String): String? {
        if (ctx == null) return null
        return try {
            val bytes = ThemeColorUtils.decodeBase64Safe(base64)
            if (bytes.isEmpty()) return null
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            val reqDim = 1280
            var inSample = 1
            if (opts.outHeight > reqDim || opts.outWidth > reqDim) {
                val halfH = opts.outHeight / 2
                val halfW = opts.outWidth / 2
                while ((halfH / inSample) >= reqDim && (halfW / inSample) >= reqDim) {
                    inSample *= 2
                }
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = inSample }
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts) ?: return null
            val imagesDir = File(ctx.filesDir, "custom_themes").apply { if (!exists()) mkdirs() }
            val destFile = File(imagesDir, "theme_bg_${System.currentTimeMillis()}.jpg")
            FileOutputStream(destFile).use { fos ->
                bmp.compress(Bitmap.CompressFormat.JPEG, 85, fos)
                fos.flush()
            }
            bmp.recycle()
            destFile.absolutePath
        } catch (_: Throwable) {
            null
        }
    }

    // Single-file JSON import: asset paths are untrusted (the zip path
    // already resolve-or-drops). Keep only bare relative names and
    // absolute paths inside the theme asset folders; drop content://,
    // other schemes, traversal, and absolute paths elsewhere, or an
    // imported theme could display/export arbitrary app files.
    private fun sanitizeAssetPath(path: String?): String? {
        if (path.isNullOrBlank()) return path
        if (path.contains("://")) return null
        val file = File(path)
        if (file.isAbsolute) return path.takeIf { isThemeAssetFile(file) }
        if (path.split('/', '\\').contains("..")) return null
        return path
    }

    private fun sanitizeSpecAssets(spec: KeyboardThemeSpec): KeyboardThemeSpec {
        fun bg(b: ThemeBackgroundSpec?): ThemeBackgroundSpec? =
            b?.copy(image = b.image?.copy(imagePath = sanitizeAssetPath(b.image.imagePath) ?: ""))
        val icons = spec.icons
        return spec.copy(
            background = bg(spec.background) ?: spec.background,
            suggestionBackground = bg(spec.suggestionBackground),
            fontPath = sanitizeAssetPath(spec.fontPath),
            icons = icons.copy(
                shift = sanitizeAssetPath(icons.shift),
                shiftOneShot = sanitizeAssetPath(icons.shiftOneShot),
                capsLock = sanitizeAssetPath(icons.capsLock),
                backspace = sanitizeAssetPath(icons.backspace),
                action = sanitizeAssetPath(icons.action),
                language = sanitizeAssetPath(icons.language),
                emoji = sanitizeAssetPath(icons.emoji),
                settings = sanitizeAssetPath(icons.settings),
                voice = sanitizeAssetPath(icons.voice),
                search = sanitizeAssetPath(icons.search),
                moreKeys = sanitizeAssetPath(icons.moreKeys)
            )
        )
    }

    private fun recordParsedSpec(
        spec: KeyboardThemeSpec,
        sink: MutableMap<String, KeyboardThemeSpec>?
    ) {
        val clean = sanitizeSpecAssets(spec)
        if (sink != null) sink[clean.id] = clean else richThemes[clean.id] = clean
    }

    /** An imported theme must never hijack a bundled/original id (it
     *  would overwrite that theme in memory and on every restart). */
    private fun importIdFor(id: String): String =
        if ((bundledThemes.containsKey(id) || originalThemes.containsKey(id)) &&
            !customThemes.containsKey(id)
        ) "custom_import_${System.currentTimeMillis()}" else id

    fun parseThemeFile(
        jsonContent: String,
        parsedSpecs: MutableMap<String, KeyboardThemeSpec>? = null
    ): Result<List<CustomThemeDef>> {
        return runCatching {
            var trimmed = jsonContent.trim().removePrefix("\uFEFF").trim()
            if (!trimmed.startsWith("{") && !trimmed.startsWith("[")) {
                val decoded = ThemeColorUtils.decodeBase64ToStringSafe(trimmed)
                if (decoded != null && (decoded.trim().startsWith("{") || decoded.trim().startsWith("["))) {
                    trimmed = decoded.trim().removePrefix("\uFEFF").trim()
                }
            }

            val jsonElement = try {
                json.parseToJsonElement(trimmed)
            } catch (_: Exception) {
                null
            }

            if (jsonElement is JsonObject) {
                val schemaVersion = jsonElement["schemaVersion"]?.let {
                    runCatching { it.jsonPrimitive.intOrNull }.getOrNull()
                }

                val hasV2Keys = jsonElement.containsKey("characterKey") ||
                    jsonElement.containsKey("perKeyOverrides") ||
                    (jsonElement.containsKey("background") && jsonElement["background"] is JsonObject)

                val hasV1Keys = listOf(
                    "backgroundType", "keyColor", "backgroundColor", "builder",
                    "enterColor", "labelKeyColor", "functionalKeyColor",
                    "gradStart", "gradEnd", "keyRadius", "stripColor",
                    "backgroundImageBase64", "themeName"
                ).any { jsonElement.containsKey(it) }

                // If schemaVersion is explicitly 2 or contains V2 specific structure:
                if (schemaVersion == 2 || (schemaVersion == null && hasV2Keys && !hasV1Keys)) {
                    try {
                        var spec = json.decodeFromJsonElement<KeyboardThemeSpec>(jsonElement)
                        if (!spec.backgroundImageBase64.isNullOrBlank()) {
                            val savedImagePath = saveBackgroundImage(context, spec.backgroundImageBase64)
                            if (savedImagePath != null) {
                                val currentImg = spec.background.image
                                val updatedImg = currentImg?.copy(imagePath = savedImagePath)
                                    ?: ImageBackgroundSpec(imagePath = savedImagePath)
                                spec = spec.copy(
                                    // Strip base64 once materialised: persisting it
                                    // re-saved a new JPEG every restart (orphan leak).
                                    backgroundImageBase64 = null,
                                    background = spec.background.copy(image = updatedImg)
                                )
                            }
                        }
                        recordParsedSpec(spec, parsedSpecs)
                        return@runCatching listOf(spec.toCustomThemeDef())
                    } catch (_: Exception) {}
                }

                // If schemaVersion is 1 or contains V1 keys:
                if (schemaVersion == 1 || hasV1Keys) {
                    try {
                        val exported = json.decodeFromJsonElement<BornoExportedTheme>(jsonElement)
                        val imagePath = if (!exported.backgroundImageBase64.isNullOrBlank()) {
                            saveBackgroundImage(context, exported.backgroundImageBase64)
                        } else exported.backgroundPath
                        val def = exported.toCustomThemeDef(resolvedImagePath = imagePath)
                        val richSpec = exported.toKeyboardThemeSpec(customId = def.id, resolvedImagePath = imagePath)
                        recordParsedSpec(richSpec, parsedSpecs)
                        return@runCatching listOf(def)
                    } catch (_: Exception) {}
                }

                // Try V2 again if V1 didn't match or failed. Guarded:
                // every field of both models has a default, so an
                // unguarded fallback imported ANY JSON object ({} or a
                // dictionary/clipboard backup picked by mistake) as a
                // default "Imported Theme" instead of failing. An
                // unknown future schemaVersion also lands here and
                // must fail rather than decode as v1/v2 defaults.
                if (schemaVersion == 2 || (schemaVersion == null && hasV2Keys)) try {
                    var spec = json.decodeFromJsonElement<KeyboardThemeSpec>(jsonElement)
                    if (!spec.backgroundImageBase64.isNullOrBlank()) {
                        val savedImagePath = saveBackgroundImage(context, spec.backgroundImageBase64)
                        if (savedImagePath != null) {
                            val currentImg = spec.background.image
                            val updatedImg = currentImg?.copy(imagePath = savedImagePath)
                                ?: ImageBackgroundSpec(imagePath = savedImagePath)
                            spec = spec.copy(
                                // Strip base64 once materialised: persisting it
                                // re-saved a new JPEG every restart (orphan leak).
                                backgroundImageBase64 = null,
                                background = spec.background.copy(image = updatedImg)
                            )
                        }
                    }
                    recordParsedSpec(spec, parsedSpecs)
                    return@runCatching listOf(spec.toCustomThemeDef())
                } catch (_: Exception) {}

                // Try BornoExportedTheme again as fallback (guarded, see above)
                if (schemaVersion == 1 || (schemaVersion == null && hasV1Keys)) try {
                    val exported = json.decodeFromJsonElement<BornoExportedTheme>(jsonElement)
                    val imagePath = if (!exported.backgroundImageBase64.isNullOrBlank()) {
                        saveBackgroundImage(context, exported.backgroundImageBase64)
                    } else exported.backgroundPath
                    val def = exported.toCustomThemeDef(resolvedImagePath = imagePath)
                    val richSpec = exported.toKeyboardThemeSpec(customId = def.id, resolvedImagePath = imagePath)
                    recordParsedSpec(richSpec, parsedSpecs)
                    return@runCatching listOf(def)
                } catch (_: Exception) {}

                // Try Standalone Borno color theme object
                if (jsonElement.containsKey("backgroundColor") && jsonElement.containsKey("keyColor")) {
                    try {
                        val color = json.decodeFromJsonElement<BornoColorTheme>(jsonElement)
                        val def = color.toCustomThemeDef("custom_${System.currentTimeMillis()}_${color.id ?: color.name.hashCode()}")
                        val richSpec = color.toKeyboardThemeSpec(def.id)
                        recordParsedSpec(richSpec, parsedSpecs)
                        return@runCatching listOf(def)
                    } catch (_: Exception) {}
                }

                // Try flat CustomThemeDef
                try {
                    val customDef = json.decodeFromJsonElement<CustomThemeDef>(jsonElement)
                    val richSpec = customDef.toKeyboardThemeSpec()
                    recordParsedSpec(richSpec, parsedSpecs)
                    return@runCatching listOf(customDef)
                } catch (_: Exception) {}
            }

            // Multi-theme bundle (borno_themes.json)
            if (trimmed.contains("\"themes\"") && trimmed.contains("\"colors\"")) {
                val bundle = json.decodeFromString<BornoThemeFile>(trimmed)
                val list = mutableListOf<CustomThemeDef>()
                for (group in bundle.themes) {
                    for (color in group.colors) {
                        val def = color.toCustomThemeDef("custom_${System.currentTimeMillis()}_${color.id ?: color.name.hashCode()}")
                        val richSpec = color.toKeyboardThemeSpec(def.id)
                        recordParsedSpec(richSpec, parsedSpecs)
                        list.add(def)
                    }
                }
                if (list.isNotEmpty()) return@runCatching list
            }

            throw IllegalArgumentException("Unsupported or corrupted theme file format")
        }
    }

    fun importTheme(jsonContent: String): Result<List<ThemeOptionItem>> {
        // Parse into a sink: parsing straight into live richThemes
        // meant a failed import (invalid id, write error) still left
        // the new spec live in-session, and re-import truncated the
        // existing theme file in place before success was known.
        val sink = mutableMapOf<String, KeyboardThemeSpec>()
        val parseResult = parseThemeFile(jsonContent, sink)
        return parseResult.mapCatching { list ->
            // Validate every id before writing/committing anything.
            val prepared = list.map { parsedDef ->
                var def = parsedDef
                var richSpec = sink[def.id]
                val importId = importIdFor(def.id)
                if (importId != def.id) {
                    def = def.copy(id = importId)
                    richSpec = richSpec?.copy(id = importId)
                }
                val file = requireNotNull(safeThemeChild("${def.id}.bornotheme")) { "Invalid theme id: ${def.id}" }
                Triple(def, richSpec, file)
            }
            val importedItems = mutableListOf<ThemeOptionItem>()
            for ((def, richSpec, file) in prepared) {
                val versionTag = if (richSpec?.schemaVersion == 2) "v2" else "v1"
                val content = if (richSpec != null) {
                    json.encodeToString(KeyboardThemeSpec.serializer(), richSpec.copy(schemaVersion = 2))
                } else {
                    json.encodeToString(CustomThemeDef.serializer(), def)
                }
                // Temp + rename: a kill/disk-full mid-write must not
                // corrupt the previously working theme file.
                val tmp = File(file.parentFile, file.name + ".tmp")
                tmp.writeText(content, Charsets.UTF_8)
                if (!tmp.renameTo(file)) {
                    tmp.copyTo(file, overwrite = true)
                    tmp.delete()
                }
                removeOtherRepresentations(def.id, file.name)
                if (richSpec != null) richThemes[def.id] = richSpec
                customThemes[def.id] = def
                val scheme = richSpec?.toKeyboardColorScheme() ?: def.toKeyboardColorScheme()
                schemeCache[def.id] = scheme
                importedItems.add(
                    ThemeOptionItem(
                        id = def.id,
                        name = def.name,
                        description = "Custom Borno theme ($versionTag)",
                        scheme = scheme,
                        isCustom = true,
                        category = ThemeCategory.CUSTOM
                    )
                )
            }
            importedItems
        }
    }

    fun importRichTheme(spec: KeyboardThemeSpec): ThemeOptionItem {
        val versionedSpec = spec.copy(schemaVersion = 2)
        // Store by theme id, not name+author: two designer themes
        // with the same name overwrote each other's file, and
        // deleting one deleted the survivor's file too.
        val file = requireNotNull(safeThemeChild("${versionedSpec.id}.bornothemepack")) {
            "Invalid theme id: ${versionedSpec.id}"
        }
        // Temp + rename, maps committed only after the write:
        // a truncating writeText + pre-committed maps left memory
        // and disk disagreeing on disk-full/kill, destroying the
        // previously working theme (bug hunt 2026-12-12).
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(json.encodeToString(KeyboardThemeSpec.serializer(), versionedSpec), Charsets.UTF_8)
        if (!tmp.renameTo(file)) {
            tmp.copyTo(file, overwrite = true)
            tmp.delete()
        }
        removeOtherRepresentations(versionedSpec.id, file.name)
        richThemes[versionedSpec.id] = versionedSpec
        // Remove the legacy name-based file when no other live theme
        // shares that name, or the stale copy reloads on restart.
        val legacyStem = versionedSpec.fileBaseName()
        if (legacyStem.isNotBlank() &&
            richThemes.values.none { it.id != versionedSpec.id && it.fileBaseName() == legacyStem }
        ) {
            safeThemeChild("$legacyStem.bornothemepack")?.let { legacy ->
                if (legacy.absolutePath != file.absolutePath && legacy.exists()) {
                    legacy.delete()
                }
            }
        }
        val scheme = versionedSpec.toKeyboardColorScheme()
        val def = versionedSpec.toCustomThemeDef()
        customThemes[versionedSpec.id] = def
        schemeCache[versionedSpec.id] = scheme
        return ThemeOptionItem(
            id = versionedSpec.id,
            name = versionedSpec.name,
            description = "Custom Borno theme (v2)",
            scheme = scheme,
            isCustom = true,
            category = ThemeCategory.CUSTOM
        )
    }

    /**
     * Exports a theme by ID as a modern .bornotheme (Version 2) string.
     * If the theme has a local background image, it is automatically embedded
     * as Base64 for 100% portable single-file distribution.
     */
    fun exportTheme(id: String, asBase64: Boolean = false): Result<String> {
        return runCatching {
            val cid = canonicalId(id)
            val richSpec = richThemes[cid]
                ?: customThemes[cid]?.toKeyboardThemeSpec()
                ?: bundledThemes[cid]?.toKeyboardThemeSpec()
                ?: throw IllegalArgumentException("Theme not found: $id")

            var exportSpec = richSpec.copy(schemaVersion = 2)
            val imagePath = richSpec.background.image?.imagePath
            if (!imagePath.isNullOrBlank() && richSpec.backgroundImageBase64.isNullOrBlank()) {
                val file = File(imagePath)
                // Only embed images that live in the theme folders; an
                // imported spec pointing elsewhere (e.g. clipboard store)
                // must not leak that file into a shared theme.
                if (file.exists() && file.canRead() && isThemeAssetFile(file)) {
                    val bytes = file.readBytes()
                    val b64 = ThemeColorUtils.encodeBase64Safe(bytes)
                    exportSpec = exportSpec.copy(backgroundImageBase64 = b64)
                }
            }

            val jsonStr = json.encodeToString(KeyboardThemeSpec.serializer(), exportSpec)
            if (asBase64) {
                ThemeColorUtils.encodeBase64Safe(jsonStr)
            } else {
                jsonStr
            }
        }
    }

    fun parseThemeBytes(bytes: ByteArray): Result<ParsedThemeBundle> {
        if (ThemeZipUtils.isZipBytes(bytes)) {
            return runCatching {
                val stagingDir = File(context.cacheDir, "theme_staging_${System.currentTimeMillis()}").apply {
                    if (exists()) deleteRecursively()
                    mkdirs()
                }
                ThemeZipUtils.extractZipSafe(bytes, stagingDir)
                val parsedSpec = ThemeZipUtils.discoverAndNormalizeThemePackage(stagingDir, json)
                val spec = parsedSpec.copy(id = importIdFor(parsedSpec.id))
                val def = spec.toCustomThemeDef()
                ParsedThemeBundle(
                    definitions = listOf(def),
                    stagingDir = stagingDir,
                    richSpecs = mapOf(spec.id to spec)
                )
            }
        }
        val text = bytes.toString(Charsets.UTF_8)
        val sink = mutableMapOf<String, KeyboardThemeSpec>()
        return parseThemeFile(text, sink).map { list ->
            val defs = list.map { def ->
                val importId = importIdFor(def.id)
                if (importId == def.id) def else {
                    sink.remove(def.id)?.let { sink[importId] = it.copy(id = importId) }
                    def.copy(id = importId)
                }
            }
            ParsedThemeBundle(definitions = defs, stagingDir = null, richSpecs = sink)
        }
    }

    fun importStagedTheme(themeId: String, stagingDir: File): Result<ThemeOptionItem> {
        return runCatching {
            val destDir = requireNotNull(safeThemeChild(themeId)) { "Invalid theme id: $themeId" }
            // Copy + validate in a temp sibling FIRST: deleting the
            // old theme before the copy/validation meant a failed
            // import destroyed the previously working theme
            // (bug hunt 2026-12-12).
            val tmpDir = requireNotNull(
                safeThemeChild("$themeId.importing-${System.currentTimeMillis()}")
            ) { "Invalid theme id: $themeId" }
            try {
                if (tmpDir.exists()) tmpDir.deleteRecursively()
                tmpDir.mkdirs()
                stagingDir.copyRecursively(tmpDir, overwrite = true)
                val spec = ThemeZipUtils.discoverAndNormalizeThemePackage(tmpDir, json)
                val versionedSpec = spec.copy(schemaVersion = 2, id = themeId)
                File(tmpDir, "theme.json").writeText(
                    json.encodeToString(KeyboardThemeSpec.serializer(), versionedSpec),
                    Charsets.UTF_8
                )
                // Validated: swap into place, then commit maps.
                if (destDir.exists()) destDir.deleteRecursively()
                if (!tmpDir.renameTo(destDir)) {
                    destDir.mkdirs()
                    tmpDir.copyRecursively(destDir, overwrite = true)
                    tmpDir.deleteRecursively()
                }
                try { stagingDir.deleteRecursively() } catch (_: Exception) {}
                removeOtherRepresentations(themeId, themeId)
                richThemes[versionedSpec.id] = versionedSpec
                val def = versionedSpec.toCustomThemeDef()
                customThemes[versionedSpec.id] = def
                val scheme = versionedSpec.toKeyboardColorScheme()
                schemeCache[versionedSpec.id] = scheme

                ThemeOptionItem(
                    id = versionedSpec.id,
                    name = versionedSpec.name,
                    description = "Custom Borno theme (v2)",
                    scheme = scheme,
                    isCustom = true,
                    category = ThemeCategory.CUSTOM
                )
            } finally {
                // Failed import: drop the temp copy, old theme intact.
                try { if (tmpDir.exists()) tmpDir.deleteRecursively() } catch (_: Exception) {}
            }
        }
    }

    fun importThemeBytes(bytes: ByteArray): Result<List<ThemeOptionItem>> {
        if (ThemeZipUtils.isZipBytes(bytes)) {
            return runCatching {
                val tempDir = File(context.cacheDir, "theme_temp_${System.currentTimeMillis()}").apply {
                    if (exists()) deleteRecursively()
                    mkdirs()
                }
                ThemeZipUtils.extractZipSafe(bytes, tempDir)
                val parsedSpec = ThemeZipUtils.discoverAndNormalizeThemePackage(tempDir, json)
                val item = importStagedTheme(importIdFor(parsedSpec.id), tempDir).getOrThrow()
                listOf(item)
            }
        }
        val text = bytes.toString(Charsets.UTF_8)
        return importTheme(text)
    }

    fun exportThemeZip(id: String, outputFile: File): Result<File> {
        return runCatching {
            val cid = canonicalId(id)
            val richSpec = richThemes[cid]
                ?: customThemes[cid]?.toKeyboardThemeSpec()
                ?: bundledThemes[cid]?.toKeyboardThemeSpec()
                ?: throw IllegalArgumentException("Theme not found: $id")
            ThemeZipUtils.packageThemeZip(richSpec, outputFile, json,
                allowedAssetRoots = listOf(customThemesDir, File(context.filesDir, "custom_themes")))
        }
    }

    /**
     * Exports a theme into `<cacheDir>/shared_themes/<name>.bornotheme` ready to be shared via FileProvider.
     * Uses a ZIP `.bornotheme` archive if the theme bundles local assets (wallpaper, font, icons),
     * or a clean single-file JSON `.bornotheme` if it is a pure color/gradient theme.
     */
    fun exportThemeFileForSharing(id: String): Result<File> {
        return runCatching {
            val cid = canonicalId(id)
            val richSpec = richThemes[cid]
                ?: customThemes[cid]?.toKeyboardThemeSpec()
                ?: bundledThemes[cid]?.toKeyboardThemeSpec()
                ?: throw IllegalArgumentException("Theme not found: $id")

            val shareDir = File(context.cacheDir, "shared_themes").apply {
                if (!exists()) mkdirs()
            }
            val safeName = richSpec.fileBaseName().ifEmpty { cid }
            val outFile = File(shareDir, "$safeName.bornothemepack")
            if (outFile.exists()) outFile.delete()

            val hasLocalAssets = listOfNotNull(
                richSpec.background.image?.imagePath,
                richSpec.fontPath,
                richSpec.icons.shift,
                richSpec.icons.shiftOneShot,
                richSpec.icons.capsLock,
                richSpec.icons.backspace,
                richSpec.icons.action,
                richSpec.icons.language,
                richSpec.icons.emoji,
                richSpec.icons.settings,
                richSpec.icons.voice,
                richSpec.icons.search,
                richSpec.icons.moreKeys
            ).any { path -> path.isNotBlank() && File(path).exists() }

            if (hasLocalAssets) {
                ThemeZipUtils.packageThemeZip(richSpec, outFile, json,
                    allowedAssetRoots = listOf(customThemesDir, File(context.filesDir, "custom_themes")))
            } else {
                val jsonStr = exportTheme(cid, asBase64 = false).getOrThrow()
                outFile.writeText(jsonStr, Charsets.UTF_8)
                outFile
            }
        }
    }

    fun deleteCustomTheme(id: String): Boolean {
        var anyDeleted = false
        val themeDir = safeThemeChild(id)
        if (themeDir != null && themeDir.exists()) {
            if (themeDir.deleteRecursively()) anyDeleted = true
        }

        val spec = richThemes[id]
        // Name-based legacy files only when no other live theme
        // shares the name, or deleting one theme kills the other.
        val legacyStem = spec?.fileBaseName()?.takeIf { stem ->
            stem.isNotBlank() &&
                richThemes.values.none { it.id != id && it.fileBaseName() == stem }
        }
        val files = listOfNotNull(
            safeThemeChild("$id.bornothemepack"),
            legacyStem?.let { safeThemeChild("$it.bornothemepack") },
            safeThemeChild("$id.bornotheme"),
            legacyStem?.let { safeThemeChild("$it.bornotheme") },
            safeThemeChild("$id.kbtheme"),
            safeThemeChild("$id.json")
        )
        val imgPath = spec?.background?.image?.imagePath
        if (!imgPath.isNullOrBlank()) {
            try {
                val imgFile = File(imgPath)
                // Canonical check inside the theme folders only: deleting a
                // theme must never delete an unrelated app file its spec
                // happened to point at.
                if (imgFile.exists() && isThemeAssetFile(imgFile)) {
                    imgFile.delete()
                }
            } catch (_: Exception) {}
        }
        for (f in files) {
            if (f.exists()) {
                if (f.delete()) anyDeleted = true
            }
        }
        customThemes.remove(id)
        richThemes.remove(id)
        // If a custom theme had shadowed a bundled id, restore the
        // bundled rich spec instead of leaving it missing until restart.
        bundledThemes[id]?.let { richThemes[id] = it.toKeyboardThemeSpec() }
        schemeCache.remove(id)
        return anyDeleted || files.none { it.exists() }
    }

    /** True only for files under filesDir/themes or filesDir/custom_themes. */
    private fun isThemeAssetFile(file: File): Boolean {
        val canonical = try { file.canonicalPath } catch (_: Exception) { return false }
        return listOf("themes", "custom_themes").any { dir ->
            val root = File(context.filesDir, dir).canonicalPath
            canonical.startsWith(root + File.separator)
        }
    }

    companion object {
        @Volatile
        private var instance: ThemeRepository? = null

        fun getInstance(context: Context): ThemeRepository {
            return instance ?: synchronized(this) {
                instance ?: ThemeRepository(context.applicationContext ?: context).also { instance = it }
            }
        }
    }
}
