import android.app.Instrumentation;
import android.os.SystemClock;
import android.system.Os;
import android.system.OsConstants;
import android.view.InputDevice;
import android.view.KeyEvent;
import java.io.BufferedReader;
import java.io.FileReader;

/** Run on the TV under adb shell. Never sends OK, Back or Home. */
public final class RemoteProbe {
    private static long ticks(String pid) throws Exception {
        try (BufferedReader in = new BufferedReader(new FileReader("/proc/" + pid + "/stat"))) {
            String row = in.readLine();
            String[] f = row.substring(row.lastIndexOf(')') + 2).split(" ");
            return Long.parseLong(f[11]) + Long.parseLong(f[12]);
        }
    }

    public static void main(String[] args) throws Exception {
        android.os.Looper.prepare();
        String pid = Integer.toString(Integer.parseInt(args[0]));
        // The 507 ms cadence moves presses across the 60 Hz refresh cycle.
        int interval = args.length == 3 ? Integer.parseInt(args[2]) : 500;
        if (interval != 500 && interval != 507) throw new IllegalArgumentException();
        Instrumentation remote = new Instrumentation();
        long hz = Os.sysconf(OsConstants._SC_CLK_TCK);
        long[] starts = new long[8];
        long before = ticks(pid);
        long idle = System.nanoTime();
        SystemClock.sleep(Long.parseLong(args[1]));
        long mid = ticks(pid);
        long active = System.nanoTime();
        for (int i = 0; i < starts.length; i++) {
            int code = i % 2 == 0 ? KeyEvent.KEYCODE_DPAD_RIGHT : KeyEvent.KEYCODE_DPAD_LEFT;
            long down = SystemClock.uptimeMillis();
            starts[i] = System.nanoTime();
            for (int action = 0; action < 2; action++) {
                remote.sendKeySync(new KeyEvent(down, SystemClock.uptimeMillis(), action, code,
                    0, 0, -1, 0, 0, InputDevice.SOURCE_DPAD));
            }
            SystemClock.sleep(Math.max(0, down + interval - SystemClock.uptimeMillis()));
        }
        long after = ticks(pid);
        long end = System.nanoTime();
        System.out.println("CPU " + hz + " " + (mid-before) + " " + (active-idle) + " "
            + (after-mid) + " " + (end-active));
        for (long t : starts) System.out.println("KEY " + t);
    }
}
