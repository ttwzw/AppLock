package com.custom.applock

import android.accessibilityservice.AccessibilityService
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.view.accessibility.AccessibilityEvent
import androidx.core.app.NotificationCompat

class AppMonitorService : AccessibilityService() {

    companion object {
        var lockMode: Int = 0
        private val unlockedTimestamps = mutableMapOf<String, Long>()
        private var lastActivePackage: String = ""

        fun markAppUnlocked(packageName: String) {
            unlockedTimestamps[packageName] = System.currentTimeMillis()
        }

        fun clearAllUnlocks() {
            unlockedTimestamps.clear()
        }
    }

    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF) {
                clearAllUnlocks()
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        startProtectionNotification()
        registerReceiver(screenOffReceiver, IntentFilter(Intent.ACTION_SCREEN_OFF))
    }

    private fun startProtectionNotification() {
        val channelId = "applock_guard_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "حماية التطبيقات",
                NotificationManager.IMPORTANCE_LOW
            )
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }

        val notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("AppLock نشط")
            .setContentText("حماية التطبيقات المقفلة تعمل في الخلفية")
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setOngoing(true)
            .build()

        startForeground(1001, notification)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val currentPkg = event.packageName?.toString() ?: return

        if (currentPkg == packageName || currentPkg == "com.android.systemui") return

        val prefs = getSharedPreferences("AppLockPrefs", Context.MODE_PRIVATE)
        val lockedApps = prefs.getStringSet("LOCKED_APPS", emptySet()) ?: emptySet()
        lockMode = prefs.getInt("LOCK_MODE", 0)

        if (lastActivePackage.isNotEmpty() && lastActivePackage != currentPkg && lockMode == 0) {
            unlockedTimestamps.remove(lastActivePackage)
        }
        lastActivePackage = currentPkg

        if (lockedApps.contains(currentPkg)) {
            val lastUnlockTime = unlockedTimestamps[currentPkg] ?: 0L
            val isStillUnlocked = when (lockMode) {
                0 -> lastUnlockTime > 0L
                1 -> (System.currentTimeMillis() - lastUnlockTime) < 60_000L
                2 -> lastUnlockTime > 0L
                else -> false
            }

            if (!isStillUnlocked) {
                val lockIntent = Intent(this, LockActivity::class.java).apply {
                    addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                    )
                    putExtra("TARGET_PACKAGE", currentPkg)
                }
                startActivity(lockIntent)
            }
        }
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        unregisterReceiver(screenOffReceiver)
        super.onDestroy()
    }
}
