package com.example.gamecachecleaner

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.widget.Toast
import androidx.core.app.NotificationCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class BackgroundTimerService : Service() {

    companion object {
        var isRunning = false
        var startTimeMillis = 0L
        var lastCleanTimeStr = "еще не выполнялась"
        var cleanCount = 0
        var showToasts = true

        fun getFormattedUptime(): String {
            if (!isRunning || startTimeMillis == 0L) return "00:00:00"
            val elapsedSec = (SystemClock.elapsedRealtime() - startTimeMillis) / 1000
            val hours = elapsedSec / 3600
            val minutes = (elapsedSec % 3600) / 60
            val seconds = elapsedSec % 60
            return String.format(Locale.getDefault(), "%02d:%02d:%02d", hours, minutes, seconds)
        }

        fun getDeviceName(): String {
            val manufacturer = Build.MANUFACTURER.replaceFirstChar { it.uppercase() }
            val model = Build.MODEL
            return if (model.startsWith(manufacturer, ignoreCase = true)) model else "$manufacturer $model"
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private var secondsCounter = 0

    private val tickerRunnable = object : Runnable {
        override fun run() {
            secondsCounter++
            if (secondsCounter >= 60) {
                secondsCounter = 0
                executeCacheCleanAndNotify()
            }
            handler.postDelayed(this, 1000L)
        }
    }

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        startTimeMillis = SystemClock.elapsedRealtime()
        cleanCount = 0
        secondsCounter = 0

        createNotificationChannel()
        startForeground(101, buildNotification("Запуск мониторинга..."))

        executeCacheCleanAndNotify()
        handler.postDelayed(tickerRunnable, 1000L)
    }

    private fun executeCacheCleanAndNotify() {
        try {
            val method = packageManager.javaClass.methods.find { it.name == "freeStorageAndNotify" }
            method?.invoke(packageManager, 50L * 1024 * 1024 * 1024, null)
        } catch (e: Exception) {
            System.gc()
        }

        cleanCount++
        val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
        lastCleanTimeStr = timeFormat.format(Date())

        val allApps = packageManager.getInstalledApplications(0)
        val userAppsCount = allApps.count { (it.flags and ApplicationInfo.FLAG_SYSTEM) == 0 }
        val device = getDeviceName()
        val uptime = getFormattedUptime()

        val fullMessage = "Телефон: $device\n" +
                "Приложений: ${allApps.size} (скачанных: $userAppsCount)\n" +
                "Работает: $uptime | Очистка кэша в $lastCleanTimeStr"

        updateNotification(fullMessage)

        if (showToasts) {
            Toast.makeText(applicationContext, fullMessage, Toast.LENGTH_LONG).show()
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                "cache_cleaner_channel",
                "Статистика и очистка кэша",
                NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun buildNotification(contentText: String): Notification {
        val intent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE)

        return NotificationCompat.Builder(this, "cache_cleaner_channel")
            .setContentTitle("Очистка кэша выполнена ($cleanCount)")
            .setContentText("Очистка в $lastCleanTimeStr • Работает: ${getFormattedUptime()}")
            .setStyle(NotificationCompat.BigTextStyle().bigText(contentText))
            .setSmallIcon(android.R.drawable.ic_menu_delete)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .build()
    }

    private fun updateNotification(text: String) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(101, buildNotification(text))
    }

    override fun onDestroy() {
        isRunning = false
        handler.removeCallbacks(tickerRunnable)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
