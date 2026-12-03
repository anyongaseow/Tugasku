# Tugasku

Aplikasi task manager Android yang berjalan sepenuhnya offline. Semua data tersimpan di perangkat: tidak perlu akun, tidak perlu internet.

Versi saat ini: **0.3.1** · Android 8.0 (API 26) ke atas · Bahasa Indonesia dan Inggris

## Fitur utama

- **Quick Add** dengan bahasa sehari-hari, Indonesia atau Inggris (misalnya "rapat besok jam 9 #kantor"), dari aplikasi, widget, shortcut, atau menu Share.
- **Hari ini, Mendatang, Inbox**, dan pencarian teks penuh.
- **Proyek** dengan tampilan Tugas, Selesai, Timeline (Gantt), Kalender, dan Lampiran.
- **Papan status** (To do, In progress, Review, Selesai) dengan drag-and-drop.
- **Tugas berulang** (harian, mingguan, bulanan, hari tertentu).
- **Pengingat** dengan aksi langsung dari notifikasi (selesai, tunda), dan tetap berjalan setelah HP restart.
- **Pencatat waktu** per tugas dan feed aktivitas.
- **Ringkasan** berisi grafik status, mingguan, dan prioritas.
- **Lampiran file** dan foto pada tugas.
- **Widget** layar utama: daftar Hari ini dan Tambah cepat.
- **Backup dan ekspor** ke JSON, CSV, dan ICS, plus backup lokal harian otomatis.

## Isi repo

| Folder | Isi |
| --- | --- |
| [`android/`](android/) | Source code aplikasi (Kotlin, Jetpack Compose, Room). Detail arsitektur ada di [android/README.md](android/README.md). |
| [`docs/`](docs/) | [Panduan Pemakaian Tugasku](docs/Panduan%20Pemakaian%20Tugasku.pdf) (PDF) untuk pengguna. |
| [`reports/`](reports/) | Laporan riset fitur aplikasi task manager Android. |
| [`research_notes/`](research_notes/) | Catatan riset pendukung: fitur ClickUp/Asana, aplikasi lain, tren 2025–2026, implementasi offline di Android. |

## Build

Butuh JDK 17+ (JBR bawaan Android Studio cukup) dan Android SDK platform 34. Jalankan dari folder `android/`:

```powershell
.\gradlew.bat :app:testDebugUnitTest
.\gradlew.bat :app:assembleDebug
```

APK debug ada di `android/app/build/outputs/apk/debug/`.

Untuk APK release yang ditandatangani, jalankan `android/scripts/release.ps1`. Skrip ini membuat keystore di `android/keystore/` pada pemakaian pertama, lalu meminta password-nya. Password hanya diteruskan lewat environment variable, dan keystore tidak ikut di-commit. Simpan keystore beserta password-nya di tempat aman: tanpa keduanya, update aplikasi tidak bisa ditandatangani lagi.

## Teknologi

Kotlin · Jetpack Compose (Material 3) · Room (FTS4) · DataStore · WorkManager · AlarmManager · Glance (widget) · kotlinx.serialization
