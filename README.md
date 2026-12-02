# Lunatide (Android)

Pemutar musik native: Kotlin, Jetpack Compose, Media3. Min. Android 8.0.

## Build
- **Android Studio:** Open folder ini, tunggu Gradle Sync, lalu Run.
- **GitHub:** push isi folder ini ke repo, buka tab Actions > Build APK, unduh artifact `lunatide-debug-apk`.
- **Terminal** (JDK 17 + Android SDK 35): `./gradlew assembleDebug`

## Fitur
Profil PIN (PBKDF2) dan sesi, pemutaran latar dengan notifikasi, antrean, playlist, suka,
pencarian dan urutan, scan musik perangkat, Studio (rakit lagu sendiri), Ramalan Nada,
misi harian, level, pencapaian, statistik 7 hari, equalizer, kecepatan, timer tidur,
mode diam, mode kalem.

## Sumber musik online
- **Audius**: API resmi dan gratis, artis dikreditkan.
- **YouTube Music**: lewat [NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor) (InnerTube, **tidak resmi**). Tidak ada izin dari Google, melanggar Ketentuan Layanan YouTube, bisa berhenti bekerja kapan saja, dan semua hak cipta milik pemiliknya. Pakai atas risiko sendiri. Tidak ada kode Metrolist yang disalin.

## Lisensi
GPL-3.0 (lihat `LICENSE`), karena memakai NewPipeExtractor yang berlisensi GPL-3.0.

## Catatan
- Proyek belum pernah di-build dengan Android SDK.
- PIN hanya kunci profil lokal, bukan enkripsi data.

## Rilis
Build otomatis lewat GitHub Actions. Tambahkan rahasia `KEYSTORE_PASSWORD` di Settings > Secrets and variables > Actions agar build bisa menandatangani APK. File `signing/release.jks` aman dipublikasikan selama kata sandinya tetap rahasia.
