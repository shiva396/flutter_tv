package dev.shiva.flutter_tv

import java.io.File
import java.math.BigInteger
import java.security.MessageDigest

/** Disposable artwork and labels on the serial app queue. Android still resolves every launch. */
internal class ShortcutCache(private val directory: File) {
    private val keys = mutableMapOf<String, String>()

    fun beginScan() = keys.clear()

    fun register(id: String, source: File, configuration: String) {
        if (keys.size >= 128) return
        val modified = source.lastModified()
        if (modified == 0L) return
        val identity = "$id\u0000$source\u0000$modified\u0000$configuration"
        val digest = MessageDigest.getInstance("SHA-256").digest(identity.toByteArray())
        keys[id] = BigInteger(1, digest).toString(16)
    }

    fun assetKey(id: String) = keys[id].orEmpty()

    fun prune() {
        val live = keys.values.toHashSet()
        directory.listFiles()?.forEach {
            if (it.name.substringBefore('.') !in live || it.name.endsWith(".tmp")) it.delete()
        }
    }

    fun get(id: String, kind: String, load: () -> ByteArray): ByteArray {
        val key = keys[id] ?: return load()
        val file = File(directory, "$key.$kind")
        if (file.length() in 1L..65536L) {
            runCatching { file.readBytes() }.getOrNull()?.let { return it }
        }
        val bytes = load()
        if (bytes.size in 1..65536) {
            // These files are reproducible. Rename in place without forcing a disk
            // sync for every package. Storage pressure must never block a launch.
            runCatching {
                directory.mkdirs()
                val temp = File(directory, "$key.$kind.tmp")
                temp.writeBytes(bytes)
                if (!temp.renameTo(file)) temp.delete()
            }
        }
        return bytes
    }
}
