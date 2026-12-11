# Riwayat Notifikasi — 2.1 (audit candidate)

Aplikasi Android offline berbasis Kotlin, Jetpack Compose Material 3, Room, DataStore, coroutines, StateFlow, WorkManager dan AndroidX Biometric. Android 8.0+ (minSdk 26), target/compile 35, JDK 17, Gradle 8.9. Package ID dan komponen listener dipertahankan. Riwayat Java v1.1 disimpan dalam commit fde98e8; migrasi database 1→2 menyalin data dan ID lama, bukan reset database.

## Penggunaan
Aktifkan akses notifikasi dari pengaturan aplikasi. Menu Aplikasi adalah tampilan awal; Riwayat menampilkan semua aplikasi, filter tanggal, pencarian dan favorit. Tap kartu untuk detail, tombol Buka tujuan asli untuk menjalankan PendingIntent dari notifikasi yang sama jika masih tersedia. Pengaturan: jeda, kecualikan paket, ongoing, tema, kunci biometrik/PIN, retensi, ekspor/impor JSON.

## Batasan
- Android/app asal bisa membatasi isi sensitif, pengambilan gambar, dan tujuan asli. Tidak ada rekonstruksi tujuan dari teks atau fallback ke halaman utama. Token hanya di memori (1000), dapat hilang setelah proses dihentikan/restart; token aktif yang cocok dapat disambungkan kembali. Pembaruan token menonaktifkan token lama.
- Tidak merekam notifikasi sebelum akses diberikan atau saat layanan terputus; ringkasan grup tidak dicatat. Ongoing default mati. Maksimum 256 event menunggu pemrosesan; kegagalan dilaporkan per sesi. Isi percakapan disimpan sebagai snapshot, bukan dekomposisi tiap pesan.
- Pratinjau gambar hanya bitmap EXTRA_PICTURE yang tersedia, dibatasi 384px dan 64KiB. Cadangan hanya teks (maksimum 50.000 entri/20 MiB), tidak terenkripsi, tidak memulihkan token dan dapat menambah duplikat. Pemilih file Android dapat menawarkan penyedia cloud; aplikasi tidak mengunggah sendiri.
- Kunci biometrik/PIN melindungi layar, bukan enkripsi database terpisah. Data privat dalam sandbox Android; backup otomatis dinonaktifkan. Tangkapan layar diblokir. Hapus otomatis bersifat best-effort WorkManager dan favorit dikecualikan.
- Nama/ikon aplikasi dapat dibatasi package visibility. Perangkat dengan penghemat baterai agresif perlu uji nyata.

## Build dan pengujian
Buka root proyek di Android Studio atau gunakan Gradle 8.9: gradle :app:assembleDebug :app:lintDebug :app:assembleDebugAndroidTest. Pengujian perangkat: gradle :app:connectedDebugAndroidTest. GitHub Actions menyediakan APK debug setelah build lolos. Lihat AUDIT_READINESS.md untuk matriks verifikasi. Jangan menganggap implementasi atau keberadaan test sebagai kelulusan.

## v2.1 audit fixes
Time filters and visible dates follow capture/update time. History uses 100-row pages. Privacy policy changes discard pending captures from previous policy generation. CI checks for INTERNET permission and runs Android instrumentation on API 30/35. Debug APKs from different CI runs may have different signing keys; use a stable private key for production and export history before any necessary reinstall. Do not assume new build passes before CI completes.
