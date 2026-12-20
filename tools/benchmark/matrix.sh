#!/system/bin/sh
# Run with adb shell sh -s -- A B C D E F G T <tools/benchmark/matrix.sh
set -eu
lab=dev.shiva.tvstudy
focus() {
    dumpsys window windows | grep mCurrentFocus | grep -Fq "$1/" || exit 2
}
stage() {
    am start -W -n dev.shiva.player/.PlayerActivity >/dev/null
    sleep 1
    focus dev.shiva.player
}
sample() {
    echo "SAMPLE $1"
    dumpsys meminfo -d "$pid" | sed '/^ Objects/,$d'
}
launch() {
    am start -W -a android.intent.action.MAIN -c android.intent.category.LAUNCHER \
        -n "$component" --es stage "$mode" | grep -E 'Time:|Status:'
}
for mode in "$@"; do
    pkg=$lab
    component="$lab/dev.shiva.flutter_tv.MainActivity"
    prefix='SurfaceView - '
    case "$mode" in
        A) component="$lab/dev.shiva.flutter_tv.BlankActivity";;
        B|C|D|E|F) ;;
        G) component="$lab/dev.shiva.flutter_tv.LeanActivity";;
        T) pkg=com.tvlauncher; component="$pkg/$pkg.MainActivity"; prefix='';;
        *) exit 1;;
    esac
    echo "RUN $mode"
    stage
    am force-stop "$lab"
    am force-stop com.tvlauncher
    launch
    pid=$(pidof "$pkg")
    sample early
    sleep 4
    focus "$pkg"
    sample settled
    case "$mode" in
        E|F|G|T)
            CLASSPATH=/data/local/tmp/flutter-tv-bench.jar app_process /system/bin RemoteProbe "$pid" 500 507
            dumpsys SurfaceFlinger --latency "${prefix}${component}#0" | awk '$2 > 0 {print "FRAME",$1,$2,$3}'
            focus "$pkg";;
        *) sleep 4.6;;
    esac
    sample after
    stage
    if [ "$(pidof "$pkg" || :)" = "$pid" ]; then sample background; fi
    echo RETURN
    launch
    focus "$pkg"
    if [ "$(pidof "$pkg")" = "$pid" ]; then echo WARM; else echo RESTARTED; fi
    echo END
done
