package dev.shiva.flutter_tv

/** Monotonic nanoseconds. Only one request can consume each press. */
internal class KeyFrameGate {
    private var keyTime: Long? = null
    private var lastFrame: Long? = null

    fun press(now: Long) { keyTime = now }
    fun delivered(now: Long) { lastFrame = now }

    fun take(now: Long, period: Long): Boolean {
        val press = keyTime ?: return false
        keyTime = null
        val previous = lastFrame
        if (now - press !in 0 until period ||
            (previous != null && now - previous < 3 * period)) return false
        delivered(now)
        return true
    }
}
