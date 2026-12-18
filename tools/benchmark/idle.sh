#!/system/bin/sh
# Secondary check for post-startup CPU. No other app launches during each interval.
set -e
for component in "$@"; do
    case "$component" in
        dev.shiva.flutter_tv/.MainActivity|me.efesser.flauncher/.MainActivity|com.tvlauncher/.MainActivity|com.spocky.projengmenu/.ui.home.MainActivity) ;;
        *) exit 2;;
    esac
    pkg=${component%/*}
    am start -W -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n "$component" >/dev/null
    sleep 25
    foreground() { dumpsys window windows | grep mCurrentFocus | grep -Fq "$pkg/"; }
    foreground
    pid=$(pidof "$pkg")
    # Android 9 on hi352l, 100 ticks/s as measured by RemoteProbe.
    counters() {
        awk '{print $14+$15}' /proc/"$pid"/stat
        cut -d' ' -f1 /proc/uptime
    }
    echo "START $pkg"
    counters
    sleep 10
    counters
    foreground
    test "$(pidof "$pkg")" = "$pid"
    dumpsys meminfo "$pkg" | grep -E 'TOTAL:|TOTAL PSS:'
    echo END
done
