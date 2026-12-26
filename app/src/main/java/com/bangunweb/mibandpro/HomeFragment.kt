package com.bangunweb.mibandpro

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.google.android.material.button.MaterialButton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class HomeFragment : Fragment() {
    private lateinit var stepsValue: TextView
    private lateinit var stepsSub: TextView
    private lateinit var stepsProgress: LinearLayout
    private lateinit var chart: StepsChart
    private lateinit var kcalTv: TextView
    private lateinit var distTv: TextView
    private lateinit var heartTv: TextView
    private lateinit var spo2Tv: TextView
    private lateinit var sleepTv: TextView
    private lateinit var waterValue: TextView
    private lateinit var waterProgress: LinearLayout
    private lateinit var syncStatus: TextView
    private lateinit var syncBtn: MaterialButton

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val ctx = requireContext()
        val (sv, col) = ctx.scrollPage()

        val head = LinearLayout(ctx)
        head.orientation = LinearLayout.VERTICAL
        head.setPadding(ctx.dp(18), ctx.dp(12), ctx.dp(18), ctx.dp(4))
        head.addView(ctx.title("MiBand Pro", 24f))
        val today = SimpleDateFormat("EEEE, d MMMM yyyy", Locale("id", "ID")).format(Date())
        head.addView(ctx.label(today, 13f))
        col.addView(head)

        // Sync card
        val (syncCard, syncCol) = ctx.card("DATA KESEHATAN")
        syncStatus = ctx.label("Memeriksa Health Connect...", 14f, R.color.text_primary)
        syncCol.addView(syncStatus)
        syncBtn = ctx.button("Sambungkan Health Connect", true) {
            (activity as? MainActivity)?.requestHealthPermissions { granted ->
                if (granted.isNotEmpty()) {
                    refresh()
                } else {
                    syncStatus.text = "Izin belum diberikan. Pastikan aplikasi Health Connect terpasang dan Mi Fitness sudah sinkron."
                }
            }
        }
        val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.topMargin = ctx.dp(10)
        syncCol.addView(syncBtn, lp)
        syncCol.addView(ctx.label("Data langkah, jantung, tidur, dan SpO2 dibaca dari Health Connect (hasil sinkron Mi Fitness / Gadgetbridge).", 12f).apply {
            setPadding(0, ctx.dp(8), 0, 0)
        })
        col.addView(syncCard)

        // Steps card
        val (stepCard, stepCol) = ctx.card("LANGKAH HARI INI")
        val row = LinearLayout(ctx)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = android.view.Gravity.BOTTOM
        stepsValue = ctx.title("0", 38f)
        stepsSub = ctx.label(" / 8000 langkah", 14f)
        row.addView(stepsValue)
        row.addView(stepsSub)
        stepCol.addView(row)
        val plp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ctx.dp(10))
        plp.topMargin = ctx.dp(10)
        stepsProgress = ctx.progressBar(0f)
        stepCol.addView(stepsProgress, plp)
        chart = StepsChart(ctx)
        val clp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ctx.dp(180))
        clp.topMargin = ctx.dp(10)
        stepCol.addView(chart, clp)
        stepCol.addView(ctx.label("Grafik 7 hari terakhir (garis hijau = target)", 11f))
        col.addView(stepCard)

        // Metrics card
        val (metCard, metCol) = ctx.card("TUBUH & AKTIVITAS")
        fun metricRow(name: String): TextView {
            val r = LinearLayout(ctx)
            r.orientation = LinearLayout.HORIZONTAL
            r.setPadding(0, ctx.dp(7), 0, ctx.dp(7))
            val l = ctx.label(name, 15f)
            l.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            val v = ctx.label("-", 16f, R.color.text_primary, true)
            r.addView(l)
            r.addView(v)
            metCol.addView(r)
            return v
        }
        kcalTv = metricRow("Kalori terbakar")
        distTv = metricRow("Jarak")
        heartTv = metricRow("Detak jantung terakhir")
        spo2Tv = metricRow("SpO2 (oksigen darah)")
        sleepTv = metricRow("Tidur semalam")
        col.addView(metCard)

        // Water card
        val (waterCard, waterCol) = ctx.card("AIR MINUM HARI INI")
        waterValue = ctx.title("0 / 8 gelas", 22f)
        waterCol.addView(waterValue)
        val wlp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ctx.dp(10))
        wlp.topMargin = ctx.dp(10)
        waterProgress = ctx.progressBar(0f, R.color.accent)
        waterCol.addView(waterProgress, wlp)
        val wrow = LinearLayout(ctx)
        wrow.orientation = LinearLayout.HORIZONTAL
        wrow.setPadding(0, ctx.dp(10), 0, 0)
        val b1 = ctx.button("+1 gelas", true) {
            Prefs.addWater(ctx, 1)
            renderWater()
        }
        b1.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        val b2 = ctx.button("Reset", false) {
            Prefs.addWater(ctx, -99)
            renderWater()
        }
        b2.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        wrow.addView(b1)
        wrow.addView(b2)
        waterCol.addView(wrow)
        col.addView(waterCard)

        col.addView(ctx.label("Tips: aktifkan notifikasi aplikasi MiBand Pro di Mi Fitness agar petunjuk belokan tampil di layar Mi Band 9.", 12f).apply {
            setPadding(ctx.dp(20), ctx.dp(10), ctx.dp(20), 0)
        })

        return sv
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun renderWater() {
        val ctx = requireContext()
        val c = Prefs.waterCount(ctx)
        val g = Prefs.waterGoal(ctx)
        waterValue.text = "$c / $g gelas"
        waterProgress.removeAllViews()
        val p = ctx.progressBar(c.toFloat() / g.coerceAtLeast(1), R.color.accent)
        waterProgress.addView(p)
    }

    private fun refresh() {
        val ctx = requireContext()
        renderWater()
        val goal = Prefs.stepGoal(ctx)
        if (!HealthRepo.isAvailable(ctx)) {
            syncStatus.text = "Health Connect belum tersedia di HP ini. Pasang/aktifkan Health Connect lalu izinkan Mi Fitness menulis data."
            syncBtn.visibility = View.GONE
            chart.setData(emptyList(), goal)
            return
        }
        syncBtn.visibility = View.VISIBLE
        val act = activity as? MainActivity
        act?.lifecycleScope?.launch {
            val granted = withContext(Dispatchers.IO) { HealthRepo.granted(ctx) }
            if (granted.containsAll(HealthRepo.permissions)) {
                syncStatus.text = "Terhubung ✓ Data akan diperbarui otomatis."
                syncBtn.text = "Sinkron ulang"
            } else {
                syncStatus.text = "Belum terhubung. Tekan tombol di bawah dan izinkan akses baca data kesehatan."
                syncBtn.text = "Sambungkan Health Connect"
            }
            val today = withContext(Dispatchers.IO) { HealthRepo.today(ctx) }
            val week = withContext(Dispatchers.IO) { HealthRepo.weekSteps(ctx) }
            if (!isAdded) return@launch
            val nf = NumberFormat.getNumberInstance(Locale("id", "ID"))
            stepsValue.text = nf.format(today.steps)
            stepsSub.text = " / ${nf.format(goal)} langkah"
            stepsProgress.removeAllViews()
            stepsProgress.addView(ctx.progressBar(today.steps.toFloat() / goal.coerceAtLeast(1)))
            chart.setData(week, goal)
            kcalTv.text = "${today.calories.toInt()} kkal"
            distTv.text = String.format(Locale.US, "%.2f km", today.distanceM / 1000f)
            heartTv.text = today.heart?.let { "$it bpm" } ?: "-"
            spo2Tv.text = today.spo2?.let { String.format(Locale.US, "%.0f%%", it) } ?: "-"
            sleepTv.text = if (today.sleepMin > 0) "${today.sleepMin / 60} jam ${today.sleepMin % 60} mnt" else "-"
        }
    }
}
