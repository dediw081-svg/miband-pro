package com.bangunweb.mibandpro

import android.app.TimePickerDialog
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import com.google.android.material.button.MaterialButton
import java.text.NumberFormat
import java.util.Locale

class ToolsFragment : Fragment() {
    private lateinit var reminderStatus: TextView
    private lateinit var reminderBtn: MaterialButton
    private lateinit var goalValue: TextView
    private lateinit var waterGoalValue: TextView
    private lateinit var bodyValue: TextView

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val ctx = requireContext()
        val (sv, col) = ctx.scrollPage()

        val head = LinearLayout(ctx)
        head.orientation = LinearLayout.VERTICAL
        head.setPadding(ctx.dp(18), ctx.dp(12), ctx.dp(18), ctx.dp(4))
        head.addView(ctx.title("Lainnya", 24f))
        head.addView(ctx.label("Pengingat, target, dan pengaturan MiBand Pro.", 13f))
        col.addView(head)

        // Reminder
        val (remCard, remCol) = ctx.card("PENGINGAT MINUM AIR")
        reminderStatus = ctx.title("Nonaktif", 17f)
        remCol.addView(reminderStatus)
        remCol.addView(ctx.label("Pengingat dikirim sebagai notifikasi HP dan otomatis tampil di Mi Band 9 bila notifikasi MiBand Pro diizinkan di Mi Fitness.", 12f).apply {
            setPadding(0, ctx.dp(6), 0, ctx.dp(10))
        })
        val remRow = LinearLayout(ctx)
        remRow.orientation = LinearLayout.HORIZONTAL
        reminderBtn = ctx.button("Atur jam", true) { pickTime() }
        reminderBtn.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        val offBtn = ctx.button("Matikan", false) {
            Prefs.setReminder(ctx, false, Prefs.reminderHour(ctx), Prefs.reminderMinute(ctx))
            Reminders.cancel(ctx)
            renderReminder()
            Toast.makeText(ctx, "Pengingat dimatikan.", Toast.LENGTH_SHORT).show()
        }
        offBtn.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        val testBtn = ctx.button("Tes", false) {
            Notif.postBandNotification(
                ctx, 502,
                "Tes pengingat",
                "Kalau notifikasi ini muncul di Mi Band 9, pengaturan sudah benar."
            )
            Toast.makeText(ctx, "Notifikasi tes dikirim ke HP (dan diteruskan ke Mi Band).", Toast.LENGTH_LONG).show()
        }
        testBtn.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        remRow.addView(reminderBtn)
        remRow.addView(offBtn)
        remRow.addView(testBtn)
        remCol.addView(remRow)
        col.addView(remCard)

        // Targets
        val (goalCard, goalCol) = ctx.card("TARGET HARIAN")
        goalValue = ctx.label("", 15f, R.color.text_primary, true)
        goalCol.addView(goalValue)
        val ge = ctx.input("Contoh: 10000")
        val glp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        glp.topMargin = ctx.dp(8)
        goalCol.addView(ge, glp)
        val saveGoal = ctx.button("Simpan target langkah", true) {
            val v = ge.text.toString().trim().toIntOrNull()
            if (v == null || v < 500) {
                Toast.makeText(ctx, "Masukkan angka minimal 500.", Toast.LENGTH_SHORT).show()
            } else {
                Prefs.setStepGoal(ctx, v)
                renderValues()
                Toast.makeText(ctx, "Target langkah disimpan.", Toast.LENGTH_SHORT).show()
            }
        }
        val sglp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        sglp.topMargin = ctx.dp(6)
        goalCol.addView(saveGoal, sglp)

        waterGoalValue = ctx.label("", 15f, R.color.text_primary, true).apply {
            setPadding(0, ctx.dp(12), 0, 0)
        }
        goalCol.addView(waterGoalValue)
        val minRow = LinearLayout(ctx)
        minRow.orientation = LinearLayout.HORIZONTAL
        minRow.setPadding(0, ctx.dp(8), 0, 0)
        val minus = ctx.button("-1 gelas", false) {
            Prefs.setWaterGoal(ctx, (Prefs.waterGoal(ctx) - 1).coerceAtLeast(1))
            renderValues()
        }
        minus.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        val plus = ctx.button("+1 gelas", true) {
            Prefs.setWaterGoal(ctx, (Prefs.waterGoal(ctx) + 1).coerceAtMost(30))
            renderValues()
        }
        plus.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        minRow.addView(minus)
        minRow.addView(plus)
        goalCol.addView(minRow)
        col.addView(goalCard)

        // Body profile
        val (bodyCard, bodyCol) = ctx.card("PROFIL TUBUH")
        bodyValue = ctx.label("", 15f, R.color.text_primary, true)
        bodyCol.addView(bodyValue)
        val he = ctx.input("Tinggi (cm)")
        val we = ctx.input("Berat (kg)")
        val hl = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        hl.topMargin = ctx.dp(8)
        bodyCol.addView(he, hl)
        val wl = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        wl.topMargin = ctx.dp(6)
        bodyCol.addView(we, wl)
        val saveBody = ctx.button("Simpan profil", true) {
            val h = he.text.toString().trim().replace(',', '.').toFloatOrNull()
            val w = we.text.toString().trim().replace(',', '.').toFloatOrNull()
            if (h == null || w == null || h < 80f || h > 250f || w < 20f || w > 300f) {
                Toast.makeText(ctx, "Isi tinggi (80-250 cm) dan berat (20-300 kg) dengan benar.", Toast.LENGTH_LONG).show()
            } else {
                Prefs.setBody(ctx, h, w)
                renderValues()
                Toast.makeText(ctx, "Profil disimpan.", Toast.LENGTH_SHORT).show()
            }
        }
        val sblp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        sblp.topMargin = ctx.dp(6)
        bodyCol.addView(saveBody, sblp)
        col.addView(bodyCard)

        // Health Connect
        val (hcCard, hcCol) = ctx.card("HEALTH CONNECT")
        hcCol.addView(ctx.label("Data Mi Band 9 masuk lewat Mi Fitness → Health Connect. Tombol ini membuka pengaturan Health Connect di HP untuk mengatur izin baca data.", 13f))
        val openBtn = ctx.button("Buka pengaturan Health Connect", true) {
            try {
                startActivity(Intent("android.health.connect.action.HEALTH_HOME_SETTINGS"))
            } catch (e: Exception) {
                Toast.makeText(ctx, "Health Connect belum terpasang di HP ini.", Toast.LENGTH_LONG).show()
            }
        }
        val olp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        olp.topMargin = ctx.dp(10)
        hcCol.addView(openBtn, olp)
        col.addView(hcCard)

        // How to
        val (howCard, howCol) = ctx.card("CARA MENAMPILKAN NAVIGASI DI MI BAND 9")
        val steps = listOf(
            "1. Pasang Mi Fitness, sambungkan Mi Band 9, lalu aktifkan \"Notifikasi aplikasi\" dan \"Bangunkan layar\" untuk MiBand Pro.",
            "2. Di tab Peta, cari tujuan atau tahan peta, lalu tekan Hitung Rute.",
            "3. Tekan Mulai Navigasi: HP membuka layar peta navigasi yang mengikuti posisi Anda, lengkap dengan panah belokan, sisa jarak, dan perkiraan tiba.",
            "4. Di Mi Band 9 muncul petunjuk belokan (nama jalan, jarak, laluan berikutnya) dan jam bergetar setiap ada belokan baru.",
            "5. Unduh area peta lebih dulu (tombol Unduh Area). Rute terakhir juga tersimpan sehingga bisa dipakai tanpa internet.",
            "6. Untuk data langkah, tidur, dan detak jantung: aktifkan sinkron Health Connect di Mi Fitness."
        )
        steps.forEach { s ->
            howCol.addView(ctx.label(s, 13f, R.color.text_primary).apply {
                setPadding(0, 0, 0, ctx.dp(8))
            })
        }
        col.addView(howCard)

        return sv
    }

    override fun onResume() {
        super.onResume()
        renderReminder()
        renderValues()
    }

    private fun renderReminder() {
        val ctx = requireContext()
        if (Prefs.reminderEnabled(ctx)) {
            reminderStatus.text = String.format(
                Locale.US, "Aktif setiap hari jam %02d:%02d",
                Prefs.reminderHour(ctx), Prefs.reminderMinute(ctx)
            )
            reminderBtn.text = "Ubah jam"
        } else {
            reminderStatus.text = "Nonaktif"
            reminderBtn.text = "Atur jam"
        }
    }

    private fun renderValues() {
        val ctx = requireContext()
        val nf = NumberFormat.getNumberInstance(Locale("id", "ID"))
        goalValue.text = "Target langkah: ${nf.format(Prefs.stepGoal(ctx))} langkah"
        waterGoalValue.text = "Target air minum: ${Prefs.waterGoal(ctx)} gelas per hari"
        bodyValue.text = "Tinggi ${Prefs.heightCm(ctx).toInt()} cm • Berat ${Prefs.weightKg(ctx).toInt()} kg"
    }

    private fun pickTime() {
        val ctx = requireContext()
        TimePickerDialog(
            ctx,
            { _, h, m ->
                Prefs.setReminder(ctx, true, h, m)
                val act = activity as? MainActivity
                if (act != null && android.os.Build.VERSION.SDK_INT >= 33 &&
                    androidx.core.content.ContextCompat.checkSelfPermission(
                        ctx, android.Manifest.permission.POST_NOTIFICATIONS
                    ) != android.content.pm.PackageManager.PERMISSION_GRANTED
                ) {
                    act.requestBasicPermissions()
                }
                Reminders.schedule(ctx, h, m)
                renderReminder()
                Toast.makeText(ctx, String.format(Locale.US, "Pengingat disetel jam %02d:%02d.", h, m), Toast.LENGTH_SHORT).show()
            },
            Prefs.reminderHour(ctx),
            Prefs.reminderMinute(ctx),
            true
        ).show()
    }
}
