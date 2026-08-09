package com.example.tvsim

import android.os.Environment
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.Random

class CommercialManager {

    private var commercials: List<String> = emptyList()

    fun load(baseDir: String = defaultCommercialsDir()) {
        val root = File(baseDir)
        if (!root.exists() || !root.isDirectory) {
            Log.w(TAG, "Commercials directory not found: $baseDir")
            commercials = emptyList()
            return
        }
        commercials = root.listFiles { f -> f.isFile && f.extension.lowercase() in VIDEO_EXTENSIONS }
            ?.sortedBy { it.name.lowercase() }
            ?.map { it.absolutePath }
            ?: emptyList()
        Log.i(TAG, "Loaded ${commercials.size} commercials from $baseDir")
    }

    fun pickCommercial(channelNumber: Int, dateString: String): String? {
        if (commercials.isEmpty()) return null
        val seed = "${channelNumber}-$dateString".hashCode().toLong()
        return commercials[Random(seed).nextInt(commercials.size)]
    }

    fun currentDateString(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    private fun defaultCommercialsDir(): String =
        File(
            File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES), "TV"),
            "commercials",
        ).absolutePath

    private companion object {
        const val TAG = "CommercialManager"
        val VIDEO_EXTENSIONS = setOf("mp4", "mkv", "avi")
    }
}