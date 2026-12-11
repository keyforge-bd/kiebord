package com.codepotro.borno.kiebord.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import java.security.MessageDigest
import androidx.core.content.FileProvider
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONObject

/**
 * In-app update check against the PUBLIC releases repo (APK only, no source).
 * No token in the app: the GitHub API for a public repo needs no auth.
 * Privacy: the only request is "latest release?" — no user data is sent.
 *
 * Two separate channels (user 2026-12-10: "amar ta alada, sobar ta alada"):
 *  - Public channel (everyone, default): promoted releases only, found
 *    via releases.atom. Test builds are NEVER offered here.
 *  - Test channel (only the user's phone, hidden opt-in: tap the
 *    "Current version" line in Settings > About 7 times): CI uploads
 *    every new build to ONE fixed prerelease tagged [TEST_CHANNEL_TAG]
 *    carrying test-channel.json + the APK. The tag does not match the
 *    v<code>-<name> format, so even old public updaters parsing the
 *    atom feed skip it — a test build cannot leak to public users.
 *    After the user tests and approves, scripts/promote-release.sh
 *    publishes that same APK as the public Latest release.
 *
 * Release tag format (set by CI): v<versionCode>-<versionName>
 * e.g. v48-0.3.6-screenshot.19
 */
object UpdateChecker {

    const val RELEASES_REPO = "keyforge-bd/kiebord-releases"
    // Atom feed instead of api.github.com: no unauthenticated rate limit.
    private const val LATEST_RELEASE_FEED =
        "https://github.com/$RELEASES_REPO/releases.atom"
    const val TEST_CHANNEL_TAG = "test-channel"
    private const val TEST_CHANNEL_JSON_URL =
        "https://github.com/$RELEASES_REPO/releases/download/$TEST_CHANNEL_TAG/test-channel.json"
    const val AUTO_CHECK_INTERVAL_MS = 24L * 60 * 60 * 1000 // once a day
    private const val MAX_APK_BYTES = 150L * 1024 * 1024
    const val PREFS = "update_check"
    private const val KEY_LAST_CHECK = "last_check_ms"
    const val KEY_TEST_CHANNEL = "test_channel_enabled"

    data class ReleaseInfo(
        val versionCode: Int,
        val versionName: String,
        val apkUrl: String,
        val apkName: String,
        val sizeBytes: Long,
        val notes: String,
        val isTest: Boolean = false
    )

    // ---- Pure logic (unit-tested) ----

    /** Parses "v48-0.3.6-screenshot.19" -> (48, "0.3.6-screenshot.19"). */
    fun parseTag(tag: String): Pair<Int, String>? {
        val match = Regex("""^v(\d+)-(.+)$""").matchEntire(tag.trim()) ?: return null
        val code = match.groupValues[1].toIntOrNull() ?: return null
        return code to match.groupValues[2]
    }

    fun isUpdateAvailable(currentVersionCode: Int, releaseVersionCode: Int): Boolean =
        releaseVersionCode > currentVersionCode

    fun shouldAutoCheck(nowMs: Long, lastCheckMs: Long, intervalMs: Long = AUTO_CHECK_INTERVAL_MS): Boolean =
        lastCheckMs <= 0L || nowMs - lastCheckMs >= intervalMs

    /** Picks the .apk asset out of a GitHub release JSON payload. */
    fun parseReleaseJson(json: String): ReleaseInfo? {
        val root = JSONObject(json)
        val tag = root.optString("tag_name")
        val (code, name) = parseTag(tag) ?: return null
        val assets = root.optJSONArray("assets") ?: return null
        for (i in 0 until assets.length()) {
            val asset = assets.optJSONObject(i) ?: continue
            val assetName = asset.optString("name")
            if (assetName.endsWith(".apk", ignoreCase = true)) {
                val url = asset.optString("browser_download_url")
                if (url.isBlank()) continue
                return ReleaseInfo(
                    versionCode = code,
                    versionName = name,
                    apkUrl = url,
                    apkName = assetName,
                    sizeBytes = asset.optLong("size", -1L),
                    notes = root.optString("body")
                )
            }
        }
        return null
    }

    /**
     * Parses the test-channel manifest CI uploads next to the test APK:
     * {"versionCode":90,"versionName":"0.3.30","apkName":"Kiebord-0-3-30.apk"}
     * The APK name must be exactly the constructed dash name for the
     * version, so a tampered manifest cannot point the installer at an
     * arbitrary file. Returns null on anything unexpected.
     */
    fun parseTestChannelJson(json: String): ReleaseInfo? {
        // Strict field extraction instead of org.json: the manifest
        // shape is fixed (CI-generated), and org.json is not mocked
        // in local unit tests, so the JSONObject version's tests
        // could never pass off-device.
        fun intField(key: String): Long? =
            Regex("\"" + key + "\"\\s*:\\s*(-?\\d+)").find(json)
                ?.groupValues?.get(1)?.toLongOrNull()
        fun stringField(key: String): String? =
            Regex("\"" + key + "\"\\s*:\\s*\"([^\"]*)\"").find(json)
                ?.groupValues?.get(1)?.trim()
        // Range-check before toInt(): 4294970295 wrapped to 999.
        val codeLong = intField("versionCode") ?: return null
        if (codeLong !in 1..Int.MAX_VALUE.toLong()) return null
        val code = codeLong.toInt()
        val name = stringField("versionName") ?: return null
        val apkName = stringField("apkName") ?: return null
        if (code <= 0 || name.isBlank()) return null
        if (!name.matches(Regex("[A-Za-z0-9._+\\-]+"))) return null
        if (apkName != apkFileName(name)) return null
        return ReleaseInfo(
            versionCode = code,
            versionName = name,
            apkUrl = "https://github.com/$RELEASES_REPO/releases/download/" +
                "$TEST_CHANNEL_TAG/$apkName",
            apkName = apkName,
            sizeBytes = intField("sizeBytes") ?: -1L,
            notes = "",
            isTest = true
        )
    }

    /** Newer of the public/test candidates; public wins ties (promoted). */
    fun pickNewer(public: ReleaseInfo?, test: ReleaseInfo?): ReleaseInfo? = when {
        public == null -> test
        test == null -> public
        test.versionCode > public.versionCode -> test
        else -> public
    }

    // ---- Android side ----

    /** Test channel is OFF by default; only the user's phone opts in. */
    fun testChannelEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_TEST_CHANNEL, false)

    fun setTestChannelEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_TEST_CHANNEL, enabled).apply()
    }

    /** Flips the test channel; returns the new state. */
    fun toggleTestChannel(context: Context): Boolean {
        val enabled = !testChannelEnabled(context)
        setTestChannelEnabled(context, enabled)
        return enabled
    }

    fun currentVersionCode(context: Context): Int {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.longVersionCode.toInt()
        } else {
            @Suppress("DEPRECATION") info.versionCode
        }
    }

    fun currentVersionName(context: Context): String =
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "?"

    fun lastCheckMs(context: Context): Long =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(KEY_LAST_CHECK, 0L)

    private fun markChecked(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putLong(KEY_LAST_CHECK, System.currentTimeMillis()).apply()
    }

    /**
     * Fetches the latest release for THIS phone's channel. Blocking —
     * call from IO dispatcher. Public channel (default): promoted
     * releases only. Test channel (user's phone only): also checks the
     * test-channel manifest and offers whichever is newer, so a test
     * build appears in his About/notification while everyone else
     * keeps seeing only the public Latest. A test-feed failure never
     * hides a public update.
     */
    fun fetchLatestRelease(context: Context, markChecked: Boolean = true): ReleaseInfo? {
        if (!testChannelEnabled(context)) {
            return fetchLatestPublicRelease(context, markChecked)
        }
        // A public-feed failure (rate limit / 5xx) must not hide a
        // reachable test build, and vice versa: only fail when both do.
        var publicError: Exception? = null
        val public = try {
            fetchLatestPublicRelease(context, markChecked)
        } catch (e: Exception) {
            publicError = e
            null
        }
        val test = try {
            fetchTestChannelRelease()
        } catch (_: Exception) {
            null
        }
        val picked = pickNewer(public, test)
        if (picked == null && publicError != null) throw publicError
        return picked
    }

    /** Test-channel manifest fetch. Blocking — call from IO dispatcher. */
    private fun fetchTestChannelRelease(): ReleaseInfo? {
        val connection = (URL(TEST_CHANNEL_JSON_URL).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 15_000
            instanceFollowRedirects = true
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "Kiebord-UpdateCheck/1.0 (Android)")
        }
        try {
            if (connection.responseCode != HttpURLConnection.HTTP_OK) return null
            val body = connection.inputStream.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(4096)
                var total = 0
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    total += read
                    if (total > 64 * 1024) return null
                    out.write(buffer, 0, read)
                }
                out.toString(Charsets.UTF_8.name())
            }
            return parseTestChannelJson(body)
        } finally {
            connection.disconnect()
        }
    }

    /**
     * Fetches the latest PUBLIC release. Blocking — call from IO.
     * Returns null when there is no release yet (404) or no APK asset.
     * Throws on network/HTTP errors so UI can show a retry message.
     */
    private fun fetchLatestPublicRelease(context: Context, stampChecked: Boolean = true): ReleaseInfo? {
        var lastError: Exception? = null
        repeat(2) { attempt ->
            try {
                val connection = (URL(LATEST_RELEASE_FEED).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 15_000
                    readTimeout = 15_000
                    instanceFollowRedirects = true
                    setRequestProperty("Accept", "application/atom+xml")
                    setRequestProperty("User-Agent", "Kiebord-UpdateCheck/1.0 (Android)")
                }
                try {
                    when (connection.responseCode) {
                        HttpURLConnection.HTTP_OK -> {
                            // Capped streaming read: readText() on an
                            // endless/chunked body OOMs before any cap.
                            val body = connection.inputStream.use { input ->
                                val out = java.io.ByteArrayOutputStream()
                                val buffer = ByteArray(8192)
                                var total = 0
                                while (true) {
                                    val read = input.read(buffer)
                                    if (read < 0) break
                                    total += read
                                    if (total > 512 * 1024) throw IllegalStateException("Update feed too large")
                                    out.write(buffer, 0, read)
                                }
                                out.toString(Charsets.UTF_8.name())
                            }
                            // Only in-app checks stamp the shared 24h
                            // throttle: the hourly background check
                            // stamping it starved the About card/dialog
                            // auto-check (build never showed in About).
                            if (stampChecked) markChecked(context)
                            return parseReleaseAtom(body)
                        }
                        HttpURLConnection.HTTP_NOT_FOUND -> {
                            if (stampChecked) markChecked(context)
                            return null
                        }
                        403, 429 -> throw IllegalStateException(
                            "GitHub is rate-limiting right now — please try again in a few minutes")
                        else -> throw IllegalStateException("GitHub HTTP ${connection.responseCode}")
                    }
                } finally { connection.disconnect() }
            } catch (e: Exception) {
                lastError = e
                if (attempt == 0) Thread.sleep(1500)
            }
        }
        throw lastError ?: IllegalStateException("Update check failed")
    }

    /**
     * Release APK file name for a version: "0.3.6.35" -> "Kiebord-0-3-6-35.apk".
     * Version dots become dashes so the ONLY dot in the name is the one
     * before "apk" — with dotted names (Kiebord-0.3.6.35.apk) some Android
     * file managers/downloads lose the .apk extension and the file no
     * longer shows as an installable app until renamed by hand.
     * CI (release-build.yml) names the asset exactly this way, and also
     * uploads the old dotted name so already-installed older updaters
     * (which construct the dotted name) keep working.
     */
    fun apkFileName(versionName: String): String =
        "Kiebord-" + versionName.replace('.', '-') + ".apk"

    /**
     * Highest-versionCode atom entry -> ReleaseInfo with constructed
     * APK URL. The feed is newest-published first, not highest
     * version first: re-publishing an older release (CI clobber path)
     * after a newer one exists must not hide the newer update.
     */
    fun parseReleaseAtom(xml: String): ReleaseInfo? {
        val best = Regex("""releases/tag/([^"<\s]+)""").findAll(xml)
            .mapNotNull { match ->
                val tag = match.groupValues[1]
                parseTag(tag)?.let { (code, name) -> Triple(code, name, tag) }
            }
            .maxByOrNull { it.first } ?: return null
        val (code, name, tag) = best
        val apkName = apkFileName(name)
        return ReleaseInfo(
            versionCode = code, versionName = name,
            apkUrl = "https://github.com/$RELEASES_REPO/releases/download/$tag/$apkName",
            apkName = apkName, sizeBytes = -1L, notes = ""
        )
    }

    /**
     * Downloads the APK into cacheDir/updates/. Blocking — call from IO.
     * onProgress receives 0..100, or -1 when size is unknown.
     */
    fun downloadApk(context: Context, release: ReleaseInfo, onProgress: (Int) -> Unit): File {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        val target = File(dir, release.apkName)
        // Unique temp per attempt: leaving About cancels the UI
        // coroutine but not this blocking loop, so a second Download
        // tap used to interleave two writers into one .part file and
        // could rename a corrupt APK into place.
        val temp = File(dir, release.apkName + "." + System.nanoTime() + ".part")
        val connection = (URL(release.apkUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = 20_000
            readTimeout = 60_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Kiebord-UpdateCheck")
        }
        try {
            if (connection.responseCode !in 200..299) {
                throw IllegalStateException("Download HTTP ${connection.responseCode}")
            }
            val total = if (release.sizeBytes > 0) release.sizeBytes else connection.contentLengthLong
            var downloaded = 0L
            connection.inputStream.use { input ->
                temp.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        downloaded += read
                        // Hard cap: a chunked/endless response (no length,
                        // read timeout resets per read) must not fill storage.
                        if (downloaded > MAX_APK_BYTES) {
                            temp.delete()
                            throw IllegalStateException("Download exceeds size limit")
                        }
                        output.write(buffer, 0, read)
                        onProgress(if (total > 0) ((downloaded * 100) / total).toInt().coerceIn(0, 100) else -1)
                    }
                }
            }
            if (total > 0 && downloaded != total) {
                temp.delete()
                throw IllegalStateException("Download incomplete ($downloaded/$total bytes)")
            }
        } catch (e: Exception) {
            // Network failure mid-download left orphaned .part files
            // piling up in cacheDir/updates on every retry.
            temp.delete()
            throw e
        } finally {
            connection.disconnect()
        }
        if (target.exists()) target.delete()
        check(temp.renameTo(target)) { "Could not finalize downloaded APK" }
        // Verify before offering install: package, exact versionCode
        // from the release/manifest, and signing certificate must all
        // match this app. Android blocks a same-package signature
        // mismatch itself, but a wrong-package asset would otherwise
        // be presented as a fresh install under the update flow.
        if (!verifyApk(context, target, expectedVersionCode = release.versionCode)) {
            target.delete()
            throw IllegalStateException("Downloaded APK did not verify as a Kiebord update")
        }
        onProgress(100)
        return target
    }

    fun canInstallPackages(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
            context.packageManager.canRequestPackageInstalls()

    /** Opens the system "install unknown apps" toggle for this app. */
    fun openInstallPermissionSettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    /**
     * True only if [apkFile] is this package, signed with this app's
     * certificate, and newer than the installed build (and exactly
     * [expectedVersionCode] when given).
     */
    fun verifyApk(context: Context, apkFile: File, expectedVersionCode: Int? = null): Boolean {
        return try {
            val pm = context.packageManager
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                PackageManager.GET_SIGNING_CERTIFICATES
            } else {
                @Suppress("DEPRECATION") PackageManager.GET_SIGNATURES
            }
            val archive = pm.getPackageArchiveInfo(apkFile.absolutePath, flags) ?: return false
            if (archive.packageName != context.packageName) return false
            val archiveCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                archive.longVersionCode
            } else {
                @Suppress("DEPRECATION") archive.versionCode.toLong()
            }
            if (archiveCode <= currentVersionCode(context).toLong()) return false
            if (expectedVersionCode != null && archiveCode != expectedVersionCode.toLong()) {
                return false
            }
            val installed = pm.getPackageInfo(context.packageName, flags)
            fun certDigests(info: android.content.pm.PackageInfo): Set<String> {
                val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    info.signingInfo?.apkContentsSigners?.toList().orEmpty()
                } else {
                    @Suppress("DEPRECATION") info.signatures?.toList().orEmpty()
                }
                return signatures.map { sig ->
                    MessageDigest.getInstance("SHA-256").digest(sig.toByteArray())
                        .joinToString("") { "%02x".format(it.toInt() and 0xff) }
                }.toSet()
            }
            val archiveCerts = certDigests(archive)
            archiveCerts.isNotEmpty() && archiveCerts == certDigests(installed)
        } catch (_: Exception) {
            false
        }
    }

    /** Hands the downloaded APK to the system installer, after verifying it. */
    fun installApk(context: Context, apkFile: File) {
        if (!verifyApk(context, apkFile)) {
            Toast.makeText(
                context,
                "Update file did not verify — download it again",
                Toast.LENGTH_LONG
            ).show()
            return
        }
        val uri = FileProvider.getUriForFile(
            context, "${context.packageName}.fileprovider", apkFile
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
