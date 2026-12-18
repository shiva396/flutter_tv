#!/system/bin/sh
# Run on the first card after the idle check. No launch or task switch.
set -e
pkg=dev.shiva.flutter_tv
pid=$(pidof "$pkg")
check() {
    test "$(pidof "$pkg")" = "$pid"
    dumpsys window windows | grep mCurrentFocus | grep -Fq "$pkg/"
}
for pass in 1 2 3; do
    check
    echo "PASS $pass"
    CLASSPATH=/data/local/tmp/flutter-tv-bench.jar app_process /system/bin RemoteProbe "$pid" 1000 507
    dumpsys SurfaceFlinger --latency "SurfaceView - $pkg/$pkg.MainActivity#0" | awk '$2 > 0 {print "FRAME",$1,$2}'
    check
    dumpsys meminfo "$pkg" | grep 'TOTAL:'
done
