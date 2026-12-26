package com.bangunweb.mibandpro

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationManagerCompat
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

class RecordService : Service() {
    private lateinit var lm: LocationManager
    private var modeName = "Lari"
    private var startMs = 0L
    private var distanceM = 0f
    private var lastLoc: Location? = null
    private var speedMs = 0f
    private val points = JSONArray()
    private val handler = Handler(Looper.getMainLooper())
    private var running = false

    private val ticker = object : Runnable {
        override fun run() {
            if (!running) return
            val sec = ((System.currentTimeMillis() - startMs) / 1000).toInt()
            val km = distanceM / 1000f
            onUpdate?.invoke(km, sec, speedMs * 3.6f, points.length())
            val stopPi = PendingIntent.getService(
                this@RecordService, 20,
                Intent(this@RecordService, RecordService::class.java).setAction("STOP"),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val text = String.format(Locale.US, "%.2f km • %02d:%02d • %.1f km/j", km, sec / 60, sec % 60, speedMs * 3.6f)
            NotificationManagerCompat.from(this@RecordService).notify(
                NOTIF_ID,
                Notif.recordNotification(this@RecordService, "Merekam $modeName", text, stopPi)
            )
            handler.postDelayed(this, 1000)
        }
    }

    private val listener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            if (!running) return
            val prev = lastLoc
            if (prev != null) {
                val d = prev.distanceTo(location)
                if (d > 0.5f && location.accuracy < 60f) {
                    distanceM += d
                    speedMs = if (location.hasSpeed() && location.speed > 0f) location.speed else (d / maxOf(1f, (location.time - prev.time) / 1000f))
                }
            }
            lastLoc = location
            if (location.accuracy < 60f) {
                points.put(JSONObject().put("lat", location.latitude).put("lon", location.longitude).put("t", location.time))
            }
        }
        override fun onProviderEnabled(provider: String) {}
        override fun onProviderDisabled(provider: String) {}
        @Deprecated("Deprecated in Java")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
    }

    override fun onCreate() {
        super.onCreate()
        Notif.ensureChannels(this)
        lm = getSystemService(LOCATION_SERVICE) as LocationManager
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "STOP") {
            finishRecording()
            return START_NOT_STICKY
        }
        if (intent == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        modeName = intent.getStringExtra("mode") ?: "Lari"
        startMs = System.currentTimeMillis()
        distanceM = 0f
        lastLoc = null
        speedMs = 0f
        points.length()
        while (points.length() > 0) points.remove(0)
        running = true
        active = true
        val stopPi = PendingIntent.getService(
            this, 20,
            Intent(this, RecordService::class.java).setAction("STOP"),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        startForeground(
            NOTIF_ID,
            Notif.recordNotification(this, "Merekam $modeName", "Mencari sinyal GPS...", stopPi)
        )
        startUpdates()
        handler.post(ticker)
        return START_NOT_STICKY
    }

    @SuppressLint("MissingPermission")
    private fun startUpdates() {
        if (!LocationHelper.hasPermission(this)) {
            stopSelf()
            return
        }
        try {
            if (lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 2f, listener)
            }
            if (lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                lm.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 2000L, 5f, listener)
            }
        } catch (e: Exception) {
            // ignore
        }
    }

    private fun finishRecording() {
        if (!running) {
            stopSelf()
            return
        }
        running = false
        active = false
        handler.removeCallbacks(ticker)
        try {
            lm.removeUpdates(listener)
        } catch (e: Exception) {
            // ignore
        }
        val sec = ((System.currentTimeMillis() - startMs) / 1000).toInt()
        val km = distanceM / 1000f
        if (distanceM > 20f) {
            try {
                val arr = JSONArray(Prefs.works(this))
                val o = JSONObject()
                o.put("name", modeName)
                o.put("start", startMs)
                o.put("durationSec", sec)
                o.put("km", km.toDouble())
                o.put("points", points)
                arr.put(o)
                Prefs.setWorks(this, arr.toString())
            } catch (e: Exception) {
                // ignore
            }
        }
        onUpdate?.invoke(km, sec, 0f, points.length())
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        running = false
        active = false
        handler.removeCallbacks(ticker)
        try {
            lm.removeUpdates(listener)
        } catch (e: Exception) {
            // ignore
        }
        super.onDestroy()
    }

    companion object {
        const val NOTIF_ID = 4202
        @Volatile var active = false
        @Volatile var onUpdate: ((km: Float, sec: Int, speedKmh: Float, points: Int) -> Unit)? = null
    }
}
