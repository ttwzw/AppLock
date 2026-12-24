package com.custom.applock

import android.accessibilityservice.AccessibilityService
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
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

    private var windowManager: WindowManager? = null
    private var lockOverlayView: View? = null
    private var currentLockedPkg: String? = null

    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF) {
                clearAllUnlocks()
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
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
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }

        val notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("AppLock نشط")
            .setContentText("حماية التطبيقات المقفلة تعمل")
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setOngoing(true)
            .build()

        startForeground(1001, notification)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val currentPkg = event?.packageName?.toString() ?: return
        if (currentPkg == packageName || currentPkg == "com.android.systemui") return

        val prefs = getSharedPreferences("AppLockPrefs", Context.MODE_PRIVATE)
        val lockedApps = prefs.getStringSet("LOCKED_APPS", emptySet()) ?: emptySet()
        lockMode = prefs.getInt("LOCK_MODE", 0)

        if (!lockedApps.contains(currentPkg)) {
            removeLockOverlay()
            if (lastActivePackage.isNotEmpty() && lastActivePackage != currentPkg && lockMode == 0) {
                unlockedTimestamps.remove(lastActivePackage)
            }
            lastActivePackage = currentPkg
            return
        }

        lastActivePackage = currentPkg
        val lastUnlockTime = unlockedTimestamps[currentPkg] ?: 0L
        val isStillUnlocked = when (lockMode) {
            0 -> lastUnlockTime > 0L
            1 -> (System.currentTimeMillis() - lastUnlockTime) < 60_000L
            2 -> lastUnlockTime > 0L
            else -> false
        }

        if (!isStillUnlocked) {
            showLockOverlay(currentPkg)
        } else {
            removeLockOverlay()
        }
    }

    private fun showLockOverlay(pkg: String) {
        if (lockOverlayView != null && currentLockedPkg == pkg) return
        removeLockOverlay()

        if (!Settings.canDrawOverlays(this)) return
        currentLockedPkg = pkg

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.BLACK)
            setPadding(48, 48, 48, 48)
        }

        val title = TextView(this).apply {
            text = "🔒 التطبيق مقفل"
            textSize = 24f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 40)
        }

        val btnUnlock = Button(this).apply {
            text = "فتح بالبصمة أو الرمز"
            textSize = 18f
            setOnClickListener {
                val intent = Intent(this@AppMonitorService, LockActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    putExtra("TARGET_PACKAGE", pkg)
                }
                startActivity(intent)
                removeLockOverlay()
            }
        }

        layout.addView(title)
        layout.addView(btnUnlock)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_SECURE,
            PixelFormat.TRANSLUCENT
        )

        lockOverlayView = layout
        windowManager?.addView(layout, params)
    }

    private fun removeLockOverlay() {
        lockOverlayView?.let {
            try {
                windowManager?.removeView(it)
            } catch (_: Exception) {}
        }
        lockOverlayView = null
        currentLockedPkg = null
    }

    override fun onInterrupt() {
        removeLockOverlay()
    }

    override fun onDestroy() {
        removeLockOverlay()
        unregisterReceiver(screenOffReceiver)
        super.onDestroy()
    }
}
