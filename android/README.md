# Tugasku

Task manager Android yang berjalan sepenuhnya offline, dibangun dari PRD MVP (16 fitur, F01–F16).

## Build

Butuh JDK 17+ (JBR Android Studio cukup) dan Android SDK platform 34.

```bash
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug
./gradlew :app:assembleRelease
```

APK debug ada di `app/build/outputs/apk/debug/`. `local.properties` menunjuk ke SDK lokal dan tidak ikut di-commit.

## Struktur

| Paket | Isi |
| --- | --- |
| `core` | UUIDv7, version clock, fractional index, util tanggal |
| `data/db` | Entity Room dengan kolom siap-sinkron (`SyncMeta`), DAO, FTS |
| `data` | `AttachmentStore` (salin file ke `files/attachments/`, buka lewat FileProvider), `Repository` (setiap mutasi ditulis ke `outbox` dalam satu transaksi), pengaturan DataStore |
| `data/backup` | Ekspor/impor JSON, CSV, ICS; backup lokal harian (WorkManager) |
| `domain/parser` | Parser Quick Add bahasa Indonesia + Inggris |
| `domain/recurrence` | Subset RRULE RFC 5545 (FREQ, INTERVAL, BYDAY, BYMONTHDAY) |
| `reminders` | AlarmManager, notifikasi dengan aksi, penjadwalan ulang saat boot/ganti jam/update |
| `capture` | Share target, Quick Add dari widget/shortcut, dialog tunda |
| `widget` | Widget Glance: Hari ini (dengan checkbox) dan Tambah cepat |
| `ui` | Layar Compose: Ringkasan (grafik status/mingguan/prioritas, feed aktivitas, timer berjalan, Gantt, papan status, dokumen), Hari ini, Mendatang, Perencanaan (tab Tugas per tahap dengan aksi cepat, tab Proyek dengan ubin aksi dan kartu proyek), detail Proyek (Tugas/Selesai/Timeline/Kalender/Lampiran), Jelajah (termasuk Inbox), Detail, Cari, Pengaturan, Kesehatan pengingat |

## Status, waktu, dan aktivitas

Tugas punya `status` (todo, in_progress, review); tugas yang punya `completedAt` selalu dihitung selesai. Papan status memindahkan kartu lewat drag-and-drop; lepas di Selesai berarti menyelesaikan tugas. Catatan waktu ada di `time_entries`, hanya satu timer yang boleh berjalan. Feed aktivitas dibaca dari tabel `outbox`, jadi hanya mencakup 30 hari terakhir.

## Lampiran

File lampiran disalin ke penyimpanan privat aplikasi. Lampiran tugas tidak menyimpan `projectId` sendiri; tag proyeknya diambil dari tugas, jadi ikut pindah saat tugas dipindah proyek. Backup JSON hanya memuat metadata lampiran, bukan isi file; isi file ikut saat pindah perangkat (device transfer), tidak ikut backup cloud karena batas 25 MB.

## Penyimpangan dari PRD

- **Room 2.6.1 + FTS4**, bukan Room 3 + FTS5: mesin ini hanya punya SDK 34 dan versi library yang tersedia di cache. Skema tetap memakai kolom sinkron yang sama, jadi migrasi ke Room 3 tidak mengubah data.
- **RRULE ditulis sendiri** (subset yang dipakai aplikasi, dengan unit test), bukan dmfs lib-recur.
- **Tabel `task_project` belum dibuat**; tugas menyimpan `projectId` langsung. Multi-homing (Fase 2) butuh migrasi kecil.
- **Satu modul `app`**, belum dipisah `core-data`.
