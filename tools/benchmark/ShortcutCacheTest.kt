package dev.shiva.flutter_tv

import java.io.File
import kotlin.io.path.createTempDirectory

// Standalone JVM smoke test. No Android SDK, network or actual package data.
fun main() {
    val root = createTempDirectory().toFile()
    try {
        val apk = File(root, "app.apk").apply { writeText("test") }
        val dir = File(root, "cache")
        fun scan(qualifier: String) = ShortcutCache(dir).apply {
            beginScan()
            register("tv", apk, qualifier)
            prune()
        }
        val first = scan("en")
        first.get("tv", "txt") { "Movies".toByteArray() }
        first.get("tv", "png") { byteArrayOf(1, 2) }
        val next = scan("en")
        check(next.get("tv", "txt") { error("miss") }.decodeToString() == "Movies")
        check(next.get("tv", "png") { error("miss") }.size == 2)
        val localized = scan("ta")
        check(dir.list()!!.isEmpty())
        localized.get("tv", "txt") { "படங்கள்".toByteArray() }
        check(apk.setLastModified(apk.lastModified() + 5000))
        val updated = scan("ta")
        check(updated.get("tv", "txt") { byteArrayOf(3) }.single() == 3.toByte())
        updated.beginScan()
        updated.prune()
        check(dir.list()!!.isEmpty())
        check(dir.delete())
        dir.writeText("unavailable")
        check(scan("en").get("tv", "txt") { byteArrayOf(4) }.single() == 4.toByte())
        println("Shortcut cache checks passed")
    } finally {
        root.deleteRecursively()
    }
}
