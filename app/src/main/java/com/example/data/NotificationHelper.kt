package com.example.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

object NotificationHelper {
    private const val CHANNEL_OTP = "satyam_otp_alerts"
    private const val CHANNEL_MESSAGES = "satyam_messages"
    private const val CHANNEL_ALERTS = "satyam_account_alerts"

    fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val otpChannel = NotificationChannel(
                CHANNEL_OTP,
                "OTP Verification Codes",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Instant heads-up OTP verification codes for Satyam-Chating"
                enableVibration(true)
            }
            val msgChannel = NotificationChannel(
                CHANNEL_MESSAGES,
                "Messages & Contacts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Incoming chat messages and new contact alerts"
            }
            val alertChannel = NotificationChannel(
                CHANNEL_ALERTS,
                "Account Notifications",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Security and important Satyam-Chating account alerts"
            }
            manager.createNotificationChannel(otpChannel)
            manager.createNotificationChannel(msgChannel)
            manager.createNotificationChannel(alertChannel)
        }
    }

    fun showOtpNotification(
        context: Context,
        phone: String,
        otpCode: String
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            9001,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_OTP)
            .setSmallIcon(R.mipmap.ic_launcher_round)
            .setContentTitle("Satyam-Chating OTP: $otpCode")
            .setContentText("Your verification code for $phone is $otpCode. Valid for 5 minutes. Do not share it.")
            .setStyle(
                NotificationCompat.BigTextStyle().bigText(
                    "Your Satyam-Chating verification code for $phone is $otpCode.\nValid for 5 minutes. Never share this OTP with anyone."
                )
            )
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(9001, notification)
        }
    }

    fun showNotification(
        context: Context,
        notificationId: Int,
        title: String,
        body: String,
        isAccountAlert: Boolean = false
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val channel = if (isAccountAlert) CHANNEL_ALERTS else CHANNEL_MESSAGES
        val notification = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.mipmap.ic_launcher_round)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(if (isAccountAlert) NotificationCompat.PRIORITY_DEFAULT else NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
        }
    }
}
