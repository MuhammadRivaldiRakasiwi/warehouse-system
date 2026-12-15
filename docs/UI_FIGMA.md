# UI desktop berdasarkan referensi Figma

Referensi: https://www.figma.com/design/C7Z3w5Swdo07AUssJdLQep/Untitled?node-id=0-1

Tampilan diterapkan dengan komponen Java Swing: header dan sidebar gelap, aksi biru untuk penugasan, hijau untuk penerimaan/persetujuan, ungu untuk pengeluaran, dan sian untuk transfer.

## Menggunakan tampilan

1. Login dengan akun sesuai peran, lalu pilih Barang Masuk (SN), Barang Keluar (FIFO), atau Transfer Antar Rak.
2. Admin membuka pop-up formulir lewat **+ Buat penugasan** pada daftar. Kolom mengikuti jenis transaksi. Gunakan **Kembali ke daftar** untuk kembali ke tabel.
3. Staf membuka **Daftar Penugasan**, memilih baris, lalu klik **Buka penugasan terpilih**. Klik dua kali atau Enter juga membuka tugas.
4. Panel kanan menyediakan tab **Instruksi** untuk aturan dan detail FIFO serta tab **Saldo Rak** untuk barang terpilih.
5. Setelah staf mengirim laporan, Admin memeriksa detail di **Instruksi** dan pratinjau di **Foto Bukti**. Tombol **Lihat foto bukti** membuka foto lebih besar. Keputusan tetap diproses oleh `WorkflowService`.

Referensi enam artboard dipetakan ke jenis transaksi dan peran pengguna. Formulir memuat kolom operasional tambahan yang diperlukan aplikasi, seperti staf, tanggal, harga, dan catatan. Tata letak menyesuaikan ukuran jendela dan menggunakan scroll untuk formulir panjang.

## Sumber dan verifikasi

- File `.form`: susunan halaman, kartu, warna, tipografi, ukuran, dan border yang dapat diubah dari tab Design.
- `WarehouseTheme.java`: penggambaran tombol, tab, dan renderer tabel tanpa membangun ulang layout halaman.
- `LoginPanel.java`: tampilan login dengan status inline dan kontrol tampilkan password; autentikasi tetap berada di `FormLogin`/`UserService`.
- `ContentFrame.java`: tampilan navigasi aplikasi.
- `WorkflowPanel.java` / `.form`: daftar, formulir, FIFO, saldo rak, dan pemeriksaan laporan. Blok komponen dan descriptor tetap dapat dibaca NetBeans. Pengaturan peran dan styling berada di luar blok generated.
- `tools/generate_workflow_forms.py`: entry point bootstrap lama yang telah dinonaktifkan untuk melindungi edit Designer.
- `mvn test -Dwarehouse.preview=true`: pengujian transaksi, navigasi peran, pengikatan rak, descriptor, dan gambar pratinjau di `target/preview-*.png`. Transaksi diuji dengan H2 terisolasi; pratinjau tidak memakai data produksi.

## Penyelarasan menu lain

Login, dashboard Admin/Manager/Staf, Barang, Pengguna, Pemasok, Rak, dan Pemantauan memakai tema yang diturunkan dari referensi. Menu tersebut tidak mempunyai artboard khusus, sehingga komposisinya disesuaikan dengan kebutuhan data aplikasi.

Pencarian dan tabel Data Master menggunakan lebar panel. Tombol tambah dan pemilihan baris membuka pop-up. Form panjang dapat digulir. Tabel lebar menyediakan scroll horizontal, sementara dashboard menggunakan tab untuk inventaris dan aktivitas. Pemilihan pengguna, pemasok, dan rak bekerja dengan mouse maupun keyboard, termasuk setelah tabel diurutkan/disaring.

Daftar Data Master dan penugasan menggunakan lebar area konten. Formulir terbuka di pop-up dengan area gulir agar judul dan tombol tetap mudah dijangkau. Semua komposisi aktif sudah dipindahkan ke descriptor `.form` dan blok komponen NetBeans. Runtime hanya mengatur data, perilaku, status, dan visibilitas sesuai peran; susunan halaman tidak dibangun ulang. Panduan lengkap tersedia di `docs/EDIT_UI_NETBEANS.md`.

`UiConsistencyTest` menguji komposisi halaman pada ukuran konten 1060×740 dan 890×640, pengikatan pengguna setelah sorting/filter, serta kontrol login. Constructor internal `false` membuat panel tanpa query database untuk pengujian render; constructor publik tetap memuat data aplikasi. Pratinjau UI memakai data kosong atau fixture lokal; pengujian transaksi memakai H2 terisolasi.
