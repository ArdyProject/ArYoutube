# Aryoutube v2.0.0 — Piped (zero ads)

Klien streaming berbasis **Piped API + ExoPlayer**.

## Kenapa v2?
WebView `m.youtube.com` selalu bisa di-inject iklan dari server YouTube.
v2 pindah ke arsitektur **NewPipe-style**:

1. **Browse** lewat frontend [Piped](https://piped.video) (tanpa iklan YouTube)
2. **Play** lewat **ExoPlayer** + stream dari Piped API (`/streams/{videoId}`)

Tidak ada pre-roll / mid-roll YouTube.

## Alur
- Buka app → trending/search di Piped
- Tap video → `PlayerActivity` ambil stream dari instance Piped (fallback multi-instance)
- Putar dengan ExoPlayer (progressive / HLS / DASH / video+audio merge)

## Instance API (otomatis fallback)
- pipedapi.kavin.rocks
- pipedapi.leptons.xyz
- pipedapi.adminforge.de
- pipedapi.nosebs.ru
- api.piped.private.coffee

## Build
Android Studio → Sync Gradle → Run.

**Developer:** ArdyProject
