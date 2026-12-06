# Nexora Cloud — Native (Jetpack Compose + Material 3)

UI native sungguhan (bukan WebView/Capacitor). Application ID sama (`com.nexoracloud.app`),
jadi APK ini menggantikan versi web-wrapper di perangkat.

## Build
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

## Belum (sengaja, tahap berikutnya) — pemetaan dari versi web
| Fitur web | Rencana native |
|---|---|
| Telegram TDLib (login, channel, upload/download) | Pindahkan logika `NexoraTdlibPlugin.java` jadi `TdlibRepository` (Kotlin, Flow). `classes3.jar` + `libtdjni.so` masuk `app/libs` & `jniLibs` (lihat komentar di `app/build.gradle.kts`) |
| Google Drive / Foto, GitHub | Repository berbasis OkHttp/HttpURLConnection (logika dari `NexoraCloudHttpPlugin.java` & `cloudApis.ts`) |
| Antrean transfer + notifikasi | `NexoraTransferForegroundService` → WorkManager + foreground service |
| Backup `.nexora` (PBKDF2 + AES-GCM) | `javax.crypto`, format file sama agar backup web ↔ native kompatibel |
| Duplikat (SHA-256), Sampah, Aktivitas, Storage | Room database + layar Compose masing-masing |
| Aman: enkripsi berkas | Keystore + AES-GCM |
| Viewer: video/audio/PDF/kode | Media3 ExoPlayer, PdfRenderer |
| Pinch-zoom bebas di viewer | `transformable` + koordinasi dengan pager |

Setiap baris "Belum" sudah punya tempatnya di layar **Pengaturan → Cloud & Alat** (saat ini menampilkan toast).
