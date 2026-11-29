package com.example.gamecachecleaner

import android.Manifest
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.materialswitch.MaterialSwitch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.LinkedList
import java.util.Locale
import java.util.Queue

class MainActivity : AppCompatActivity() {

    private val appQueue: Queue<String> = LinkedList()
    private lateinit var tvDeviceModel: TextView
    private lateinit var tvAppCount: TextView
    private lateinit var tvUptime: TextView
    private lateinit var tvLastCleanTime: TextView
    private lateinit var tvStatusDesc: TextView

    private val uiHandler = Handler(Looper.getMainLooper())
    private val updateUiRunnable = object : Runnable {
        override fun run() {
            refreshStatsOnScreen()
            uiHandler.postDelayed(this, 1000L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvDeviceModel = findViewById(R.id.tvDeviceModel)
        tvAppCount = findViewById(R.id.tvAppCount)
        tvUptime = findViewById(R.id.tvUptime)
        tvLastCleanTime = findViewById(R.id.tvLastCleanTime)
        tvStatusDesc = findViewById(R.id.tvStatusDesc)

        val switchGameMode = findViewById<MaterialSwitch>(R.id.switchGameMode)
        val switchToastAlerts = findViewById<MaterialSwitch>(R.id.switchToastAlerts)
        val btnPermission = findViewById<MaterialButton>(R.id.btnPermission)
        val btnCleanRoblox = findViewById<MaterialButton>(R.id.btnCleanRoblox)
        val btnCleanNow = findViewById<MaterialButton>(R.id.btnCleanNow)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
            }
        }

        loadDeviceAndAppInfo()
        switchGameMode.isChecked = BackgroundTimerService.isRunning

        switchGameMode.setOnCheckedChangeListener { _, isChecked ->
            val serviceIntent = Intent(this, BackgroundTimerService::class.java)
            if (isChecked) {
                ContextCompat.startForegroundService(this, serviceIntent)
                tvStatusDesc.text = "Фоновый режим запущен! Сообщения с отчетом будут приходить каждую минуту."
            } else {
                stopService(serviceIntent)
                tvStatusDesc.text = "Фоновый режим остановлен."
            }
        }

        switchToastAlerts.setOnCheckedChangeListener { _, isChecked ->
            BackgroundTimerService.showToasts = isChecked
        }

        btnPermission.setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            Toast.makeText(this, "Включите Game Cache Cleaner в списке служб", Toast.LENGTH_LONG).show()
        }

        // Быстрая очистка только Roblox
        btnCleanRoblox.setOnClickListener {
            startSingleAppCleaning("com.roblox.client")
        }

        btnCleanNow.setOnClickListener {
            startManualCleaning()
        }
    }

    private fun loadDeviceAndAppInfo() {
        val deviceName = BackgroundTimerService.getDeviceName()
        val allApps = packageManager.getInstalledApplications(0)
        val userApps = allApps.count { (it.flags and ApplicationInfo.FLAG_SYSTEM) == 0 }

        tvDeviceModel.text = "Телефон: $deviceName (Android ${Build.VERSION.RELEASE})"
        tvAppCount.text = "Приложений: ${allApps.size} всего (${userApps} скачанных)"
    }

    private fun refreshStatsOnScreen() {
        tvUptime.text = "Время работы: ${BackgroundTimerService.getFormattedUptime()}"
        tvLastCleanTime.text = "Последняя очистка: ${BackgroundTimerService.lastCleanTimeStr}"
    }

    override fun onResume() {
        super.onResume()
        loadDeviceAndAppInfo()
        uiHandler.post(updateUiRunnable)
    }

    override fun onPause() {
        super.onPause()
        uiHandler.removeCallbacks(updateUiRunnable)
    }

    private fun startSingleAppCleaning(targetPackage: String) {
        try {
            packageManager.getApplicationInfo(targetPackage, 0)
        } catch (e: PackageManager.NameNotFoundException) {
            Toast.makeText(this, "Roblox не найден на устройстве", Toast.LENGTH_SHORT).show()
            return
        }

        appQueue.clear()
        appQueue.add(targetPackage)

        CacheCleanerService.isCleaning = true
        CacheCleanerService.onStepFinished = {
            runOnUiThread { cleanNextApp() }
        }
        cleanNextApp()
    }

    private fun startManualCleaning() {
        val packages = packageManager.getInstalledApplications(0)
        appQueue.clear()

        for (app in packages) {
            if ((app.flags and ApplicationInfo.FLAG_SYSTEM) == 0 && app.packageName != packageName) {
                appQueue.add(app.packageName)
            }
        }

        if (appQueue.isEmpty()) {
            Toast.makeText(this, "Приложения для очистки не найдены", Toast.LENGTH_SHORT).show()
            return
        }

        CacheCleanerService.isCleaning = true
        CacheCleanerService.onStepFinished = {
            runOnUiThread { cleanNextApp() }
        }
        cleanNextApp()
    }

    private fun cleanNextApp() {
        val nextPackage = appQueue.poll()
        if (nextPackage == null) {
            CacheCleanerService.isCleaning = false
            val now = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
            BackgroundTimerService.lastCleanTimeStr = "$now (ручная)"
            refreshStatsOnScreen()

            val report = "Готово! Телефон: ${BackgroundTimerService.getDeviceName()}. Время очистки: $now"
            Toast.makeText(this, report, Toast.LENGTH_LONG).show()

            val backIntent = Intent(this, MainActivity::class.java)
            backIntent.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
            startActivity(backIntent)
            return
        }

        tvStatusDesc.text = "Очистка... Осталось приложений: ${appQueue.size}"
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:$nextPackage")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        startActivity(intent)
    }
}
