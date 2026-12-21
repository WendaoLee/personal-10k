package com.personal10k.app.data.ai

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.BitmapFactory
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.personal10k.app.MainActivity
import com.personal10k.app.R
import com.personal10k.app.data.local.AppDatabase
import com.personal10k.app.data.local.HubMessageCacheEntity
import com.personal10k.app.data.security.CredentialStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.Call
import java.util.concurrent.TimeUnit

object HubNotificationHelper {
    const val CHANNEL_PROACTIVE = "big_jingjing_proactive_v2"
    const val CHANNEL_KEEPALIVE = "big_jingjing_keepalive"
    const val EXTRA_OPEN_BIG_JINGJING = "extra_open_big_jingjing"
    private const val KEEP_ALIVE_NOTIF_ID = 44100

    fun ensureChannels(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (nm.getNotificationChannel(CHANNEL_PROACTIVE) == null) {
            val ch = NotificationChannel(
                CHANNEL_PROACTIVE,
                "大鲸鲸主动消息",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "大鲸鲸定时提醒、跨端上下文摘要与主动汇报"
                enableVibration(true)
                enableLights(true)
                setShowBadge(true)
            }
            nm.createNotificationChannel(ch)
        }
        if (nm.getNotificationChannel(CHANNEL_KEEPALIVE) == null) {
            val ch = NotificationChannel(
                CHANNEL_KEEPALIVE,
                "大鲸鲸后台通道",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "保持与云端大鲸鲸的实时连接"
                setShowBadge(false)
            }
            nm.createNotificationChannel(ch)
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    @SuppressLint("MissingPermission")
    fun notifyMessageIfNew(context: Context, msg: HubMessageDto, creds: CredentialStore, force: Boolean = false) {
        if (msg.id <= 0L && !force) return
        if (msg.role == "user") {
            if (msg.id > creds.getHubLastNotifiedId()) creds.setHubLastNotifiedId(msg.id)
            return
        }
        val lastNotified = creds.getHubLastNotifiedId()
        if (!force && msg.id <= lastNotified) return
        // Do NOT advance lastNotified if notification permission is missing, so unread alerts are not silently dropped
        if (!hasNotificationPermission(context)) return
        if (msg.id > lastNotified) creds.setHubLastNotifiedId(msg.id)

        ensureChannels(context)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_BIG_JINGJING, true)
        }
        val notifKey = if (msg.id > 0L) 44200 + (msg.id % 500).toInt() else (System.currentTimeMillis() % 5000).toInt() + 44200
        val pending = PendingIntent.getActivity(
            context,
            notifKey,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = when {
            msg.title.isNotBlank() -> "大鲸鲸 · ${msg.title}"
            msg.kind == "context_ingest" -> "大鲸鲸收到跨端进展"
            else -> "大鲸鲸发来新消息"
        }
        val preview = msg.text.replace(Regex("\\s+"), " ").trim().take(180)
        val largeIcon = runCatching {
            BitmapFactory.decodeResource(context.resources, R.drawable.avatar_big_jingjing)
        }.getOrNull()

        val notif = NotificationCompat.Builder(context, CHANNEL_PROACTIVE)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setLargeIcon(largeIcon)
            .setContentTitle(title)
            .setContentText(preview)
            .setStyle(NotificationCompat.BigTextStyle().bigText(msg.text.take(400)))
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(notifKey, notif)
        }
    }

    fun buildKeepAliveNotification(context: Context): Notification {
        ensureChannels(context)
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_BIG_JINGJING, true)
        }
        val pending = PendingIntent.getActivity(
            context,
            KEEP_ALIVE_NOTIF_ID,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(context, CHANNEL_KEEPALIVE)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("大鲸鲸实时通道已开启")
            .setContentText("点击进入云端总管家")
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(pending)
            .build()
    }

    fun keepAliveNotifId(): Int = KEEP_ALIVE_NOTIF_ID

    fun schedulePeriodicSync(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val req = PeriodicWorkRequestBuilder<HubSyncWorker>(15, TimeUnit.MINUTES)
            .setConstraints(constraints)
            .build()
        WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
            "big_jingjing_hub_sync",
            ExistingPeriodicWorkPolicy.KEEP,
            req
        )
    }

    fun startKeepAliveService(context: Context) {
        val intent = Intent(context.applicationContext, HubKeepAliveService::class.java)
        runCatching {
            ContextCompat.startForegroundService(context.applicationContext, intent)
        }
    }

    fun stopKeepAliveService(context: Context) {
        val intent = Intent(context.applicationContext, HubKeepAliveService::class.java)
        runCatching {
            context.applicationContext.stopService(intent)
        }
    }

    suspend fun cacheMessagesLocally(context: Context, client: BigJingjingClient, msgs: List<HubMessageDto>) {
        val realMsgs = msgs.filter { it.id > 0L }
        if (realMsgs.isEmpty()) return
        runCatching {
            val dao = AppDatabase.getInstance(context.applicationContext).hubCacheDao()
            dao.upsertMessages(realMsgs.map { msg ->
                HubMessageCacheEntity(
                    id = msg.id,
                    role = msg.role,
                    kind = msg.kind,
                    sourceLabel = msg.sourceLabel,
                    title = msg.title,
                    text = msg.text,
                    toolsUsedJson = client.encodeToolsList(msg.toolsUsed),
                    stepsJson = client.encodeStepsList(msg.steps),
                    visualsJson = client.encodeVisualsList(msg.visuals),
                    attachmentsJson = client.encodeAttachmentsList(msg.attachments),
                    agyConversationId = msg.agyConversationId,
                    createdAt = msg.createdAt,
                    readAt = msg.readAt
                )
            })
        }
    }
}

class HubSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val creds = CredentialStore(applicationContext)
        val paired = creds.getCredentials() ?: return Result.success()
        val client = BigJingjingClient()
        return runCatching {
            val sinceId = creds.getHubLastNotifiedId()
            val page = client.fetchMessages(
                serverUrl = paired.serverUrl,
                deviceToken = paired.deviceToken,
                sinceId = sinceId,
                limit = 60
            )
            val latestId = page.latestId
            val msgs = page.messages
            // Persist fetched messages into local Room cache so opening the app never loses background messages
            if (msgs.isNotEmpty()) {
                HubNotificationHelper.cacheMessagesLocally(applicationContext, client, msgs)
            }
            if (sinceId == 0L && latestId > 0L) {
                // First run bootstrap: mark existing history seen so we don't spam old items
                creds.setHubLastNotifiedId(latestId)
            } else {
                for (m in msgs) {
                    if (m.kind == "proactive" || m.kind == "context_ingest") {
                        HubNotificationHelper.notifyMessageIfNew(applicationContext, m, creds)
                    } else if (m.id > creds.getHubLastNotifiedId()) {
                        creds.setHubLastNotifiedId(m.id)
                    }
                }
            }
            Result.success()
        }.getOrElse {
            Result.retry()
        }
    }
}

class HubKeepAliveService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var sseJob: Job? = null
    private var activeCall: Call? = null
    private val client = BigJingjingClient()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val creds = CredentialStore(applicationContext)
        if (!creds.isHubRealtimeBgEnabled() || creds.getCredentials() == null) {
            stopSelf()
            return START_NOT_STICKY
        }

        val notif = HubNotificationHelper.buildKeepAliveNotification(applicationContext)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                HubNotificationHelper.keepAliveNotifId(),
                notif,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(HubNotificationHelper.keepAliveNotifId(), notif)
        }

        if (sseJob?.isActive != true) {
            sseJob = serviceScope.launch {
                var backoffMs = 2_000L
                while (isActive) {
                    val paired = creds.getCredentials()
                    if (paired == null || !creds.isHubRealtimeBgEnabled()) {
                        stopSelf()
                        break
                    }
                    try {
                        val sinceId = creds.getHubLastNotifiedId()
                        client.listenEvents(
                            serverUrl = paired.serverUrl,
                            deviceToken = paired.deviceToken,
                            sinceId = sinceId,
                            peerTag = "",
                            onConnected = { backoffMs = 2_000L },
                            onMessage = { msg ->
                                serviceScope.launch {
                                    HubNotificationHelper.cacheMessagesLocally(applicationContext, client, listOf(msg))
                                }
                                if (msg.kind == "proactive" || msg.kind == "context_ingest") {
                                    HubNotificationHelper.notifyMessageIfNew(applicationContext, msg, creds)
                                } else if (msg.id > creds.getHubLastNotifiedId()) {
                                    creds.setHubLastNotifiedId(msg.id)
                                }
                            },
                            onCallCreated = { activeCall = it }
                        )
                    } catch (_: Exception) {
                        // reconnect with exponential backoff
                    }
                    delay(backoffMs)
                    backoffMs = (backoffMs * 2).coerceAtMost(60_000L)
                }
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        runCatching { activeCall?.cancel() }
        sseJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }
}
