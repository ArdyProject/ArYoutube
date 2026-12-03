# Aryoutube — Ad-Free Android Streaming Client (v1.0.2)

![Banner AR](art/banner_ar.png)

**Aryoutube** adalah aplikasi klien streaming YouTube ringan berbasis Android Kotlin dengan antarmuka kustom **Banner AR** & **Floating Glass Dock**, pemblokir iklan jaringan real-time, auto-skipper iklan video, animasi spectrum loading screen, dan mode audio latar belakang.

## Pembaruan di v1.0.2
- **Fix black screen video player:** WebView memakai hardware layer (`LAYER_TYPE_HARDWARE`), User-Agent Chrome 131, `getDefaultVideoPoster` solid black (bukan transparent 1x1), dan activity-level `hardwareAccelerated="true"`.
- **Ad skip aman:** Script injeksi tidak lagi memaksa `video.currentTime = duration` / `playbackRate = 16` pada video utama (penyebab utama black screen permanen). Hanya klik tombol Skip + mute/speed ringan saat class `ad-showing` terdeteksi.
- **CDN whitelist lebih ketat:** request ke `googlevideo`, `gvt1`, `ytimg`, `ggpht`, dll. tidak pernah diblokir.

## Pembaruan di v1.0.1
- **Perbaikan Workflow GitHub Actions (`.github/workflows/build.yml`):** Menghapus `android-actions/setup-android@v3` yang gagal di runner `ubuntu-26.04` (Node.js 24) dan menggantinya dengan `sdkmanager` bawaan `$ANDROID_HOME` untuk `platforms;android-34` dan `build-tools;34.0.0`.
- **Perbaikan Pemutar Video (`AdBlockEngine.kt` & `MainActivity.kt`):** Mengecualikan aliran video/gambar `googlevideo.com`, `ytimg.com`, dan `ggpht.com` dari pemblokiran request serta menambahkan `getDefaultVideoPoster()`.

---
**Developer:** ARDY LASRO GANDA SIHOMBING (`GitHub: ArdyProject`)
