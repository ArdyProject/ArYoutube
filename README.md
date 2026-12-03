# Aryoutube — Ad-Free Android Streaming Client (v1.0.1)

![Banner AR](art/banner_ar.png)

**Aryoutube** adalah aplikasi klien streaming YouTube ringan berbasis Android Kotlin dengan antarmuka kustom **Banner AR** & **Floating Glass Dock**, pemblokir iklan jaringan real-time, auto-skipper iklan video, animasi spectrum loading screen, dan mode audio latar belakang.

## Pembaruan di v1.0.1
- **Perbaikan Workflow GitHub Actions (`.github/workflows/build.yml`):** Menghapus `android-actions/setup-android@v3` yang gagal di runner `ubuntu-26.04` (Node.js 24) dan menggantinya dengan `sdkmanager` bawaan `$ANDROID_HOME` untuk `platforms;android-34` dan `build-tools;34.0.0`.
- **Perbaikan Pemutar Video (`AdBlockEngine.kt` & `MainActivity.kt`):** Mengecualikan aliran video/gambar `googlevideo.com`, `ytimg.com`, dan `ggpht.com` dari pemblokiran request serta menambahkan `getDefaultVideoPoster()` transparan agar ikon play abu-abu bawaan tidak menutupi video.

---
**Developer:** ARDY LASRO GANDA SIHOMBING (`GitHub: ArdyProject`)
