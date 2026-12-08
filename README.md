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

## Fitur tambahan di v4 (semua yang sebelumnya "belum")
| Fitur | Detail |
|---|---|
| Google Drive | Tempel access token → tes koneksi, unggah resumable (stream), unduh, hapus, daftar berkas dengan struktur folder |
| GitHub | PAT + repo (pilih dari daftar / buat baru), unggah (≤25 MB), unduh, hapus, daftar via git tree |
| Auto-backup | WorkManager periodik (1–24 jam), Wi-Fi saja / saat mengisi daya, pilih album, tujuan Telegram/Drive/GitHub, catatan berkas yang sudah terunggah, tombol "Cadangkan sekarang" |
| Backup `.nexora` | Ekspor/pulihkan konfigurasi, format PBKDF2-SHA256 + AES-256-GCM sama dengan web (membaca `secrets`/`tgConfig` dari backup web) |
| Aman (brankas) | Enkripsi AES-256-GCM per potongan 1 MB, kunci Android Keystore, tambah dari picker atau dari seleksi Foto, pratinjau, kembalikan ke galeri, hapus asli opsional |
| Duplikat | Cloud (berdasarkan SHA-256 caption) dan perangkat (ukuran → SHA-256), pindah ke sampah / hapus massal |
| Sampah | Sampah lunak 30 hari untuk berkas Telegram: pulihkan, hapus permanen, kosongkan, auto-purge |
| Riwayat | Log aktivitas (unggah, unduh, backup, hapus, login) |
| Storage & Analitik | Ringkasan, bar per jenis, tren 6 bulan, 10 berkas & folder terbesar |
| Pratinjau | Gambar, video/audio (Media3), PDF (PdfRenderer), teks/kode — dari Cloud dan brankas |
| Viewer | Pinch-zoom + pan, double-tap, pager terkunci saat zoom |
| Kunci aplikasi | Biometrik/kunci layar saat dibuka dan setiap kembali dari latar belakang |
| Pengaturan | Umum, Perilaku, Privasi, Memori (bersihkan cache), Tentang |

## Batasan yang perlu diketahui
- **Google access token berlaku ±1 jam** (sama seperti versi web). Login Google OAuth penuh butuh Client ID Anda sendiri — belum dibuat.
- GitHub Contents API membatasi ±25 MB per berkas.
- Pemulihan brankas ke galeri butuh Android 10+. Menghapus foto asli dari galeri (Android 11+) selalu meminta persetujuan sistem.
- Tampilan "kaca" memakai translusensi + gradien (bukan blur sungguhan) agar ringan di semua perangkat.
- Kode ditulis tanpa bisa dikompilasi di sandbox; build pertama mungkin menampilkan beberapa error kecil untuk diperbaiki bersama.
- `TdRepository` = port 1:1 dari `NexoraTdlibPlugin.java`; jika versi `classes3.jar` Anda memakai nama field berbeda, error kompilasi menunjuk barisnya.
