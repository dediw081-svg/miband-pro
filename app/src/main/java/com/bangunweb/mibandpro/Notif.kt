package com.bangunweb.mibandpro

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat

object Notif {
    const val CH_BAND = "band"
    const val CH_NAV = "nav"
    const val CH_REC = "rec"
    const val CH_TURN = "turn"

    fun ensureChannels(ctx: Context) {
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(
                NotificationChannel(CH_BAND, "Notifikasi ke Mi Band", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Pengingat dan notifikasi yang diteruskan ke Mi Band"
                }
            )
            nm.createNotificationChannel(
                NotificationChannel(CH_NAV, "Navigasi aktif", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "Status navigasi yang sedang berjalan"
                    setSound(null, null)
                    enableVibration(false)
                }
            )
            nm.createNotificationChannel(
                NotificationChannel(CH_TURN, "Petunjuk belokan", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Petunjuk belokan yang tampil di Mi Band dan bergetar"
                    setSound(null, null)
                    enableVibration(true)
                    vibrationPattern = longArrayOf(0, 450, 180, 450)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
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

    fun navIntent(ctx: Context): PendingIntent {
        return PendingIntent.getActivity(
            ctx, 11,
            Intent(ctx, NavActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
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
        NotificationManagerCompat.from(ctx).notify(id, n)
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
            .setContentIntent(navIntent(ctx))
        if (stopIntent != null) {
            b.addAction(0, "Hentikan", stopIntent)
        }
        return b.build()
    }

    fun turnAlert(ctx: Context, title: String, text: String, stopIntent: PendingIntent?, silentUpdate: Boolean): Notification {
        ensureChannels(ctx)
        val b = NotificationCompat.Builder(ctx, CH_TURN)
            .setSmallIcon(android.R.drawable.ic_menu_directions)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_NAVIGATION)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(false)
            .setOnlyAlertOnce(silentUpdate)
            .setContentIntent(navIntent(ctx))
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
