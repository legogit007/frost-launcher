package app.frostlauncher.core.crash

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.graphics.scale
import app.frostlauncher.MainActivity
import app.frostlauncher.R
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.WriterException
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

/**
 * Shows the last crash: a QR code of the short report, which a phone camera turns into text to
 * copy and send, and the full report to read or photograph. Built from plain views, not Compose,
 * so it still works if the crash came from the launcher's own UI.
 */
class CrashReportActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val full = CrashReporter.report(this)
        if (full == null) {
            openLauncher()
            return
        }
        val compact = CrashReporter.compactReport(this) ?: full
        setContentView(layout(full, qrCode(compact)))
    }

    private fun layout(full: String, qr: Bitmap?): LinearLayout {
        val padding = dp(48)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(0x12, 0x12, 0x14))
            setPadding(padding, dp(32), padding, dp(32))
        }
        root.addView(text(getString(R.string.crash_report_title), 28f, Typeface.BOLD))
        root.addView(
            text(getString(R.string.crash_report_explanation), 18f, Typeface.NORMAL).apply {
                setTextColor(Color.rgb(0xC8, 0xC8, 0xCC))
                setPadding(0, dp(8), 0, dp(20))
            },
        )
        val body = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        if (qr != null) {
            body.addView(
                ImageView(this).apply {
                    setImageBitmap(qr)
                    contentDescription = getString(R.string.crash_report_qr_description)
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    // As tall as the space allows and always square, so it is never cut off.
                    adjustViewBounds = true
                    maxWidth = dp(QR_MAX_SIZE_DP)
                    maxHeight = dp(QR_MAX_SIZE_DP)
                },
                LinearLayout.LayoutParams(WRAP_CONTENT, MATCH_PARENT).apply {
                    marginEnd = dp(32)
                },
            )
        }
        val details = ScrollView(this).apply {
            isFocusable = true
            isFocusableInTouchMode = true
            addView(
                text(full, 13f, Typeface.NORMAL).apply {
                    typeface = Typeface.MONOSPACE
                    setTextColor(Color.rgb(0xE6, 0xE6, 0xEA))
                    setTextIsSelectable(false)
                },
            )
        }
        body.addView(details, LinearLayout.LayoutParams(0, MATCH_PARENT, 1f))
        root.addView(body, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        val done = Button(this).apply {
            text = getString(R.string.crash_report_done)
            setOnClickListener {
                CrashReporter.dismiss(this@CrashReportActivity)
                openLauncher()
            }
        }
        root.addView(
            done,
            LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply {
                topMargin = dp(20)
                gravity = Gravity.START
            },
        )
        done.requestFocus()
        return root
    }

    private fun openLauncher() {
        startActivity(MainActivity.homeIntent(this))
        finish()
    }

    /** A QR code of [text], shortened until it fits; null if even a short one won't encode. */
    private fun qrCode(text: String): Bitmap? {
        var limit = QR_MAX_CHARS
        while (limit >= QR_MIN_CHARS) {
            try {
                return encode(CrashReportText.limit(text, limit))
            } catch (e: WriterException) {
                limit /= 2
            } catch (e: IllegalArgumentException) {
                limit /= 2
            }
        }
        return null
    }

    private fun encode(text: String): Bitmap {
        val hints = mapOf(
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.L,
            EncodeHintType.CHARACTER_SET to "UTF-8",
            EncodeHintType.MARGIN to 2,
        )
        val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, hints)
        val pixels = IntArray(matrix.width * matrix.height) { index ->
            if (matrix[index % matrix.width, index / matrix.width]) Color.BLACK else Color.WHITE
        }
        // One pixel per module; the ImageView scales it up. Nearest-neighbour keeps it sharp.
        val bitmap =
            Bitmap.createBitmap(pixels, matrix.width, matrix.height, Bitmap.Config.ARGB_8888)
        return bitmap.scale(matrix.width * 8, matrix.height * 8, filter = false)
    }

    private fun text(value: String, sizeSp: Float, style: Int) = TextView(this).apply {
        text = value
        setTextColor(Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
        setTypeface(typeface, style)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        /**
         * Kept well below a QR code's limit: a dense code is hard for a phone to read off a TV
         * screen from the sofa.
         */
        private const val QR_MAX_CHARS = 1_200
        private const val QR_MIN_CHARS = 150
        private const val QR_MAX_SIZE_DP = 400

        /** Shows the waiting report instead of [from] and closes [from]. True if it did. */
        fun showInstead(from: Activity): Boolean {
            if (!CrashReporter.hasReport(from)) return false
            from.startActivity(intent(from))
            from.finish()
            return true
        }

        private fun intent(context: Context): Intent =
            Intent(context, CrashReportActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
