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
    private lateinit var watchStatus: TextView
    private lateinit var watchAllowBtn: MaterialButton
    private lateinit var watchOpenBtn: MaterialButton

    private val watchListener: (WatchLinkStatus) -> Unit = { st -> renderWatch(st) }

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

        // Watch map
        val (wCard, wCol) = ctx.card("PETA DI MI BAND 9")
        watchStatus = ctx.title("Memeriksa koneksi jam...", 15f)
        wCol.addView(watchStatus)
        wCol.addView(ctx.label(
            "Peta, garis rute, dan petunjuk belokan tampil di layar Mi Band 9 saat navigasi. Pasang aplikasi jam sekali di awal:",
            12f
        ).apply {
            setPadding(0, ctx.dp(6), 0, ctx.dp(8))
        })
        wCol.addView(ctx.label(
            "Mi Fitness resmi tidak punya menu pasang aplikasi jam. Pasang lewat aplikasi gratis AstroBox:",
            12f, R.color.text_primary
        ).apply {
            setPadding(0, 0, 0, ctx.dp(6))
        })
        wCol.addView(ctx.label(
            "1. Tekan Simpan file jam (.rpk). File tersimpan di Download/MiBandPro-watch.rpk.\n" +
                "2. Pasang AstroBox dari astrobox.online/downloads (pilih Android), lalu masuk dengan akun Xiaomi Anda.\n" +
                "3. Di Mi Band 9: Pengaturan → Tentang (atau Perangkat saya) → Sambungkan ke ponsel baru, lalu centang.\n" +
                "4. Di AstroBox: sambungkan Mi Band 9 → buka kartu Perangkat → Aplikasi cepat (Quick App) → tombol + → pilih file MiBandPro-watch.rpk → Mulai.\n" +
                "5. Bila Mi Fitness sempat terputus, sambungkan lagi Mi Band 9 di Mi Fitness, lalu tekan Buka peta di jam.",
            12f, R.color.text_primary
        ).apply {
            setPadding(0, 0, 0, ctx.dp(10))
        })
        watchAllowBtn = ctx.button("Izinkan akses", false) { VelaInterconnect.requestPermission() }
        watchAllowBtn.visibility = View.GONE
        val alp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        alp.topMargin = ctx.dp(6)
        wCol.addView(watchAllowBtn, alp)
        val saveWatchBtn = ctx.button("Simpan file jam (.rpk)", false) { exportWatchApp() }
        val slp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        slp.topMargin = ctx.dp(6)
        wCol.addView(saveWatchBtn, slp)
        val astroBtn = ctx.button("Buka halaman AstroBox", false) { openAstroBoxPage() }
        val abp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        abp.topMargin = ctx.dp(6)
        wCol.addView(astroBtn, abp)
        val stopBtn = ctx.button("Hentikan Mi Fitness sementara", false) { openMiFitnessSettings() }
        val sbp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        sbp.topMargin = ctx.dp(6)
        wCol.addView(stopBtn, sbp)
        watchOpenBtn = ctx.button("Buka peta di jam", true) { VelaInterconnect.openWatchApp() }
        val olp2 = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        olp2.topMargin = ctx.dp(6)
        wCol.addView(watchOpenBtn, olp2)
        col.addView(wCard)

        // How to
        val (howCard, howCol) = ctx.card("CARA MENAMPILKAN NAVIGASI DI MI BAND 9")
        val steps = listOf(
            "1. Pasang Mi Fitness, sambungkan Mi Band 9, lalu aktifkan \"Notifikasi aplikasi\" dan \"Bangunkan layar\" untuk MiBand Pro.",
            "2. Di kartu Peta di Mi Band 9, simpan file jam (.rpk) lalu pasang lewat AstroBox (bukan Mi Fitness), kemudian tekan Buka peta di jam.",
            "3. Di tab Peta, cari tujuan atau tahan peta, lalu tekan Hitung Rute.",
            "4. Tekan Mulai Navigasi: HP membuka layar peta navigasi yang mengikuti posisi Anda, dan Mi Band 9 menampilkan peta, garis rute, serta petunjuk belokan.",
            "5. Unduh area peta lebih dulu (tombol Unduh Area) dan biarkan Mi Fitness tetap berjalan agar peta di jam tetap terkirim.",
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
        VelaInterconnect.init(requireContext().applicationContext)
        VelaInterconnect.addListener(watchListener)
        VelaInterconnect.refresh()
    }

    override fun onPause() {
        super.onPause()
        VelaInterconnect.removeListener(watchListener)
    }

    private fun renderWatch(st: WatchLinkStatus) {
        if (!isAdded || view == null) return
        watchStatus.text = st.message
        watchStatus.setTextColor(requireContext().getColor(if (st.ready) R.color.primary else R.color.text_primary))
        watchAllowBtn.visibility = if (st.needPermission) View.VISIBLE else View.GONE
    }

    private fun exportWatchApp() {
        val ctx = requireContext()
        val name = "MiBandPro-watch.rpk"
        val saved = try {
            if (android.os.Build.VERSION.SDK_INT >= 29) {
                val values = android.content.ContentValues().apply {
                    put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, name)
                    put(android.provider.MediaStore.MediaColumns.MIME_TYPE, "application/octet-stream")
                    put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, android.os.Environment.DIRECTORY_DOWNLOADS)
                    put(android.provider.MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val resolver = ctx.contentResolver
                val uri = resolver.insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return
                resolver.openOutputStream(uri)?.use { out ->
                    ctx.assets.open(name).use { it.copyTo(out) }
                }
                values.clear()
                values.put(android.provider.MediaStore.MediaColumns.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                true
            } else {
                val dir = ctx.getExternalFilesDir(android.os.Environment.DIRECTORY_DOWNLOADS) ?: ctx.filesDir
                if (!dir.exists()) dir.mkdirs()
                java.io.File(dir, name).outputStream().use { out ->
                    ctx.assets.open(name).use { it.copyTo(out) }
                }
                true
            }
        } catch (e: Exception) {
            false
        }
        if (!saved) {
            Toast.makeText(ctx, "Gagal menyimpan file jam. Coba lagi.", Toast.LENGTH_LONG).show()
            return
        }
        Toast.makeText(ctx, "File jam disimpan di Download/$name. Pasang lewat AstroBox.", Toast.LENGTH_LONG).show()
    }

    private fun openAstroBoxPage() {
        try {
            val intent = Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://astrobox.online/downloads/"))
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(requireContext(), "Buka astrobox.online/downloads di browser.", Toast.LENGTH_LONG).show()
        }
    }

    private fun openMiFitnessSettings() {
        val ctx = requireContext()
        for (pkg in listOf("com.xiaomi.wearable", "com.mi.health")) {
            try {
                val intent = Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:$pkg"))
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                ctx.startActivity(intent)
                Toast.makeText(ctx, "Tekan Hentikan paksa, buka AstroBox untuk memasang file jam, lalu buka Mi Fitness lagi.", Toast.LENGTH_LONG).show()
                return
            } catch (e: Exception) {
                // coba paket lain
            }
        }
        Toast.makeText(ctx, "Buka Pengaturan HP → Aplikasi → Mi Fitness → Hentikan paksa.", Toast.LENGTH_LONG).show()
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
