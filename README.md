# Ac3Amp

Pemutar musik pribadi untuk Android: AC3, E-AC3, DTS, TrueHD, FLAC, MP3, dan lain-lain.

## Membuat APK (lewat GitHub, tanpa PC)
1. Unggah seluruh isi folder ini ke repo GitHub (termasuk folder `.github`), branch `main`.
2. Buka tab **Actions**, tunggu "Build & Release APK" selesai.
3. Unduh artifact **Ac3Amp-debug-apk**, ekstrak, lalu pasang `app-debug.apk`.

Kalau versi lama sudah terpasang dan pemasangan ditolak, hapus dulu versi lama.

## Catatan
- File AC3 yang tidak muncul otomatis: tekan ikon folder lalu pilih folder musiknya.
- Decoder FFmpeg berasal dari proyek Jellyfin (GPL-3.0). Jika APK dibagikan ke orang lain,
  sertakan juga kode sumbernya dengan lisensi GPL-3.0.
- Link donasi: ubah `DONATE_URL` di `ui/EqScreen.kt`.
