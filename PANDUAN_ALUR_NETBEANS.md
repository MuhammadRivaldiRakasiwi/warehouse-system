# Panduan Gudangin.aja dan NetBeans

Aplikasi mengikuti **swimlane pertama**, sesuai pilihan pengguna pada 29 November 2026. Pemetaan langkah dan pengujiannya tersedia di [Kesesuaian Swimlane](docs/KESESUAIAN_SWIMLANE.md).

## Membuka dan menjalankan

1. NetBeans: **File > Open Project**, pilih folder ini yang berisi `pom.xml`.
2. Gunakan **JDK 25**. Di komputer ini tersedia pada `C:\Program Files\Apache NetBeans\jdk`.
3. Klik kanan proyek > **Clean and Build**, lalu **Run / F6**.
4. Login memakai akun database yang sudah ada. Peran: `admin`, `staff`, dan `manager`.

```powershell
mvn clean verify
java -jar target/warehouse-system-1.0-SNAPSHOT-app.jar
```

JAR `-app.jar` menyertakan dependensi. Main class adalah `com.mycompany.warehouse.system.view.FormLogin`; Run/Debug NetBeans menggunakan `nbactions.xml`. Build pertama memerlukan akses Maven Central. Tes memakai database sementara yang terpisah dari data gudang asli.

## Konfigurasi dan migrasi

Koneksi bawaan proyek tetap tersedia. Untuk database berbeda, salin `.env.example` menjadi `.env` lalu sesuaikan nilai tanpa tanda kutip. Jalankan dari folder proyek. Pengaturan juga dapat diberikan melalui environment variable atau opsi JVM `-DDB_URL`, `-DDB_USERNAME`, dan `-DDB_PASSWORD`.

Saat login, aplikasi menyiapkan tabel dari `src/main/resources/db/workflow.sql` dan kolom yang belum tersedia. Akun koneksi perlu dapat menambah tabel/kolom; aplikasi tidak mengubah pengaturan izin database. Migrasi bisnis berjalan atomik dengan penanda versi:

- Versi 1: saldo lama dijadikan batch SALDO-AWAL tanpa mengubah angkanya.
- Versi 2: menambah PO, rak tujuan, penanda saldo keluar, dan snapshot seri penugasan. Tugas keluar lama yang masih menunggu dipindahkan ke aturan pengurangan saat penugasan, hanya sekali. Transaksi keluar lama yang sudah selesai tidak dikurangi ulang.

PO yang belum tersedia pada tugas keluar lama dapat dilengkapi Admin pada form verifikasi sebelum menyetujui. Data historis yang sudah selesai tetap dipertahankan.

Tanggal masuk tiap unit SALDO-AWAL tidak diketahui. Nilai internal `1970-01-02` hanya penanda, bukan tanggal penerimaan asli. Saldo awal diprioritaskan sebelum penerimaan baru; urutan antarunit lama tidak dapat dipastikan. Admin perlu mendaftarkan nomor seri UPS saldo awal sebelum unit dapat ditugaskan.

Migrasi menolak saldo negatif atau pasangan barang/rak ganda. Semua komputer yang memakai database yang sama perlu menggunakan versi aplikasi terbaru. Perubahan saldo melalui program lama/SQL di luar alur akan menyebabkan pemeriksaan konsistensi menolak transaksi selanjutnya. Koneksi memakai waktu sesi UTC+7; tampilan laporan menggunakan WIB.

## Peran

| Kegiatan | Admin | Staf | Manager |
|---|---|---|---|
| Kelola barang, pemasok, rak, pengguna | Ya | Tidak | Tidak |
| Buat tugas masuk, keluar, transfer | Ya | Tidak | Tidak |
| Isi laporan dan bukti pelaksanaan | Tidak | Hanya tugas sendiri | Tidak |
| Setujui/tolak semua jenis laporan | Ya | Tidak | Tidak |
| Pantau saldo, riwayat, laporan | Ya | Ya | Ya |

Daftar/rincian penugasan staf dibatasi ke tugas miliknya. Inventaris dan riwayat stok umum dapat dipantau semua peran. Manager dapat membaca status seluruh penugasan tetapi tidak mengubah transaksi.

## Barang masuk

1. Admin memilih barang, staf, dan rencana penerimaan lalu **Buat penugasan**. Status **Menunggu Pelaksanaan**; saldo tetap.
2. Staf memilih tugasnya dan mengisi jumlah aktual, tanggal, rak tujuan, pemasok jika relevan, kondisi, harga, keterangan, serta nomor seri manual UPS. Pemasok dapat dipilih **Tidak relevan / internal**.
3. Staf memilih foto JPG/PNG maksimum 8 MB lalu **Kirim laporan penerimaan**. Status **Menunggu Verifikasi Admin**; saldo tetap.
4. Admin memeriksa rincian dan **Lihat foto bukti**, lalu **Setujui laporan** atau **Tolak laporan** dengan catatan.
5. Jika disetujui, saldo rak bertambah menurut jumlah aktual, batch FIFO dibuat, dan transaksi/riwayat disimpan bersama. Jika ditolak, saldo tetap; staf dapat memperbaiki dan mengirim ulang laporan.

Jumlah aktual boleh berbeda dari jumlah rencana; keduanya ditampilkan. Pemasok internal pada transaksi final dipetakan ke data pemasok internal agar tetap kompatibel dengan tabel penerimaan lama.

## Barang keluar

1. Admin memilih jenis barang dan jumlah. Sistem menampilkan **nomor seri FIFO otomatis**, tanggal penerimaan asal, dan rak pengambilan. Admin tidak memilih seri atau rak secara acak.

   Kolom rak mengikuti hasil alokasi barang tersebut. Jika alokasi berasal dari beberapa batch/rak, semua rak ditampilkan dengan total jumlah yang diambil dari masing-masing rak. Barang tanpa nomor seri juga menampilkan rak dan jumlah pada form utama. Saat barang/jumlah berganti, hasil lama langsung dikosongkan sampai alokasi baru siap.
2. Admin mengisi **referensi PO wajib** (maksimum 50 karakter), staf pelaksana, tujuan, penerima, dan instruksi. Referensi berasal dari dokumen PO yang dimiliki Admin; aplikasi tidak membuat PO. Tujuan dan penerima masing-masing maksimum 200 karakter mengikuti tabel transaksi lama.
3. Saat **Buat penugasan** disimpan, sistem memeriksa stok bebas, mengurangi saldo rak dan batch, mengunci seri, dan menetapkan **Menunggu Pelaksanaan** dalam satu transaksi.
4. Staf membuka rincian PO/seri/rak, mengambil unit sesuai penugasan, melampirkan foto, dan memilih **Ajukan penyelesaian**. Status menjadi **Menunggu Verifikasi Admin**. Staf tidak mengesahkan status akhir.
5. Admin mencocokkan foto dengan PO dan rincian tugas. Jika disetujui, status disahkan **Sudah Keluar** dan transaksi final dicatat. Saldo tidak dikurangi untuk kedua kali.
6. Jika ditolak, saldo kembali ke **rak asal** dan seri tersedia kembali. Alokasi serta foto pada riwayat tugas yang ditolak tetap dapat dilihat. Admin perlu membuat penugasan baru jika pekerjaan akan dilanjutkan.

FIFO memakai tanggal penerimaan asal, lalu waktu laporan bila tanggal sama. Transfer rak mempertahankan prioritas penerimaan tersebut. Seri dalam satu penerimaan yang sama dapat dipilih menurut nomor seri. Pratinjau belum mengunci stok; penyimpanan menghitung ulang ketersediaan dan menampilkan seri final pada tugas yang baru dibuat.

Pembatalan tugas keluar yang belum selesai juga mengembalikan saldo dan seri, hanya sekali, dengan alasan tercatat. Pengembalian akibat penolakan/pembatalan dapat ditelusuri pada riwayat berreferensi akhiran `-RET`, beserta saldo sebelum dan sesudah.

## Transfer antar rak

1. **Admin** membuka Transfer Barang dan memilih barang, staf, **rak asal, rak tujuan yang berbeda, serta jumlah**.

   Daftar rak asal hanya memuat rak yang memiliki stok bebas barang terpilih; rak dengan saldo nol atau seluruh unit terkunci tidak ditawarkan. Rak tujuan tetap dapat dipilih dari seluruh rak aktif, termasuk rak kosong.
2. Sistem memeriksa stok bebas di rak asal dan membuat penugasan. Unit/seri transfer dikunci agar tidak terpakai tugas lain, tetapi saldo kedua rak belum berubah.
3. **Staf yang ditugaskan** memindahkan barang sesuai rincian lalu **Ajukan penyelesaian**, dengan keterangan. Foto boleh dilampirkan.
4. **Admin** menyetujui/menolak laporan. Persetujuan mengurangi saldo asal dan menambah saldo tujuan dalam satu transaksi, mencatat riwayat kedua rak, serta mempertahankan tanggal penerimaan asal. Rak tujuan boleh belum mempunyai baris inventaris.
5. Penolakan/pembatalan tidak memindahkan saldo; alokasi dilepas. Tugas yang ditolak memerlukan penugasan baru dari Admin jika dilanjutkan.

Transfer langsung oleh staf atau Admin melalui form lama telah ditutup. Menu aktif menggunakan alur penugasan dan verifikasi.

## Nomor seri

Barang dengan kata UPS pada nama/kategori wajib memiliki satu nomor seri manual per unit penerimaan. Seri diseragamkan menjadi kapital, maksimum 120 karakter, dan hanya memakai huruf, angka, titik, minus, garis bawah, atau garis miring. Isi satu per baris atau pisahkan dengan koma/titik koma.

Seri harus unik di seluruh barang, termasuk laporan penerimaan yang menunggu dan unit yang sudah keluar. Database juga memiliki kunci unik. Jika barang selain UPS diberi seri, jumlah seri harus sesuai jumlah unit.

Untuk saldo awal: Admin membuka **Pemantauan > Inventaris, FIFO, nomor seri, dan riwayat**, memilih **Batch FIFO**, memilih SALDO-AWAL, lalu **Daftarkan seri saldo awal** dengan catatan sumber. Nomor seri penerimaan tidak dibuat otomatis; pemilihan seri pengeluaran dilakukan otomatis.

## Pemantauan dan laporan

Menu **Pemantauan** pada bilah menu atas menyediakan:

- **Stok per rak**: saldo tercatat, unit dikunci untuk transfer, saldo bebas dialokasikan, serta jumlah menunggu pengeluaran yang sudah dikurangi pada penugasan.
- **Status barang keluar**: referensi, PO, jumlah, staf, status pelaksanaan/verifikasi, dan waktu selesai.
- **Status penugasan**: seluruh jenis tugas; staf melihat tugasnya sendiri.
- **Batch FIFO**, **Nomor seri**, **Riwayat stok**, dan **Riwayat aktivitas**.

Rentang tanggal bersifat inklusif dan bisa lintas tahun. Tanggal memfilter status/riwayat; saldo/batch/seri menunjukkan keadaan terkini. Klik **Tampilkan** untuk memperbarui data. **Cetak / Tinjau laporan** memakai JasperReports berdasarkan hasil filter yang dimuat; **Ekspor CSV** menyimpan data yang sama.

Foto bukti disimpan sebagai data di database sehingga dapat dibuka dari komputer lain dengan akses akun yang sesuai.

Penghapusan master meminta alasan dan menonaktifkan data agar riwayat tetap ada. Master yang masih digunakan saldo/tugas aktif tidak dapat dinonaktifkan. Akun nonaktif tidak dapat login/menerima tugas baru; Admin tidak dapat menonaktifkan dirinya sendiri.

## Mengubah tampilan di NetBeans

- **`WorkflowPanel.java` + `WorkflowPanel.form`**: form aktif untuk Barang Masuk, Barang Keluar, dan Transfer Barang. Mode ditentukan oleh constructor; constructor tanpa argumen tidak mengakses database.
- **`MonitoringPanel.java` + `MonitoringPanel.form`**: inventaris, status, seri, riwayat, cetak, dan ekspor.
- Form login, dashboard, master, dan ContentFrame tetap memiliki pasangan Java/Form aslinya.

Buka file Java > **Design** untuk mengubah kontrol dan layout. Logika ditulis pada **Source** di luar blok `GEN-BEGIN`/`GEN-END`. Aturan transaksi berada di `service/WorkflowService.java`; laporan cetak berada di `service/InventoryReportService.java`. Menu Pemantauan dipasang melalui `setupMonitoringMenu()` pada ContentFrame.

`BarangMasukPanel`, `BarangKeluarPanel`, dan `TransferBarangPanel` lama dipertahankan sebagai referensi desain; ketiganya tidak dipakai navigasi transaksi aktif. Untuk mengubah layar transaksi, edit **WorkflowPanel**.

Layout aktif kini dimiliki file `.form` dan dikelola lewat GUI Builder. Generator bootstrap `tools/generate_workflow_forms.py` telah dinonaktifkan agar edit dari Design tidak tertimpa. Lihat `docs/EDIT_UI_NETBEANS.md` untuk pemetaan semua form, pengaturan layout, serta kartu transaksi.

## Pengujian

`mvn test` menguji JDBC pada H2 mode MySQL: penerimaan aktual, persetujuan/penolakan, PO wajib, FIFO lintas rak, penugasan bersamaan, pengurangan saldo saat penugasan, verifikasi Admin, pengembalian tepat sekali, snapshot seri, transfer melalui tugas, rollback, peran, migrasi lama, dan riwayat lintas tahun. Laporan Jasper juga diuji kompilasi, pagination, dan rendering. Descriptor form diperiksa terhadap komponen Java.

Uji penerimaan operasional memakai tiga akun: Admin memberi tugas, staf melaporkan, lalu Admin menyetujui/menolak. Bandingkan saldo pada setiap tahap, termasuk penolakan pengeluaran dan transfer. Manager memantau status dan laporan.

Lingkup tetap tidak mencakup sewa, surat jalan, stock opname, atau pengeluaran fisik tanpa transaksi Admin. Pencatatan bergantung pada transaksi serta laporan pengguna.
