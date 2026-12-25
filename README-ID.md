# Kope Desktop Browser — v1.0.0

Browser Android berbasis WebView dengan profil User-Agent desktop, viewport lebar, tab, bookmark, riwayat, download HTTPS, dan penolakan sertifikat TLS yang tidak valid.

## Build dari HP Android

1. Unduh ZIP proyek ini dan ekstrak menggunakan pengelola berkas Android.
2. Buka https://github.com dan masuk ke akun GitHub.
3. Buat repository baru bernama `kope-desktop-browser`.
4. Pilih **Add file → Upload files**.
5. Unggah seluruh ISI folder proyek (termasuk folder `.github`; jika folder tersembunyi tidak tampak, aktifkan tampilkan file tersembunyi).
6. Commit ke branch `main`.
7. Buka tab **Actions** pada repository.
8. Pilih workflow **Build Kope Desktop Browser Release**.
9. Tekan **Run workflow** bila belum berjalan otomatis.
10. Tunggu sampai status hijau.
11. Buka hasil run → bagian **Artifacts** → unduh `Kope-Desktop-Browser-Release-APK.zip`.
12. Ekstrak ZIP artifact untuk mendapatkan APK.

## Catatan tanda tangan APK — PENTING

Workflow awal ini menandatangani varian `release` dengan debug keystore bawaan Android Gradle Plugin agar APK dapat dipasang untuk pengujian. Ini BUKAN kunci rilis permanen dan TIDAK BOLEH dipakai untuk publikasi GetApps/Play Store. Sebelum publikasi, buat satu keystore rilis pribadi, simpan aman, lalu pindahkan informasi signing ke GitHub Actions Secrets. Jangan unggah keystore atau password ke repository.

Jika APK dibuat ulang dengan debug signing key yang berbeda, Android mungkin menolak pembaruan di atas instalasi sebelumnya. Uninstall versi uji lama terlebih dahulu atau gunakan keystore rilis permanen setelah disiapkan.

## Batasan dan keamanan

- Aplikasi memakai Android System WebView yang terpasang di perangkat, bukan Chromium desktop penuh.
- User-Agent Windows/Chrome dipakai untuk meminta versi desktop. Client Hints, fitur perangkat, atau pemeriksaan lain tetap dapat mengungkap Android.
- Google dan sebagian penyedia OAuth membatasi login di embedded WebView. Login tersebut mungkin perlu dibuka melalui browser eksternal yang didukung penyedia.
- Mixed content diblokir, HTTP diblokir, dan kesalahan sertifikat TLS selalu dibatalkan.
- Tidak ada server/backend milik aplikasi. Data bookmark dan riwayat disimpan lokal.
- Jangan menganggap browser ini menjamin keamanan semua situs. Tetap periksa domain dan jangan memasukkan data akun pada situs yang tidak dikenal.

## Versi awal

Fitur dasar tersedia: address bar/search, desktop UA, viewport lebar, tab, bookmark, riwayat, download HTTPS, cookie sesi WebView, Safe Browsing, dan penolakan sertifikat SSL.
