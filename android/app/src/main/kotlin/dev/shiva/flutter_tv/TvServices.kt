package dev.shiva.flutter_tv

import android.Manifest
import android.app.Activity
import android.app.ActivityManager
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.tv.TvContract
import android.media.tv.TvInputInfo
import android.media.tv.TvInputManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.Build
import android.provider.Settings
import io.flutter.plugin.common.BinaryMessenger
import io.flutter.plugin.common.MethodChannel
import io.flutter.plugin.common.StandardMethodCodec
import java.net.Inet4Address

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
                "skin" -> result.success(activity.getPreferences(0).getString("skin",null))
                "saveSkin" -> {
                    activity.getPreferences(0).edit().putString("skin",call.arguments as? String).apply()
                    result.success(null)
                }
                "device", "check" -> try {
                    val checks=DeviceChecks(activity)
                    if(call.method=="device")result.success(checks.device())
                    else result.success(checks.run(call.arguments as? String))
                } catch(e:Exception) {
                    result.error("unavailable","Device service unavailable",null)
                }
                "favorites" -> {
                    val ids = activity.getPreferences(0).getString("favorites", null)
                    result.success(ids?.split("\n")?.filter { it.isNotEmpty() })
                }
                "saveFavorites" -> {
                    val ids = (call.arguments as? List<*>)?.filterIsInstance<String>()
                    if (ids == null || ids.size > 5 || ids.any { '\n' in it }) {
                        result.error("invalid_favorites", "Invalid favorite IDs", null)
                    } else {
                        activity.getPreferences(0).edit().putString("favorites", ids.joinToString("\n")).apply()
                        result.success(null)
                    }
                }
                "indicators" -> try {
                    result.success(indicators())
                } catch (e: RuntimeException) {
                    result.error("indicators_failed", e.message, null)
                }
                "showWifiName" -> activity.runOnUiThread {
                    try {
                        val permissions = if (Build.VERSION.SDK_INT <= 28) {
                            arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION)
                        } else {
                            arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION)
                        }
                        activity.requestPermissions(permissions, 7401)
                        result.success(null)
                    } catch (e: RuntimeException) {
                        result.error("permission_failed", e.message, null)
                    }
                }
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

    @Suppress("DEPRECATION")
    private fun indicators(): Map<String, Any?> {
        val transport = runCatching { network() }.getOrDefault("Unknown")
        val audio = runCatching { activity.getSystemService(AudioManager::class.java) }.getOrNull()
        val wifi = if (transport == "Wi-Fi") runCatching {
            activity.applicationContext.getSystemService(WifiManager::class.java)?.connectionInfo
        }.getOrNull() else null
        val ssid = wifi?.ssid?.removeSurrounding("\"")?.takeUnless {
            it.isBlank() || it == WifiManager.UNKNOWN_SSID || it == "0x"
        }
        val permission = if (Build.VERSION.SDK_INT <= 28)
            Manifest.permission.ACCESS_COARSE_LOCATION else Manifest.permission.ACCESS_FINE_LOCATION
        val memory = ActivityManager.MemoryInfo()
        activity.getSystemService(ActivityManager::class.java)?.getMemoryInfo(memory)
        return mapOf(
            "ramTotal" to memory.totalMem / 1048576,
            "ramUsed" to (memory.totalMem - memory.availMem).coerceAtLeast(0L) / 1048576,
            "network" to transport,
            "ssid" to ssid,
            "askName" to (transport == "Wi-Fi" && ssid == null &&
                activity.checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED),
            "bars" to wifi?.rssi?.takeIf { it in -126..-1 }?.let { WifiManager.calculateSignalLevel(it, 4) + 1 },
            "volume" to runCatching { audio?.getStreamVolume(AudioManager.STREAM_MUSIC) }.getOrNull(),
            "maxVolume" to runCatching { audio?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) }.getOrNull(),
            "muted" to runCatching { audio?.isStreamMute(AudioManager.STREAM_MUSIC) }.getOrNull()
        )
    }

    private fun status(): Map<String, Any?> {
        val pm = activity.packageManager
        val homeInfo = runCatching { homeInfo() }.getOrNull()
        val ipv4 = runCatching {
            val manager = activity.getSystemService(ConnectivityManager::class.java)
            manager?.getLinkProperties(manager.activeNetwork)?.linkAddresses
                ?.map { it.address }?.firstOrNull { it is Inet4Address }?.hostAddress
        }.getOrNull()
        val inputs = runCatching {
            activity.getSystemService(TvInputManager::class.java)?.tvInputList
        }.getOrNull()
        val available = settings.filterValues { action ->
            val info = runCatching { pm.resolveActivity(Intent(action), 0)?.activityInfo }.getOrNull()
            info != null && info.exported && !info.name.endsWith(".EmptyStubActivity")
        }.keys.toList()
        return indicators() + mapOf(
            "actions" to available,
            "ipv4" to ipv4,
            "home" to homeInfo?.loadLabel(pm)?.toString(),
            "isHome" to (homeInfo?.packageName == activity.packageName),
            "hdmi" to inputs?.count { it.type == TvInputInfo.TYPE_HDMI },
            "liveTv" to (Intent(Intent.ACTION_VIEW, TvContract.Channels.CONTENT_URI)
                .resolveActivity(pm) != null)
        )
    }
}
