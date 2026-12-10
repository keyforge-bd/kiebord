package com.codepotro.borno.data

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * In-app debug log for realtime bug reports. Privacy rule: events, error
 * codes and timings ONLY — never typed text, never API keys.
 * Stored in app-private filesDir, last ~200 lines.
 */
object DebugLog {
    private const val FILE = "debug-log.txt"
    private const val MAX_LINES = 200
    @Volatile
    private var crashHandlerInstalled = false

    @Synchronized
    fun log(context: Context, event: String) {
        try {
            val ts = SimpleDateFormat("MM-dd HH:mm:ss", Locale.US).format(Date())
            val safe = event.replace(Regex("[\\r\\n]+"), " ").take(220)
            val f = File(context.filesDir, FILE)
            val lines = if (f.exists()) f.readLines() else emptyList()
            f.writeText((lines + "$ts $safe").takeLast(MAX_LINES).joinToString("\n"))
        } catch (_: Throwable) {}
    }

    fun read(context: Context): String = try {
        val f = File(context.filesDir, FILE)
        if (f.exists()) f.readText().ifBlank { "(empty)" } else "(empty — use the keyboard first)"
    } catch (_: Throwable) { "(unreadable)" }

    fun clear(context: Context) {
        try { File(context.filesDir, FILE).delete() } catch (_: Throwable) {}
    }

    @Synchronized
    fun installCrashHandler(context: Context) {
        // Install once: every service onCreate re-wrapped the previous
        // handler, growing an unbounded chain of duplicate writes.
        if (crashHandlerInstalled) return
        crashHandlerInstalled = true
        val appContext = context.applicationContext ?: context
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, e ->
            // Class + message alone was not enough to diagnose the
            // autofill tap crash (2026-12-11); keep the top stack
            // frames too, one short line each. Still no typed text,
            // no field contents - class/method names only.
            log(appContext, "CRASH ${e.javaClass.name}: ${e.message?.take(120)}")
            e.stackTrace.take(8).forEach { frame ->
                log(
                    appContext,
                    "  at ${frame.className}.${frame.methodName}" +
                        "(${frame.fileName}:${frame.lineNumber})"
                )
            }
            e.cause?.let { cause ->
                log(appContext, "  caused by ${cause.javaClass.name}: ${cause.message?.take(100)}")
                cause.stackTrace.take(4).forEach { frame ->
                    log(
                        appContext,
                        "  at ${frame.className}.${frame.methodName}" +
                            "(${frame.fileName}:${frame.lineNumber})"
                    )
                }
            }
            prev?.uncaughtException(thread, e)
        }
    }

    private val TIMESTAMP = Regex("^\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2} ")

    /**
     * Shrink the log for upload (user 2026-12-11: log app theke direct
     * pathano jay na). The raw log is mostly the same panel event repeated
     * hundreds of times; free relays timed out / rejected it, and the old
     * takeLast(3000) cut the crash lines off the front. Collapse
     * consecutive repeats (timestamp ignored) into one line with a count,
     * then keep the tail up to [maxChars] so the newest crash survives.
     */
    fun collapseForUpload(raw: String, maxChars: Int = 10_000): String {
        val out = mutableListOf<String>()
        var lastKey: String? = null
        var repeats = 0
        fun flush() {
            if (repeats > 1 && out.isNotEmpty()) {
                out[out.lastIndex] = out.last() + " (x$repeats)"
            }
            repeats = 0
        }
        for (line in raw.lineSequence()) {
            if (line.isBlank()) continue
            val key = line.replace(TIMESTAMP, "")
            if (key == lastKey) {
                repeats++
            } else {
                flush()
                out.add(line)
                lastKey = key
                repeats = 1
            }
        }
        flush()
        var text = out.joinToString("\n")
        if (text.length > maxChars) {
            text = text.takeLast(maxChars)
            // Do not start mid-line.
            val nl = text.indexOf('\n')
            if (nl in 0 until text.length - 1) text = text.substring(nl + 1)
        }
        return text
    }
}
