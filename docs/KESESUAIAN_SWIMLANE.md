# Kesesuaian dengan swimlane pilihan pengguna

Acuan adalah **gambar pertama**, `Swimlane_Sistem_Gudangin_Aja.png`, sesuai pilihan pengguna pada 29 November 2026. Gambar kedua tidak digunakan untuk menentukan waktu perubahan saldo atau otorisasi akhir.

| Langkah pada gambar pertama | Perilaku aplikasi | Verifikasi utama |
|---|---|---|
| Kredensial valid dan peran akun | Login memeriksa hash kata sandi dan akun aktif; dashboard/menu mengikuti Admin, Staff, Manager | `UserService`, `ContentFrame`, pemeriksaan peran oleh service |
| Admin mengelola barang, pemasok, rak, pengguna | Master hanya dapat diubah Admin; penghapusan mencatat alasan dan mempertahankan data historis | Pengujian penghapusan master dan akun nonaktif |
| Admin membuat tiga jenis penugasan | Menu Barang Masuk, Barang Keluar, dan Transfer Barang menggunakan form penugasan yang sama | `WorkflowPanel` + `.form`; penolakan penugasan oleh staf/Manager |
| Barang keluar perlu PO, barang, staf, dan jumlah | Referensi PO wajib, jumlah positif, staf aktif; ketersediaan diperiksa dalam transaksi database | `outboundNeedsPoAndOnlyAdminCanFinalizeAfterStaffReport` |
| Transfer perlu rak berbeda dan stok asal mencukupi | Rak asal/tujuan wajib aktif dan berbeda; unit asal dikunci agar tidak terpakai tugas lain | Pengujian validasi dan alokasi transfer |
| Keluar: FIFO, kurangi saldo, kunci seri, Menunggu Pelaksanaan | Seri dipilih dari penerimaan tertua; saldo dan batch berkurang saat penugasan disimpan; seri terkunci | Pengujian FIFO lintas rak, tanggal sama, alokasi bersamaan |
| Staf hanya melaksanakan penugasannya | Daftar/rincian tugas dibatasi staf penerima; staf tidak membuat transaksi sendiri | Pengujian kepemilikan tugas dan peran |
| Masuk: jumlah, tanggal, rak, pemasok jika relevan, seri UPS manual, foto | Staf mengisi data aktual; pemasok boleh internal/tidak relevan; seri UPS unik per unit; foto wajib | Pengujian penerimaan, pemasok, bukti, seri ganda |
| Keluar: ambil sesuai FIFO/PO dan ajukan penyelesaian dengan foto | Staf mengirim laporan dan foto; status menjadi Menunggu Verifikasi Admin | Pengujian alur keluar dan kegagalan approval |
| Transfer: pindahkan sesuai tugas dan laporkan | Staf hanya melaporkan jumlah/rak yang ditugaskan; saldo belum dipindah | `transferIsAssignedAndDoesNotMoveBalancesUntilAdminApproval` |
| Semua laporan diperiksa Admin | Ketiga jenis laporan memiliki tombol Setujui/Tolak khusus Admin | Pengujian otorisasi dan verifikasi semua jenis |
| Masuk disetujui: tambah saldo | Batch dan saldo aktual baru bertambah ketika Admin menyetujui | Pengujian penerimaan aktual dan klik ulang |
| Keluar disetujui: sahkan Sudah Keluar | Tidak mengurangi stok kedua kali; mencatat transaksi final, PO, waktu, seri, dan bukti | Pengujian pengeluaran dan riwayat |
| Transfer disetujui: kurangi asal, tambah tujuan | Perubahan dua rak dalam satu transaksi; tanggal asal FIFO dipertahankan | Pengujian transfer ke rak kosong dan rollback |
| Masuk/transfer ditolak: saldo tetap | Masuk tidak menambah saldo; transfer melepas alokasi tanpa memindah saldo | Pengujian penolakan penerimaan/transfer |
| Keluar ditolak: kembalikan saldo dan seri | Saldo kembali ke rak asal, seri tersedia lagi; snapshot seri pada tugas ditolak tetap ada | `rejectingOutboundRestoresOriginalRackAndSerialsExactlyOnceWithHistoryRetained` |
| Manager memantau saldo, status keluar, aktivitas, laporan | Menu Pemantauan memuat saldo/rak, status keluar/semua penugasan, seri, riwayat; cetak/tinjau JasperReports dan ekspor CSV | Pengujian akses Manager dan laporan multipage |

Status internal: `MENUNGGU_PELAKSANAAN` → `MENUNGGU_VERIFIKASI_ADMIN` → `DISETUJUI` (masuk), `SUDAH_KELUAR` (keluar), atau `SELESAI_TRANSFER`. Penolakan memakai `DITOLAK` dan menyimpan alasannya.

Penerimaan yang ditolak dapat diperbaiki staf lalu diajukan kembali. Pengeluaran/transfer yang ditolak sudah melepas unitnya; kelanjutan pekerjaan memerlukan penugasan baru oleh Admin.

Referensi PO diisi dari dokumen yang dimiliki Admin dan dipakai untuk mencocokkan laporan/foto. Aplikasi tidak membuat PO atau surat jalan. Foto transfer boleh dilampirkan; foto wajib berlaku pada penerimaan dan pengeluaran, sebagaimana langkah staf pada gambar.

Migrasi versi 2 menambah kolom dan snapshot seri tanpa menghapus transaksi lama. Penugasan keluar lama yang belum selesai dipindahkan ke aturan pengurangan saat penugasan secara atomik dan hanya sekali. PO yang belum tersedia pada tugas lama harus dilengkapi Admin saat persetujuan. Saldo awal lama tetap memiliki penanda tanggal tidak diketahui; urutan antarunit lama tidak dapat dipastikan tanpa data penerimaan asal.

Pemeriksaan otomatis menggunakan database sementara H2 mode MySQL, bukan transaksi percobaan pada gudang asli. Kode layout aktif tetap memiliki pasangan `.java` dan `.form` agar dapat diedit di NetBeans.
