package com.custom.applock

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setFlags(
            WindowManager.LayoutParams.FLAG_SECURE,
            WindowManager.LayoutParams.FLAG_SECURE
        )
        window.decorView.setBackgroundColor(android.graphics.Color.BLACK)
        authenticateUser()
    }

    private fun authenticateUser() {
        val executor = ContextCompat.getMainExecutor(this)
        val biometricPrompt = BiometricPrompt(this, executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    setupAppListUI()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    finish()
                }
            })

        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle("AppLock")
            .setSubtitle("تحقق للهوية لفتح الإعدادات")
            .setAllowedAuthenticators(
                BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
            )
            .build()

        biometricPrompt.authenticate(promptInfo)
    }

    private fun setupAppListUI() {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(android.graphics.Color.BLACK)
            setPadding(32, 48, 32, 32)
        }

        val prefs = getSharedPreferences("AppLockPrefs", Context.MODE_PRIVATE)
        val lockedSet = prefs.getStringSet("LOCKED_APPS", mutableSetOf())?.toMutableSet() ?: mutableSetOf()

        val btnPerm = Button(this).apply {
            text = "1. تفعيل إذن مراقبة التطبيقات (Accessibility)"
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
        }
        layout.addView(btnPerm)

        val radioGroup = RadioGroup(this).apply {
            orientation = RadioGroup.HORIZONTAL
            val modes = listOf("فوراً", "بعد دقيقة", "عند قفل الشاشة")
            modes.forEachIndexed { index, label ->
                val rb = RadioButton(context).apply {
                    text = label
                    setTextColor(android.graphics.Color.WHITE)
                    id = index
                    isChecked = (prefs.getInt("LOCK_MODE", 0) == index)
                }
                addView(rb)
            }
            setOnCheckedChangeListener { _, checkedId ->
                prefs.edit().putInt("LOCK_MODE", checkedId).apply()
            }
        }
        layout.addView(radioGroup)

        val pm = packageManager
        val installedApps = pm.getInstalledApplications(PackageManager.GET_META_DATA)
            .filter { pm.getLaunchIntentForPackage(it.packageName) != null && it.packageName != packageName }
            .sortedBy { it.loadLabel(pm).toString() }

        val listView = ListView(this)
        val appNames = installedApps.map {
            val status = if (lockedSet.contains(it.packageName)) "🔒 " else "🔓 "
            status + it.loadLabel(pm).toString()
        }.toMutableList()

        val adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, appNames)
        listView.adapter = adapter

        listView.setOnItemClickListener { _, _, position, _ ->
            val selectedApp = installedApps[position]
            val pkg = selectedApp.packageName
            if (lockedSet.contains(pkg)) {
                lockedSet.remove(pkg)
                appNames[position] = "🔓 " + selectedApp.loadLabel(pm).toString()
            } else {
                lockedSet.add(pkg)
                appNames[position] = "🔒 " + selectedApp.loadLabel(pm).toString()
            }
            prefs.edit().putStringSet("LOCKED_APPS", lockedSet).apply()
            adapter.notifyDataSetChanged()
        }

        layout.addView(listView)
        setContentView(layout)
    }
}
