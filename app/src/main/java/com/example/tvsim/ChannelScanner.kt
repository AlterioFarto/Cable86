package com.example.tvsim

import android.media.MediaMetadataRetriever
import android.os.Environment
import android.util.Log
import java.io.File
import java.util.Calendar

class ChannelScanner {

    fun scanTVDirectory(
        broadcastEpochMs: Long = startOfTodayMs(),
        baseDir: String = defaultTVDir(),
    ): List<Channel> {
        val root = File(baseDir)
        if (!root.exists() || !root.isDirectory) {
            Log.e(TAG, "TV directory not found: $baseDir")
            return emptyList()
        }

        val folders = root.listFiles { f -> f.isDirectory && !f.name.equals(COMMERCIALS_DIR, ignoreCase = true) }
            ?.sortedBy { it.name.lowercase() }
            ?: return emptyList()

        val channels = mutableListOf<Channel>()
        var fallbackNumber = 1
        for (folder in folders) {
            val number = parseChannelNumber(folder.name) ?: fallbackNumber++
            val name = parseChannelName(folder.name)
            val programs = scanVideos(folder, number)
            if (programs.isEmpty()) {
                Log.w(TAG, "No videos found in channel folder: ${folder.name}")
                continue
            }
            channels.add(
                Channel(
                    number = number,
                    name = name,
                    broadcastEpochMs = broadcastEpochMs,
                    schedule = programs,
                    logoPath = findLogo(folder),
                ),
            )
        }
        Log.i(TAG, "Scanned ${channels.size} channels from $baseDir")
        return channels
    }

    private fun scanVideos(folder: File, channelNumber: Int): List<Program> {
        val files = folder.listFiles { f -> f.isFile && f.extension.lowercase() in VIDEO_EXTENSIONS }
            ?.sortedBy { it.name.lowercase() }
            ?: return emptyList()

        return files.mapIndexed { index, file ->
            Program(
                id = "ch${channelNumber}p${index + 1}",
                title = file.nameWithoutExtension.replace('_', ' '),
                videoPath = file.absolutePath,
                durationMs = readDuration(file),
            )
        }
    }

    private fun readDuration(file: File): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()
                ?.takeIf { it > 0 }
                ?: FALLBACK_DURATION_MS
        } catch (e: Exception) {
            Log.w(TAG, "Failed to read duration for ${file.name}", e)
            FALLBACK_DURATION_MS
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun findLogo(folder: File): String? =
        folder.listFiles { f -> f.isFile && f.name.lowercase() in LOGO_FILE_NAMES }
            ?.firstOrNull()
            ?.absolutePath

    private fun parseChannelNumber(folderName: String): Int? =
        folderName.takeWhile { it.isDigit() }.toIntOrNull()?.takeIf { it > 0 }

    private fun parseChannelName(folderName: String): String {
        val cleaned = folderName.replace(Regex("^\\d+"), "").replace('_', ' ').trim()
        return cleaned.ifEmpty { folderName }
    }

    private fun defaultTVDir(): String =
        File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES), "TV").absolutePath

    private fun startOfTodayMs(): Long {
        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    private companion object {
        const val TAG = "ChannelScanner"
        const val FALLBACK_DURATION_MS = 1_200_000L
        const val COMMERCIALS_DIR = "commercials"
        val VIDEO_EXTENSIONS = setOf("mp4", "mkv", "avi")
        val LOGO_FILE_NAMES = setOf("logo.png", "logo.jpg", "logo.jpeg")
    }
}