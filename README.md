# Nexora Cloud — Native (Jetpack Compose + Material 3)

UI native sungguhan (bukan WebView/Capacitor). Application ID sama (`com.nexoracloud.app`),
jadi APK ini menggantikan versi web-wrapper di perangkat.

## Build
0. **Wajib sekali:** `./scripts/fetch-tdlib.sh` (unduh `classes3.jar` + `libtdjni.so` arm64-v8a; CI melakukannya otomatis)
- Android Studio (Koala+) → Open folder ini → Run, **atau**
- `./gradlew assembleDebug` (JDK 17, Android SDK 35), **atau**
- GitHub Actions: `.github/workflows/build-native-apk.yml`

## Sudah ada di kerangka ini
| Area | Isi |
|---|---|
| Tema | 8 paket (Liquid Glass, Google Foto, Material 3, Aurora, Sakura, Midnight OLED, Forest, Sunset) × terang/gelap/sistem, warna berpindah dengan animasi |
| Liquid | Latar mesh beranimasi (Canvas, tanpa blur mahal), permukaan kaca (translusen + kilau + tepi terang) |
| Gerak | Pegas kenyal saat ditekan, masuk berurutan (stagger), transisi layar arah-sadar, indikator nav bergeser, viewer zoom-in. Tingkat: Premium / Tenang / Mati |
| Navigasi | Bar atas ala Google Foto (kolom cari + avatar), kapsul nav melayang 4 tab, back-handler lengkap |
| Foto | Galeri perangkat nyata via MediaStore, grup per hari, izin media Android 8–15, thumbnail ber-cache |
| Album / Cari | Album otomatis per folder; pencarian nama + filter Foto/Video |
| Aman | Brankas dengan BiometricPrompt (sidik jari/wajah/kunci layar) — isi brankas belum |
| Viewer | Pager geser, double-tap zoom, info berkas |
| Pengaturan | Gaya Foto Lavender (grup kartu bundar); layar **Tampilan & Nuansa** berfungsi penuh |
| **Telegram (TDLib)** | Login lengkap: API ID/Hash → nomor → OTP → 2FA → registrasi, atau **QR**. Sesi tersimpan & dilanjutkan otomatis (database dienkripsi, kunci acak per-instalasi) |
| **Channel** | Pilih tujuan dari daftar chat (channel/grup/forum/Saved Messages) atau buat channel privat baru |
| **Cloud** | Daftar berkas channel (format caption `Folder:/File:/SHA256:` sama dengan versi web → data lama langsung terbaca), unduh ke `Download/Nexora Cloud`, hapus |
| **Upload** | Dari layar Cloud (pilih berkas), dari Foto (tekan lama → pilih banyak → Unggah), atau dari viewer. Folder otomatis `Cadangan/<album>` |
| **Transfer** | Antrean 2 paralel, progres real-time, batal / ulangi / buka hasil, **foreground service + notifikasi** agar jalan saat app ditutup |

## Belum — pemetaan dari versi web
| Fitur web | Rencana native |
|---|---|
| Google Drive / Foto, GitHub | Repository berbasis OkHttp/HttpURLConnection (logika dari `NexoraCloudHttpPlugin.java` & `cloudApis.ts`) |
| Auto-backup terjadwal | WorkManager memakai `TransferManager` yang sudah ada |
| Backup `.nexora` (PBKDF2 + AES-GCM) | `javax.crypto`, format sama agar kompatibel dengan versi web |
| Duplikat (SHA-256), Sampah, Aktivitas, Storage | Room + layar Compose masing-masing |
| Aman: enkripsi berkas | Keystore + AES-GCM (sekarang baru gerbang biometrik) |
| Viewer cloud: pratinjau video/audio/PDF | Media3 ExoPlayer, PdfRenderer |
| Proxy SOCKS5/MTProto | API sudah ada di `TdRepository.start(proxy=…)`, tinggal UI |
| Pinch-zoom bebas di viewer | `transformable` + koordinasi dengan pager |

Baris di **Pengaturan → Cloud & Alat** yang belum diport masih menampilkan toast.

## Catatan teknis
- `TdRepository` = port 1:1 dari `NexoraTdlibPlugin.java` (semua pemanggilan `TdApi.*` dipertahankan persis).
  Jika `classes3.jar` Anda berbeda versi dan ada nama field yang berubah, error kompilasi akan menunjuk baris yang tepat.
- Kerangka ini ditulis tanpa bisa dikompilasi di sandbox; build pertama mungkin menampilkan beberapa error kecil untuk diperbaiki bersama.
