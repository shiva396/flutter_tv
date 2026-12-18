package dev.shiva.flutter_tv

import android.app.Activity
import android.content.Intent
import android.media.AudioManager
import android.media.tv.TvContract
import android.media.tv.TvInputInfo
import android.media.tv.TvInputManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.provider.Settings
import io.flutter.plugin.common.BinaryMessenger
import io.flutter.plugin.common.MethodChannel
import io.flutter.plugin.common.StandardMethodCodec

class TvServices(private val activity: Activity, messenger: BinaryMessenger) {
    private val channel = MethodChannel(
        messenger, "dev.shiva.flutter_tv/services",
        StandardMethodCodec.INSTANCE, messenger.makeBackgroundTaskQueue()
    )
    private val settings = mapOf(
        "network" to Settings.ACTION_WIFI_SETTINGS,
        "sound" to Settings.ACTION_SOUND_SETTINGS,
        "settings" to Settings.ACTION_SETTINGS,
        "about" to Settings.ACTION_DEVICE_INFO_SETTINGS
    )

    init {
        channel.setMethodCallHandler { call, result ->
            when (call.method) {
                "isHome" -> result.success(homeInfo()?.packageName == activity.packageName)
                "status" -> try {
                    result.success(status())
                } catch (e: RuntimeException) {
                    result.error("status_failed", e.message, null)
                }
                "open" -> {
                    val action = settings[call.arguments as? String]
                    if (action == null) {
                        result.error("unsupported", "Unknown setting", null)
                    } else activity.runOnUiThread {
                        try {
                            activity.startActivity(Intent(action))
                            result.success(null)
                        } catch (e: RuntimeException) {
                            result.error("open_failed", e.message, null)
                        }
                    }
                }
                else -> result.notImplemented()
            }
        }
    }

    fun onHome() = channel.invokeMethod("home", null)

    private fun network(): String {
        val manager = activity.getSystemService(ConnectivityManager::class.java) ?: return "Unknown"
        val network = manager.activeNetwork ?: return "Offline"
        val caps = manager.getNetworkCapabilities(network) ?: return "Unknown"
        return when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            else -> "Connected"
        }
    }

    private fun homeInfo() = activity.packageManager.resolveActivity(
        Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0
    )?.activityInfo

    private fun status(): Map<String, Any?> {
        val pm = activity.packageManager
        val homeInfo = homeInfo()
        val audio = activity.getSystemService(AudioManager::class.java)
        val inputs = runCatching {
            activity.getSystemService(TvInputManager::class.java)?.tvInputList
        }.getOrNull()
        val available = settings.filterValues { action ->
            val info = pm.resolveActivity(Intent(action), 0)?.activityInfo
            info != null && info.exported && !info.name.endsWith(".EmptyStubActivity")
        }.keys.toList()
        return mapOf(
            "actions" to available,
            "home" to homeInfo?.loadLabel(pm)?.toString(),
            "isHome" to (homeInfo?.packageName == activity.packageName),
            "network" to runCatching { network() }.getOrDefault("Unknown"),
            "volume" to audio?.getStreamVolume(AudioManager.STREAM_MUSIC),
            "maxVolume" to audio?.getStreamMaxVolume(AudioManager.STREAM_MUSIC),
            "muted" to audio?.isStreamMute(AudioManager.STREAM_MUSIC),
            "hdmi" to inputs?.count { it.type == TvInputInfo.TYPE_HDMI },
            "liveTv" to (Intent(Intent.ACTION_VIEW, TvContract.Channels.CONTENT_URI)
                .resolveActivity(pm) != null)
        )
    }
}
