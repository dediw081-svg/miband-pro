package com.bangunweb.mibandpro

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.google.android.material.button.MaterialButton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ActivityFragment : Fragment() {
    private var recording = false
    private lateinit var statsTv: TextView
    private lateinit var stopBtn: MaterialButton
    private lateinit var startRow: LinearLayout
    private lateinit var listCol: LinearLayout

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val ctx = requireContext()
        val (sv, col) = ctx.scrollPage()

        val head = LinearLayout(ctx)
        head.orientation = LinearLayout.VERTICAL
        head.setPadding(ctx.dp(18), ctx.dp(12), ctx.dp(18), ctx.dp(4))
        head.addView(ctx.title("Olahraga", 24f))
        head.addView(ctx.label("Rekam latihan GPS dan lihat riwayat dari Health Connect.", 13f))
        col.addView(head)

        val (recCard, recCol) = ctx.card("REKAM LATIHAN GPS")
        statsTv = ctx.title("Siap merekam. Pastikan GPS aktif.", 16f)
        recCol.addView(statsTv)
        val sub = ctx.label("Data rute disimpan di HP ini. Selama merekam, aplikasi tetap berjalan di latar belakang.", 12f)
        sub.setPadding(0, ctx.dp(6), 0, ctx.dp(10))
        recCol.addView(sub)
        startRow = LinearLayout(ctx)
        startRow.orientation = LinearLayout.HORIZONTAL
        listOf("Lari", "Sepeda", "Jalan").forEach { name ->
            val b = ctx.button(name, true) { startRecord(name) }
            b.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            startRow.addView(b)
        }
        recCol.addView(startRow)
        stopBtn = ctx.button("Selesai & Simpan", false) { stopRecord() }
        stopBtn.visibility = View.GONE
        val slp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        slp.topMargin = ctx.dp(6)
        recCol.addView(stopBtn, slp)
        col.addView(recCard)

        val (histCard, histCol) = ctx.card("RIWAYAT LATIHAN")
        listCol = LinearLayout(ctx)
        listCol.orientation = LinearLayout.VERTICAL
        histCol.addView(listCol)
        col.addView(histCard)

        return sv
    }

    override fun onResume() {
        super.onResume()
        val act = activity as? MainActivity
        if (act != null && !act.hasLocationPermission()) act.requestBasicPermissions()
        recording = RecordService.active
        if (recording) {
            statsTv.text = "Sedang merekam..."
            startRow.visibility = View.GONE
            stopBtn.visibility = View.VISIBLE
        }
        RecordService.onUpdate = { km, sec, speed, points ->
            activity?.runOnUiThread {
                if (!isAdded) return@runOnUiThread
                statsTv.text = String.format(
                    Locale.US,
                    "%.2f km • %02d:%02d\nKecepatan: %.1f km/j • Titik GPS: %d",
                    km, sec / 60, sec % 60, speed, points
                )
            }
        }
        loadHistory()
    }

    override fun onPause() {
        super.onPause()
        RecordService.onUpdate = null
    }

    private fun startRecord(name: String) {
        val ctx = requireContext()
        val act = activity as? MainActivity
        if (act != null && !act.hasLocationPermission()) {
            act.requestBasicPermissions()
            Toast.makeText(ctx, "Izinkan akses lokasi dulu.", Toast.LENGTH_SHORT).show()
            return
        }
        val i = Intent(ctx, RecordService::class.java).putExtra("mode", name)
        ContextCompat.startForegroundService(ctx, i)
        recording = true
        statsTv.text = "Merekam $name... menunggu sinyal GPS."
        startRow.visibility = View.GONE
        stopBtn.visibility = View.VISIBLE
    }

    private fun stopRecord() {
        val ctx = requireContext()
        ctx.startService(Intent(ctx, RecordService::class.java).setAction("STOP"))
        recording = false
        startRow.visibility = View.VISIBLE
        stopBtn.visibility = View.GONE
        statsTv.text = "Latihan disimpan."
        listCol.postDelayed({ if (isAdded) loadHistory() }, 600)
    }

    private fun loadHistory() {
        val ctx = requireContext()
        val fm = SimpleDateFormat("d MMM yyyy, HH:mm", Locale("id", "ID"))
        listCol.removeAllViews()
        // Local recordings
        try {
            val arr = JSONArray(Prefs.works(ctx))
            if (arr.length() > 0) {
                listCol.addView(ctx.label("Rekaman GPS", 13f, R.color.primary_dark, true).apply {
                    setPadding(0, 0, 0, ctx.dp(4))
                })
            }
            for (i in arr.length() - 1 downTo 0) {
                val o = arr.getJSONObject(i)
                val sec = o.optInt("durationSec", 0)
                val km = o.optDouble("km", 0.0)
                val row = ctx.metricRow(
                    "${o.optString("name", "Latihan")} • ${fm.format(Date(o.optLong("start", 0)))}",
                    String.format(Locale.US, "%.2f km • %d mnt", km, sec / 60)
                )
                listCol.addView(row)
            }
        } catch (e: Exception) {
            // ignore
        }
        if (!HealthRepo.isAvailable(ctx)) {
            listCol.addView(ctx.label("Health Connect tidak tersedia untuk riwayat Mi Fitness.", 13f))
            return
        }
        val act = activity as? MainActivity
        act?.lifecycleScope?.launch {
            val works = withContext(Dispatchers.IO) { HealthRepo.workouts(ctx) }
            if (!isAdded) return@launch
            if (works.isNotEmpty()) {
                listCol.addView(ctx.label("Dari Health Connect (30 hari terakhir)", 13f, R.color.primary_dark, true).apply {
                    setPadding(0, ctx.dp(10), 0, ctx.dp(4))
                })
                works.forEach { w ->
                    val row = ctx.metricRow(
                        "${w.title} • ${fm.format(Date(w.startMs))}",
                        "${w.durationSec / 60} mnt"
                    )
                    listCol.addView(row)
                }
            } else {
                listCol.addView(ctx.label("Belum ada latihan dari Health Connect. Hubungkan di tab Beranda.", 12f).apply {
                    setPadding(0, ctx.dp(8), 0, 0)
                })
            }
        }
    }
}
