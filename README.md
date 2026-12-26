# MiBand Pro

Aplikasi Android pendamping Mi Band 9: peta offline/online + navigasi belokan ke Mi Band (lewat notifikasi yang diteruskan Mi Fitness), ditambah dashboard kesehatan dari Health Connect (langkah, tidur, detak jantung, SpO2, kalori, latihan) dan perekam latihan GPS.

## Fitur
- Peta OpenStreetMap (online) dan unduh area untuk dipakai offline.
- Cari tempat (Nominatim), hitung rute mobil/sepeda/jalan kaki (OSRM), gambar rute di peta.
- Navigasi belokan dengan layar nyala terus: notifikasi berisi panah belokan, nama jalan, jarak, plus suara Bahasa Indonesia. Notifikasi ini tampil di Mi Band 9 bila notifikasi MiBand Pro diizinkan di Mi Fitness.
- Rekam latihan GPS (lari, sepeda, jalan) dengan ringkasan kecepatan dan riwayat.
- Dashboard kesehatan dari Health Connect (hasil sinkron Mi Fitness / Gadgetbridge): langkah + grafik 7 hari, kalori, jarak, detak jantung, SpO2, tidur.
- Pengingat minum air harian (notifikasi HP + Mi Band), target langkah, target air, profil tubuh.

## Build
APK dibangun otomatis di GitHub Actions (`.github/workflows/build.yml`) setiap push, lalu diunduh dari tab Actions → Build APK → Artifact `MiBandPro-debug`.

## Catatan
- Mi Band 9 tidak menjalankan aplikasi peta sendiri; karena itu rute ditampilkan lewat notifikasi (sama seperti aplikasi G Navigation).
- Health Connect butuh Android 9+ dan aplikasi Health Connect (sudah bawaan di Android 14+).
