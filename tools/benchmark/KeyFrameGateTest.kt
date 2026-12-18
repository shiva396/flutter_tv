package dev.shiva.flutter_tv

fun main() {
    val clock = KeyFrameGate()
    val period = 16_666_667L
    val t = 1_000_000_000L
    check(!clock.take(t, period))
    clock.press(t)
    check(clock.take(t + 1, period))
    check(!clock.take(t + 2, period)) // Never consume a press twice.
    clock.press(t + period)
    check(!clock.take(t + period + 1, period)) // Already active.
    check(!clock.take(t + 10 * period, period)) // No queued credit.
    clock.delivered(t + 10 * period)
    clock.press(t + 11 * period)
    check(!clock.take(t + 11 * period, period))
    clock.press(t + 14 * period)
    check(!clock.take(t + 15 * period, period)) // Stale press.
    clock.press(t + 16 * period)
    check(clock.take(t + 16 * period + period - 1, period))
    println("Frame gate checks passed")
}
