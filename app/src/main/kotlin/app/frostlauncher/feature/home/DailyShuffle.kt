package app.frostlauncher.feature.home

import java.time.Duration
import java.time.LocalDate
import java.time.ZonedDateTime
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow

/**
 * [items] in the order they take on [day] (days since 1970-01-01, local time).
 *
 * Each item gets its own place for the day from its [id] and the day alone, so the order stays
 * the same all day, and an item coming or going leaves the others in the same order. Another day
 * gives another order.
 */
internal fun <T> dailyShuffle(items: List<T>, day: Long, id: (T) -> Long): List<T> =
    items.sortedWith(compareBy<T> { dailyRank(id(it), day) }.thenBy(id))

/**
 * Where an item with [id] goes on [day]: a well-mixed 64-bit value (the SplitMix64 finalizer),
 * so neighbouring ids and days land far apart.
 */
internal fun dailyRank(id: Long, day: Long): Long {
    var z = id * GOLDEN_GAMMA + day
    z = (z xor (z ushr 30)) * MIX_1
    z = (z xor (z ushr 27)) * MIX_2
    return z xor (z ushr 31)
}

/**
 * Today, as days since 1970-01-01 in the device's time zone, and each new day as it starts. The
 * date is checked at least once an hour as well as at midnight, so a clock or time-zone change
 * is picked up within the hour; nothing is emitted until the day actually changes.
 */
internal fun localEpochDays(): Flow<Long> = flow {
    while (true) {
        emit(LocalDate.now().toEpochDay())
        val now = ZonedDateTime.now()
        val midnight = now.toLocalDate().plusDays(1).atStartOfDay(now.zone)
        val untilMidnight = Duration.between(now, midnight)
        delay(untilMidnight.toMillis().coerceIn(1L, MAX_DAY_CHECK_MILLIS) + MIDNIGHT_SLACK_MILLIS)
    }
}.distinctUntilChanged()

private const val GOLDEN_GAMMA = -0x61c8864680b583ebL
private const val MIX_1 = -0x40a7b892e31b1a47L
private const val MIX_2 = -0x6b2fb644ecceee15L

/** The day is checked again within the hour, whatever the clock does. */
private const val MAX_DAY_CHECK_MILLIS = 60 * 60 * 1000L

/** Checked just after midnight, never just before it. */
private const val MIDNIGHT_SLACK_MILLIS = 1_000L
