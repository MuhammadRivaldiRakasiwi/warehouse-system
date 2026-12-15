# Panduan proyek warehouse-system

## Kompatibilitas Apache NetBeans

- Semua perubahan dalam proyek ini harus tetap dapat dibuka, diedit, dibangun, dan dijalankan lewat Apache NetBeans dengan konfigurasi Maven dan JDK proyek.
- Untuk tampilan Swing, simpan perubahan komponen, tata letak, dan properti visual di NetBeans GUI Builder agar tetap bisa diedit dari tab **Design**. Perbarui pasangan `.java` dan `.form` bersama saat mengubah desain.
- Letakkan logika aplikasi dan data dinamis di luar blok kode yang dikelola GUI Builder. Pertahankan penanda `GEN-BEGIN` dan `GEN-END` serta pengikatan event ketika mengubah form.
- Verifikasi build Maven dan jalankan pengujian form yang relevan saat mengubah tampilan. Laporkan jika tab **Design** belum diperiksa langsung.

Lihat [panduan edit UI di NetBeans](docs/EDIT_UI_NETBEANS.md) untuk alur kerja proyek.

<!-- postman-cli:installation:start -->
Postman CLI is installed on this device, and can be used for API Engineering work.
<!-- postman-cli:installation:end -->
