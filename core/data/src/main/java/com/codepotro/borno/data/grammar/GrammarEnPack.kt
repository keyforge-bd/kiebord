package com.codepotro.borno.data.grammar

import android.content.Context
import com.codepotro.borno.data.DebugLog
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.zip.ZipInputStream

/**
 * Optional downloadable English spelling pack for the Grammar
 * tool on-device mode (~1 MB, 80k words with frequencies from
 * the dictionary already shipped in Kiebord, GPL-3.0).
 * Settings > Grammar downloads it; without it on-device
 * grammar uses rules only. Zip SHA-256 verified, entries
 * whitelisted. Rebuild: scripts/build-grammar-en-pack.sh
 */
object GrammarEnPack {

    const val PACK_VERSION = 1

    /** Zip size in bytes, shown in Settings before download. */
    const val DOWNLOAD_SIZE_BYTES = 1_005_514L

    private const val PACK_URL =
        "https://github.com/keyforge-bd/kiebord-releases/releases/download/" +
            "grammar-en-pack-v1/kiebord-grammar-en-pack-v1.zip"
    private const val PACK_SHA256 =
        "d55fd89c6bcc5e0912134b07c0c15684042bc14e12b2693e8d465270049c29aa"

    private const val MODEL_NAME = "words.txt"
    private const val VOCAB_NAME = "NOTICE.txt"
    private const val MARKER_NAME = "pack-version.txt"

    private val EXPECTED_SIZES = mapOf(
        MODEL_NAME to 1_005_054L,
        VOCAB_NAME to 248L
    )
    private val EXPECTED_SHA256 = mapOf(
        MODEL_NAME to "01f90450916c997c7ef69a1cb9598179151475c9c727c373a5aa9ef22b03275f"
    )

    fun packDir(context: Context): File = File(context.filesDir, "grammar-en-pack")
    fun modelFile(context: Context): File = File(packDir(context), MODEL_NAME)
    fun wordsFile(context: Context): File = File(packDir(context), MODEL_NAME)

    fun isInstalled(context: Context): Boolean = isInstalledIn(packDir(context))

    internal fun isInstalledIn(dir: File): Boolean {
        val marker = File(dir, MARKER_NAME)
        if (!marker.isFile) return false
        if (runCatching { marker.readText().trim() }.getOrNull() != PACK_VERSION.toString()) {
            return false
        }
        return EXPECTED_SIZES.all { (name, size) ->
            val f = File(dir, name)
            f.isFile && f.length() == size
        }
    }

    // Serializes download/install/delete: leaving and re-entering
    // Settings cancels the UI scope but not the blocking download,
    // and a second tap used to start a concurrent download writing
    // the same tmp zip and staging dir, corrupting both installs.
    private val installLock = Any()

    /**
     * The pack also ships inside the APK (assets/grammar-en, ~1 MB
     * compressed) so install never depends on the network: the
     * user's phone could not resolve github.com (private DNS),
     * which made every download fail (2026-12-12). Install from
     * the bundled copy first; the network zip stays as fallback.
     */
    fun ensureInstalled(context: Context): Boolean {
        if (isInstalled(context)) return true
        synchronized(installLock) {
            if (isInstalled(context)) return true
            return installFromBundled(context)
        }
    }

    private fun installFromBundled(context: Context): Boolean {
        val dir = packDir(context)
        val parent = dir.parentFile ?: return false
        val staging = File(parent, dir.name + ".staging")
        staging.deleteRecursively()
        if (!staging.mkdirs()) return false
        return try {
            for ((name, size) in EXPECTED_SIZES) {
                val out = File(staging, name)
                context.assets.open("grammar-en/$name").use { input ->
                    out.outputStream().use { input.copyTo(it) }
                }
                if (out.length() != size) return false
            }
            for ((name, sha) in EXPECTED_SHA256) {
                if (sha256(File(staging, name)) != sha) return false
            }
            File(staging, MARKER_NAME).writeText(PACK_VERSION.toString())
            dir.deleteRecursively()
            if (!staging.renameTo(dir)) {
                dir.mkdirs()
                staging.listFiles()?.forEach { it.copyTo(File(dir, it.name), overwrite = true) }
            }
            val ok = isInstalledIn(dir)
            if (ok) DebugLog.log(context, "grammar en pack installed from bundle")
            ok
        } catch (_: Throwable) {
            false
        } finally {
            staging.deleteRecursively()
        }
    }

    // Parsed pack cache: re-reading + re-parsing 80k lines on
    // every Check was pure waste (bug hunt 2026-12-12).
    @Volatile
    private var cachedWords: Map<String, Int>? = null

    /** Parsed word -> frequency map, cached per process. */
    fun words(context: Context): Map<String, Int>? {
        cachedWords?.let { return it }
        val parsed = runCatching {
            wordsFile(context).readLines().mapNotNull { line ->
                val parts = line.split('\t')
                if (parts.size == 2) {
                    parts[0] to (parts[1].toIntOrNull() ?: 0)
                } else null
            }.toMap()
        }.getOrNull()
        if (!parsed.isNullOrEmpty()) cachedWords = parsed
        return parsed
    }

    fun delete(context: Context) {
        cachedWords = null
        synchronized(installLock) {
            packDir(context).deleteRecursively()
        }
        DebugLog.log(context, "grammar en pack deleted")
    }

    /**
     * Downloads, verifies and installs the pack. Blocking; call from
     * a background dispatcher. [onProgress] receives 0..100.
     * Throws [IOException] on any failure, leaving no partial pack.
     */
    fun downloadAndInstall(context: Context, onProgress: (Int) -> Unit) {
        synchronized(installLock) {
            // A concurrent download (screen left and re-entered)
            // already installed it while this call waited.
            if (isInstalled(context)) {
                onProgress(100)
                return
            }
            // Bundled copy first: instant, offline, no DNS needed.
            if (installFromBundled(context)) {
                onProgress(100)
                return
            }
            downloadAndInstallLocked(context, onProgress)
        }
    }

    private fun downloadAndInstallLocked(
        context: Context,
        onProgress: (Int) -> Unit
    ) {
        val tmpZip = File(context.cacheDir, "grammar-en-pack-v$PACK_VERSION.zip.tmp")
        try {
            val connection = (URL(PACK_URL).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 30_000
                setRequestProperty("User-Agent", "Kiebord-GrammarEnPack/1.0 (Android)")
            }
            try {
                if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                    throw IOException("HTTP ${connection.responseCode}")
                }
                val digest = MessageDigest.getInstance("SHA-256")
                var total = 0L
                connection.inputStream.use { input ->
                    tmpZip.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            total += read
                            if (total > DOWNLOAD_SIZE_BYTES) {
                                throw IOException("pack larger than expected")
                            }
                            digest.update(buffer, 0, read)
                            output.write(buffer, 0, read)
                            onProgress(
                                (total * 100 / DOWNLOAD_SIZE_BYTES).toInt().coerceIn(0, 100)
                            )
                        }
                    }
                }
                if (total != DOWNLOAD_SIZE_BYTES) {
                    throw IOException("pack size $total != $DOWNLOAD_SIZE_BYTES")
                }
                val sha = digest.digest().joinToString("") { "%02x".format(it) }
                if (sha != PACK_SHA256) throw IOException("pack sha256 mismatch")
            } finally {
                connection.disconnect()
            }
            if (!installFromZip(packDir(context), tmpZip)) {
                throw IOException("pack extract failed")
            }
            onProgress(100)
            DebugLog.log(context, "grammar en pack installed v$PACK_VERSION")
        } catch (t: Throwable) {
            DebugLog.log(context, "grammar en pack download failed ${t.javaClass.simpleName}")
            throw if (t is IOException) t else IOException(t.message, t)
        } finally {
            tmpZip.delete()
        }
    }

    /**
     * Extracts [zip] into [dir] after verifying every entry is
     * whitelisted and the words hashes match. Extracts to a
     * sibling temp dir first and only swaps into place when complete,
     * so a bad zip never leaves a half-installed pack. The zip's own
     * SHA-256 is verified by the caller before this runs.
     */
    internal fun installFromZip(dir: File, zip: File): Boolean {
        val parent = dir.parentFile ?: return false
        val staging = File(parent, dir.name + ".staging")
        staging.deleteRecursively()
        if (!staging.mkdirs()) return false
        try {
            val seen = mutableSetOf<String>()
            ZipInputStream(zip.inputStream().buffered()).use { zin ->
                while (true) {
                    val entry = zin.nextEntry ?: break
                    val name = entry.name
                    // Whitelist only: no paths, no traversal, no extras.
                    if (name !in EXPECTED_SIZES || entry.isDirectory) return false
                    val expected = EXPECTED_SIZES.getValue(name)
                    val out = File(staging, name)
                    var total = 0L
                    out.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val read = zin.read(buffer)
                            if (read < 0) break
                            total += read
                            if (total > expected) return false
                            output.write(buffer, 0, read)
                        }
                    }
                    if (total != expected) return false
                    seen += name
                    zin.closeEntry()
                }
            }
            if (seen != EXPECTED_SIZES.keys) return false
            for ((name, sha) in EXPECTED_SHA256) {
                if (sha256(File(staging, name)) != sha) return false
            }
            File(staging, MARKER_NAME).writeText(PACK_VERSION.toString())
            dir.deleteRecursively()
            if (!staging.renameTo(dir)) {
                // Same-filesystem rename should work; fall back to copy.
                dir.mkdirs()
                staging.listFiles()?.forEach { it.copyTo(File(dir, it.name), overwrite = true) }
                staging.deleteRecursively()
            }
            return isInstalledIn(dir)
        } catch (_: Throwable) {
            return false
        } finally {
            staging.deleteRecursively()
        }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
