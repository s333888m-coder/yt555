package com.ytprolite.app.service

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.ytprolite.app.MainActivity
import com.ytprolite.app.R
import com.ytprolite.app.comment.CommentVisibilityVerifier
import com.ytprolite.app.data.PrefsManager
import com.ytprolite.app.notify.NotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.net.HttpURLConnection
import java.net.URL

class YouTubeMonitorService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var channelMonitorJob: Job? = null
    private var commentTrackerJob: Job? = null
    private lateinit var prefs: PrefsManager

    override fun onCreate() {
        super.onCreate()
        prefs = PrefsManager(this)
        NotificationHelper.createChannels(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val notification = buildForegroundNotification()
        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        } else 0
        ServiceCompat.startForeground(this, 101, notification, fgsType)

        when (intent?.action) {
            ACTION_CLEAR_TRACKED_COMMENTS -> {
                prefs.clearTrackedComments()
                commentTrackerJob?.cancel()
                NotificationHelper.updateCommentTrackerNotification(this, emptyList())
                sendStatusBroadcast("", "", false)
            }
            ACTION_START_COMMENT_TRACKER -> {
                val list = prefs.getTrackedComments()
                NotificationHelper.updateCommentTrackerNotification(this, list)
                startCommentVerificationLoop()
            }
            else -> {
                startChannelPollingLoop()
                val all = prefs.getTrackedComments()
                if (all.isNotEmpty()) {
                    NotificationHelper.updateCommentTrackerNotification(this, all)
                    if (all.any { !it.isPublic }) {
                        startCommentVerificationLoop()
                    }
                }
            }
        }
        return START_STICKY
    }

    private fun buildForegroundNotification(): Notification {
        val pi = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, NotificationHelper.CH_SERVICE)
            .setSmallIcon(R.drawable.ic_bell)
            .setContentTitle("YT Premium Pro Monitor Active")
            .setContentText("Live alerts, videos & comment status tracking ready")
            .setOngoing(true)
            .setContentIntent(pi)
            .build()
    }

    /**
     * Continuously checks all pending (not yet publicly visible) comments online in the background.
     * - As soon as a comment becomes Public -> marks ✅ Live, plays beep alert, updates panel & stops checking that comment.
     * - Once ALL comments are Public -> automatically STOPS the background checking process!
     */
    private fun startCommentVerificationLoop() {
        if (commentTrackerJob?.isActive == true) return
        commentTrackerJob = scope.launch {
            delay(7000L) // Brief initial indexing grace
            while (isActive) {
                val now = System.currentTimeMillis()
                val maxAgeMs = 24L * 60L * 60L * 1000L // Safety cap: stop checking stale comments older than 24h
                val all = prefs.getTrackedComments()
                val pending = all.filter { !it.isPublic && (now - it.createdAt) < maxAgeMs }

                if (pending.isEmpty()) {
                    NotificationHelper.updateCommentTrackerNotification(this@YouTubeMonitorService, all)
                    break // Auto-stop background checking loop!
                }

                for (item in pending) {
                    val result = CommentVisibilityVerifier.checkCommentPublicVisibility(
                        item.videoId,
                        item.fullText
                    )
                    val updated = prefs.updateTrackedComment(
                        id = item.id,
                        isPublic = result.isPublic,
                        resolvedChannelName = result.resolvedChannelName,
                        incrementCheck = true
                    )
                    if (result.isPublic) {
                        NotificationHelper.notifyCommentPublishedNow(
                            context = this@YouTubeMonitorService,
                            channelShortName = updated?.channelShortName ?: item.channelShortName,
                            profileName = item.profileName,
                            shortText = item.shortText,
                            videoId = item.videoId
                        )
                        sendStatusBroadcast(item.videoId, item.fullText, true)
                    }
                    delay(1200L)
                }

                val updatedAll = prefs.getTrackedComments()
                NotificationHelper.updateCommentTrackerNotification(this@YouTubeMonitorService, updatedAll)

                val stillPending = updatedAll.filter { !it.isPublic && (System.currentTimeMillis() - it.createdAt) < maxAgeMs }
                if (stillPending.isEmpty()) {
                    break // All comments are now Public -> STOP background comment checking!
                }

                // Adaptive interval: 25s initially -> 60s after 20 checks -> 180s after 80 checks
                val minChecks = stillPending.minOf { it.checkCount }
                val waitMs = when {
                    minChecks < 20 -> 25_000L
                    minChecks < 80 -> 60_000L
                    else -> 180_000L
                }
                delay(waitMs)
            }
        }
    }

    private fun sendStatusBroadcast(videoId: String, commentText: String, isPublic: Boolean) {
        val intent = Intent(ACTION_COMMENT_STATUS_UPDATED).apply {
            setPackage(packageName)
            putExtra("video_id", videoId)
            putExtra("comment_text", commentText)
            putExtra("is_public", isPublic)
        }
        sendBroadcast(intent)
    }

    private fun startChannelPollingLoop() {
        if (channelMonitorJob?.isActive == true) return
        channelMonitorJob = scope.launch {
            while (isActive) {
                if (prefs.monitorEnabled) checkTrackedChannels()
                delay(90_000L)
            }
        }
    }

    private fun checkTrackedChannels() {
        val channels = prefs.getTrackedChannels()
        for (ch in channels) {
            runCatching {
                val xml = fetchText("https://www.youtube.com/feeds/videos.xml?channel_id=${ch.channelId}")
                if (xml != null) {
                    val vidId = Regex("<yt:videoId>([^<]+)</yt:videoId>").find(xml)?.groupValues?.get(1)
                    val title = Regex("<entry>[\\s\\S]*?<title>([^<]+)</title>").find(xml)?.groupValues?.get(1)
                    if (!vidId.isNullOrBlank()) {
                        val prev = prefs.getLastVideoId(ch.channelId)
                        if (prev != null && prev != vidId) {
                            NotificationHelper.notifyNewVideo(
                                this,
                                ch.name,
                                title ?: "New upload available",
                                "https://m.youtube.com/watch?v=$vidId"
                            )
                            NotificationHelper.notifyChannelOnlineBlueDot(this, ch.name, "Subscribed Feed")
                        }
                        prefs.setLastVideoId(ch.channelId, vidId)
                    }
                }

                val livePage = fetchText("https://www.youtube.com/channel/${ch.channelId}/live")
                if (livePage != null) {
                    val isLiveNow = livePage.contains("\"isLive\":true") || livePage.contains("\"isLiveNow\":true")
                    val wasLive = prefs.wasChannelLive(ch.channelId)
                    if (isLiveNow && !wasLive) {
                        NotificationHelper.notifyChannelLive(
                            this,
                            ch.name,
                            "All Profiles",
                            "https://m.youtube.com/channel/${ch.channelId}/live"
                        )
                    }
                    prefs.setChannelLive(ch.channelId, isLiveNow)
                }
            }
        }
    }

    private fun fetchText(urlStr: String): String? {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8000
            readTimeout = 8000
            setRequestProperty(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Mobile Safari/537.36"
            )
        }
        return try {
            if (conn.responseCode in 200..299) {
                conn.inputStream.bufferedReader().use { it.readText() }
            } else null
        } finally {
            conn.disconnect()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_START_COMMENT_TRACKER = "com.ytprolite.app.START_COMMENT_TRACKER"
        const val ACTION_CLEAR_TRACKED_COMMENTS = "com.ytprolite.app.CLEAR_TRACKED_COMMENTS"
        const val ACTION_COMMENT_STATUS_UPDATED = "com.ytprolite.app.COMMENT_STATUS_UPDATED"

        fun start(context: Context) {
            val intent = Intent(context, YouTubeMonitorService::class.java)
            startCompat(context, intent)
        }

        fun triggerCommentCheck(context: Context) {
            val intent = Intent(context, YouTubeMonitorService::class.java).apply {
                action = ACTION_START_COMMENT_TRACKER
            }
            startCompat(context, intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, YouTubeMonitorService::class.java))
        }

        private fun startCompat(context: Context, intent: Intent) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }
}
