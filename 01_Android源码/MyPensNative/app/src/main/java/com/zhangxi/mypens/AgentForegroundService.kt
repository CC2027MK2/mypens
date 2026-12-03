package com.zhangxi.mypens

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.zhangxi.mypens.data.AgentHttpServer

/**
 * 只在「Agent 本机接口」开关为开时运行的前台服务。
 *
 * 职责只有两件：持有进程 + 显示低优先级常驻通知。
 * HTTP 监听、同步、Provider 仍留在原有的单例里，不搬进 Service。
 *
 * 生命周期：
 * - MainActivity 启动时按开关启动（Android 12+ 只能在前后台可见时启动 FGS）
 * - 面板关闭接口 → AgentHttpServer.setEnabled(false) 同时停掉本服务
 * - 通知「停止接口」动作 → 关开关 + 停服务
 * - 用户从最近任务划掉 App（stopWithTask）→ 服务停止，onDestroy 一并停止监听
 */
class AgentForegroundService : Service() {

    companion object {
        private const val TAG = "AgentFgService"
        private const val CHANNEL_ID = "agent_service"
        private const val NOTIFY_ID = 18766

        private const val ACTION_START = "com.zhangxi.mypens.action.START_AGENT"
        private const val ACTION_STOP = "com.zhangxi.mypens.action.STOP_AGENT"

        /** 接口开关为开时拉起前台服务；关闭或已在运行都由系统保证幂等 */
        fun start(context: Context) {
            if (!AgentHttpServer.enabled(context)) return
            val intent = Intent(context, AgentForegroundService::class.java)
                .setAction(ACTION_START)
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } catch (e: Exception) {
                // Android 12+ 后台启动 FGS 会抛异常，此时退回普通后台线程监听即可
                Log.w(TAG, "前台服务启动失败：${e.message}")
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, AgentForegroundService::class.java))
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            // 通知上的「停止接口」：与面板关开关走同一条路径
            AgentHttpServer.setEnabled(this, false)
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        val port = AgentHttpServer.port(this)
        val notification = buildNotification(port)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceCompat.startForeground(
                    this,
                    NOTIFY_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                ServiceCompat.startForeground(this, NOTIFY_ID, notification, 0)
            }
        } catch (e: Exception) {
            Log.w(TAG, "startForeground 失败：${e.message}")
            stopSelf()
            return START_NOT_STICKY
        }
        // 用户划掉最近任务即视为明确停止意图，不强行复活
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        // 划掉任务 / 系统销毁：监听一并停止；开关配置保留，下次打开 App 自动恢复
        AgentHttpServer.stop()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Agent 接口",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Agent 本机接口运行时的常驻通知"
            setShowBadge(false)
            setSound(null, null)
            enableVibration(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(port: Int): android.app.Notification {
        val contentIntent = PendingIntent.getActivity(
            this,
            1,
            Intent(this, MainActivity::class.java)
                .setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra(MainActivity.EXTRA_OPEN_AGENT, true),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, AgentForegroundService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_agent_notify)
            .setContentTitle("我的钢笔 · Agent 接口运行中（127.0.0.1:$port）")
            .setContentText("仅本机可访问 · 点击打开 Agent 面板")
            .setContentIntent(contentIntent)
            .addAction(0, "停止接口", stopIntent)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setSilent(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }
}
