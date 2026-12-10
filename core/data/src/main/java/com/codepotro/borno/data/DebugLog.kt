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
}
