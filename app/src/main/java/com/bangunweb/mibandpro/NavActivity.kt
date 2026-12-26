package com.bangunweb.mibandpro

import android.content.Intent
import android.graphics.Paint
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class NavActivity : AppCompatActivity() {
    private var map: MapView? = null
    private lateinit var arrowTv: TextView
    private lateinit var instrTv: TextView
    private lateinit var distTv: TextView
    private lateinit var nextTv: TextView
    private lateinit var infoTv: TextView
    private lateinit var stopBtn: MaterialButton
    private var meMarker: Marker? = null
    private var routeLine: Polyline? = null
    private var routeKey = ""
    private var follow = true

    private val listener: (NavUiState) -> Unit = { s -> render(s) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(buildUi())
    }

    private fun buildUi(): FrameLayout {
        val ctx = this
        val root = FrameLayout(ctx)
        root.layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)

        val mv = MapView(ctx)
        mv.setTileSource(TileSourceFactory.MAPNIK)
        mv.setMultiTouchControls(true)
        mv.zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
        mv.controller.setZoom(16.5)
        mv.controller.setCenter(GeoPoint(-6.2, 106.816666))
        map = mv
        root.addView(mv, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        // ===== Kartu atas: petunjuk belokan =====
        val topCard = MaterialCardView(ctx)
        topCard.radius = ctx.dp(18).toFloat()
        topCard.cardElevation = ctx.dp(4).toFloat()
        topCard.setCardBackgroundColor(ctx.getColor(R.color.surface))
        val topCol = LinearLayout(ctx)
        topCol.orientation = LinearLayout.VERTICAL
        topCol.setPadding(ctx.dp(14), ctx.dp(12), ctx.dp(14), ctx.dp(12))
        topCard.addView(topCol)

        val row = LinearLayout(ctx)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        arrowTv = ctx.label("↑", 40f, R.color.primary, true)
        arrowTv.gravity = Gravity.CENTER
        arrowTv.layoutParams = LinearLayout.LayoutParams(ctx.dp(64), ViewGroup.LayoutParams.WRAP_CONTENT)
        row.addView(arrowTv)
        val col = LinearLayout(ctx)
        col.orientation = LinearLayout.VERTICAL
        col.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        instrTv = ctx.title("Menyiapkan navigasi...", 18f)
        col.addView(instrTv)
        distTv = ctx.label("", 24f, R.color.primary_dark, true)
        col.addView(distTv)
        row.addView(col)
        topCol.addView(row)

        nextTv = ctx.label("", 13f, R.color.text_secondary)
        nextTv.setPadding(0, ctx.dp(6), 0, 0)
        topCol.addView(nextTv)

        val tlp = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        tlp.setMargins(ctx.dp(10), ctx.dp(10), ctx.dp(10), 0)
        tlp.gravity = Gravity.TOP
        root.addView(topCard, tlp)

        // ===== Kartu bawah: info perjalanan =====
        val botCard = MaterialCardView(ctx)
        botCard.radius = ctx.dp(18).toFloat()
        botCard.cardElevation = ctx.dp(4).toFloat()
        botCard.setCardBackgroundColor(ctx.getColor(R.color.surface))
        val botCol = LinearLayout(ctx)
        botCol.orientation = LinearLayout.VERTICAL
        botCol.setPadding(ctx.dp(14), ctx.dp(12), ctx.dp(14), ctx.dp(12))
        botCard.addView(botCol)

        infoTv = ctx.label("", 15f, R.color.text_primary, true)
        botCol.addView(infoTv)

        val btnRow = LinearLayout(ctx)
        btnRow.orientation = LinearLayout.HORIZONTAL
        val b0 = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        val recBtn = ctx.button("Ikuti Posisi", false) {
            follow = true
            val s = NavState.state
            if (s.lat != 0.0) map?.controller?.setCenter(GeoPoint(s.lat, s.lon))
        }
        recBtn.layoutParams = b0
        val b1 = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        b1.leftMargin = ctx.dp(8)
        stopBtn = ctx.button("Hentikan", true) { onStopClicked() }
        stopBtn.layoutParams = b1
        btnRow.addView(recBtn)
        btnRow.addView(stopBtn)
        val brlp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        brlp.topMargin = ctx.dp(10)
        botCol.addView(btnRow, brlp)

        val blp = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        blp.setMargins(ctx.dp(10), 0, ctx.dp(10), ctx.dp(10))
        blp.gravity = Gravity.BOTTOM
        root.addView(botCard, blp)

        return root
    }

    private fun onStopClicked() {
        val s = NavState.state
        if (s.active) {
            startService(Intent(this, NavigationService::class.java).setAction("STOP"))
        }
        finish()
    }

    private fun fmtDist(m: Double): String {
        return if (m >= 1000.0) String.format(Locale.US, "%.1f km", m / 1000.0) else "${m.toInt()} m"
    }

    private fun fmtDistShort(m: Float): String {
        return if (m >= 1000f) String.format(Locale.US, "%.1f km", m / 1000f) else "${m.toInt()} m"
    }

    private fun render(s: NavUiState) {
        val mv = map ?: return
        if (s.arrived) {
            arrowTv.text = "TIBA"
            arrowTv.textSize = 16f
            instrTv.text = "Tiba di tujuan"
            distTv.text = ""
            nextTv.text = "Perjalanan selesai. Hati-hati saat memarkir kendaraan."
            infoTv.text = "Terima kasih sudah memakai MiBand Pro."
            stopBtn.text = "Tutup"
            return
        }
        arrowTv.textSize = 40f
        arrowTv.text = Routes.arrowFor(s.instruction)
        if (!s.active) {
            instrTv.text = "Navigasi tidak aktif"
            distTv.text = ""
            nextTv.text = "Mulai lagi dari tab Peta."
            infoTv.text = "Tidak ada perjalanan yang sedang berjalan."
            stopBtn.text = "Tutup"
            return
        }
        instrTv.text = s.instruction.ifBlank { "Lanjut lurus" }
        distTv.text = fmtDistShort(s.distToTurnM)
        nextTv.text = if (s.nextInstruction.isNotBlank()) "Lalu: ${s.nextInstruction}" else "Ikuti rute di peta."
        val eta = SimpleDateFormat("HH:mm", Locale.US).format(Date(System.currentTimeMillis() + (s.remainingSec * 1000).toLong()))
        val parts = mutableListOf<String>()
        parts.add("Sisa ${fmtDist(s.remainingM)}")
        parts.add("Tiba $eta")
        if (s.speedKmh > 1f) parts.add(String.format(Locale.US, "%.0f km/j", s.speedKmh))
        if (s.offRoute) parts.add("Di luar rute, menyusun ulang...")
        infoTv.text = parts.joinToString(" • ")
        stopBtn.text = "Hentikan"

        // Rute di peta
        val key = "${s.steps.size}-${s.points.size}-${s.points.firstOrNull()}-${s.points.lastOrNull()}"
        if (key != routeKey && s.points.size > 1) {
            routeKey = key
            routeLine?.let { mv.overlays.remove(it) }
            val line = Polyline(mv)
            line.setPoints(s.points.map { GeoPoint(it.first, it.second) })
            line.outlinePaint.color = getColor(R.color.primary)
            line.outlinePaint.strokeWidth = dp(8).toFloat()
            line.outlinePaint.strokeCap = Paint.Cap.ROUND
            line.outlinePaint.strokeJoin = Paint.Join.ROUND
            mv.overlays.add(0, line)
            routeLine = line
            follow = true
        }

        // Posisi saya
        if (s.lat != 0.0 || s.lon != 0.0) {
            val p = GeoPoint(s.lat, s.lon)
            var marker = meMarker
            if (marker == null) {
                marker = Marker(mv)
                marker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                marker.icon = ContextCompat.getDrawable(this, android.R.drawable.ic_menu_mylocation)
                marker.title = "Posisi saya"
                mv.overlays.add(marker)
                meMarker = marker
            }
            marker.position = p
            if (follow) {
                mv.controller.setCenter(p)
            }
        }
        mv.invalidate()
    }

    override fun onResume() {
        super.onResume()
        map?.onResume()
        NavState.addListener(listener)
    }

    override fun onPause() {
        super.onPause()
        NavState.removeListener(listener)
        map?.onPause()
    }

    override fun onDestroy() {
        super.onDestroy()
        NavState.removeListener(listener)
        map?.onDetach()
        map = null
    }
}
