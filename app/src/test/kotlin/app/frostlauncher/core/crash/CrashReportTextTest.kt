package app.frostlauncher.core.crash

import com.google.common.truth.Truth.assertThat
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import org.junit.Test

class CrashReportTextTest {

    private val context = CrashContext(
        appVersion = "1.0.2 (3)",
        device = "TestMaker TestTV",
        android = "11 (API 30)",
        build = "TEST.000000.001",
        time = "2026-11-29 21:00:00 +00:00",
        thread = "main",
    )

    private fun chain(depth: Int): Throwable {
        var error: Throwable = IllegalStateException("root cause")
        repeat(depth - 1) { error = RuntimeException("wrapper $it", error) }
        return error
    }

    @Test
    fun full_hasHeaderAndEveryCause() {
        val text = CrashReportText.full(context, chain(3))

        assertThat(text).startsWith("Frost Launcher 1.0.2 (3)\n")
        assertThat(text).contains("Android: 11 (API 30)")
        assertThat(text).contains("Thread: main")
        assertThat(text).contains("java.lang.RuntimeException: wrapper 1")
        assertThat(text).contains("Caused by: java.lang.IllegalStateException: root cause")
    }

    @Test
    fun compact_keepsTheRootCauseOfALongChain() {
        val text = CrashReportText.compact(context, chain(10))

        assertThat(text).contains("java.lang.RuntimeException: wrapper 8")
        assertThat(text).contains("Caused by: java.lang.IllegalStateException: root cause")
        assertThat(text).doesNotContain("wrapper 3")
    }

    @Test
    fun compact_limitsFramesPerException() {
        val text = CrashReportText.compact(context, chain(1))

        assertThat(text.lines().count { it.startsWith("  at ") }).isAtMost(6)
    }

    @Test
    fun limit_marksTheCut() {
        assertThat(CrashReportText.limit("abcdef", 10)).isEqualTo("abcdef")
        assertThat(CrashReportText.limit("abcdefghijkl", 5)).isEqualTo("abcd…")
    }

    @Test
    fun compactReport_fitsTheQrCodeTheScreenShows() {
        // The same encoder and settings as CrashReportActivity, at its first-try length.
        val text = CrashReportText.limit(CrashReportText.compact(context, chain(10)), 1_200)
        val hints = mapOf(
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.L,
            EncodeHintType.CHARACTER_SET to "UTF-8",
            EncodeHintType.MARGIN to 2,
        )

        val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, hints)

        assertThat(matrix.width).isGreaterThan(0)
    }
}
