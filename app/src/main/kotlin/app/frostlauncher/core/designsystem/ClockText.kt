package app.frostlauncher.core.designsystem

import android.icu.text.SimpleDateFormat
import android.text.format.DateFormat
import java.util.Locale

/**
 * A formatter for the time of day in [locale], on the 24-hour clock or the 12-hour clock.
 *
 * Android's ICU both picks the pattern and formats with it, so every letter the pattern can hold
 * is understood: some languages' 12-hour patterns use the day period `B` (Traditional Chinese,
 * "Bh:mm"), which java.time's DateTimeFormatter rejects with an exception and
 * android.text.format.DateFormat prints as a literal letter. Not thread-safe: one per caller.
 */
internal fun clockFormat(locale: Locale, is24Hour: Boolean): SimpleDateFormat {
    val skeleton = if (is24Hour) "Hm" else "hm"
    return SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, skeleton), locale)
}
