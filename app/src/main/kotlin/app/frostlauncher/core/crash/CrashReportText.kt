package app.frostlauncher.core.crash

import java.io.PrintWriter
import java.io.StringWriter

/** Where and when a crash happened, written at the top of every report. */
data class CrashContext(
    val appVersion: String,
    val device: String,
    val android: String,
    val build: String,
    val time: String,
    val thread: String?,
)

/**
 * Turns a crash into text: the full report shown on screen, and a short one that fits a QR code
 * a phone can scan from across the room.
 */
object CrashReportText {

    /** Frames kept for each exception in [compact]; the top frames say where it failed. */
    private const val COMPACT_FRAMES = 6

    /** Exceptions kept from a cause chain in [compact]. */
    private const val COMPACT_CAUSES = 4

    fun header(context: CrashContext): String = buildString {
        appendLine("Frost Launcher ${context.appVersion}")
        appendLine("Device: ${context.device}")
        appendLine("Android: ${context.android}")
        appendLine("Build: ${context.build}")
        appendLine("Time: ${context.time}")
        context.thread?.let { appendLine("Thread: $it") }
    }

    /** The header and the complete stack trace, with every cause. */
    fun full(context: CrashContext, error: Throwable): String {
        val trace = StringWriter().also { error.printStackTrace(PrintWriter(it)) }.toString()
        return header(context) + "\n" + trace.trimEnd() + "\n"
    }

    /**
     * The header, then each exception in the cause chain with its first frames. The root cause
     * (the last "Caused by") is usually what matters, so it is always kept.
     */
    fun compact(context: CrashContext, error: Throwable): String = buildString {
        append(header(context))
        val chain = generateSequence(error) { it.cause.takeIf { cause -> cause !== it } }
            .take(32)
            .toList()
        val kept = if (chain.size <= COMPACT_CAUSES) {
            chain
        } else {
            chain.take(COMPACT_CAUSES - 1) + chain.last()
        }
        kept.forEachIndexed { index, throwable ->
            appendLine()
            if (index > 0) append("Caused by: ")
            appendLine(throwable.toString())
            throwable.stackTrace.take(COMPACT_FRAMES).forEach { appendLine("  at $it") }
            val more = throwable.stackTrace.size - COMPACT_FRAMES
            if (more > 0) appendLine("  … $more more")
        }
    }

    /** [text] cut to at most [maxChars], marking the cut. */
    fun limit(text: String, maxChars: Int): String =
        if (text.length <= maxChars) text else text.take(maxChars - 1).trimEnd() + "…"
}
