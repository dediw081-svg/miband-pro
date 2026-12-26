package com.bangunweb.mibandpro

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat

object Notif {
    const val CH_BAND = "band"
    const val CH_NAV = "nav"
    const val CH_REC = "rec"

    fun ensureChannels(ctx: Context) {
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(
                NotificationChannel(CH_BAND, "Notifikasi ke Mi Band", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Pengingat dan notifikasi yang diteruskan ke Mi Band"
                }
            )
            nm.createNotificationChannel(
                NotificationChannel(CH_NAV, "Navigasi", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "Petunjuk belokan saat navigasi aktif"
                    setSound(null, null)
                    enableVibration(false)
                }
            )
            nm.createNotificationChannel(
                NotificationChannel(CH_REC, "Rekam Latihan", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "Status latihan GPS yang sedang direkam"
                    setSound(null, null)
                }
            )
        }
    }

    fun postBandNotification(ctx: Context, id: Int, title: String, text: String) {
        ensureChannels(ctx)
        val pi = PendingIntent.getActivity(
            ctx, 0, Intent(ctx, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val n = NotificationCompat.Builder(ctx, CH_BAND)
            .setSmallIcon(android.R.drawable.ic_dialog_map)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(id, n)
    }

    fun navNotification(ctx: Context, title: String, text: String, stopIntent: PendingIntent?): Notification {
        ensureChannels(ctx)
        val b = NotificationCompat.Builder(ctx, CH_NAV)
            .setSmallIcon(android.R.drawable.ic_menu_directions)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_NAVIGATION)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        if (stopIntent != null) {
            b.addAction(0, "Hentikan", stopIntent)
        }
        return b.build()
    }

    fun recordNotification(ctx: Context, title: String, text: String, stopIntent: PendingIntent?): Notification {
        ensureChannels(ctx)
        val b = NotificationCompat.Builder(ctx, CH_REC)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setSilent(true)
        if (stopIntent != null) b.addAction(0, "Selesai", stopIntent)
        return b.build()
    }
}
