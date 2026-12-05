package com.ytprolite.app.notify

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.Uri
import android.os.Build
import android.speech.tts.TextToSpeech
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.ytprolite.app.MainActivity
import com.ytprolite.app.R
import com.ytprolite.app.data.PrefsManager
import com.ytprolite.app.data.TrackedComment
import com.ytprolite.app.service.YouTubeMonitorService
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

object NotificationHelper {

    const val CH_NEW_VIDEO = "ytpro_new_video_v2"
    const val CH_LIVE_NOW = "ytpro_live_now_v2"
    const val CH_REPLY = "ytpro_reply_v2"
    const val CH_ONLINE_DOT = "ytpro_online_dot_v2"
    const val CH_COMMENT_STATUS = "ytpro_comment_status_v2"
    const val CH_COMMENT_TRACKER_LIST = "ytpro_comment_tracker_list_v2"
    const val CH_SERVICE = "ytpro_monitor_service"
    const val CH_AUDIO = "ytpro_bg_audio_service"

    const val COMMENT_TRACKER_NOTIF_ID = 3001

    private val notifId = AtomicInteger(2100)
    private var tts: TextToSpeech? = null
    private var ttsReady = false

    fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val audioAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val alertSound = Uri.parse("android.resource://${context.packageName}/${R.raw.alert_beep}")
        val liveSound = Uri.parse("android.resource://${context.packageName}/${R.raw.live_beep}")
        val replySound = Uri.parse("android.resource://${context.packageName}/${R.raw.reply_beep}")
        val pubSound = Uri.parse("android.resource://${context.packageName}/${R.raw.published_beep}")

        val channels = listOf(
            NotificationChannel(CH_NEW_VIDEO, "New Video Alerts", NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(alertSound, audioAttrs)
                enableVibration(true)
            },
            NotificationChannel(CH_LIVE_NOW, "Channel Live Alerts", NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(liveSound, audioAttrs)
                enableVibration(true)
            },
            NotificationChannel(CH_REPLY, "Comment Reply Alerts", NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(replySound, audioAttrs)
                enableVibration(true)
            },
            NotificationChannel(CH_ONLINE_DOT, "Channel Online / Blue Dot Alerts", NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(alertSound, audioAttrs)
                enableVibration(true)
            },
            NotificationChannel(CH_COMMENT_STATUS, "Comment Live Green Tick Alerts", NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(pubSound, audioAttrs)
                enableVibration(true)
            },
            NotificationChannel(CH_COMMENT_TRACKER_LIST, "Live Comment Status Panel", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Shows ALL posted comments with Channel name, short comment & live status"
            },
            NotificationChannel(CH_SERVICE, "Background Monitor", NotificationManager.IMPORTANCE_LOW),
            NotificationChannel(CH_AUDIO, "Background Music Playback", NotificationManager.IMPORTANCE_LOW)
        )
        nm.createNotificationChannels(channels)
    }

    private fun hasNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context, Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun playInstantBeep() {
        runCatching {
            val tg = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 90)
            tg.startTone(ToneGenerator.TONE_PROP_BEEP2, 220)
        }
    }

    private fun speakIfEnabled(context: Context, prefs: PrefsManager, text: String) {
        if (!prefs.voiceAnnounceEnabled) return
        if (tts == null) {
            tts = TextToSpeech(context.applicationContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    tts?.language = Locale("en", "IN")
                    ttsReady = true
                    tts?.speak(text, TextToSpeech.QUEUE_ADD, null, "ytpro_tts")
                }
            }
        } else if (ttsReady) {
            tts?.speak(text, TextToSpeech.QUEUE_ADD, null, "ytpro_tts")
        }
    }

    /**
     * Shows ALL tracked comments in the Android Notification Panel using BigTextStyle:
     * Each line displays: Status Tick/Pending | Channel Short Name | Comment Short Text (Profile)
     * Automatically becomes dismissible & shows "Auto-stopped" once all comments are Public.
     */
    fun updateCommentTrackerNotification(context: Context, comments: List<TrackedComment>) {
        if (!hasNotificationPermission(context)) return
        val nm = NotificationManagerCompat.from(context)
        if (comments.isEmpty()) {
            nm.cancel(COMMENT_TRACKER_NOTIF_ID)
            return
        }

        val publicCount = comments.count { it.isPublic }
        val pendingCount = comments.count { !it.isPublic }

        val title = if (pendingCount > 0) {
            "Comments: ✅ $publicCount Live • ⏳ $pendingCount Checking"
        } else {
            "✅ All $publicCount Comments Live! (Auto-Stopped)"
        }

        val summary = if (pendingCount > 0) {
            "Online checking active • Public hote hi ✅ tick aayega"
        } else {
            "All public • Background check stopped"
        }

        val linesText = comments.joinToString("\n") { c ->
            val icon = if (c.isPublic) "✅" else "⏳"
            val state = if (c.isPublic) "Live" else "Checking"
            "$icon [${c.channelShortName}] '${c.shortText}' (${c.profileName}) - $state"
        }

        val collapsedLine = comments.firstOrNull()?.let { c ->
            val icon = if (c.isPublic) "✅" else "⏳"
            "$icon [${c.channelShortName}] '${c.shortText}' (${c.profileName})"
        } ?: summary

        val openListIntent = PendingIntent.getActivity(
            context,
            3002,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("open_comment_tracker", true)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val clearIntent = PendingIntent.getService(
            context,
            3003,
            Intent(context, YouTubeMonitorService::class.java).apply {
                action = YouTubeMonitorService.ACTION_CLEAR_TRACKED_COMMENTS
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notif = NotificationCompat.Builder(context, CH_COMMENT_TRACKER_LIST)
            .setSmallIcon(R.drawable.ic_check_circle)
            .setContentTitle(title)
            .setContentText(collapsedLine)
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .setBigContentTitle(title)
                    .setSummaryText(summary)
                    .bigText(linesText)
            )
            .setOnlyAlertOnce(true)
            .setOngoing(pendingCount > 0)
            .setContentIntent(openListIntent)
            .addAction(R.drawable.ic_check_circle, "Full List", openListIntent)
            .addAction(R.drawable.ic_bell, "Clear All", clearIntent)
            .build()

        nm.notify(COMMENT_TRACKER_NOTIF_ID, notif)
    }

    fun notifyNewVideo(context: Context, channelName: String, videoTitle: String, videoUrl: String) {
        send(context, CH_NEW_VIDEO, "New Video - $channelName", videoTitle, videoUrl, "New video from $channelName")
    }

    fun notifyChannelLive(context: Context, channelName: String, profileName: String, url: String = "https://m.youtube.com/feed/subscriptions") {
        send(context, CH_LIVE_NOW, "LIVE NOW - $channelName", "Channel is Live! (Profile: $profileName)", url, "$channelName is now live")
    }

    fun notifyCommentReply(context: Context, channelName: String, profileName: String, preview: String) {
        send(
            context,
            CH_REPLY,
            "Reply - $channelName",
            "Profile [$profileName]: $preview",
            "https://m.youtube.com/feed/notifications",
            "Reply from $channelName on $profileName",
            openQuickReply = true
        )
    }

    fun notifyChannelOnlineBlueDot(context: Context, channelName: String, profileName: String) {
        send(
            context,
            CH_ONLINE_DOT,
            "Online - $channelName",
            "Blue dot / new activity detected on $profileName",
            "https://m.youtube.com/feed/subscriptions",
            "Online $channelName"
        )
    }

    fun notifyCommentPublishedNow(
        context: Context,
        channelShortName: String,
        profileName: String,
        shortText: String,
        videoId: String
    ) {
        val title = "✅ Live on $channelShortName ($profileName)"
        val body = "Publicly visible: '$shortText'"
        val url = if (videoId.isNotBlank()) "https://m.youtube.com/watch?v=$videoId" else ""
        send(context, CH_COMMENT_STATUS, title, body, url, "Comment live on $channelShortName")
    }

    private fun send(
        context: Context,
        channelId: String,
        title: String,
        body: String,
        targetUrl: String,
        ttsMessage: String,
        openQuickReply: Boolean = false
    ) {
        val prefs = PrefsManager(context)
        if (prefs.beepSoundEnabled) playInstantBeep()
        speakIfEnabled(context, prefs, ttsMessage)

        if (!hasNotificationPermission(context)) return

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (targetUrl.isNotBlank()) putExtra("open_url", targetUrl)
            putExtra("open_quick_reply", openQuickReply)
        }
        val pi = PendingIntent.getActivity(
            context,
            notifId.incrementAndGet(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_bell)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pi)

        if (openQuickReply) {
            builder.addAction(R.drawable.ic_reply, "Quick Reply", pi)
        }

        NotificationManagerCompat.from(context).notify(notifId.incrementAndGet(), builder.build())
    }
}
