package com.fajralarm.alarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.fajralarm.R
import com.fajralarm.core.Settings
import com.fajralarm.core.Tracks

data class Ring(val planDate: String, val index: Int, val total: Int, val test: Boolean)

/**
 * Plays the chosen track in a loop (alarm audio stream, fading in) until RingActivity
 * reports that the sentence puzzle was solved and sends ACTION_STOP.
 */
class RingService : Service() {
    companion object {
        private const val CHANNEL = "fajr_ring"
        private const val NOTIF_ID = 42
        private const val ACTION_START = "com.fajralarm.START"
        private const val ACTION_STOP = "com.fajralarm.STOP"

        fun startIntent(ctx: Context, planDate: String, index: Int, total: Int, test: Boolean): Intent =
            Intent(ctx, RingService::class.java).setAction(ACTION_START)
                .putExtra(AlarmScheduler.EXTRA_PLAN_DATE, planDate)
                .putExtra(AlarmScheduler.EXTRA_INDEX, index)
                .putExtra(AlarmScheduler.EXTRA_TOTAL, total)
                .putExtra(AlarmScheduler.EXTRA_TEST, test)

        fun stop(ctx: Context) {
            ctx.startService(Intent(ctx, RingService::class.java).setAction(ACTION_STOP))
        }

        /** What is ringing right now (null when silent). MainActivity uses it to reopen the puzzle. */
        @Volatile
        var ringing: Ring? = null

        fun ringActivityIntent(ctx: Context, r: Ring): Intent =
            Intent(ctx, RingActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(AlarmScheduler.EXTRA_PLAN_DATE, r.planDate)
                .putExtra(AlarmScheduler.EXTRA_INDEX, r.index)
                .putExtra(AlarmScheduler.EXTRA_TOTAL, r.total)
                .putExtra(AlarmScheduler.EXTRA_TEST, r.test)
    }

    private var player: MediaPlayer? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var focus: AudioFocusRequest? = null
    private val handler = Handler(Looper.getMainLooper())
    private var volume = 0.1f

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            release()
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        createChannel()
        val index = intent?.getIntExtra(AlarmScheduler.EXTRA_INDEX, 0) ?: 0
        val total = intent?.getIntExtra(AlarmScheduler.EXTRA_TOTAL, 1) ?: 1
        val planDate = intent?.getStringExtra(AlarmScheduler.EXTRA_PLAN_DATE).orEmpty()
        val test = intent?.getBooleanExtra(AlarmScheduler.EXTRA_TEST, false) ?: false

        val ring = Ring(planDate, index, total, test)
        ringing = ring
        val ringUi = PendingIntent.getActivity(
            this, 1, ringActivityIntent(this, ring),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_fajr)
            .setContentTitle(if (test) "Fajr alarm (test)" else "Fajr alarm ${index + 1} of $total")
            .setContentText("Sort the sentence to stop the alarm")
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(ringUi)
            .setFullScreenIntent(ringUi, true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
        ServiceCompat.startForeground(this, NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)

        if (player == null) startPlayback() // a later alarm while one is ringing just keeps ringing
        return START_REDELIVER_INTENT
    }

    private fun startPlayback() {
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val am = getSystemService(AudioManager::class.java)
        focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
            .setAudioAttributes(attrs).build().also { am.requestAudioFocus(it) }

        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "fajralarm:ring").apply { acquire(60 * 60_000L) }

        val track = Tracks.byId(Settings(this).soundId)
        resources.openRawResourceFd(track.res).use { afd ->
            player = MediaPlayer().apply {
                setAudioAttributes(attrs)
                setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                isLooping = true
                setVolume(volume, volume)
                prepare()
                start()
            }
        }
        handler.postDelayed(object : Runnable { // fade in over ~12 s so it wakes you gently
            override fun run() {
                volume = (volume + 0.075f).coerceAtMost(1f)
                player?.setVolume(volume, volume)
                if (volume < 1f) handler.postDelayed(this, 1000)
            }
        }, 1000)

        @Suppress("DEPRECATION")
        (getSystemService(Context.VIBRATOR_SERVICE) as Vibrator)
            .vibrate(VibrationEffect.createWaveform(longArrayOf(0, 700, 600), 0))
    }

    private fun release() {
        ringing = null
        handler.removeCallbacksAndMessages(null)
        player?.run { runCatching { stop() }; release() }
        player = null
        @Suppress("DEPRECATION")
        (getSystemService(Context.VIBRATOR_SERVICE) as Vibrator).cancel()
        focus?.let { getSystemService(AudioManager::class.java).abandonAudioFocusRequest(it) }
        focus = null
        wakeLock?.takeIf { it.isHeld }?.release()
        wakeLock = null
        volume = 0.1f
    }

    override fun onDestroy() {
        release()
        super.onDestroy()
    }

    private fun createChannel() {
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, "Fajr alarm", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Shown while a Fajr alarm is ringing"
                    setSound(null, null) // audio is played by the service itself
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                },
            )
        }
    }
}
