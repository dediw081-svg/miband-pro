# MiBand Pro

Aplikasi Android pendamping Mi Band 9: **peta dan rute langsung di layar jam** (v1.2.0), navigasi belokan lewat notifikasi Mi Fitness, ditambah dashboard kesehatan dari Health Connect (langkah, tidur, detak jantung, SpO2, kalori, latihan) dan perekam latihan GPS.

## Fitur
- **Peta di Mi Band 9**: aplikasi jam (quick app Vela) menampilkan peta OpenStreetMap, garis rute, posisi Anda, jarak ke belokan, nama jalan, laluan berikutnya, sisa jarak, dan ETA. Jam bergetar saat belokan baru.
- Peta OpenStreetMap (online) dan unduh area untuk dipakai offline.
- Cari tempat (Nominatim), hitung rute mobil, motor, sepeda, atau jalan kaki (OSRM), gambar rute di peta. Rute terakhir tersimpan untuk dipakai offline.
- Mode Navigasi penuh di HP: peta bergerak mengikuti posisi GPS, panah belokan besar, jarak, ETA, kecepatan, dan tombol Ikuti Posisi.
- Navigasi belokan dengan layar nyala terus: notifikasi berisi panah belokan, nama jalan, jarak, plus suara Bahasa Indonesia. Notifikasi tetap tampil di Mi Band 9 bila notifikasi MiBand Pro diizinkan di Mi Fitness.
- Rekam latihan GPS (lari, sepeda, jalan) dengan ringkasan kecepatan dan riwayat.
- Dashboard kesehatan dari Health Connect (hasil sinkron Mi Fitness / Gadgetbridge): langkah + grafik 7 hari, kalori, jarak, detak jantung, SpO2, tidur.
- Pengingat minum air harian (notifikasi HP + Mi Band), target langkah, target air, profil tubuh.

## Cara memakai peta di jam (sekali pasang)
1. Pasang APK `MiBandPro-...apk` dan sambungkan Mi Band 9 di Mi Fitness.
2. Di aplikasi MiBand Pro, buka tab **Lainnya** → kartu **Peta di Mi Band 9**, tekan **Simpan file jam (.rpk)**. File tersimpan di folder Download.
3. Mi Fitness terbuka otomatis (atau buka manual) → **Perangkat → Aplikasi jam → Pasang aplikasi pihak ketiga** → pilih `MiBandPro-watch.rpk`.
4. Kembali ke MiBand Pro → tab **Lainnya**. Bila diminta, tekan **Izinkan akses**, lalu tekan **Buka peta di jam**.
5. Mulai navigasi seperti biasa (tab **Peta** → Hitung Rute → Mulai Navigasi). Peta di jam ikut bergerak setiap detik.

Catatan:
- APK dan file `.rpk` ditandatangani dengan kunci yang sama. Bila pernah memasang versi jam lain dengan paket sama, hapus dulu aplikasi jam lama di Mi Fitness.
- Peta di jam memakai internet untuk mengunduh gambar peta; area yang sudah diunduh lewat tombol **Unduh Area** (zoom 12–16) tetap bisa dipakai tanpa internet.
- Jam menampilkan peta saat aplikasi jam dibuka dan navigasi aktif. Mi Fitness harus tetap berjalan di latar belakang.

## Build
APK release ditandatangani otomatis di GitHub Actions (`.github/workflows/build.yml`) setiap push. Kunci tanda tangan disimpan di GitHub Secrets (`SIGNING_KEYSTORE_B64` dan `SIGNING_PROPERTIES`); untuk build lokal letakkan `signing/release.p12` dan `signing/keystore.properties`. Hasil build diunduh dari tab Actions → Build APK → Artifact `MiBandPro-release` (APK + `MiBandPro-watch.rpk`).

Sumber aplikasi jam ada di folder `watchapp/` (Vela quick app, `aiot build` / `aiot release`).

## Catatan
- Tanpa aplikasi jam, rute tetap tampil lewat notifikasi seperti versi sebelumnya.
- Health Connect butuh Android 9+ dan aplikasi Health Connect (sudah bawaan di Android 14+).
