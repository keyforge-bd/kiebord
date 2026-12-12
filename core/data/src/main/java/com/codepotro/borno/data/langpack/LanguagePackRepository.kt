package com.codepotro.borno.data.langpack

import android.content.Context
import com.codepotro.borno.common.model.KeyboardLayoutDef
import com.codepotro.borno.data.layout.LayoutRepository
import com.codepotro.borno.data.layout.ReservedLayoutIds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipInputStream

class LanguagePackRepository internal constructor(
    private val filesDirProvider: () -> File,
    private val onInvalidateLayouts: () -> Unit = {}
) {
    private constructor(context: Context) : this(
        filesDirProvider = { context.filesDir },
        onInvalidateLayouts = { LayoutRepository.getInstance(context).invalidateCache() }
    )

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
    }

    private val metadataCache = ConcurrentHashMap<String, LanguagePackMetadata>()
    private val scriptRulesCache = ConcurrentHashMap<String, ScriptRules>()
    private val charFoldingCache = ConcurrentHashMap<String, String>()

    val langpacksDir: File
        get() = File(filesDirProvider(), "langpacks").apply { if (!exists()) mkdirs() }

    val customLayoutsDir: File
        get() = File(filesDirProvider(), "layouts").apply { if (!exists()) mkdirs() }

    val customRulesDir: File
        get() = File(filesDirProvider(), "rules").apply { if (!exists()) mkdirs() }

    /**
     * Pack ids / relative paths come from the imported pack's own pack.json,
     * so they are untrusted: an id like ".." would make install/uninstall
     * deleteRecursively() outside langpacks/ (wiping app files). Only allow
     * paths whose canonical form stays inside [parent].
     */
    private fun childInside(parent: File, child: String): File? {
        if (child.isBlank()) return null
        val dest = File(parent, child)
        val parentPath = parent.canonicalPath
        return dest.takeIf { it.canonicalPath.startsWith(parentPath + File.separator) }
    }

    private val uninstalledPacksFile: File
        get() = File(langpacksDir, UNINSTALLED_PACKS_FILE)

    init {
        reloadInstalledCache()
    }

    private fun readUninstalledPackIds(): MutableSet<String> {
        val file = uninstalledPacksFile
        if (!file.exists()) return linkedSetOf()
        return runCatching {
            file.readLines(Charsets.UTF_8)
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .toMutableSet()
        }.getOrDefault(linkedSetOf())
    }

    private fun writeUninstalledPackIds(ids: Set<String>) {
        val file = uninstalledPacksFile
        runCatching {
            if (ids.isEmpty()) {
                if (file.exists()) file.delete()
            } else {
                file.parentFile?.mkdirs()
                file.writeText(ids.sorted().joinToString("\n"), Charsets.UTF_8)
            }
        }
    }

    @Synchronized
    fun isPackUninstalled(packId: String): Boolean {
        return packId in readUninstalledPackIds()
    }

    @Synchronized
    private fun markPackUninstalled(packId: String) {
        if (packId.isBlank()) return
        val ids = readUninstalledPackIds()
        if (ids.add(packId)) {
            writeUninstalledPackIds(ids)
        }
    }

    @Synchronized
    private fun clearPackUninstalled(packId: String) {
        if (packId.isBlank()) return
        val ids = readUninstalledPackIds()
        if (ids.remove(packId)) {
            writeUninstalledPackIds(ids)
        }
    }

    @Synchronized
    fun reloadInstalledCache() {
        metadataCache.clear()
        scriptRulesCache.clear()
        charFoldingCache.clear()

        val dirs = langpacksDir.listFiles { f -> f.isDirectory && !f.name.startsWith(".") } ?: emptyArray()
        for (dir in dirs) {
            val manifestFile = File(dir, "pack.json")
            if (manifestFile.exists()) {
                runCatching {
                    val meta = json.decodeFromString<LanguagePackMetadata>(manifestFile.readText(Charsets.UTF_8))
                    metadataCache[meta.id] = meta
                    metadataCache[meta.language] = meta

                    meta.scriptRulesFile?.let { relPath ->
                        val rulesFile = childInside(dir, relPath)
                        if (rulesFile != null && rulesFile.exists()) {
                            val rulesJson = json.decodeFromString<ScriptRulesJson>(rulesFile.readText(Charsets.UTF_8))
                            val scriptRules = ScriptRules(
                                primaryScript = rulesJson.primaryScript,
                                allowedCharacters = rulesJson.allowedCharacters.toSet(),
                                wordConnectors = rulesJson.wordConnectors.mapNotNull { it.firstOrNull() }.toSet()
                            )
                            scriptRulesCache[meta.id] = scriptRules
                            scriptRulesCache[meta.language] = scriptRules
                        }
                    }

                    meta.charFoldingFile?.let { relPath ->
                        val foldingFile = childInside(dir, relPath)
                        if (foldingFile != null && foldingFile.exists()) {
                            val content = foldingFile.readText(Charsets.UTF_8)
                            charFoldingCache[meta.id] = content
                            charFoldingCache[meta.language] = content
                        }
                    }
                }
            }
        }
    }

    fun getInstalledPacks(): List<LanguagePackMetadata> {
        return metadataCache.values.distinctBy { it.id }
    }

    fun getPack(idOrLang: String): LanguagePackMetadata? {
        metadataCache[idOrLang]?.let { return it }
        val base = idOrLang.substringBefore('_')
        return metadataCache[base]
    }

    fun getPackForLayout(layoutId: String): LanguagePackMetadata? {
        val baseId = layoutId.removePrefix("bn_")
        for (pack in metadataCache.values) {
            if (pack.layouts.contains(layoutId) || pack.layouts.contains(baseId)) {
                return pack
            }
        }
        val prefix = layoutId.substringBefore('_')
        return getPack(prefix)
    }

    fun getDictionaryFile(idOrLang: String): File? {
        val pack = getPack(idOrLang) ?: return null
        val dictPath = pack.dictionaryFile ?: return null
        val packDir = childInside(langpacksDir, pack.id) ?: return null
        val file = childInside(packDir, dictPath) ?: return null
        return if (file.exists()) file else null
    }

    fun getScriptRules(idOrLang: String): ScriptRules? {
        scriptRulesCache[idOrLang]?.let { return it }
        val base = idOrLang.substringBefore('_')
        return scriptRulesCache[base]
    }

    fun getCharFoldingJson(idOrLang: String): String? {
        charFoldingCache[idOrLang]?.let { return it }
        val base = idOrLang.substringBefore('_')
        return charFoldingCache[base]
    }

    /** Read one zip entry as UTF-8, failing past [maxBytes]
     *  instead of materialising an unbounded string. */
    private fun readEntryTextCapped(zipIn: ZipInputStream, maxBytes: Int): String {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var total = 0
        while (true) {
            val read = zipIn.read(buffer)
            if (read < 0) break
            total += read
            require(total <= maxBytes) {
                "Language pack entry exceeds $maxBytes bytes"
            }
            out.write(buffer, 0, read)
        }
        return out.toString(Charsets.UTF_8.name())
    }

    /** What a .bornolang file claims to be, for the install
     *  confirmation dialog (nothing is installed by peeking). */
    data class PackPreview(
        val metadata: LanguagePackMetadata,
        val layoutIds: List<String>,
        val reservedLayoutIds: List<String>
    )

    fun peekPack(inputStream: InputStream): Result<PackPreview> = runCatching {
        var meta: LanguagePackMetadata? = null
        val layoutIds = mutableListOf<String>()
        ZipInputStream(BufferedInputStream(inputStream)).use { zipIn ->
            // Same zip-bomb caps as install: peek runs BEFORE the
            // confirm dialog (and automatically for intent-opened
            // files), so an uncapped readText() here OOM-crashed
            // the app on a crafted pack before install's caps
            // ever applied.
            var entryCount = 0
            var entry = zipIn.nextEntry
            while (entry != null) {
                require(++entryCount <= 500) {
                    "Language pack has too many entries"
                }
                when {
                    entry.name == "pack.json" -> {
                        meta = json.decodeFromString<LanguagePackMetadata>(
                            readEntryTextCapped(zipIn, MAX_PEEK_MANIFEST_BYTES)
                        )
                    }
                    entry.name.startsWith("layouts/") &&
                        entry.name.endsWith(".json") &&
                        !entry.name.removePrefix("layouts/").contains("/") -> {
                        val layout = json.decodeFromString<KeyboardLayoutDef>(
                            readEntryTextCapped(zipIn, MAX_PEEK_LAYOUT_BYTES)
                        )
                        layoutIds.add(layout.id)
                    }
                }
                zipIn.closeEntry()
                entry = zipIn.nextEntry
            }
        }
        val metadata = requireNotNull(meta) { "Invalid .bornolang pack: pack.json is missing" }
        PackPreview(
            metadata = metadata,
            layoutIds = layoutIds,
            reservedLayoutIds = layoutIds.filter { ReservedLayoutIds.isReserved(it) }
        )
    }

    /**
     * Every layout json file in the pack: filename stem must equal
     * the internal layout id, ids must be safe, declared in
     * pack.json, and reserved ids (bn_unijoy/tr_q/ar_arabic/
     * borno_math/symbols/num...) require explicit confirmation.
     * Symbols companions follow the same rule as custom import.
     */
    private fun validatePackLayouts(
        packDir: File,
        meta: LanguagePackMetadata,
        allowReservedLayoutIds: Boolean
    ) {
        val layoutsDir = File(packDir, "layouts")
        val files = if (layoutsDir.isDirectory) {
            layoutsDir.listFiles { f -> f.isFile && f.extension == "json" } ?: emptyArray()
        } else emptyArray()
        for (file in files) {
            val layout = json.decodeFromString<KeyboardLayoutDef>(
                file.readText(Charsets.UTF_8)
            )
            val stem = file.name.removeSuffix(".json")
            require(layout.id == stem) {
                "Layout file ${file.name} declares id ${layout.id}; filename must match id"
            }
            require(ReservedLayoutIds.isSafeLayoutId(layout.id)) {
                "Invalid layout id: ${layout.id}"
            }
            if (meta.layouts.isNotEmpty()) {
                require(layout.id in meta.layouts) {
                    "Layout ${layout.id} is not declared in pack.json"
                }
            }
            require(allowReservedLayoutIds || !ReservedLayoutIds.isReserved(layout.id)) {
                "Pack claims reserved layout id ${layout.id}; confirmation required"
            }
            layout.effectiveSymbolsLayout()?.let { sym ->
                require(ReservedLayoutIds.isSafeLayoutId(sym.id) &&
                    (sym.id == "${layout.id}_symbols" ||
                        allowReservedLayoutIds ||
                        !ReservedLayoutIds.isReserved(sym.id))) {
                    "Symbols layout id is reserved: ${sym.id}"
                }
            }
            layout.effectiveMoreSymbolsLayout()?.let { sym ->
                require(ReservedLayoutIds.isSafeLayoutId(sym.id) &&
                    (sym.id == "${layout.id}_symbols_more" ||
                        allowReservedLayoutIds ||
                        !ReservedLayoutIds.isReserved(sym.id))) {
                    "Symbols layout id is reserved: ${sym.id}"
                }
            }
        }
        for (declared in meta.layouts) {
            require(ReservedLayoutIds.isSafeLayoutId(declared)) {
                "Invalid declared layout id: $declared"
            }
            require(allowReservedLayoutIds || !ReservedLayoutIds.isReserved(declared)) {
                "Pack claims reserved layout id $declared; confirmation required"
            }
        }
    }

    @Synchronized
    fun installPack(
        inputStream: InputStream,
        expectedId: String? = null,
        expectedVersion: Int? = null,
        allowReservedLayoutIds: Boolean = false
    ): Result<LanguagePackMetadata> {
        return runCatching {
            val tempDir = File(langpacksDir, ".tmp_install_${UUID.randomUUID()}").apply { mkdirs() }
            // Rollback state: a failed upgrade must not destroy the
            // working pack. The old pack dir and any layout/rule files
            // we overwrite are backed up until the install succeeds.
            var backupPackDir: File? = null
            var targetPackDir: File? = null
            var swappedIn = false
            val overwrittenBackups = mutableListOf<Pair<File, File?>>()
            val fileBackupDir = File(langpacksDir, ".tmp_backup_${UUID.randomUUID()}")
            try {
                unzipWithZipSlipProtection(inputStream, tempDir)

                val manifestFile = File(tempDir, "pack.json")
                require(manifestFile.exists()) { "Invalid .bornolang pack: pack.json is missing" }

                val meta = json.decodeFromString<LanguagePackMetadata>(manifestFile.readText(Charsets.UTF_8))
                // Strict single-segment id/language: childInside alone
                // allowed ".uninstalled_packs" (deletes the tombstone,
                // resurrects uninstalled packs), "victim/layouts"
                // (deletes another pack's layouts) and "a/b" (installs
                // invisibly, reload is top-level only). A newline in the
                // id would also corrupt the tombstone list.
                val safeId = Regex("^[A-Za-z0-9][A-Za-z0-9_-]{0,63}$")
                require(safeId.matches(meta.id)) { "Invalid pack id: ${meta.id}" }
                // Catalog downloads must be the promised pack,
                // checked before anything is swapped in: a
                // mismatched zip would install/overwrite a
                // different pack while the catalog row keeps
                // offering "Get" forever.
                if (expectedId != null) {
                    require(meta.id == expectedId &&
                        meta.version == expectedVersion) {
                        "Downloaded pack ${meta.id} v${meta.version} " +
                            "does not match catalog $expectedId v$expectedVersion"
                    }
                }
                require(safeId.matches(meta.language)) { "Invalid pack language: ${meta.language}" }
                // Validate layout files BEFORE anything is swapped
                // in or copied over shared layout files.
                validatePackLayouts(tempDir, meta, allowReservedLayoutIds)

                val target = requireNotNull(childInside(langpacksDir, meta.id)) {
                    "Invalid pack id: ${meta.id}"
                }
                targetPackDir = target
                if (target.exists()) {
                    val backup = File(langpacksDir, ".bak_${meta.id}_${UUID.randomUUID()}")
                    if (target.renameTo(backup)) {
                        backupPackDir = backup
                    } else {
                        target.copyRecursively(backup, overwrite = true)
                        backupPackDir = backup
                        target.deleteRecursively()
                    }
                }

                swappedIn = true
                if (!tempDir.renameTo(target)) {
                    target.mkdirs()
                    tempDir.copyRecursively(target, overwrite = true)
                    tempDir.deleteRecursively()
                }

                fun copyWithBackup(sourceDir: File, destDir: File, jsonOnly: Boolean) {
                    if (!sourceDir.exists() || !sourceDir.isDirectory) return
                    val files = sourceDir.listFiles { f ->
                        f.isFile && (!jsonOnly || f.extension == "json")
                    } ?: emptyArray()
                    for (file in files) {
                        val dest = File(destDir, file.name)
                        val backupFile = if (dest.exists()) {
                            fileBackupDir.mkdirs()
                            File(fileBackupDir, "${destDir.name}_${file.name}").also {
                                dest.copyTo(it, overwrite = true)
                            }
                        } else null
                        overwrittenBackups.add(dest to backupFile)
                        file.copyTo(dest, overwrite = true)
                    }
                }
                copyWithBackup(File(target, "layouts"), customLayoutsDir, jsonOnly = true)
                copyWithBackup(File(target, "rules"), customRulesDir, jsonOnly = false)

                clearPackUninstalled(meta.id)
                reloadInstalledCache()
                onInvalidateLayouts()

                backupPackDir?.deleteRecursively()
                fileBackupDir.deleteRecursively()
                meta
            } catch (t: Throwable) {
                // Restore overwritten layout/rule files, then the old pack.
                for ((dest, backupFile) in overwrittenBackups.asReversed()) {
                    runCatching {
                        if (backupFile != null && backupFile.exists()) {
                            backupFile.copyTo(dest, overwrite = true)
                        } else {
                            dest.delete()
                        }
                    }
                }
                val target = targetPackDir
                val backup = backupPackDir
                if (target != null && backup != null && backup.exists()) {
                    runCatching {
                        target.deleteRecursively()
                        if (!backup.renameTo(target)) {
                            backup.copyRecursively(target, overwrite = true)
                            backup.deleteRecursively()
                        }
                        reloadInstalledCache()
                        onInvalidateLayouts()
                    }
                } else if (target != null && backup == null && swappedIn) {
                    // Fresh install failed midway: drop the partial pack.
                    runCatching {
                        target.deleteRecursively()
                        reloadInstalledCache()
                        onInvalidateLayouts()
                    }
                }
                if (tempDir.exists()) tempDir.deleteRecursively()
                if (fileBackupDir.exists()) fileBackupDir.deleteRecursively()
                throw t
            }
        }
    }

    @Synchronized
    fun uninstallPack(packId: String): Boolean {
        // Exact id only: the cache also keys packs by language,
        // so metadataCache["bn"] may be a different pack whose
        // language is bn, and uninstalling it would delete the
        // wrong pack.
        val pack = metadataCache.values.firstOrNull { it.id == packId }
        val resolvedPackId = pack?.id ?: packId
        val targetPackDir = childInside(langpacksDir, resolvedPackId) ?: return false

        // Layout/rule files live in shared dirs keyed by bare filename.
        // If another installed pack ships/references the same filename,
        // deleting it would break that pack: restore its copy instead,
        // or keep the file when it only references the name.
        fun removeSharedFile(subdir: String, fileName: String, destDir: File) {
            val dest = childInside(destDir, fileName) ?: return
            val otherDirs = langpacksDir.listFiles { f ->
                f.isDirectory && !f.name.startsWith(".") && f.name != resolvedPackId
            } ?: emptyArray()
            for (other in otherDirs) {
                val otherCopy = File(File(other, subdir), fileName)
                if (otherCopy.exists() && otherCopy.isFile) {
                    runCatching { otherCopy.copyTo(dest, overwrite = true) }
                    return
                }
            }
            if (subdir == "layouts") {
                val layoutName = fileName.removeSuffix(".json")
                val referencedByOther = metadataCache.values.any {
                    it.id != resolvedPackId && layoutName in it.layouts
                }
                if (referencedByOther) return
            }
            if (dest.exists()) dest.delete()
        }

        if (pack != null) {
            for (layoutName in pack.layouts) {
                removeSharedFile("layouts", "$layoutName.json", customLayoutsDir)
            }
        }

        val targetLayoutsDir = File(targetPackDir, "layouts")
        if (targetLayoutsDir.exists() && targetLayoutsDir.isDirectory) {
            val layoutFiles = targetLayoutsDir.listFiles { f -> f.extension == "json" } ?: emptyArray()
            for (layoutFile in layoutFiles) {
                removeSharedFile("layouts", layoutFile.name, customLayoutsDir)
            }
        }

        val targetRulesDir = File(targetPackDir, "rules")
        if (targetRulesDir.exists() && targetRulesDir.isDirectory) {
            val ruleFiles = targetRulesDir.listFiles() ?: emptyArray()
            for (ruleFile in ruleFiles) {
                if (ruleFile.isFile) removeSharedFile("rules", ruleFile.name, customRulesDir)
            }
        }

        val deleted = if (targetPackDir.exists()) targetPackDir.deleteRecursively() else false
        markPackUninstalled(resolvedPackId)

        reloadInstalledCache()
        onInvalidateLayouts()
        return deleted
    }

    suspend fun fetchCatalog(catalogUrl: String = DEFAULT_CATALOG_URL): Result<List<PackCatalogEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            val url = URL(catalogUrl)
            require(url.protocol == "https") { "Catalog URL must be https" }
            val connection = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 10000
                readTimeout = 15000
                requestMethod = "GET"
                setRequestProperty("User-Agent", "Kiebord-Android")
            }

            connection.inputStream.use { stream ->
                val out = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                var total = 0L
                while (true) {
                    val read = stream.read(buffer)
                    if (read < 0) break
                    total += read
                    require(total <= 5L * 1024 * 1024) { "Catalog is too large" }
                    out.write(buffer, 0, read)
                }
                json.decodeFromString<List<PackCatalogEntry>>(out.toString(Charsets.UTF_8.name()))
            }
        }
    }

    suspend fun downloadAndInstall(
        entry: PackCatalogEntry,
        onProgress: (Float) -> Unit = {}
    ): Result<LanguagePackMetadata> = withContext(Dispatchers.IO) {
        runCatching {
            val tempDownloadFile = File(langpacksDir, ".tmp_dl_${UUID.randomUUID()}.bornolang")
            try {
                val url = URL(entry.downloadUrl)
                // Packs install layouts/rules/dictionaries; never fetch
                // them over plaintext (sha256 may be empty in catalog).
                require(url.protocol == "https") { "Pack download URL must be https" }
                val connection = (url.openConnection() as HttpURLConnection).apply {
                    connectTimeout = 15000
                    readTimeout = 30000
                    requestMethod = "GET"
                    setRequestProperty("User-Agent", "Kiebord-Android")
                }

                val totalBytes = if (connection.contentLengthLong > 0) connection.contentLengthLong else entry.sizeBytes
                val digest = MessageDigest.getInstance("SHA-256")

                connection.inputStream.use { rawInput ->
                    BufferedInputStream(rawInput).use { input ->
                        FileOutputStream(tempDownloadFile).use { output ->
                            val buffer = ByteArray(8192)
                            var read: Int
                            var downloaded: Long = 0L

                            while (input.read(buffer).also { read = it } != -1) {
                                downloaded += read
                                require(downloaded <= 50L * 1024 * 1024) {
                                    "Language pack download is too large"
                                }
                                digest.update(buffer, 0, read)
                                output.write(buffer, 0, read)
                                if (totalBytes > 0) {
                                    onProgress((downloaded.toFloat() / totalBytes).coerceIn(0f, 1f))
                                }
                            }
                        }
                    }
                }

                val computedHash = digest.digest().joinToString("") { "%02x".format(it) }
                val expectedHash = entry.sha256.trim().lowercase()

                // An empty/malformed catalog hash must not silently
                // disable integrity: the zip installs layouts,
                // rules and dictionaries from an arbitrary https
                // host, so TLS alone is not verification.
                require(expectedHash.matches(Regex("[0-9a-f]{64}"))) {
                    "Catalog entry for ${entry.name} has no valid SHA-256"
                }
                if (!computedHash.equals(expectedHash, ignoreCase = true)) {
                    throw SecurityException("SHA-256 mismatch for ${entry.name}. Expected $expectedHash but got $computedHash")
                }

                tempDownloadFile.inputStream().use { stream ->
                    installPack(stream, entry.id, entry.version, allowReservedLayoutIds = true).getOrThrow()
                }
            } finally {
                if (tempDownloadFile.exists()) {
                    tempDownloadFile.delete()
                }
            }
        }
    }

    @Synchronized
    internal fun installBundledPackIfNeeded(
        packId: String,
        version: Int,
        openStream: () -> InputStream
    ): Boolean {
        if (isPackUninstalled(packId)) {
            return false
        }
        val installed = metadataCache[packId]
        if (installed == null || installed.version < version) {
            return openStream().use { stream ->
                installPack(stream, allowReservedLayoutIds = true).isSuccess
            }
        }
        return false
    }

    @Synchronized
    fun installBundledExtensionsIfNeeded(context: Context) {
        try {
            val extensionFiles = context.assets.list("extensions") ?: emptyArray()
            for (fileName in extensionFiles) {
                if (!fileName.endsWith(".bornolang")) continue
                val assetPath = "extensions/$fileName"
                try {
                    val (packId, version) = context.assets.open(assetPath).use { stream ->
                        ZipInputStream(BufferedInputStream(stream)).use { zipIn ->
                            var entry = zipIn.nextEntry
                            var id: String? = null
                            var ver = 1
                            while (entry != null) {
                                if (entry.name == "pack.json") {
                                    val content = zipIn.bufferedReader(Charsets.UTF_8).readText()
                                    val parsed = json.decodeFromString<LanguagePackMetadata>(content)
                                    id = parsed.id
                                    ver = parsed.version
                                    break
                                }
                                zipIn.closeEntry()
                                entry = zipIn.nextEntry
                            }
                            Pair(id, ver)
                        }
                    }

                    if (packId != null) {
                        installBundledPackIfNeeded(packId, version) {
                            context.assets.open(assetPath)
                        }
                    }
                } catch (_: Exception) {}
            }
        } catch (_: Exception) {}
    }

    private fun unzipWithZipSlipProtection(inputStream: InputStream, targetDir: File) {
        val canonicalTarget = targetDir.canonicalPath
        // Zip-bomb guard: a language pack is layouts/rules/dictionaries,
        // never hundreds of entries or tens of MB uncompressed.
        var entryCount = 0
        var totalBytes = 0L
        ZipInputStream(BufferedInputStream(inputStream)).use { zipIn ->
            var entry = zipIn.nextEntry
            while (entry != null) {
                if (++entryCount > 500) {
                    throw SecurityException("Language pack has too many entries")
                }
                val destFile = File(targetDir, entry.name)
                val canonicalDest = destFile.canonicalPath
                if (!canonicalDest.startsWith(canonicalTarget + File.separator) && canonicalDest != canonicalTarget) {
                    throw SecurityException("Zip Slip directory traversal detected: ${entry.name}")
                }

                if (entry.isDirectory) {
                    destFile.mkdirs()
                } else {
                    destFile.parentFile?.mkdirs()
                    FileOutputStream(destFile).use { out ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val read = zipIn.read(buffer)
                            if (read < 0) break
                            totalBytes += read
                            if (totalBytes > 50L * 1024 * 1024) {
                                throw SecurityException("Language pack expands beyond size limit")
                            }
                            out.write(buffer, 0, read)
                        }
                    }
                }
                zipIn.closeEntry()
                entry = zipIn.nextEntry
            }
        }
    }

    companion object {
        private const val UNINSTALLED_PACKS_FILE = ".uninstalled_packs"
        private const val MAX_PEEK_MANIFEST_BYTES = 1024 * 1024
        private const val MAX_PEEK_LAYOUT_BYTES = 2 * 1024 * 1024

        const val DEFAULT_CATALOG_URL =
            "https://raw.githubusercontent.com/JayedAhsan/Kiebord/main/language-packs/index.json"

        @Volatile
        private var instance: LanguagePackRepository? = null

        fun getInstance(context: Context): LanguagePackRepository {
            return instance ?: synchronized(this) {
                instance ?: LanguagePackRepository(context.applicationContext ?: context).also {
                    instance = it
                    it.installBundledExtensionsIfNeeded(context)
                }
            }
        }
    }
}
