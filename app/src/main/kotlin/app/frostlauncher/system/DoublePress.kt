package app.frostlauncher.system

/**
 * Tells a double press of a key from a single one without delaying the single press: the first
 * press acts at once, and a second press that starts within [timeoutMillis] of the first one's
 * release is the double press. A hold breaks the sequence.
 */
internal class DoublePress(private val timeoutMillis: Long) {

    private var lastReleaseAt: Long? = null
    private var isSecond = false

    /** The key went down at [time] (milliseconds, any monotonic clock). */
    fun onDown(time: Long) {
        isSecond = lastReleaseAt?.let { time - it in 0..timeoutMillis } == true
    }

    /**
     * The key was pressed and released at [time] without a hold. Returns true when this press
     * completes a double press; the next press then starts a new sequence.
     */
    fun onPress(time: Long): Boolean {
        if (isSecond) {
            reset()
            return true
        }
        lastReleaseAt = time
        return false
    }

    /** The key was held: it is neither the first nor the second press of a double press. */
    fun onHold() = reset()

    private fun reset() {
        lastReleaseAt = null
        isSecond = false
    }
}
