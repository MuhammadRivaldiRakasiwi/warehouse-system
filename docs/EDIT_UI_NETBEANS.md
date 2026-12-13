# Mengedit tampilan melalui NetBeans Design

Layout tampilan aktif sekarang disimpan dalam pasangan `.java` dan `.form`. Susunan kartu, input, tabel, sidebar, tab, warna, font, border, dan ukuran sudah menjadi properti form. Aplikasi tidak lagi membangun ulang susunan halaman melalui `WarehouseLayouts` saat dijalankan.

## Membuka dan mengubah tampilan

1. Buka project `warehouse-system` di NetBeans, lalu lakukan **Clean and Build** sekali agar komponen project tersedia.
2. Di **Source Packages > com.mycompany.warehouse.system.view**, buka file Java yang ingin diedit.
3. Pilih tab **Design**. Gunakan **Inspector/Navigator** untuk memilih panel, tab, kartu, label, input, atau tombol di dalamnya.
4. Ubah teks statis, warna, font, border, atau `preferredSize` pada **Properties**. Susunan mengikuti layout manager panel, sehingga ukuran jendela tetap menyesuaikan.
5. Untuk memindahkan komponen, ubah constraint pada panel induknya atau pindahkan melalui Inspector. Pada GridBagLayout, gunakan **Customize Layout** untuk mengatur kolom, baris, `Insets`, `Fill`, dan `Weight`.
6. Simpan lalu jalankan project untuk melihat hasilnya. Bagikan kedua file `.java` dan `.form` kepada teman, atau commit keduanya bersama.

## Form yang diedit

| Bagian | Buka tab Design pada |
| --- | --- |
| Isi halaman login: branding, input, tombol, status | `LoginPanel.java` |
| Jendela dan ukuran minimum login | `FormLogin.java` |
| Header, sidebar, navigasi, area konten aplikasi | `ContentFrame.java` |
| Dashboard Admin | `DashboardAdmin.java` |
| Dashboard Manager | `DashboardManager.java` |
| Dashboard Staf | `DashboardStaff.java` |
| Data barang | `BarangPanel.java` |
| Data pengguna | `UserPanel.java` |
| Data pemasok | `SupplierPanel.java` |
| Data rak | `RakPanel.java` |
| Penugasan, barang masuk/keluar, transfer, verifikasi | `WorkflowPanel.java` |
| Pemantauan, periode, ekspor dan laporan | `MonitoringPanel.java` |

`FormLogin` menampung komponen `LoginPanel`. Untuk mengubah isi login, buka `LoginPanel` sendiri; ini merupakan JPanel Form dengan constructor publik tanpa argumen.

## Mempertahankan tampilan yang rapi

- `BorderLayout` membagi halaman menjadi judul, isi, dan aksi; panel isi tumbuh mengikuti jendela.
- `GridBagLayout` menempatkan input dan label. Pertahankan `Fill: Horizontal` dan `Weight X: 1` untuk kolom yang perlu melebar.
- `GridLayout` menjaga kartu ringkasan dan kelompok tombol tetap seragam.
- `JScrollPane` menampung formulir panjang atau tabel lebar; judul dan aksi tetap mudah dijangkau.
- Tab dashboard dan transaksi merupakan `JTabbedPane` biasa dan dapat dipilih di Inspector.

Pada `WorkflowPanel`, `extraFieldsPanel` memakai **CardLayout** untuk pemasok, rak tujuan transfer, atau referensi PO. `detailsFieldsPanel` memiliki kartu rincian masuk dan keluar. Pilih kartu di Inspector untuk mengedit isinya. Nama kartu dipakai oleh logika pemilihan jenis transaksi; gunakan fasilitas refactoring bila perlu mengubah nama variabel.

Warna utama: biru `#2563EB`, header `#1E293B`, sidebar `#0F172A`, permukaan `#F8FAFC`, border `#CBD5E1`, hijau `#00996D`. Font utama Segoe UI 13; judul halaman 23 tebal, judul kartu 16 tebal.

## Bagian dinamis tetap di Source

Status dan referensi transaksi, angka dashboard, isi tabel, pilihan dari database, hak akses, serta kondisi tombol/kolom tetap mengikuti data dan peran pengguna. Label dinamis dapat berubah ketika aplikasi berjalan. Posisi, parent, constraint layout, ukuran, font, dan warna komponen tidak disusun ulang oleh alur tersebut.

`WarehouseTheme` memasang renderer tabel serta gaya penggambaran tombol dan tab. Properti visual komponen berada di `.form`; detail penggambaran dapat sedikit berbeda dari preview Designer sesuai Look and Feel NetBeans. `DesignerSupport` menjaga pengikatan baris terpilih dan mempertahankan lebar kolom yang dikonfigurasi melalui form saat model tabel dimuat ulang.

Blok `GEN-BEGIN`/`GEN-END` dikelola NetBeans. Letakkan logika tambahan pada event handler atau metode di luar blok tersebut. Generator bootstrap lama dinonaktifkan agar tidak menimpa edit dari Design.

## Verifikasi

`mvn clean package -Dwarehouse.preview=true` memeriksa kecocokan descriptor dengan komponen Java, hubungan parent dan jenis layout, event handler dan nama kartu, ketahanan properti Designer terhadap perubahan status, reload kolom tabel, render halaman pada dua ukuran, serta aturan transaksi pada database H2 terisolasi. Pratinjau tersimpan di `target/preview-*.png`.

Jika NetBeans tersedia di `C:/Program Files/Apache NetBeans`, pengujian tambahan membaca nilai border descriptor memakai parser NetBeans itu secara terisolasi. Lokasi lain dapat diberikan melalui `-Dwarehouse.netbeansHome=...`. Pengujian ini tidak membuka atau mengendalikan jendela IDE dan akan dilewati jika instalasi tidak tersedia.
