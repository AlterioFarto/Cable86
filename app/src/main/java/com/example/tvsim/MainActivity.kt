package com.example.tvsim

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.KeyEvent
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import java.io.File

class MainActivity : AppCompatActivity() {

    private lateinit var playerView: PlayerView
    private lateinit var exoPlayer: ExoPlayer
    private lateinit var tvPlayer: TVPlayer
    private val scheduler = Scheduler()

    private lateinit var osdContainer: View
    private lateinit var osdChannel: TextView
    private lateinit var osdProgram: TextView
    private lateinit var osdVolume: TextView
    private lateinit var osdVolumeBar: TextView
    private lateinit var volumeOsdContainer: View
    private lateinit var permanentLogoImageView: ImageView
    private lateinit var staticNoiseView: StaticNoiseView

    private val osdHandler = Handler(Looper.getMainLooper())
    private val osdHideRunnable = Runnable { osdContainer.visibility = View.GONE }
    private val volumeHideRunnable = Runnable {
        volumeOsdContainer.animate().alpha(0f).setDuration(FADE_MS).withEndAction {
            volumeOsdContainer.visibility = View.GONE
            volumeOsdContainer.alpha = 1f
        }
    }

    private val channelScanner = ChannelScanner()
    private val commercialManager = CommercialManager()
    private var channels: List<Channel> = emptyList()
    private var currentChannelIndex = 0
    private var resumeFromBackground = false

    private var tvVolume = 100
    private var isMuted = false
    private var playingCommercial = false
    private var currentLogoBitmap: Bitmap? = null

    private val channelBuffer = StringBuilder()
    private val channelInputTimeout = Runnable { commitChannelInput() }

    private val glitchHandler = Handler(Looper.getMainLooper())
    private val glitchRunnable = Runnable {
        staticNoiseView.playGlitches()
        startAmbientGlitches()
    }

    private val storagePermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                initializePlayer()
            } else {
                Log.e(TAG, "Storage permission denied")
                Toast.makeText(this, "Storage access denied", Toast.LENGTH_LONG).show()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        hideSystemBars()

        setContentView(R.layout.activity_main)

        playerView = findViewById(R.id.player_view)
        playerView.useController = false
        osdContainer = findViewById(R.id.osd_container)
        osdChannel = findViewById(R.id.osd_channel_name)
        osdProgram = findViewById(R.id.osd_program_title)
        osdVolume = findViewById(R.id.osd_volume)
        osdVolumeBar = findViewById(R.id.osd_volume_bar)
        volumeOsdContainer = findViewById(R.id.volume_osd_container)
        permanentLogoImageView = findViewById(R.id.permanent_logo_image_view)
        staticNoiseView = findViewById(R.id.static_noise_view)

        if (hasStoragePermission()) {
            initializePlayer()
        } else {
            storagePermissionLauncher.launch(storagePermission())
        }
    }

    override fun onStart() {
        super.onStart()
        if (::tvPlayer.isInitialized && resumeFromBackground) {
            resumeFromBackground = false
            resyncToLive()
        }
    }

    override fun onStop() {
        cancelAmbientGlitches()
        if (::tvPlayer.isInitialized) {
            resumeFromBackground = true
            tvPlayer.pause()
        }
        super.onStop()
    }

    override fun onDestroy() {
        cancelAmbientGlitches()
        currentLogoBitmap?.recycle()
        currentLogoBitmap = null
        if (::tvPlayer.isInitialized) {
            tvPlayer.release()
        }
        super.onDestroy()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_DPAD_RIGHT,
                KeyEvent.KEYCODE_CHANNEL_UP -> {
                    switchChannel(+1)
                    return true
                }

                KeyEvent.KEYCODE_DPAD_LEFT,
                KeyEvent.KEYCODE_CHANNEL_DOWN -> {
                    switchChannel(-1)
                    return true
                }

                KeyEvent.KEYCODE_DPAD_UP,
                KeyEvent.KEYCODE_VOLUME_UP -> {
                    adjustVolume(+VOLUME_STEP)
                    return true
                }

                KeyEvent.KEYCODE_DPAD_DOWN,
                KeyEvent.KEYCODE_VOLUME_DOWN -> {
                    adjustVolume(-VOLUME_STEP)
                    return true
                }

                KeyEvent.KEYCODE_M,
                KeyEvent.KEYCODE_VOLUME_MUTE -> {
                    toggleMute()
                    return true
                }

                in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> {
                    appendChannelDigit(event.keyCode - KeyEvent.KEYCODE_0)
                    return true
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun initializePlayer() {
        exoPlayer = ExoPlayer.Builder(this).build()
        playerView.player = exoPlayer
        applyVolume()

        tvPlayer = TVPlayer(exoPlayer)
        tvPlayer.onPlaybackEnded = { onPlaybackEnded() }

        loadChannels()
        Log.i(TAG, "Player initialized")
    }

    private fun loadChannels() {
        Thread {
            val discovered = channelScanner.scanTVDirectory()
            commercialManager.load()
            runOnUiThread {
                channels = discovered
                if (channels.isEmpty()) {
                    Log.e(TAG, "No channels discovered in Movies/TV/")
                    Toast.makeText(this, "No channels found", Toast.LENGTH_LONG).show()
                    return@runOnUiThread
                }
                currentChannelIndex = 0
                tuneToChannel(channels[0])
            }
        }.start()
    }

    private fun switchChannel(direction: Int) {
        cancelChannelInput()
        if (channels.isEmpty()) return
        val size = channels.size
        currentChannelIndex = (currentChannelIndex + direction + size) % size
        tuneToChannel(channels[currentChannelIndex])
    }

    private fun tuneToNumber(number: Int) {
        val channel = channels.find { it.number == number } ?: return
        tuneToChannel(channel)
    }

    private fun tuneToChannel(channel: Channel) {
        if (!::tvPlayer.isInitialized) return
        cancelChannelInput()
        cancelAmbientGlitches()
        playingCommercial = false
        currentChannelIndex = channels.indexOf(channel)
        updatePermanentLogo(channel)
        staticNoiseView.playStatic(CHANNEL_STATIC_MS)
        val position = scheduler.resolve(channel, System.currentTimeMillis())
        Log.i(TAG, "Tuned ${channel.number} ${channel.name} -> ${position.program.title} @ ${position.offsetMs}ms")
        showOSD(channel, position.program.title)
        tvPlayer.playProgram(position.program, position.offsetMs)
        glitchHandler.postDelayed({ startAmbientGlitches() }, CHANNEL_STATIC_MS)
    }

    private fun startAmbientGlitches() {
        cancelAmbientGlitches()
        glitchHandler.postDelayed(glitchRunnable, randomGlitchDelay())
    }

    private fun cancelAmbientGlitches() {
        glitchHandler.removeCallbacks(glitchRunnable)
    }

    private fun randomGlitchDelay(): Long {
        val range = AMBIENT_GLITCH_MAX_MS - AMBIENT_GLITCH_MIN_MS
        return AMBIENT_GLITCH_MIN_MS + kotlin.random.Random.nextLong(range.coerceAtLeast(1))
    }

    private fun onPlaybackEnded() {
        if (channels.isEmpty()) return
        val channel = channels[currentChannelIndex]
        if (playingCommercial) {
            playingCommercial = false
            playNextScheduled(channel)
            return
        }
        val commercial = commercialManager.pickCommercial(
            channel.number,
            commercialManager.currentDateString(),
        )
        if (commercial != null) {
            playingCommercial = true
            Log.i(TAG, "Commercial break on ${channel.name}")
            tvPlayer.playVideoPath(commercial)
        } else {
            playNextScheduled(channel)
        }
    }

    private fun playNextScheduled(channel: Channel) {
        if (!::tvPlayer.isInitialized) return
        val position = scheduler.resolve(channel, System.currentTimeMillis())
        Log.i(TAG, "Next program -> ${position.program.title} @ ${position.offsetMs}ms")
        tvPlayer.playProgram(position.program, position.offsetMs)
    }

    private fun appendChannelDigit(digit: Int) {
        if (channels.isEmpty()) return
        channelBuffer.append(digit)
        showTuningOSD(channelBuffer.toString())
        osdHandler.removeCallbacks(channelInputTimeout)
        osdHandler.postDelayed(channelInputTimeout, CHANNEL_INPUT_TIMEOUT_MS)
    }

    private fun commitChannelInput() {
        val number = channelBuffer.toString().toIntOrNull()
        channelBuffer.clear()
        if (number != null) {
            tuneToNumber(number)
        }
    }

    private fun cancelChannelInput() {
        osdHandler.removeCallbacks(channelInputTimeout)
        channelBuffer.clear()
    }

    private fun adjustVolume(delta: Int) {
        if (!::exoPlayer.isInitialized) return
        if (isMuted) isMuted = false
        tvVolume = (tvVolume + delta).coerceIn(0, 100)
        applyVolume()
        showVolumeOSD()
    }

    private fun toggleMute() {
        if (!::exoPlayer.isInitialized) return
        isMuted = !isMuted
        applyVolume()
        showVolumeOSD()
    }

    private fun applyVolume() {
        exoPlayer.volume = if (isMuted) 0f else tvVolume / 100f
    }

    private fun showVolumeOSD() {
        val filled = (tvVolume / VOLUME_STEP).coerceIn(0, VOLUME_BLOCKS)
        val empty = VOLUME_BLOCKS - filled
        osdVolume.text = if (isMuted) "MUTED" else "VOLUME $tvVolume"
        osdVolumeBar.text = "█".repeat(filled) + "░".repeat(empty)
        volumeOsdContainer.alpha = 1f
        volumeOsdContainer.visibility = View.VISIBLE
        osdHandler.removeCallbacks(volumeHideRunnable)
        osdHandler.postDelayed(volumeHideRunnable, VOLUME_OSD_DURATION_MS)
    }

    private fun showOSD(channel: Channel, programTitle: String) {
        osdChannel.text = "%02d %s".format(channel.number, channel.name.uppercase())
        osdProgram.text = programTitle
        osdContainer.visibility = View.VISIBLE
        scheduleOsdHide()
    }

    private fun showTuningOSD(buffer: String) {
        osdChannel.text = "TUNING TO $buffer..."
        osdProgram.text = ""
        osdContainer.visibility = View.VISIBLE
        scheduleOsdHide()
    }

    private fun updatePermanentLogo(channel: Channel) {
        currentLogoBitmap?.recycle()
        currentLogoBitmap = null
        permanentLogoImageView.setImageDrawable(null)

        val logoPath = channel.logoPath
        if (!logoPath.isNullOrEmpty() && File(logoPath).exists()) {
            val bitmap = BitmapFactory.decodeFile(logoPath)
            if (bitmap != null) {
                currentLogoBitmap = bitmap
                permanentLogoImageView.setImageBitmap(bitmap)
                permanentLogoImageView.visibility = View.VISIBLE
                return
            }
        }
        permanentLogoImageView.visibility = View.GONE
    }

    private fun scheduleOsdHide() {
        osdHandler.removeCallbacks(osdHideRunnable)
        osdHandler.postDelayed(osdHideRunnable, OSD_DURATION_MS)
    }

    private fun resyncToLive() {
        if (channels.isEmpty()) return
        val channel = channels[currentChannelIndex]
        val position = scheduler.resolve(channel, System.currentTimeMillis())
        Log.i(TAG, "Resync -> ${position.program.title} @ ${position.offsetMs}ms")
        tvPlayer.playProgram(position.program, position.offsetMs)
    }

    private fun hasStoragePermission(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true
        val permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_VIDEO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        return ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED
    }

    private fun storagePermission(): String =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_VIDEO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }

    private fun hideSystemBars() {
        val windowInsetsController = WindowInsetsControllerCompat(window, window.decorView)
        windowInsetsController.hide(WindowInsetsCompat.Type.systemBars())
        windowInsetsController.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    }

    private companion object {
        const val TAG = "TVSim"
        const val OSD_DURATION_MS = 3000L
        const val VOLUME_OSD_DURATION_MS = 2500L
        const val CHANNEL_INPUT_TIMEOUT_MS = 1500L
        const val FADE_MS = 300L
        const val CHANNEL_STATIC_MS = 350L
        const val VOLUME_STEP = 5
        const val VOLUME_BLOCKS = 20
        const val AMBIENT_GLITCH_MIN_MS = 15_000L
        const val AMBIENT_GLITCH_MAX_MS = 45_000L
    }
}