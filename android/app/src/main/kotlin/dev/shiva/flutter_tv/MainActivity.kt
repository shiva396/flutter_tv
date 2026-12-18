package dev.shiva.flutter_tv

import android.content.Context
import android.content.ComponentName
import android.content.Intent
import android.content.pm.LauncherApps
import android.hardware.display.DisplayManager
import android.view.KeyEvent
import android.os.SystemClock
import android.os.UserHandle
import android.util.Log
import java.util.concurrent.atomic.AtomicLong
import android.graphics.Bitmap
import android.graphics.Canvas
import io.flutter.FlutterInjector
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodChannel
import io.flutter.plugin.common.StandardMethodCodec
import java.io.ByteArrayOutputStream
import java.io.File

class MainActivity : FlutterActivity() {
    // Accessed only on the channel's serial background queue.
    private val shortcuts by lazy { ShortcutCache(File(cacheDir, "shortcuts-v1")) }
    private var entries = emptyMap<String, Intent>()

    // Callbacks run on the main thread. Only transfer an invalidation counter
    // across threads, keeping package enumeration on the channel queue.
    private val revision = AtomicLong()
    private var watcher: LauncherApps? = null
    private var loadedRevision = -1L
    private var loadedAt = 0L
    private var loadedConfiguration = ""
    private var snapshot = emptyList<Map<String, Any>>()
    private val changes = object : LauncherApps.Callback() {
        private fun invalidate() { revision.incrementAndGet() }
        override fun onPackageAdded(name: String, user: UserHandle) = invalidate()
        override fun onPackageRemoved(name: String, user: UserHandle) = invalidate()
        override fun onPackageChanged(name: String, user: UserHandle) = invalidate()
        override fun onPackagesAvailable(names: Array<out String>, user: UserHandle, replacing: Boolean) = invalidate()
        override fun onPackagesUnavailable(names: Array<out String>, user: UserHandle, replacing: Boolean) = invalidate()
    }

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        // Overlap engine library loading with window setup. FlutterActivity
        // finishes initialization using the same process-wide loader.
        FlutterInjector.instance().flutterLoader().startInitialization(base.applicationContext)
    }

    override fun onDestroy() {
        runCatching { watcher?.unregisterCallback(changes) }
        super.onDestroy()
    }

    private var clock: KeyFrameClock? = null

    override fun onResume() {
        super.onResume()
        // A per-launch opt-out lets the benchmark compare the same APK.
        if (!intent.getBooleanExtra("dev.shiva.flutter_tv.standardVsync", false)) {
            clock = KeyFrameClock.start(getSystemService(DisplayManager::class.java))
        }
    }

    override fun onPause() {
        clock?.stop()
        clock = null
        super.onPause()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        clock?.onKey(event)
        return super.dispatchKeyEvent(event)
    }

    private var services: TvServices? = null

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_HOME)) {
            services?.onHome()
        }
    }

    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)
        watcher = runCatching {
            getSystemService(LauncherApps::class.java)?.also { it.registerCallback(changes) }
        }.getOrNull()
        val messenger = flutterEngine.dartExecutor.binaryMessenger
        services = TvServices(this, messenger)
        MethodChannel(
            messenger, "dev.shiva.flutter_tv/apps",
            StandardMethodCodec.INSTANCE, messenger.makeBackgroundTaskQueue()
        ).setMethodCallHandler { call, result ->
            val intent = entries[call.arguments as? String]
            when (call.method) {
                "list" -> try {
                    result.success(listApps())
                } catch (e: RuntimeException) {
                    result.error("list_failed", e.message, null)
                }
                "icon" -> result.success(intent?.component?.let { component ->
                    runCatching {
                        shortcuts.get(component.flattenToString(), "png") { icon(component) }
                    }.getOrNull()
                })
                "launch" -> if (intent == null) {
                    revision.incrementAndGet()
                    result.error("unavailable", "Unknown activity", null)
                } else runOnUiThread {
                    try {
                        startActivity(Intent(intent))
                        result.success(null)
                    } catch (e: RuntimeException) {
                        revision.incrementAndGet()
                        result.error("launch_failed", e.message, null)
                    }
                }
                else -> result.notImplemented()
            }
        }
    }

    private fun listApps(): List<Map<String, Any>> {
        val start = SystemClock.elapsedRealtimeNanos()
        val current = revision.get()
        val config = resources.configuration
        val qualifier = "${config.locales.toLanguageTags()}/${config.densityDpi}/${config.uiMode}"
        // A one-minute ceiling bounds stale results on incomplete OEM callbacks.
        if (watcher != null && loadedRevision == current && loadedConfiguration == qualifier &&
            start - loadedAt < 60_000_000_000L && snapshot.isNotEmpty()) {
            Log.d("FlutterTvCatalog", "reuse us=" + (SystemClock.elapsedRealtimeNanos() - start) / 1000)
            return snapshot
        }
        shortcuts.beginScan()
        val intents = linkedMapOf<String, Intent>()
        val apps = mutableListOf<Map<String, Any>>()
        for (category in listOf(Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER)) {
            val query = Intent(Intent.ACTION_MAIN).addCategory(category)
            for (match in packageManager.queryIntentActivities(query, 0)) {
                val info = match.activityInfo
                if (!info.exported || info.packageName == packageName ||
                    info.packageName == "com.vstv.mercurytransit") continue
                val component = ComponentName(info.packageName, info.name)
                val id = component.flattenToString()
                if (id in intents) continue
                intents[id] = Intent(query).setComponent(component)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
                shortcuts.register(id, File(info.applicationInfo.sourceDir), qualifier)
                val label = runCatching {
                    shortcuts.get(id, "txt") {
                        match.loadLabel(packageManager).toString().trim().toByteArray()
                    }.decodeToString()
                }.getOrNull().orEmpty().ifBlank { info.packageName }
                apps.add(mapOf(
                    "id" to id, "label" to label,
                    "tv" to (category == Intent.CATEGORY_LEANBACK_LAUNCHER),
                    "assetKey" to shortcuts.assetKey(id)
                ))
            }
        }
        shortcuts.prune()
        loadedAt = start
        loadedRevision = current
        loadedConfiguration = qualifier
        snapshot = apps
        Log.d("FlutterTvCatalog", "scan us=" + (SystemClock.elapsedRealtimeNanos() - start) / 1000)
        entries = intents
        return apps
    }

    private fun icon(component: ComponentName): ByteArray {
        val drawable = packageManager.getActivityIcon(component)
        val bitmap = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
        try {
            drawable.setBounds(0, 0, 96, 96)
            drawable.draw(Canvas(bitmap))
            return ByteArrayOutputStream().use { stream ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
                stream.toByteArray()
            }
        } finally {
            bitmap.recycle()
        }
    }
}
