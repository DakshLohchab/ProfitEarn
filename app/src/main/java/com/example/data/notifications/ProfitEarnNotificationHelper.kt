package com.example.data.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

object ProfitEarnNotificationHelper {
    private const val TAG = "ProfitEarnNotify"

    const val CHANNEL_IPO_ALERTS = "profitearn_ipo_alerts"
    const val CHANNEL_FII_ALERTS = "profitearn_fii_alerts"

    const val EXTRA_TARGET_TAB = "profitearn_target_tab"
    const val EXTRA_TARGET_IPO = "profitearn_target_ipo"

    const val TAB_IPO_HUB = "ipo_hub"
    const val TAB_FII_RADAR = "fii_radar"

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }
    }

    fun ensureChannelsCreated(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        val ipoChannel = NotificationChannel(
            CHANNEL_IPO_ALERTS,
            "IPO Open & Close Alerts",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Alerts when watched or live Indian IPOs open for bidding, open tomorrow, or close today."
        }

        val fiiChannel = NotificationChannel(
            CHANNEL_FII_ALERTS,
            "FII / DII Market Flow Alerts",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Alerts when provisional NSE FII/FPI and DII cash flow figures cross your threshold."
        }

        manager.createNotificationChannel(ipoChannel)
        manager.createNotificationChannel(fiiChannel)
    }

    fun showIpoAlert(
        context: Context,
        notificationId: Int,
        title: String,
        body: String,
        ipoName: String
    ): Boolean {
        return postNotification(
            context = context,
            channelId = CHANNEL_IPO_ALERTS,
            notificationId = notificationId,
            title = title,
            body = body,
            targetTab = TAB_IPO_HUB,
            targetIpoName = ipoName,
            priority = NotificationCompat.PRIORITY_HIGH
        )
    }

    fun showFiiFlowAlert(
        context: Context,
        notificationId: Int,
        title: String,
        body: String
    ): Boolean {
        return postNotification(
            context = context,
            channelId = CHANNEL_FII_ALERTS,
            notificationId = notificationId,
            title = title,
            body = body,
            targetTab = TAB_FII_RADAR,
            targetIpoName = "",
            priority = NotificationCompat.PRIORITY_DEFAULT
        )
    }

    private fun postNotification(
        context: Context,
        channelId: String,
        notificationId: Int,
        title: String,
        body: String,
        targetTab: String,
        targetIpoName: String,
        priority: Int
    ): Boolean {
        ensureChannelsCreated(context)
        if (!hasNotificationPermission(context)) {
            Log.d(TAG, "Skipping system notification (POST_NOTIFICATIONS not granted): $title")
            return false
        }

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_TARGET_TAB, targetTab)
            if (targetIpoName.isNotBlank()) {
                putExtra(EXTRA_TARGET_IPO, targetIpoName)
            }
        }

        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification_profitearn)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(priority)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        return try {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
            true
        } catch (se: SecurityException) {
            Log.w(TAG, "SecurityException posting notification: ${se.message}")
            false
        }
    }
}
