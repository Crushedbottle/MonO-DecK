package com.nothingmedia.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.view.View
import android.view.WindowInsets
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private lateinit var badge: TextView

    @Suppress("DEPRECATION")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        if (Build.VERSION.SDK_INT >= 30) window.setDecorFitsSystemWindows(false)

        badge = findViewById(R.id.badge)

        val root = findViewById<View>(R.id.root)
        root.setOnApplyWindowInsetsListener { v, insets ->
            val top: Int
            val bottom: Int
            if (Build.VERSION.SDK_INT >= 30) {
                val b = insets.getInsets(WindowInsets.Type.systemBars())
                top = b.top
                bottom = b.bottom
            } else {
                top = insets.systemWindowInsetTop
                bottom = insets.systemWindowInsetBottom
            }
            v.setPadding(0, top, 0, bottom)
            insets
        }

        findViewById<View>(R.id.btn_access).setOnClickListener {
            try {
                startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            } catch (e: ActivityNotFoundException) {
                openAppInfo()
            }
        }
        findViewById<View>(R.id.btn_appinfo).setOnClickListener { openAppInfo() }
        findViewById<View>(R.id.btn_pin).setOnClickListener { requestPin() }
    }

    override fun onResume() {
        super.onResume()
        refreshStatus()
        if (MediaSessions.isListenerEnabled(this)) {
            try {
                NotificationListenerService.requestRebind(ComponentName(this, MediaListenerService::class.java))
            } catch (e: Exception) {
                // ignore
            }
        }
        WidgetUpdater.updateAll(this)
    }

    private fun refreshStatus() {
        val on = MediaSessions.isListenerEnabled(this)
        val red = Color.parseColor("#D71921")
        badge.setText(if (on) R.string.badge_on else R.string.badge_off)
        badge.setTextColor(if (on) Color.BLACK else red)
        badge.background = GradientDrawable().apply {
            cornerRadius = 999f * resources.displayMetrics.density
            setColor(if (on) Color.WHITE else Color.parseColor("#26D71921"))
            setStroke((resources.displayMetrics.density).toInt().coerceAtLeast(1), if (on) Color.WHITE else red)
        }
    }

    private fun openAppInfo() {
        try {
            startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
            )
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, R.string.pin_unsupported, Toast.LENGTH_LONG).show()
        }
    }

    private fun requestPin() {
        val mgr = AppWidgetManager.getInstance(this)
        if (mgr.isRequestPinAppWidgetSupported) {
            mgr.requestPinAppWidget(ComponentName(this, MediaWidgetProvider::class.java), null, null)
        } else {
            Toast.makeText(this, R.string.pin_unsupported, Toast.LENGTH_LONG).show()
        }
    }
}
