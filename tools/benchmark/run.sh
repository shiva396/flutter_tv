#!/system/bin/sh
# Android 9. Run with adb shell sh -s -- ours tv fl proj < tools/benchmark/run.sh
set -e
focus() {
    dumpsys window windows | grep mCurrentFocus | grep -Fq "$1/" || {
        echo "ABORT unexpected foreground, expected $1" >&2
        exit 1
    }
}
stage() {
    am start -W -n dev.shiva.player/.PlayerActivity >/dev/null
    sleep 1
    focus dev.shiva.player
}
sample() {
    dumpsys meminfo "$pkg" | grep -E 'TOTAL:|TOTAL PSS:'
}
if [ "${PIPELINE:-0}" = 1 ] && [ "$*" != ours ]; then
    echo "ABORT pipeline capture expects one Flutter TV trial" >&2
    exit 2
fi
for target in "$@"; do
    prefix=''
    case "$target" in
        ours|standard) pkg=dev.shiva.flutter_tv; prefix='SurfaceView - ';;
        fl) pkg=me.efesser.flauncher; prefix='SurfaceView - ';;
        tv) pkg=com.tvlauncher;;
        proj) pkg=com.spocky.projengmenu;;
        *) exit 2;;
    esac
    component="$pkg/$pkg.MainActivity"
    if [ "$target" = proj ]; then component="$pkg/$pkg.ui.home.MainActivity"; fi
    echo "RUN $target"
    stage
    if [ ! -r /data/local/tmp/flutter-tv-bench.jar ]; then echo "ABORT missing helper"; exit 1; fi
    am force-stop "$pkg"
    if pidof "$pkg" >/dev/null; then echo 'ABORT process still running'; exit 1; fi
    if [ "$target" = standard ]; then
        am start -W -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n "$component" \
            --ez dev.shiva.flutter_tv.standardVsync true | grep -E "ThisTime:|TotalTime:"
    else
        am start -W -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n "$component" | grep -E "ThisTime:|TotalTime:"
    fi
    sleep "${SETTLE:-4}"
    focus "$pkg"
    pid=$(pidof "$pkg")
    sample
    if [ "${PIPELINE:-0}" = 1 ]; then
        CLASSPATH=/data/local/tmp/flutter-tv-bench.jar app_process /system/bin RemoteProbe "$pid" 4200
        dumpsys SurfaceFlinger --latency "${prefix}${component}#0" | awk '$2 > 0 {print "FRAME",$1,$2,$3}'
        focus "$pkg"
        sample
        sleep 4
        logcat -b main --pid="$pid" -d -v raw -s flutter:I TvPipe:I | grep -E '^(INPUT|PIPE|DART|MAPS) '
        echo END
        continue
    fi
    CLASSPATH=/data/local/tmp/flutter-tv-bench.jar app_process /system/bin RemoteProbe "$pid" "${IDLE_MS:-5000}" "${INTERVAL_MS:-500}"
    dumpsys SurfaceFlinger --latency "${prefix}${component}#0" | awk '$2 > 0 {print "FRAME",$1,$2,$3}'
    focus "$pkg"
    sample
    stage
    am start -W -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n "$component" | grep TotalTime
    focus "$pkg"
    if [ "$(pidof "$pkg")" = "$pid" ]; then echo WARM; else echo RESTARTED; fi
    echo END
done
