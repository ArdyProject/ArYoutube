# Aryoutube — Ad-Free Android Streaming Client

![Banner AR](art/banner_ar.png)

**Aryoutube** adalah aplikasi klien streaming YouTube ringan berbasis Android Kotlin dengan antarmuka kustom **Banner AR** & **Floating Glass Dock**, pemblokir iklan jaringan real-time, auto-skipper iklan video, animasi spectrum loading screen, dan mode audio latar belakang.

## Fitur Utama
- **Zero Ads Engine (`AdBlockEngine`)**: Memblokir domain iklan jaringan, menyembunyikan *banner/promoted cards*, serta mempercepat & melewati iklan video secara otomatis.
- **Tampilan Utama Berbeda (Custom AR UI)**:
  - **Banner AR Header**: Dilengkapi emblem AR, penghitung iklan terblokir (*ArShield Counter*), tombol audio latar belakang, dan bilah pencarian cepat.
  - **Floating Glass Navigation Dock**: Navigasi mengambang untuk Beranda, Jelajah, Shorts, Langganan, dan Koleksi.
  - **Tema Obsidian & Kartu Membulat**: Menyembunyikan bilah bawaan web agar navigasi terasa seperti aplikasi native mandiri.
- **Animated Spectrum Loading Screen**: Layar pembuka dengan visualisasi gelombang spektrum 60fps & popup kredit pengembang dengan opsi lewati permanen.
- **Auto Fullscreen Landscape & Background Audio**: Mendukung rotasi layar penuh otomatis saat menonton dan audio tetap berjalan saat layar dimatikan.

## Build Otomatis APK di GitHub Actions
1. Upload seluruh isi proyek ini ke repositori GitHub Anda.
2. Buka tab **Actions** pada repositori GitHub.
3. Jalankan workflow **Build Aryoutube Debug APK** (atau otomatis berjalan setiap `push`).
4. Unduh file `app-debug.apk` di bagian **Artifacts**.

---
**Developer:** ARDY LASRO GANDA SIHOMBING (`GitHub: ArdyProject`)
