package dev.shiva.flutter_tv

import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Process
import android.view.Choreographer
import android.view.Display
import android.view.KeyEvent
import io.flutter.embedding.engine.FlutterJNI
import io.flutter.view.VsyncWaiter

/**
 * Single-engine launcher, Android 9 ARM32 only. Flutter uses its Java vsync
 * delegate on this combination. While idle an isolated D-pad press may start
 * one frame immediately. SurfaceFlinger still decides when it is displayed.
 * The delegate is process-wide, so release it when Home leaves the foreground.
 */
internal class KeyFrameClock private constructor(
    private val display: Display,
    private val standard: VsyncWaiter
) : FlutterJNI.AsyncWaitForVsyncDelegate {
    private val gate = KeyFrameGate()
    private val choreographer = Choreographer.getInstance()
    private val period: Long
        get() = (1_000_000_000.0 / (display.refreshRate.takeIf { it > 0f } ?: 60f)).toLong()

    fun onKey(event: KeyEvent) {
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0 &&
            event.keyCode in KeyEvent.KEYCODE_DPAD_UP..KeyEvent.KEYCODE_DPAD_RIGHT) {
            gate.press(System.nanoTime())
        }
    }

    override fun asyncWaitForVsync(cookie: Long) {
        val interval = period
        if (gate.take(System.nanoTime(), interval)) {
            // A demand-driven frame, with its origin at the current instant.
            bridge.onVsync(0L, interval, cookie)
        } else {
            choreographer.postFrameCallback { frame ->
                gate.delivered(frame)
                bridge.onVsync((System.nanoTime() - frame).coerceAtLeast(0L), interval, cookie)
            }
        }
    }

    fun stop() {
        // Already-posted callbacks still owe Flutter their original cookie.
        standard.init()
    }

    companion object {
        private val bridge by lazy { FlutterJNI() }

        fun start(manager: DisplayManager?): KeyFrameClock? {
            if (Build.VERSION.SDK_INT != 28 || Process.is64Bit() || Build.MODEL != "hi352l") return null
            val screen = manager?.getDisplay(Display.DEFAULT_DISPLAY) ?: return null
            if (screen.refreshRate !in 59f..61f) return null
            val clock = KeyFrameClock(screen, VsyncWaiter.getInstance(manager, bridge))
            bridge.setAsyncWaitForVsyncDelegate(clock)
            return clock
        }
    }
}
