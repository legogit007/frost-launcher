package app.frostlauncher.core.crash

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.core.content.edit
import androidx.core.content.pm.PackageInfoCompat
import java.io.File
import java.io.IOException
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Keeps the last crash on the device so the next launch can show it ([CrashReportActivity]).
 * Nothing is sent anywhere: the person reads it off the screen or scans its QR code.
 *
 * - Java and Kotlin exceptions: caught by the default uncaught-exception handler, which saves
 *   the full stack trace and then lets Android end the process as usual.
 * - Native crashes and ANRs never reach that handler. From Android 11 the system records them
 *   ([ApplicationExitInfo]); the next start turns the newest one into a report. Android 11 only
 *   gives a short description for a native crash (its full trace needs Android 12).
 *
 * A report waiting to be read is never replaced, so a crash while it is shown can't hide it.
 */
object CrashReporter {

    private const val TAG = "CrashReporter"
    private const val REPORT_FILE = "crash_report.txt"
    private const val COMPACT_FILE = "crash_report_short.txt"
    private const val PREFERENCES = "crash_reports"
    private const val KEY_LAST_EXIT = "last_exit_millis"
    private const val EXIT_REASONS_TO_READ = 5

    /** ANR traces list every thread; the main thread comes first, so the start is enough. */
    private const val MAX_ANR_TRACE_CHARS = 6_000

    private val timeFormat: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss xxx")

    /** Call once, first thing in [android.app.Application.onCreate]. */
    fun install(context: Context) {
        val appContext = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                save(appContext, thread.name, error)
            } catch (t: Throwable) {
                // Never let reporting get in the way of the crash itself.
                Log.e(TAG, "Couldn't save crash report", t)
            }
            if (previous != null) {
                previous.uncaughtException(thread, error)
            } else {
                android.os.Process.killProcess(android.os.Process.myPid())
                System.exit(10)
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                recordSystemExit(appContext)
            } catch (e: RuntimeException) {
                Log.w(TAG, "Couldn't read exit reasons", e)
            } catch (e: IOException) {
                // A full disk must not stop the app from starting.
                Log.w(TAG, "Couldn't save exit report", e)
            }
        }
    }

    /** Whether a crash report is waiting to be shown. */
    fun hasReport(context: Context): Boolean = reportFile(context).exists()

    /** The full report, or null if there is none. */
    fun report(context: Context): String? = read(reportFile(context))

    /** The short report for the QR code, or null if there is none. */
    fun compactReport(context: Context): String? = read(compactFile(context))

    /** Deletes the waiting report once it has been read. */
    fun dismiss(context: Context) {
        reportFile(context).delete()
        compactFile(context).delete()
    }

    private fun save(context: Context, threadName: String, error: Throwable) {
        if (hasReport(context)) return
        val crash = crashContext(context, System.currentTimeMillis(), threadName)
        write(context, CrashReportText.full(crash, error), CrashReportText.compact(crash, error))
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun recordSystemExit(context: Context) {
        val preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
        val activityManager = context.getSystemService(ActivityManager::class.java) ?: return
        val exits = activityManager.getHistoricalProcessExitReasons(null, 0, EXIT_REASONS_TO_READ)
        val newest = exits.maxOfOrNull { it.timestamp } ?: 0L
        val lastSeen = preferences.getLong(KEY_LAST_EXIT, -1L)
        preferences.edit { putLong(KEY_LAST_EXIT, maxOf(newest, lastSeen)) }
        // First run with reporting: older exits belong to earlier versions.
        if (lastSeen < 0L || hasReport(context)) return
        val exit = exits
            .filter { it.timestamp > lastSeen }
            .filter {
                it.reason == ApplicationExitInfo.REASON_CRASH_NATIVE ||
                    it.reason == ApplicationExitInfo.REASON_ANR
            }
            .maxByOrNull { it.timestamp } ?: return
        val crash = crashContext(context, exit.timestamp, thread = null)
        val kind = if (exit.reason == ApplicationExitInfo.REASON_ANR) {
            "App not responding (ANR)"
        } else {
            "Native crash"
        }
        val summary = buildString {
            append(CrashReportText.header(crash))
            appendLine()
            appendLine(kind)
            exit.description?.let { appendLine("Description: $it") }
            appendLine("Process: ${exit.processName} (importance ${exit.importance})")
        }
        val trace = if (exit.reason == ApplicationExitInfo.REASON_ANR) {
            try {
                exit.traceInputStream?.bufferedReader()?.use { reader ->
                    val buffer = CharArray(MAX_ANR_TRACE_CHARS)
                    val read = reader.read(buffer)
                    if (read > 0) String(buffer, 0, read) else null
                }
            } catch (e: IOException) {
                null
            }
        } else {
            null
        }
        write(context, summary + trace?.let { "\n$it\n" }.orEmpty(), summary)
    }

    private fun crashContext(context: Context, millis: Long, thread: String?): CrashContext {
        val version = try {
            @Suppress("DEPRECATION")
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            "${info.versionName} (${PackageInfoCompat.getLongVersionCode(info)})"
        } catch (e: Exception) {
            "unknown"
        }
        return CrashContext(
            appVersion = version,
            device = "${Build.MANUFACTURER} ${Build.MODEL}",
            android = "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            build = Build.DISPLAY,
            time = timeFormat.format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())),
            thread = thread,
        )
    }

    private fun write(context: Context, full: String, compact: String) {
        // The short file first: the full one is what marks a report as waiting.
        compactFile(context).writeText(compact)
        reportFile(context).writeText(full)
    }

    private fun read(file: File): String? = try {
        file.takeIf { it.exists() }?.readText()
    } catch (e: IOException) {
        null
    }

    private fun reportFile(context: Context) = File(context.filesDir, REPORT_FILE)
    private fun compactFile(context: Context) = File(context.filesDir, COMPACT_FILE)
}
