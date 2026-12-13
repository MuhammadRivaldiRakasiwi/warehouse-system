# Warehouse System

Aplikasi persediaan gudang Java Swing + Maven untuk Admin, Staf, dan Manager. Membutuhkan JDK 25 serta koneksi ke database MySQL/TiDB proyek.

Alur mengikuti swimlane pertama: Admin menugaskan barang masuk, barang keluar dengan PO, atau transfer rak; staf melaporkan pelaksanaan; Admin memverifikasi semua laporan. Saldo keluar dikurangi saat penugasan dan dikembalikan jika laporan ditolak. Status Sudah Keluar disahkan Admin. Saldo masuk dan transfer berubah setelah persetujuan. Nomor seri keluar dipilih otomatis menurut FIFO.

## NetBeans

1. File > Open Project > pilih folder ini.
2. Gunakan Java Platform JDK 25.
3. Clean and Build, lalu Run Project (F6).
4. Login menggunakan akun database yang sudah ada.

Panduan lengkap: [PANDUAN_ALUR_NETBEANS.md](PANDUAN_ALUR_NETBEANS.md).

Seluruh tampilan aktif mempunyai pasangan `.java` dan `.form` untuk tab **Design** NetBeans: login, navigasi, dashboard, master, pemantauan, dan transaksi. Isi login diedit pada `LoginPanel.java`; transaksi memakai `WorkflowPanel.java`. Lihat [panduan edit UI NetBeans](docs/EDIT_UI_NETBEANS.md) untuk daftar form dan cara mengubah layout tanpa kehilangan tema.

## Build dan tes

```powershell
mvn clean verify
java -jar target/warehouse-system-1.0-SNAPSHOT-app.jar
```

JAR `-app.jar` menyertakan dependensi. Tes berjalan di database sementara, terpisah dari data gudang asli.

Koneksi bawaan tetap tersedia. Untuk database berbeda, salin `.env.example` menjadi `.env`, lalu sesuaikan URL dan kredensial. Migrasi tambahan dijalankan saat login pertama. Saldo dan transaksi lama dipertahankan; tanggal unit lama yang tidak diketahui ditandai sebagai SALDO-AWAL.

Sumber aturan transaksi: `src/main/java/com/mycompany/warehouse/system/service/WorkflowService.java`. Sumber migrasi: `src/main/resources/db/workflow.sql`.
