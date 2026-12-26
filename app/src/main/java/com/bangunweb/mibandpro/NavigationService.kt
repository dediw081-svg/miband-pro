package com.bangunweb.mibandpro

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.IBinder
import android.speech.tts.TextToSpeech
import androidx.core.app.NotificationManagerCompat
import org.json.JSONArray
import java.util.Locale

class NavigationService : Service(), TextToSpeech.OnInitListener {
    private lateinit var lm: LocationManager
    private var steps: List<NavStep> = emptyList()
    private var targetIdx = 1
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var arrived = false
    private var started = false
    private var lastNotify = 0L
    private var mode = "Mobil"
    private val spokenTargets = mutableSetOf<Int>()

    private val listener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            handleLocation(location)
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
        tts = TextToSpeech(this, this)
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            try {
                tts?.language = Locale("id", "ID")
                ttsReady = true
            } catch (e: Exception) {
                ttsReady = false
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "STOP") {
            stopSelf()
            return START_NOT_STICKY
        }
        if (intent == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        steps = parseSteps(intent.getStringExtra("steps") ?: "[]")
        mode = intent.getStringExtra("mode") ?: "Mobil"
        targetIdx = 1
        arrived = false
        spokenTargets.clear()
        val stopPi = PendingIntent.getService(
            this, 10,
            Intent(this, NavigationService::class.java).setAction("STOP"),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        startForeground(
            NOTIF_ID,
            Notif.navNotification(this, "Navigasi aktif", "Menunggu sinyal GPS...", stopPi)
        )
        if (!started) {
            started = true
            startUpdates()
        }
        return START_NOT_STICKY
    }

    private fun parseSteps(json: String): List<NavStep> {
        val out = mutableListOf<NavStep>()
        try {
            val arr = JSONArray(json)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                out.add(
                    NavStep(
                        o.optString("instruction", "Lanjut lurus"),
                        o.optDouble("lat", 0.0),
                        o.optDouble("lon", 0.0)
                    )
                )
            }
        } catch (e: Exception) {
            // ignore
        }
        return out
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
        val last = LocationHelper.lastLocation(this)
        if (last != null) handleLocation(last)
    }

    private fun targetLocation(s: NavStep): Location {
        return Location("step").apply {
            latitude = s.lat
            longitude = s.lon
        }
    }

    private fun handleLocation(loc: Location) {
        if (arrived || steps.isEmpty()) return
        // advance past reached maneuvers
        while (targetIdx < steps.size) {
            val dist = loc.distanceTo(targetLocation(steps[targetIdx]))
            if (dist < 28f) {
                targetIdx++
            } else {
                break
            }
        }
        val stopPi = PendingIntent.getService(
            this, 10,
            Intent(this, NavigationService::class.java).setAction("STOP"),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        if (targetIdx >= steps.size) {
            arrived = true
            val done = Notif.navNotification(this, "Tiba di tujuan", "Perjalanan selesai. Hati-hati saat memarkir kendaraan.", stopPi)
            NotificationManagerCompat.from(this).notify(NOTIF_ID, done)
            speak("Anda telah tiba di tujuan.")
            try {
                lm.removeUpdates(listener)
            } catch (e: Exception) {
                // ignore
            }
            stopForeground(STOP_FOREGROUND_DETACH)
            stopSelf()
            return
        }
        val target = steps[targetIdx]
        val dist = loc.distanceTo(targetLocation(target))
        val arrow = Routes.arrowFor(target.instruction)
        val distText = if (dist >= 1000f) String.format(Locale.US, "%.1f km", dist / 1000f) else "${dist.toInt()} m"
        val nextText = steps.getOrNull(targetIdx + 1)?.let { "Lalu: ${it.instruction}" } ?: ""
        val title = "$arrow ${target.instruction}"
        val cleanText = "$distText" + if (nextText.isNotEmpty()) "\n$nextText" else ""

        val now = System.currentTimeMillis()
        if (now - lastNotify > 900) {
            lastNotify = now
            val n = Notif.navNotification(this, title, cleanText, stopPi)
            NotificationManagerCompat.from(this).notify(NOTIF_ID, n)
        }
        if (dist < 180f && spokenTargets.add(targetIdx)) {
            speak("${target.instruction}. $distText.")
        }
    }

    private fun speak(text: String) {
        if (!ttsReady) return
        try {
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "nav")
        } catch (e: Exception) {
            // ignore
        }
    }

    override fun onDestroy() {
        try {
            lm.removeUpdates(listener)
        } catch (e: Exception) {
            // ignore
        }
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (e: Exception) {
            // ignore
        }
        super.onDestroy()
    }

    companion object {
        const val NOTIF_ID = 4201
    }
}
