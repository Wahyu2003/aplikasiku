# Riwayat Notifikasi
Android native, Java, SQLite lokal. Android 8.0+.
Aktifkan akses notifikasi melalui aplikasi. Riwayat dimulai setelah izin diberikan; notifikasi lama yang sudah hilang tidak dapat dipulihkan. Isi yang disembunyikan Android/aplikasi asal tidak dapat dibaca.
Data hanya di perangkat; tidak ada izin internet, backup, atau akun. Hapus riwayat dari aplikasi kapan saja. Aplikasi mencatat perubahan isi notifikasi, mengabaikan notifikasi ongoing dan ringkasan grup untuk mengurangi duplikasi.
Build: JDK 17, Gradle 8.9, Android SDK 35; jalankan gradle :app:assembleDebug. CI tersedia pada GitHub Actions.

## v1.1
- Aplikasi dan riwayat diurutkan berdasarkan urutan kejadian terbaru yang tercatat (ID SQLite menurun), termasuk pembaruan isi.
- Tombol Buka tujuan asli menjalankan contentIntent notifikasi tanpa mengubah data atau menebak alamat. Token disimpan sementara di memori (maksimal 1000); jika proses berhenti, token hanya dapat dipulihkan dari notifikasi aktif yang cocok dengan riwayat. Token lama dinonaktifkan ketika key/token dipakai lagi, izin dicabut, atau tindakan dibatalkan. Android/aplikasi asal dapat membatasi atau mengubah tujuan; riwayat teks tetap tersedia. Tidak ada fallback ke halaman utama aplikasi.
- Uji manual: kirim pesan dari dua chat berbeda, buka detail serta tujuan asli tiap pesan, hapus notifikasi, cek ketersediaan token, kirim pembaruan untuk aplikasi lama dan pastikan pindah ke atas, cabut izin dan ulangi. Belum diuji pada perangkat fisik.
