package com.sojibhuiya.jarves.system

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 0.2.34: the last problem the app hit, kept in a file so it survives the
 * app closing. The 0.2.33 phone test played a video for 12 s and then the
 * app closed, and the diagnostics said nothing about why — there was no
 * crash log, and ExoPlayer errors never reached the diagnostics.
 *
 * Two one-line records, each overwritten when a new one happens:
 * - a crash (an uncaught exception) — installed as the default handler in
 *   MainActivity.onCreate and chained to the previous handler, so the app
 *   still closes the normal way;
 * - a mid-playback player error — recorded by the activity when ExoPlayer
 *   reports one while a video is playing.
 *
 * Only the exception's class name and the top stack frame are kept — never
 * a message, a URL, or anything the user typed.
 */
private const val CRASH_FILE = "jarves-crash.log"
private const val PLAYBACK_ERROR_FILE = "jarves-playback-error.log"

fun installCrashHandler(context: Context) {
    val appContext = context.applicationContext
    val previous = Thread.getDefaultUncaughtExceptionHandler()
    Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
        runCatching {
            writeLine(appContext, CRASH_FILE, crashSummary(nowStamp(), thread.name, throwable))
        }
        previous?.uncaughtException(thread, throwable) ?: run {
            android.os.Process.killProcess(android.os.Process.myPid())
            kotlin.system.exitProcess(10)
        }
    }
}

/** The last recorded crash, or null when none has been recorded. */
fun readLastCrash(context: Context): String? = readLine(context, CRASH_FILE)

/**
 * Records a mid-playback player error (its diagnostic is already sanitized)
 * and returns the line that was written, so the activity can show it in
 * this session too.
 */
fun recordPlaybackError(context: Context, diagnostic: String): String {
    val line = playbackErrorLine(nowStamp(), diagnostic)
    writeLine(context, PLAYBACK_ERROR_FILE, line)
    return line
}

/** The last recorded mid-playback player error, or null when none has been recorded. */
fun readLastPlaybackError(context: Context): String? = readLine(context, PLAYBACK_ERROR_FILE)

/** "2026-11-30 14:05:22 | main | NullPointerException | com.example.Foo.bar". */
internal fun crashSummary(timestamp: String, threadName: String, throwable: Throwable): String {
    val frame = throwable.stackTrace
        .firstOrNull { it.className.startsWith("com.sojibhuiya") }
        ?: throwable.stackTrace.firstOrNull()
    val where = frame?.let { "${it.className}.${it.methodName}" } ?: "unknown"
    return "$timestamp | $threadName | ${throwable.javaClass.simpleName} | $where"
}

internal fun playbackErrorLine(timestamp: String, diagnostic: String): String =
    "$timestamp | $diagnostic"

private fun nowStamp(): String =
    SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())

private fun writeLine(context: Context, name: String, line: String) {
    runCatching { File(context.filesDir, name).writeText(line) }
}

private fun readLine(context: Context, name: String): String? {
    val file = File(context.filesDir, name)
    if (!file.exists()) return null
    return runCatching { file.readText().trim().takeIf { it.isNotEmpty() } }.getOrNull()
}
