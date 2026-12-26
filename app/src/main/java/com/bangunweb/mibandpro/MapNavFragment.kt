package com.bangunweb.mibandpro

import android.content.Intent
import android.graphics.Color as AColor
import android.graphics.Paint
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import org.json.JSONArray
import org.json.JSONObject
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.cachemanager.CacheManager
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import java.util.Locale

class MapNavFragment : Fragment() {
    private var map: MapView? = null
    private var mode = "Mobil"
    private var offline = false
    private var dest: GeoPoint? = null
    private var destName = "Tujuan"
    private var route: RouteResult? = null
    private lateinit var summaryTv: TextView
    private lateinit var searchEdit: EditText
    private lateinit var modeBtn: MaterialButton
    private lateinit var offlineBtn: MaterialButton
    private lateinit var startBtn: MaterialButton
    private val routeOverlays = mutableListOf<org.osmdroid.views.overlay.Overlay>()
    private var destMarker: Marker? = null
    private var meMarker: Marker? = null

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val ctx = requireContext()
        val root = FrameLayout(ctx)
        root.layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)

        val mv = MapView(ctx)
        mv.setTileSource(TileSourceFactory.MAPNIK)
        mv.setMultiTouchControls(true)
        mv.zoomController.setVisibility(CustomZoomButtonsController.Visibility.SHOW_AND_FADEOUT)
        mv.controller.setZoom(14.0)
        mv.controller.setCenter(GeoPoint(-6.200000, 106.816666))
        map = mv
        root.addView(mv, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        mv.overlays.add(
            MapEventsOverlay(object : MapEventsReceiver {
                override fun singleTapConfirmedHelper(p: GeoPoint): Boolean = false
                override fun longPressHelper(p: GeoPoint): Boolean {
                    setDest(p, "Titik di peta")
                    Toast.makeText(ctx, "Tujuan dipilih. Tekan Hitung Rute.", Toast.LENGTH_SHORT).show()
                    return true
                }
            })
        )

        // Top overlay: search + controls
        val topCard = MaterialCardView(ctx)
        topCard.radius = ctx.dp(16).toFloat()
        topCard.cardElevation = ctx.dp(4).toFloat()
        topCard.setCardBackgroundColor(ctx.getColor(R.color.surface))
        val topCol = LinearLayout(ctx)
        topCol.orientation = LinearLayout.VERTICAL
        topCol.setPadding(ctx.dp(10), ctx.dp(8), ctx.dp(10), ctx.dp(8))
        topCard.addView(topCol)

        val searchRow = LinearLayout(ctx)
        searchRow.orientation = LinearLayout.HORIZONTAL
        searchEdit = EditText(ctx)
        searchEdit.hint = "Cari tempat / alamat..."
        searchEdit.textSize = 14f
        searchEdit.setSingleLine(true)
        searchEdit.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        val searchBtn = ctx.button("Cari") { doSearch() }
        searchRow.addView(searchEdit)
        searchRow.addView(searchBtn)
        topCol.addView(searchRow)

        val ctrlRow = LinearLayout(ctx)
        ctrlRow.orientation = LinearLayout.HORIZONTAL
        modeBtn = ctx.button("Mode: Mobil") {
            mode = when (mode) {
                "Mobil" -> "Motor"
                "Motor" -> "Sepeda"
                "Sepeda" -> "Jalan"
                else -> "Mobil"
            }
            modeBtn.text = "Mode: $mode"
            route = null
        }
        modeBtn.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        offlineBtn = ctx.button("Offline: OFF") {
            offline = !offline
            offlineBtn.text = if (offline) "Offline: ON" else "Offline: OFF"
            mv.setUseDataConnection(!offline)
            Toast.makeText(
                ctx,
                if (offline) "Mode offline: peta hanya memakai area yang sudah diunduh."
                else "Mode online: peta memakai internet.",
                Toast.LENGTH_SHORT
            ).show()
        }
        offlineBtn.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        val dlBtn = ctx.button("Unduh Area") { chooseDownload() }
        dlBtn.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        ctrlRow.addView(modeBtn)
        ctrlRow.addView(offlineBtn)
        ctrlRow.addView(dlBtn)
        topCol.addView(ctrlRow)

        val tlp = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        tlp.setMargins(ctx.dp(10), ctx.dp(10), ctx.dp(10), 0)
        tlp.gravity = Gravity.TOP
        root.addView(topCard, tlp)

        // Bottom overlay: route summary + actions
        val bottomCard = MaterialCardView(ctx)
        bottomCard.radius = ctx.dp(16).toFloat()
        bottomCard.cardElevation = ctx.dp(4).toFloat()
        bottomCard.setCardBackgroundColor(ctx.getColor(R.color.surface))
        val bottomCol = LinearLayout(ctx)
        bottomCol.orientation = LinearLayout.VERTICAL
        bottomCol.setPadding(ctx.dp(12), ctx.dp(10), ctx.dp(12), ctx.dp(10))
        bottomCard.addView(bottomCol)
        summaryTv = ctx.label("Cari tempat atau tahan peta untuk memilih tujuan.", 13f, R.color.text_primary)
        bottomCol.addView(summaryTv)
        val btnRow = LinearLayout(ctx)
        btnRow.orientation = LinearLayout.HORIZONTAL
        val locBtn = ctx.button("Lokasi Saya") { goToMyLocation() }
        locBtn.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        val routeBtn = ctx.button("Hitung Rute", true) { computeRoute() }
        routeBtn.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        startBtn = ctx.button("Mulai Navigasi") { startNavigation() }
        startBtn.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        startBtn.isEnabled = false
        btnRow.addView(locBtn)
        btnRow.addView(routeBtn)
        btnRow.addView(startBtn)
        val blp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        blp.topMargin = ctx.dp(6)
        bottomCol.addView(btnRow, blp)

        val blp2 = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        blp2.setMargins(ctx.dp(10), 0, ctx.dp(10), ctx.dp(10))
        blp2.gravity = Gravity.BOTTOM
        root.addView(bottomCard, blp2)

        (activity as? MainActivity)?.requestBasicPermissions()
        return root
    }

    private fun hasInternet(): Boolean {
        val cm = requireContext().getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun setDest(p: GeoPoint, name: String) {
        dest = p
        destName = name
        val m = map ?: return
        destMarker?.let { m.overlays.remove(it) }
        val marker = Marker(m)
        marker.position = p
        marker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
        marker.title = name
        m.overlays.add(marker)
        destMarker = marker
        route = null
        startBtn.isEnabled = false
        m.invalidate()
    }

    private fun doSearch() {
        val q = searchEdit.text.toString().trim()
        if (q.isEmpty()) return
        if (!hasInternet()) {
            Toast.makeText(requireContext(), "Pencarian tempat butuh internet.", Toast.LENGTH_SHORT).show()
            return
        }
        summaryTv.text = "Mencari \"$q\"..."
        Thread {
            try {
                val results = Routes.search(q)
                activity?.runOnUiThread {
                    if (!isAdded) return@runOnUiThread
                    if (results.isEmpty()) {
                        summaryTv.text = "Tempat tidak ditemukan."
                        return@runOnUiThread
                    }
                    val names = results.map { it.name }.toTypedArray()
                    AlertDialog.Builder(requireContext())
                        .setTitle("Pilih hasil")
                        .setItems(names) { _, i ->
                            val r = results[i]
                            val p = GeoPoint(r.lat, r.lon)
                            setDest(p, r.name)
                            map?.controller?.animateTo(p, 16.0, 500L)
                            summaryTv.text = "Tujuan: ${r.name}\nTekan Hitung Rute."
                        }
                        .show()
                }
            } catch (e: Exception) {
                activity?.runOnUiThread {
                    if (isAdded) summaryTv.text = "Gagal mencari: ${e.message}"
                }
            }
        }.start()
    }

    private fun goToMyLocation() {
        val act = activity as? MainActivity
        if (act != null && !act.hasLocationPermission()) {
            act.requestBasicPermissions()
            Toast.makeText(requireContext(), "Izinkan akses lokasi lalu coba lagi.", Toast.LENGTH_SHORT).show()
            return
        }
        LocationHelper.requestOnce(requireContext()) { loc ->
            activity?.runOnUiThread {
                if (!isAdded) return@runOnUiThread
                if (loc == null) {
                    Toast.makeText(requireContext(), "Lokasi belum tersedia. Pastikan GPS aktif.", Toast.LENGTH_SHORT).show()
                    return@runOnUiThread
                }
                val p = GeoPoint(loc.latitude, loc.longitude)
                val m = map ?: return@runOnUiThread
                meMarker?.let { m.overlays.remove(it) }
                val marker = Marker(m)
                marker.position = p
                marker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                marker.title = "Lokasi saya"
                m.overlays.add(marker)
                meMarker = marker
                m.controller.animateTo(p, 16.0, 500L)
                m.invalidate()
            }
        }
    }

    private fun chooseDownload() {
        val ctx = requireContext()
        val options = arrayOf(
            "Zoom 12-14 (ringan, area luas)",
            "Zoom 12-15 (sedang)",
            "Zoom 13-16 (detail, agak besar)"
        )
        AlertDialog.Builder(ctx)
            .setTitle("Unduh peta offline area layar ini")
            .setItems(options) { _, which ->
                val (z0, z1) = when (which) {
                    0 -> 12 to 14
                    1 -> 12 to 15
                    else -> 13 to 16
                }
                val m = map ?: return@setItems
                if (m.boundingBox == null) {
                    Toast.makeText(ctx, "Peta belum siap, coba lagi.", Toast.LENGTH_SHORT).show()
                    return@setItems
                }
                Toast.makeText(ctx, "Mulai mengunduh peta area ini...", Toast.LENGTH_SHORT).show()
                try {
                    CacheManager(m).downloadAreaAsync(ctx, m.boundingBox, z0, z1)
                } catch (e: Exception) {
                    Toast.makeText(ctx, "Gagal unduh: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun clearRouteOverlays() {
        val m = map ?: return
        routeOverlays.forEach { m.overlays.remove(it) }
        routeOverlays.clear()
    }

    private fun computeRoute() {
        val ctx = requireContext()
        val target = dest
        if (target == null) {
            if (!loadSavedRoute()) {
                Toast.makeText(ctx, "Pilih tujuan dulu (cari tempat atau tahan peta).", Toast.LENGTH_SHORT).show()
            }
            return
        }
        if (!hasInternet()) {
            if (loadSavedRoute()) {
                Toast.makeText(ctx, "Internet tidak ada. Memakai rute terakhir yang tersimpan.", Toast.LENGTH_LONG).show()
            } else {
                Toast.makeText(ctx, "Menghitung rute butuh internet. Peta offline tetap bisa dilihat.", Toast.LENGTH_LONG).show()
            }
            return
        }
        val act = activity as? MainActivity
        if (act != null && !act.hasLocationPermission()) {
            act.requestBasicPermissions()
            Toast.makeText(ctx, "Izinkan akses lokasi untuk menentukan titik awal.", Toast.LENGTH_SHORT).show()
            return
        }
        summaryTv.text = "Menghitung rute ($mode)..."
        LocationHelper.requestOnce(ctx) { loc ->
            val startLat = loc?.latitude ?: map?.mapCenter?.latitude ?: return@requestOnce
            val startLon = loc?.longitude ?: map?.mapCenter?.longitude ?: return@requestOnce
            Thread {
                try {
                    val r = Routes.route(startLat, startLon, target.latitude, target.longitude, mode)
                    activity?.runOnUiThread {
                        if (!isAdded) return@runOnUiThread
                        route = r
                        Prefs.setLastRoute(ctx, routeToJson(r, target.latitude, target.longitude, destName))
                        drawRoute(r, GeoPoint(startLat, startLon))
                        val km = r.distanceM / 1000.0
                        val mins = (r.durationSec / 60).toInt()
                        val next = r.steps.getOrNull(1)?.instruction ?: r.steps.getOrNull(0)?.instruction ?: ""
                        summaryTv.text = String.format(
                            Locale.US,
                            "Rute %s: %.1f km • %d mnt\nLangkah pertama: %s\nTekan Mulai Navigasi untuk peta langsung dan panduan di Mi Band.",
                            mode, km, mins, next
                        )
                        startBtn.isEnabled = true
                    }
                } catch (e: Exception) {
                    activity?.runOnUiThread {
                        if (isAdded) summaryTv.text = "Gagal menghitung rute: ${e.message}"
                    }
                }
            }.start()
        }
    }

    private fun drawRoute(r: RouteResult, start: GeoPoint) {
        val m = map ?: return
        clearRouteOverlays()
        val line = Polyline(m)
        line.setPoints(r.points)
        line.outlinePaint.color = requireContext().getColor(R.color.primary)
        line.outlinePaint.strokeWidth = requireContext().dp(6).toFloat()
        line.outlinePaint.strokeCap = Paint.Cap.ROUND
        line.outlinePaint.strokeJoin = Paint.Join.ROUND
        m.overlays.add(line)
        routeOverlays.add(line)
        if (r.steps.isNotEmpty()) {
            val first = r.steps.first()
            val marker = Marker(m)
            marker.position = GeoPoint(first.lat, first.lon)
            marker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
            marker.title = "Awal"
            m.overlays.add(marker)
            routeOverlays.add(marker)
        }
        val all = r.points
        if (all.isNotEmpty()) {
            m.controller.animateTo(all.first(), 14.5, 500L)
        }
        m.invalidate()
    }

    private fun routeToJson(r: RouteResult, dLat: Double, dLon: Double, dName: String): String {
        val steps = JSONArray()
        r.steps.forEach { s ->
            steps.put(
                JSONObject()
                    .put("instruction", s.instruction)
                    .put("lat", s.lat)
                    .put("lon", s.lon)
                    .put("distance", s.distanceM)
            )
        }
        val pts = JSONArray()
        r.points.forEach { p ->
            pts.put(JSONObject().put("lat", p.latitude).put("lon", p.longitude))
        }
        return JSONObject()
            .put("steps", steps)
            .put("points", pts)
            .put("distance", r.distanceM)
            .put("duration", r.durationSec)
            .put("mode", mode)
            .put("destLat", dLat)
            .put("destLon", dLon)
            .put("destName", dName)
            .toString()
    }

    private fun loadSavedRoute(): Boolean {
        val ctx = requireContext()
        val raw = Prefs.lastRoute(ctx)
        if (raw.isBlank()) return false
        return try {
            val o = JSONObject(raw)
            val stepsArr = o.optJSONArray("steps") ?: JSONArray()
            val st = mutableListOf<NavStep>()
            for (i in 0 until stepsArr.length()) {
                val so = stepsArr.getJSONObject(i)
                st.add(
                    NavStep(
                        so.optString("instruction"),
                        so.optDouble("lat", 0.0),
                        so.optDouble("lon", 0.0),
                        so.optDouble("distance", 0.0)
                    )
                )
            }
            val ptsArr = o.optJSONArray("points") ?: JSONArray()
            val pts = mutableListOf<GeoPoint>()
            for (i in 0 until ptsArr.length()) {
                val po = ptsArr.getJSONObject(i)
                pts.add(GeoPoint(po.optDouble("lat", 0.0), po.optDouble("lon", 0.0)))
            }
            if (st.isEmpty() || pts.size < 2) return false
            val r = RouteResult(pts, st, o.optDouble("distance", 0.0), o.optDouble("duration", 0.0))
            route = r
            mode = o.optString("mode", mode)
            modeBtn.text = "Mode: $mode"
            val dLat = o.optDouble("destLat", 0.0)
            val dLon = o.optDouble("destLon", 0.0)
            val dName = o.optString("destName", "Tujuan")
            if (dLat != 0.0 || dLon != 0.0) {
                dest = GeoPoint(dLat, dLon)
                destName = dName
                map?.let { m ->
                    destMarker?.let { m.overlays.remove(it) }
                    val marker = Marker(m)
                    marker.position = GeoPoint(dLat, dLon)
                    marker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                    marker.title = dName
                    m.overlays.add(marker)
                    destMarker = marker
                }
            }
            drawRoute(r, r.points.first())
            startBtn.isEnabled = true
            val km = r.distanceM / 1000.0
            val mins = (r.durationSec / 60).toInt()
            summaryTv.text = String.format(
                Locale.US,
                "Rute tersimpan (offline): %.1f km • %d mnt\nKe %s\nTekan Mulai Navigasi.",
                km, mins, destName
            )
            true
        } catch (e: Exception) {
            false
        }
    }

    private fun startNavigation() {
        val r = route ?: return
        val ctx = requireContext()
        val steps = JSONArray()
        r.steps.forEach { s ->
            val o = JSONObject()
            o.put("instruction", s.instruction)
            o.put("lat", s.lat)
            o.put("lon", s.lon)
            o.put("distance", s.distanceM)
            steps.put(o)
        }
        val pts = JSONArray()
        r.points.forEach { p ->
            pts.put(JSONObject().put("lat", p.latitude).put("lon", p.longitude))
        }
        val dLat = dest?.latitude ?: 0.0
        val dLon = dest?.longitude ?: 0.0
        Prefs.setLastRoute(ctx, routeToJson(r, dLat, dLon, destName))
        val i = Intent(ctx, NavigationService::class.java)
        i.putExtra("steps", steps.toString())
        i.putExtra("points", pts.toString())
        i.putExtra("distance", r.distanceM)
        i.putExtra("duration", r.durationSec)
        i.putExtra("mode", mode)
        i.putExtra("destLat", dLat)
        i.putExtra("destLon", dLon)
        ContextCompat.startForegroundService(ctx, i)
        Toast.makeText(ctx, "Navigasi dimulai. Panduan belokan tampil di Mi Band.", Toast.LENGTH_LONG).show()
        startActivity(Intent(ctx, NavActivity::class.java))
    }

    override fun onResume() {
        super.onResume()
        map?.onResume()
    }

    override fun onPause() {
        super.onPause()
        map?.onPause()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        map?.onDetach()
        map = null
    }
}
