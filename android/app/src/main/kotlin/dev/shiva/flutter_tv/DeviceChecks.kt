package dev.shiva.flutter_tv

import android.Manifest
import android.app.Activity
import android.app.ActivityManager
import android.content.pm.PackageManager
import android.media.*
import android.os.Build
import android.os.StatFs
import android.os.SystemClock

class DeviceChecks(private val activity: Activity) {
    @Suppress("DEPRECATION")
    fun device(): Map<String,String> {
        val memory=ActivityManager.MemoryInfo()
        activity.getSystemService(ActivityManager::class.java)?.getMemoryInfo(memory)
        val disk=StatFs(activity.filesDir.path)
        val mode=runCatching { activity.windowManager.defaultDisplay.mode }.getOrNull()
        val audio=activity.getSystemService(AudioManager::class.java)
        val inputs=runCatching { audio?.getDevices(AudioManager.GET_DEVICES_INPUTS)?.size }.getOrNull()
        return linkedMapOf(
            "Device" to "${Build.MANUFACTURER}  /  ${Build.MODEL}",
            "Android" to "${Build.VERSION.RELEASE}   ·   API ${Build.VERSION.SDK_INT}",
            "Firmware" to Build.DISPLAY,
            "Kernel" to (System.getProperty("os.version") ?: "Unknown"),
            "CPU" to "${Build.SUPPORTED_ABIS.firstOrNull()}   ·   ${Runtime.getRuntime().availableProcessors()} cores",
            "Display mode" to (mode?.let { "${it.physicalWidth} × ${it.physicalHeight}   ·   ${it.refreshRate.toInt()} Hz" } ?: "Unavailable"),
            "RAM" to "${memory.availMem/1048576} MiB available of ${memory.totalMem/1048576} MiB",
            "Data storage" to "${disk.availableBytes/1048576} MiB free of ${disk.totalBytes/1048576} MiB",
            "Audio inputs" to (inputs?.toString() ?: "Unknown"),
            "Uptime" to "${SystemClock.elapsedRealtime()/60000} min"
        )
    }

    fun run(test:String?):String {
        if(test=="tone") {
            val tone=ToneGenerator(AudioManager.STREAM_MUSIC,22)
            try {
                if(!tone.startTone(ToneGenerator.TONE_PROP_BEEP,200))return "Tone unavailable"
                Thread.sleep(260)
                return "Did you hear the beep? Check mute and audio output if silent."
            } finally {tone.release()}
        }
        if(test!="mic")return "Unknown test"
        if(!activity.hasWindowFocus())return "Return to TV info to test the mic."
        if(activity.checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED) {
            activity.runOnUiThread { activity.requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO),7402) }
            return "If you allow microphone access, select Microphone again."
        }
        val size=AudioRecord.getMinBufferSize(16000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT)
        if(size<=0)return "Microphone unavailable"
        val mic=AudioRecord(MediaRecorder.AudioSource.MIC,16000,AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,maxOf(size,8192))
        try {
            if(mic.state!=AudioRecord.STATE_INITIALIZED)return "No accessible microphone"
            val chunk=ShortArray(2048)
            var peak=0
            mic.startRecording()
            val end=SystemClock.elapsedRealtime()+2000
            while(SystemClock.elapsedRealtime()<end && activity.hasWindowFocus()) {
                val n=mic.read(chunk,0,chunk.size,AudioRecord.READ_NON_BLOCKING)
                if(n<0)return "Microphone unavailable"
                for(i in 0 until n)peak=maxOf(peak,kotlin.math.abs(chunk[i].toInt()))
                Thread.sleep(40)
            }
            return if(peak==0)"No signal. Some remote mics are voice-assistant only."
                else "Peak level ${peak*100/32768}%   ·   No audio saved"
        } finally {mic.release()}
    }
}
