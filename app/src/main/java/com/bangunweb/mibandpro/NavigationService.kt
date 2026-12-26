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
import android.os.HandlerThread
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import androidx.core.app.NotificationManagerCompat
import org.json.JSONArray
import org.osmdroid.util.GeoPoint
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class NavigationService : Service(), TextToSpeech.OnInitListener {
    private lateinit var lm: LocationManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private var steps: List<NavStep> = emptyList()
    private var points: List<GeoPoint> = emptyList()
    private var targetIdx = 1
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var arrived = false
    private var started = false
    private var lastNotify = 0L
    private var lastSummary = 0L
    private var mode = "Mobil"
    private var destLat = 0.0
    private var destLon = 0.0
    private var totalDist = 0.0
    private var totalDur = 0.0
    private var alertSeq = 0
    private var currentAlertId = 0
    private var postedAlertForIdx = -1
    private var offRouteSince = 0L
    private var lastRerouteAttempt = 0L
    private var rerouting = false
    private var offRouteFlag = false
    private val spokenTargets = mutableSetOf<Int>()

    private lateinit var watchRenderer: WatchMapRenderer
    private var watchThread: HandlerThread? = null
    private var watchHandler: Handler? = null
    private var lastWatchState: NavUiState? = null
    private var lastWatchKey = ""
    private var lastTurnKey = ""
    private var lastWatchStateAt = 0L
    private var lastFrameRequestAt = 0L
    private var watchRenderBusy = false
    private var watchSeq = 0
    private var watchFinalSent = false
    private var destroyed = false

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
        watchRenderer = WatchMapRenderer()
        val ht = HandlerThread("watch-map")
        ht.start()
        watchThread = ht
        watchHandler = Handler(ht.looper)
        VelaInterconnect.init(this)
        VelaInterconnect.onWatchReady = { onWatchReady() }
        VelaInterconnect.onFrameDone = { ok ->
            mainHandler.post {
                val s = lastWatchState
                if (ok && s != null && s.active && VelaInterconnect.isReady()) {
                    requestWatchFrame(s, force = false)
                }
            }
        }
        VelaInterconnect.refresh()
    }

    private fun onWatchReady() {
        lastWatchKey = ""
        val s = lastWatchState ?: NavState.state
        if (s.active) {
            pushWatch(s, force = true)
        } else {
            watchSeq += 1
            VelaInterconnect.sendState(s, watchSeq)
        }
    }

    private fun pushWatch(s: NavUiState, force: Boolean = false) {
        lastWatchState = s
        if (!VelaInterconnect.isReady()) return
        val now = SystemClock.uptimeMillis()
        val key = "${s.active}|${s.arrived}|${s.instruction}|${s.nextInstruction}|${s.offRoute}|" +
            "${(s.distToTurnM / 10f).toInt()}|${(s.remainingM / 10.0).toInt()}|${(s.remainingSec / 5.0).toInt()}"
        if (force || key != lastWatchKey || now - lastWatchStateAt >= 900L) {
            lastWatchKey = key
            lastWatchStateAt = now
            val turnKey = "${s.active}|${s.arrived}|${s.instruction}|${s.nextInstruction}"
            // Jam bergetar hanya saat instruksi belokan berubah, bukan setiap update jarak.
            if (force || turnKey != lastTurnKey) {
                lastTurnKey = turnKey
                watchSeq = (watchSeq + 1).coerceAtLeast(1)
            }
            VelaInterconnect.sendState(s, watchSeq)
        }
        if (s.active && (s.lat != 0.0 || s.lon != 0.0)) {
            requestWatchFrame(s, force)
        }
    }

    private fun requestWatchFrame(s: NavUiState, force: Boolean) {
        if (!VelaInterconnect.isReady() || !s.active) return
        val now = SystemClock.uptimeMillis()
        if (!force && now - lastFrameRequestAt < 950L) return
        if (watchRenderBusy) return
        val handler = watchHandler ?: return
        watchRenderBusy = true
        lastFrameRequestAt = now
        val snapshot = s
        handler.post {
            val jpeg = if (destroyed) null else try {
                watchRenderer.render(snapshot)
            } catch (e: Throwable) {
                null
            }
            mainHandler.post {
                watchRenderBusy = false
                if (!destroyed && jpeg != null && VelaInterconnect.isReady()) {
                    VelaInterconnect.sendFrame(jpeg)
                }
            }
        }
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

    private fun stopPi(): PendingIntent {
        return PendingIntent.getService(
            this, 10,
            Intent(this, NavigationService::class.java).setAction("STOP"),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "STOP") {
            stopNavigation()
            return START_NOT_STICKY
        }
        if (intent == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        steps = parseSteps(intent.getStringExtra("steps") ?: "[]")
        points = parsePoints(intent.getStringExtra("points") ?: "[]")
        totalDist = intent.getDoubleExtra("distance", 0.0)
        totalDur = intent.getDoubleExtra("duration", 0.0)
        mode = intent.getStringExtra("mode") ?: "Mobil"
        destLat = intent.getDoubleExtra("destLat", 0.0)
        destLon = intent.getDoubleExtra("destLon", 0.0)
        if (totalDist <= 0.0) totalDist = steps.sumOf { it.distanceM }
        targetIdx = 1
        arrived = false
        offRouteSince = 0L
        offRouteFlag = false
        rerouting = false
        currentAlertId = 0
        postedAlertForIdx = -1
        spokenTargets.clear()
        watchFinalSent = false
        lastWatchKey = ""
        lastTurnKey = ""
        VelaInterconnect.clearPendingFrames()
        val startText = if (steps.isNotEmpty()) "${Routes.arrowFor(steps[0].instruction)} ${steps[0].instruction} • ${fmtDist(totalDist)}" else "Menyiapkan rute..."
        startForeground(
            NOTIF_ID,
            Notif.navNotification(this, "Navigasi aktif", startText, stopPi())
        )
        val initial = NavUiState(
            active = true,
            instruction = steps.getOrNull(1)?.instruction ?: steps.getOrNull(0)?.instruction.orEmpty(),
            distToTurnM = 0f,
            nextInstruction = steps.getOrNull(2)?.instruction.orEmpty(),
            remainingM = totalDist,
            remainingSec = totalDur,
            mode = mode,
            steps = steps,
            targetIdx = targetIdx,
            points = points.map { it.latitude to it.longitude }
        )
        NavState.update(initial)
        pushWatch(initial, force = true)
        if (!started) {
            started = true
            startUpdates()
        } else {
            val last = LocationHelper.lastLocation(this)
            if (last != null) handleLocation(last)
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
                        instruction = o.optString("instruction", "Lanjut lurus"),
                        lat = o.optDouble("lat", 0.0),
                        lon = o.optDouble("lon", 0.0),
                        distanceM = o.optDouble("distance", 0.0)
                    )
                )
            }
        } catch (e: Exception) {
            // ignore
        }
        return out
    }

    private fun parsePoints(json: String): List<GeoPoint> {
        val out = mutableListOf<GeoPoint>()
        try {
            val arr = JSONArray(json)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                out.add(GeoPoint(o.optDouble("lat", 0.0), o.optDouble("lon", 0.0)))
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

    private fun stepLocation(s: NavStep): Location {
        return Location("step").apply {
            latitude = s.lat
            longitude = s.lon
        }
    }

    private fun fmtDist(m: Double): String {
        return if (m >= 1000.0) String.format(Locale.US, "%.1f km", m / 1000.0) else "${m.toInt()} m"
    }

    private fun fmtDistShort(m: Float): String {
        return if (m >= 1000f) String.format(Locale.US, "%.1f km", m / 1000f) else "${m.toInt()} m"
    }

    private fun handleLocation(loc: Location) {
        if (arrived || steps.isEmpty()) return
        // advance past reached maneuvers
        while (targetIdx < steps.size) {
            val dist = loc.distanceTo(stepLocation(steps[targetIdx]))
            if (dist < 28f) {
                targetIdx++
            } else {
                break
            }
        }
        if (targetIdx >= steps.size) {
            arrive()
            return
        }
        val target = steps[targetIdx]
        val dist = loc.distanceTo(stepLocation(target))

        // sisa jarak = jarak ke belokan berikutnya + total langkah setelahnya
        var rest = 0.0
        for (i in targetIdx until steps.size) rest += steps[i].distanceM
        val remaining = (dist + rest).coerceAtMost(if (totalDist > 0) totalDist else Double.MAX_VALUE)
        val frac = if (totalDist > 0) ((totalDist - remaining) / totalDist).coerceIn(0.0, 1.0) else 0.0
        val remainingSec = (totalDur * (1.0 - frac)).coerceAtLeast(0.0)
        val speedKmh = if (loc.hasSpeed()) loc.speed * 3.6f else 0f
        val nextInstruction = steps.getOrNull(targetIdx + 1)?.instruction ?: ""

        // deteksi keluar rute
        val offDist = distanceToRoute(loc.latitude, loc.longitude, points)
        val now = System.currentTimeMillis()
        if (points.size > 1 && offDist > 80.0) {
            if (offRouteSince == 0L) offRouteSince = now
            offRouteFlag = true
            if (now - offRouteSince > 7000 && now - lastRerouteAttempt > 12000 && !rerouting && destLat != 0.0) {
                reroute(loc)
            }
        } else {
            offRouteSince = 0L
            offRouteFlag = false
        }

        // ==== Notifikasi Mi Band ====
        val stop = stopPi()
        val distText = fmtDist(dist.toDouble())
        val body = if (nextInstruction.isNotEmpty()) "$distText • lalu: $nextInstruction" else distText
        val turnTitle = "${Routes.arrowFor(target.instruction)} ${target.instruction}"

        // Alert belokan baru (ID baru = Mi Band bergetar)
        if (postedAlertForIdx != targetIdx && (dist <= 350f || targetIdx == 1)) {
            if (currentAlertId != 0) NotificationManagerCompat.from(this).cancel(currentAlertId)
            alertSeq++
            currentAlertId = ALERT_BASE + (alertSeq % 60)
            postedAlertForIdx = targetIdx
            NotificationManagerCompat.from(this).notify(
                currentAlertId,
                Notif.turnAlert(this, turnTitle, body, stop, silentUpdate = false)
            )
            lastNotify = now
        } else if (postedAlertForIdx == targetIdx && now - lastNotify > 900) {
            lastNotify = now
            NotificationManagerCompat.from(this).notify(
                currentAlertId,
                Notif.turnAlert(this, turnTitle, body, stop, silentUpdate = true)
            )
        }

        // Ringkasan navigasi yang berjalan
        if (now - lastSummary > 2000) {
            lastSummary = now
            val eta = SimpleDateFormat("HH:mm", Locale.US).format(Date(now + (remainingSec * 1000).toLong()))
            val summary = "Sisa ${fmtDist(remaining)} • ETA $eta" + (if (offRouteFlag) " • di luar rute" else "")
            NotificationManagerCompat.from(this).notify(
                NOTIF_ID,
                Notif.navNotification(this, "Navigasi aktif • $turnTitle", summary, stop)
            )
        }

        // Suara
        if (dist < 180f && spokenTargets.add(targetIdx)) {
            speak("${target.instruction}. $distText.")
        }

        val newState = NavUiState(
            active = true,
            arrived = false,
            instruction = target.instruction,
            distToTurnM = dist,
            nextInstruction = nextInstruction,
            remainingM = remaining,
            remainingSec = remainingSec,
            speedKmh = speedKmh,
            lat = loc.latitude,
            lon = loc.longitude,
            offRoute = offRouteFlag,
            mode = mode,
            steps = steps,
            targetIdx = targetIdx,
            points = points.map { it.latitude to it.longitude }
        )
        NavState.update(newState)
        pushWatch(newState)
    }

    private fun reroute(loc: Location) {
        rerouting = true
        lastRerouteAttempt = System.currentTimeMillis()
        val fLat = loc.latitude
        val fLon = loc.longitude
        val dLat = destLat
        val dLon = destLon
        val m = mode
        Thread {
            try {
                val r = Routes.route(fLat, fLon, dLat, dLon, m)
                mainHandler.post {
                    if (r.steps.isNotEmpty()) {
                        steps = r.steps
                        points = r.points
                        totalDist = r.distanceM
                        totalDur = r.durationSec
                        targetIdx = 1
                        postedAlertForIdx = -1
                        offRouteSince = 0L
                        offRouteFlag = false
                        spokenTargets.clear()
                        speak("Rute disusun ulang")
                        val last = LocationHelper.lastLocation(this)
                        if (last != null) handleLocation(last)
                    }
                    rerouting = false
                }
            } catch (e: Exception) {
                mainHandler.post { rerouting = false }
            }
        }.start()
    }

    private fun arrive() {
        arrived = true
        val stop = stopPi()
        if (currentAlertId != 0) NotificationManagerCompat.from(this).cancel(currentAlertId)
        alertSeq++
        val alertId = ALERT_BASE + (alertSeq % 60)
        NotificationManagerCompat.from(this).notify(
            alertId,
            Notif.turnAlert(this, "⚑ Tiba di tujuan", "Perjalanan selesai. Hati-hati saat memarkir kendaraan.", stop, silentUpdate = false)
        )
        speak("Anda telah tiba di tujuan.")
        val finalState = NavUiState(
            active = false,
            arrived = true,
            instruction = "Tiba di tujuan",
            remainingM = 0.0,
            remainingSec = 0.0,
            mode = mode
        )
        NavState.update(finalState)
        lastWatchState = finalState
        watchFinalSent = true
        lastTurnKey = ""
        VelaInterconnect.clearPendingFrames()
        if (VelaInterconnect.isReady()) {
            watchSeq += 1
            VelaInterconnect.sendState(finalState, watchSeq)
        }
        try {
            lm.removeUpdates(listener)
        } catch (e: Exception) {
            // ignore
        }
        NotificationManagerCompat.from(this).cancel(NOTIF_ID)
        stopForeground(STOP_FOREGROUND_DETACH)
        stopSelf()
    }

    private fun stopNavigation() {
        try {
            lm.removeUpdates(listener)
        } catch (e: Exception) {
            // ignore
        }
        if (currentAlertId != 0) NotificationManagerCompat.from(this).cancel(currentAlertId)
        NotificationManagerCompat.from(this).cancel(NOTIF_ID)
        val finalState = NavUiState(active = false, arrived = false, mode = mode)
        NavState.update(finalState)
        lastWatchState = finalState
        watchFinalSent = true
        VelaInterconnect.clearPendingFrames()
        if (VelaInterconnect.isReady()) {
            watchSeq += 1
            VelaInterconnect.sendState(finalState, watchSeq)
        }
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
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
        destroyed = true
        started = false
        try {
            lm.removeUpdates(listener)
        } catch (e: Exception) {
            // ignore
        }
        if (!watchFinalSent && VelaInterconnect.isReady()) {
            watchSeq += 1
            VelaInterconnect.sendState(NavUiState(active = false, arrived = false, mode = mode), watchSeq)
        }
        VelaInterconnect.clearPendingFrames()
        VelaInterconnect.onWatchReady = null
        VelaInterconnect.onFrameDone = null
        try {
            watchThread?.quitSafely()
        } catch (e: Exception) {
            // ignore
        }
        watchThread = null
        watchHandler = null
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
        const val ALERT_BASE = 4300

        private fun distanceToSegment(lat: Double, lon: Double, aLat: Double, aLon: Double, bLat: Double, bLon: Double): Double {
            val kx = Math.cos(Math.toRadians(lat)) * 111320.0
            val ky = 110540.0
            val ax = (aLon - lon) * kx
            val ay = (aLat - lat) * ky
            val bx = (bLon - lon) * kx
            val by = (bLat - lat) * ky
            val dx = bx - ax
            val dy = by - ay
            val len2 = dx * dx + dy * dy
            val t = if (len2 == 0.0) 0.0 else ((-ax * dx - ay * dy) / len2).coerceIn(0.0, 1.0)
            val px = ax + dx * t
            val py = ay + dy * t
            return Math.hypot(px, py)
        }

        private fun distanceToRoute(lat: Double, lon: Double, pts: List<GeoPoint>): Double {
            if (pts.size < 2) return 0.0
            var best = Double.MAX_VALUE
            var i = 0
            while (i < pts.size - 1) {
                val d = distanceToSegment(lat, lon, pts[i].latitude, pts[i].longitude, pts[i + 1].latitude, pts[i + 1].longitude)
                if (d < best) best = d
                i++
            }
            return best
        }
    }
}
