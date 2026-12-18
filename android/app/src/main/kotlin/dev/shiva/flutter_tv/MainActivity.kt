package dev.shiva.flutter_tv

import android.content.ComponentName
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodChannel
import io.flutter.plugin.common.StandardMethodCodec
import java.io.ByteArrayOutputStream

class MainActivity : FlutterActivity() {
    // Accessed only on the channel's serial background queue.
    private var entries = emptyMap<String, Intent>()

    private var services: TvServices? = null

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_HOME)) {
            services?.onHome()
        }
    }

    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)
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
                    runCatching { icon(component) }.getOrNull()
                })
                "launch" -> if (intent == null) {
                    result.error("unavailable", "Unknown activity", null)
                } else runOnUiThread {
                    try {
                        startActivity(Intent(intent))
                        result.success(null)
                    } catch (e: RuntimeException) {
                        result.error("launch_failed", e.message, null)
                    }
                }
                else -> result.notImplemented()
            }
        }
    }

    private fun listApps(): List<Map<String, Any>> {
        val intents = linkedMapOf<String, Intent>()
        val apps = mutableListOf<Map<String, Any>>()
        for (category in listOf(Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER)) {
            val query = Intent(Intent.ACTION_MAIN).addCategory(category)
            for (match in packageManager.queryIntentActivities(query, 0)) {
                val info = match.activityInfo
                if (!info.exported || info.packageName == packageName) continue
                val component = ComponentName(info.packageName, info.name)
                val id = component.flattenToString()
                if (id in intents) continue
                intents[id] = Intent(query).setComponent(component)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
                val label = runCatching { match.loadLabel(packageManager).toString().trim() }
                    .getOrNull().orEmpty().ifBlank { info.packageName }
                apps.add(mapOf("id" to id, "label" to label, "tv" to (category == Intent.CATEGORY_LEANBACK_LAUNCHER)))
            }
        }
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
