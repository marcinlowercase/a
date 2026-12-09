package marcinlowercase.a.core.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import androidx.core.app.NotificationCompat
import androidx.media.app.NotificationCompat.MediaStyle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import marcinlowercase.a.CustomApplication
import marcinlowercase.a.MainActivity
import marcinlowercase.a.R
import android.graphics.Bitmap
import android.graphics.Color
import kotlin.system.exitProcess

private const val ACTION_PLAY = "marcinlowercase.a.PLAY"
private const val ACTION_PAUSE = "marcinlowercase.a.PAUSE"
private const val ACTION_PREV_TRACK = "marcinlowercase.a.PREV_TRACK"
private const val ACTION_NEXT_TRACK = "marcinlowercase.a.NEXT_TRACK"
private const val ACTION_PREV_5 = "marcinlowercase.a.PREV_5"
private const val ACTION_NEXT_5 = "marcinlowercase.a.NEXT_5"

class MediaPlaybackService : Service() {
    private val channelId = "media_playback_channel"
    private val notificationId = 101
    private var mediaSession: MediaSessionCompat? = null

    private var currentTitle = "Browser Video"
    private var currentArtist = ""
    private var currentPositionMs = PlaybackStateCompat.PLAYBACK_POSITION_UNKNOWN
    private var currentDurationMs = -1L
    private var currentSpeed = 1.0f
    private var currentSeekStepSec = 5
    private var currentCanPrev = false
    private var currentCanNext = false
    private var currentIsPaused = false
    private var currentHidePlayPause = false
    private var blackArtBitmap: Bitmap? = null
    private var wakeLock: android.os.PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var pendingLockReleaseJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        blackArtBitmap = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.BLACK)
        }
        val powerManager = getSystemService(POWER_SERVICE) as? android.os.PowerManager
        wakeLock = powerManager?.newWakeLock(
            android.os.PowerManager.PARTIAL_WAKE_LOCK,
            "browser:MediaPlaybackWakeLock"
        )?.apply {
            setReferenceCounted(false)
        }
        val wifiManager = applicationContext.getSystemService(WIFI_SERVICE) as? WifiManager
        val wifiLockMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            WifiManager.WIFI_MODE_FULL_LOW_LATENCY
        } else {
            @Suppress("DEPRECATION")
            WifiManager.WIFI_MODE_FULL_HIGH_PERF
        }
        wifiLock = wifiManager?.createWifiLock(wifiLockMode, "browser:MediaPlaybackWifiLock")?.apply {
            setReferenceCounted(false)
        }

        val activityIntent = Intent(this, marcinlowercase.a.LauncherActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
            putExtra("FROM_MEDIA_CONTROL", true)
        }

        val pendingIntent = PendingIntent.getActivity(
            this, 0, activityIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        mediaSession = MediaSessionCompat(this, "BrowserMedia").apply {
            isActive = true
            setSessionActivity(pendingIntent)

            setCallback(object : MediaSessionCompat.Callback() {
                override fun onPlay() {
                    if (!currentHidePlayPause) handleCommand("play")
                }
                override fun onPause() {
                    if (!currentHidePlayPause) handleCommand("pause")
                }
                override fun onSkipToPrevious() {
                    if (!currentHidePlayPause) handleCommand("prev_track")
                }
                override fun onSkipToNext() {
                    if (!currentHidePlayPause) handleCommand("next_track")
                }
                override fun onRewind() {
                    if (!currentHidePlayPause) handleCommand("prev_5")
                }
                override fun onFastForward() {
                    if (!currentHidePlayPause) handleCommand("next_5")
                }
                override fun onSeekTo(pos: Long) {
                    if (!currentHidePlayPause) {
                        (applicationContext as? CustomApplication)?.geckoManager?.sendVideoCommand("seek_to", pos / 1000.0)
                    }
                }
                override fun onCustomAction(action: String?, extras: Bundle?) {
                    if (currentHidePlayPause) return
                    when (action) {
                        ACTION_PREV_5 -> handleCommand("prev_5")
                        ACTION_NEXT_5 -> handleCommand("next_5")
                    }
                }
            })
        }
    }

    private fun handleCommand(command: String) {
        (applicationContext as? CustomApplication)?.geckoManager?.sendVideoCommand(command)
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            channelId, "Media Controls", NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Shows what is playing in the browser"
            setShowBadge(false)
        }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private fun acquirePlaybackLocks() {
        pendingLockReleaseJob?.cancel()
        pendingLockReleaseJob = null
        try {
            // refresh timeout on each track update for long background playlists
            wakeLock?.acquire(6 * 60 * 60 * 1000L)
        } catch (_: Exception) {
        }
        try {
            if (wifiLock?.isHeld == false) {
                wifiLock?.acquire()
            }
        } catch (_: Exception) {
        }
    }

    private fun schedulePlaybackLockRelease() {
        if (pendingLockReleaseJob?.isActive == true) return
        pendingLockReleaseJob = serviceScope.launch {
            // keep cpu and wifi awake across brief track switches or loop gaps
            delay(45_000L)
            releasePlaybackLocksImmediate()
        }
    }

    private fun releasePlaybackLocksImmediate() {
        pendingLockReleaseJob?.cancel()
        pendingLockReleaseJob = null
        try {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        } catch (_: Exception) {
        }
        try {
            if (wifiLock?.isHeld == true) {
                wifiLock?.release()
            }
        } catch (_: Exception) {
        }
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        val gm = (applicationContext as? CustomApplication)?.geckoManager
        val removedClassName = rootIntent?.component?.className
        val mediaTabId = gm?.getActiveMediaTabId()
        val mediaHostClassName = MainActivity.findHostActivityClassNameForTab(mediaTabId)

        if (removedClassName != null && mediaHostClassName != null && removedClassName != mediaHostClassName) {
            // another window was swiped away while media keeps playing in its own window
            return
        }

        if (MainActivity.hasOtherLiveInstanceByClassName(removedClassName)) {
            if (mediaTabId != null) {
                gm?.forceKillSession(mediaTabId)
            }
            releasePlaybackLocksImmediate()
            mediaSession?.isActive = false
            mediaSession?.release()
            mediaSession = null
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        } else {
            gm?.stopAllMediaImmediate()
            releasePlaybackLocksImmediate()
            mediaSession?.isActive = false
            mediaSession?.release()
            mediaSession = null
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            exitProcess(0)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        intent?.getStringExtra("TITLE")?.let { currentTitle = it }
        intent?.getStringExtra("ARTIST")?.let { currentArtist = it }
        if (intent?.hasExtra("POSITION_MS") == true) {
            currentPositionMs = intent.getLongExtra("POSITION_MS", PlaybackStateCompat.PLAYBACK_POSITION_UNKNOWN)
        }
        if (intent?.hasExtra("DURATION_MS") == true) {
            currentDurationMs = intent.getLongExtra("DURATION_MS", -1L)
        }
        if (intent?.hasExtra("SPEED") == true) {
            currentSpeed = intent.getFloatExtra("SPEED", 1.0f)
        }
        if (intent?.hasExtra("SEEK_STEP_SEC") == true) {
            currentSeekStepSec = intent.getIntExtra("SEEK_STEP_SEC", 5).coerceIn(1, 60)
        }
        if (intent?.hasExtra("CAN_PREV") == true) {
            currentCanPrev = intent.getBooleanExtra("CAN_PREV", false)
        }
        if (intent?.hasExtra("CAN_NEXT") == true) {
            currentCanNext = intent.getBooleanExtra("CAN_NEXT", false)
        }
        if (intent?.hasExtra("IS_PAUSED") == true) {
            currentIsPaused = intent.getBooleanExtra("IS_PAUSED", false)
        }
        if (intent?.hasExtra("HIDE_PLAY_PAUSE") == true) {
            currentHidePlayPause = intent.getBooleanExtra("HIDE_PLAY_PAUSE", false)
        }

        when (intent?.action) {
            ACTION_PLAY -> if (!currentHidePlayPause) {
                currentIsPaused = false
                handleCommand("play")
            }
            ACTION_PAUSE -> if (!currentHidePlayPause) {
                currentIsPaused = true
                handleCommand("pause")
            }
            ACTION_PREV_TRACK -> if (!currentHidePlayPause) handleCommand("prev_track")
            ACTION_NEXT_TRACK -> if (!currentHidePlayPause) handleCommand("next_track")
            ACTION_PREV_5 -> if (!currentHidePlayPause) handleCommand("prev_5")
            ACTION_NEXT_5 -> if (!currentHidePlayPause) handleCommand("next_5")
        }

        updateNotification(currentTitle, currentArtist, currentIsPaused, currentHidePlayPause)
        return START_NOT_STICKY
    }

    private fun serviceActionPendingIntent(requestCode: Int, action: String): PendingIntent {
        return PendingIntent.getService(
            this,
            requestCode,
            Intent(this, MediaPlaybackService::class.java).apply { this.action = action },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun updateNotification(title: String, artist: String, isPaused: Boolean, hideControls: Boolean) {
        val state = if (isPaused) PlaybackStateCompat.STATE_PAUSED else PlaybackStateCompat.STATE_PLAYING
        val supportedActions = if (hideControls) {
            0L
        } else {
            var actionsMask = PlaybackStateCompat.ACTION_PLAY or
                    PlaybackStateCompat.ACTION_PAUSE or
                    PlaybackStateCompat.ACTION_PLAY_PAUSE or
                    PlaybackStateCompat.ACTION_REWIND or
                    PlaybackStateCompat.ACTION_FAST_FORWARD or
                    PlaybackStateCompat.ACTION_SEEK_TO
            if (currentCanPrev) {
                actionsMask = actionsMask or PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS
            }
            if (currentCanNext) {
                actionsMask = actionsMask or PlaybackStateCompat.ACTION_SKIP_TO_NEXT
            }
            actionsMask
        }

        val playbackStateBuilder = PlaybackStateCompat.Builder()
            .setState(
                state,
                if (hideControls) PlaybackStateCompat.PLAYBACK_POSITION_UNKNOWN else currentPositionMs,
                if (isPaused || hideControls) 0f else currentSpeed
            )
            .setActions(supportedActions)
        if (!hideControls) {
            playbackStateBuilder
                .addCustomAction(
                    PlaybackStateCompat.CustomAction.Builder(
                        ACTION_PREV_5,
                        "Back ${currentSeekStepSec}s",
                        R.drawable.ic_replay_5
                    ).build()
                )
                .addCustomAction(
                    PlaybackStateCompat.CustomAction.Builder(
                        ACTION_NEXT_5,
                        "Forward ${currentSeekStepSec}s",
                        R.drawable.ic_forward_5
                    ).build()
                )
        }
        mediaSession?.setPlaybackState(playbackStateBuilder.build())

        val metadataBuilder = MediaMetadataCompat.Builder()
            .putString(MediaMetadataCompat.METADATA_KEY_TITLE, title)
            .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, artist)
        val artwork = (applicationContext as? CustomApplication)?.geckoManager?.currentArtworkBitmap
            ?: blackArtBitmap
        artwork?.takeIf { !it.isRecycled }?.let {
            metadataBuilder.putBitmap(MediaMetadataCompat.METADATA_KEY_ALBUM_ART, it)
        }
        if (!hideControls && currentDurationMs > 0L) {
            metadataBuilder.putLong(MediaMetadataCompat.METADATA_KEY_DURATION, currentDurationMs)
        }
        mediaSession?.setMetadata(metadataBuilder.build())

        val prevTrackAction = NotificationCompat.Action(
            R.drawable.ic_skip_previous,
            "Previous",
            serviceActionPendingIntent(3, ACTION_PREV_TRACK)
        )
        val prev5Action = NotificationCompat.Action(
            R.drawable.ic_replay_5,
            "Back ${currentSeekStepSec}s",
            serviceActionPendingIntent(4, ACTION_PREV_5)
        )
        val toggleAction = if (isPaused) {
            NotificationCompat.Action(
                R.drawable.ic_play_arrow,
                "Play",
                serviceActionPendingIntent(1, ACTION_PLAY)
            )
        } else {
            NotificationCompat.Action(
                R.drawable.ic_pause,
                "Pause",
                serviceActionPendingIntent(2, ACTION_PAUSE)
            )
        }
        val next5Action = NotificationCompat.Action(
            R.drawable.ic_forward_5,
            "Forward ${currentSeekStepSec}s",
            serviceActionPendingIntent(5, ACTION_NEXT_5)
        )
        val nextTrackAction = NotificationCompat.Action(
            R.drawable.ic_skip_next,
            "Next",
            serviceActionPendingIntent(6, ACTION_NEXT_TRACK)
        )

        val notificationBuilder = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.drawable.ic_empty_logo)
            .setColor(Color.BLACK)
            .setColorized(true)
            .setContentTitle(title)
            .setContentText(artist)
            .setOngoing(!isPaused && !hideControls)
            .setSilent(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(mediaSession?.controller?.sessionActivity)

        val mediaStyle = MediaStyle()
            .setMediaSession(mediaSession?.sessionToken)

        if (!hideControls) {
            val actions = mutableListOf<NotificationCompat.Action>()
            if (currentCanPrev) actions.add(prevTrackAction)
            actions.add(prev5Action)
            val toggleIndex = actions.size
            actions.add(toggleAction)
            actions.add(next5Action)
            if (currentCanNext) actions.add(nextTrackAction)

            actions.forEach { notificationBuilder.addAction(it) }

            val compactIndices = when {
                currentCanPrev && currentCanNext -> intArrayOf(0, toggleIndex, actions.lastIndex)
                currentCanPrev -> intArrayOf(0, toggleIndex, toggleIndex + 1)
                currentCanNext -> intArrayOf(0, toggleIndex, actions.lastIndex)
                else -> intArrayOf(0, toggleIndex, 2)
            }
            mediaStyle.setShowActionsInCompactView(*compactIndices)
        }

        notificationBuilder.setStyle(mediaStyle)

        if (!isPaused) {
            acquirePlaybackLocks()
        } else {
            schedulePlaybackLockRelease()
        }

        val notification = notificationBuilder.build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(notificationId, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else {
            startForeground(notificationId, notification)
        }
    }

    override fun onDestroy() {
        releasePlaybackLocksImmediate()
        serviceScope.cancel()
        wakeLock = null
        wifiLock = null
        mediaSession?.isActive = false
        mediaSession?.release()
        blackArtBitmap?.recycle()
        blackArtBitmap = null
        super.onDestroy()
    }
}