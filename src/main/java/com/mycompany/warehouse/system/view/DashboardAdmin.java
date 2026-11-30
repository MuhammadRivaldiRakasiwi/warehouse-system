/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/GUIForms/JPanel.java to edit this template
 */
package com.mycompany.warehouse.system.view;

import com.mycompany.warehouse.system.service.DashboardService;
import com.mycompany.warehouse.system.util.Debouncer;
import com.mycompany.warehouse.system.util.TableUtil;
import com.mycompany.warehouse.system.util.UiWorker;
import javax.swing.JOptionPane;

/**
 *
 * @author ndesc
 */
public class DashboardAdmin extends javax.swing.JPanel {
    public static DashboardAdmin instance;

    private static final String[] KOLOM_AKTIFITAS =
            {"ID", "Jam", "Aktifitas", "Barang", "Lokasi", "Stok Sebelum", "Stok Sesudah"};
    private static final String[] KOLOM_INVENTORY =
            {"ID", "Nama Barang", "Lokasi", "Stok Terkini"};

    private static final String SELECT_AKTIFITAS = """
            SELECT sh.id, sh.waktu_transaksi, sh.jenis_transaksi, i.nama_item,
                   l.kode_lokasi, sh.stock_sebelum, sh.stock_sesudah
            FROM stock_history sh
            INNER JOIN items i ON sh.item_id = i.id
            INNER JOIN locations l ON sh.location_id = l.id
            """;
    private static final String SELECT_INVENTORY = """
            SELECT inv.id, i.nama_item, l.kode_lokasi, inv.stok_terkini
            FROM inventory inv
            INNER JOIN items i ON inv.item_id = i.id
            INNER JOIN locations l ON inv.location_id = l.id
            """;

    private static final TableUtil.RowMapper MAP_AKTIFITAS = rs -> new Object[]{
        rs.getInt("id"),
        rs.getString("waktu_transaksi"),
        rs.getString("jenis_transaksi"),
        rs.getString("nama_item"),
        rs.getString("kode_lokasi"),
        rs.getString("stock_sebelum"),
        rs.getString("stock_sesudah")
    };
    private static final TableUtil.RowMapper MAP_INVENTORY = rs -> new Object[]{
        rs.getInt("id"),
        rs.getString("nama_item"),
        rs.getString("kode_lokasi"),
        rs.getString("stok_terkini")
    };

    // Search dijalankan 350 ms setelah user berhenti mengetik (bukan per huruf)
    private final Debouncer searchActivityDebouncer = new Debouncer(350, this::cariActivity);
    private final Debouncer searchInventoryDebouncer = new Debouncer(350, this::cariInventory);

    // Nomor request terakhir per tabel: hasil query lama yang datang terlambat diabaikan
    private int requestAktifitas = 0;
    private int requestInventory = 0;

    private int currentPageAktifitas = 1;
    private final int dataPerPageAktifitas = 10;
    private int totalPageAktifitas = 0;

    private int currentPageInventory = 1;
    private final int dataPerPageInventory = 10;
    private int totalPageInventory = 0;

    /**
     * Creates new form DashboardAdmin
     */
    public DashboardAdmin() {this(true);}
    DashboardAdmin(boolean load) {
        initComponents();
        WarehouseTheme.install(this);
        instance = this;

        // Sembunyikan tombol Cari (search sudah realtime)


        // Search realtime (dengan debounce) untuk Aktifitas & Inventory
        TSearchActivity.getDocument().addDocumentListener(TableUtil.onChange(searchActivityDebouncer::trigger));
        TSearchInventory.getDocument().addDocumentListener(TableUtil.onChange(searchInventoryDebouncer::trigger));

        TableUtil.disablePagination(BPActivity, BNActivity);
        TableUtil.disablePagination(BPInventory, BNInventory);

        // Semua data dimuat di background, UI tetap responsif
        TAktifitas.setModel(TableUtil.readOnlyModel(KOLOM_AKTIFITAS,java.util.List.of()));
        TInventory.setModel(TableUtil.readOnlyModel(KOLOM_INVENTORY,java.util.List.of()));
        TableUtil.hideColumn(TAktifitas,0);TableUtil.hideColumn(TInventory,0);

        if(load){loadDataAktifitas();loadDataInventory();loadDataCount();}
    }

    /** Memuat angka kartu ringkasan (1 query, async). */
    public final void loadDataCount() {
        UiWorker.run(DashboardService::getAdminCounts, c -> {
            LUser.setText(String.valueOf(c.users()));
            LItem.setText(String.valueOf(c.items()));
            LSupplier.setText(String.valueOf(c.suppliers()));
            LLocation.setText(String.valueOf(c.locations()));
            LBarangMasuk.setText(String.valueOf(c.barangMasuk()));
            LBarangKeluar.setText(String.valueOf(c.barangKeluar()));
        }, null);
    }

    /** Memuat halaman aktifitas saat ini (async). */
    public final void loadDataAktifitas() {
        if (!TSearchActivity.getText().trim().isEmpty()) {
            cariActivity();
            return;
        }
        final int request = ++requestAktifitas;
        final int page = currentPageAktifitas;
        UiWorker.run(
                () -> TableUtil.queryPage(
                        "SELECT COUNT(*) FROM stock_history",
                        SELECT_AKTIFITAS + " ORDER BY sh.id DESC LIMIT ? OFFSET ?",
                        page, dataPerPageAktifitas, MAP_AKTIFITAS),
                result -> {
                    if (request != requestAktifitas) {
                        return;
                    }
                    currentPageAktifitas = result.page();
                    totalPageAktifitas = result.totalPages();
                    tampilkanAktifitas(result.rows());
                    LPActivity.setText(TableUtil.pageLabel(currentPageAktifitas, totalPageAktifitas));
                    TableUtil.updatePagination(BPActivity, BNActivity, currentPageAktifitas, totalPageAktifitas);
                },
                e -> tampilkanError(request == requestAktifitas, e));
    }

    private void cariActivity() {
        String keyword = TSearchActivity.getText().trim();
        if (keyword.isEmpty()) {
            loadDataAktifitas();
            return;
        }
        final int request = ++requestAktifitas;
        final String pola = TableUtil.like(keyword);
        UiWorker.run(
                () -> TableUtil.query(
                        SELECT_AKTIFITAS + """
                         WHERE sh.jenis_transaksi LIKE ?
                            OR i.nama_item LIKE ?
                            OR l.kode_lokasi LIKE ?
                         ORDER BY sh.id DESC
                         LIMIT 50
                        """,
                        MAP_AKTIFITAS, pola, pola, pola),
                rows -> {
                    if (request != requestAktifitas) {
                        return;
                    }
                    tampilkanAktifitas(rows);
                    LPActivity.setText("Hasil pencarian: " + rows.size());
                    TableUtil.disablePagination(BPActivity, BNActivity);
                },
                e -> tampilkanError(request == requestAktifitas, e));
    }

    private void tampilkanAktifitas(java.util.List<Object[]> rows) {
        TAktifitas.setModel(TableUtil.readOnlyModel(KOLOM_AKTIFITAS, rows));
        TableUtil.hideColumn(TAktifitas, 0);
    }

    /** Memuat halaman inventory saat ini (async, dengan pagination). */
    public final void loadDataInventory() {
        if (!TSearchInventory.getText().trim().isEmpty()) {
            cariInventory();
            return;
        }
        final int request = ++requestInventory;
        final int page = currentPageInventory;
        UiWorker.run(
                () -> TableUtil.queryPage(
                        "SELECT COUNT(*) FROM inventory inv "
                        + "INNER JOIN items i ON inv.item_id = i.id "
                        + "INNER JOIN locations l ON inv.location_id = l.id",
                        SELECT_INVENTORY + " ORDER BY inv.id DESC LIMIT ? OFFSET ?",
                        page, dataPerPageInventory, MAP_INVENTORY),
                result -> {
                    if (request != requestInventory) {
                        return;
                    }
                    currentPageInventory = result.page();
                    totalPageInventory = result.totalPages();
                    tampilkanInventory(result.rows());
                    LPInventory.setText(TableUtil.pageLabel(currentPageInventory, totalPageInventory));
                    TableUtil.updatePagination(BPInventory, BNInventory, currentPageInventory, totalPageInventory);
                },
                e -> tampilkanError(request == requestInventory, e));
    }

    private void cariInventory() {
        String keyword = TSearchInventory.getText().trim();
        if (keyword.isEmpty()) {
            loadDataInventory();
            return;
        }
        final int request = ++requestInventory;
        final String pola = TableUtil.like(keyword);
        UiWorker.run(
                () -> TableUtil.query(
                        SELECT_INVENTORY + """
                         WHERE inv.stok_terkini > 0
                           AND (i.nama_item LIKE ? OR l.kode_lokasi LIKE ?)
                         ORDER BY inv.id DESC
                         LIMIT 50
                        """,
                        MAP_INVENTORY, pola, pola),
                rows -> {
                    if (request != requestInventory) {
                        return;
                    }
                    tampilkanInventory(rows);
                    LPInventory.setText("Hasil pencarian: " + rows.size());
                    TableUtil.disablePagination(BPInventory, BNInventory);
                },
                e -> tampilkanError(request == requestInventory, e));
    }

    private void tampilkanInventory(java.util.List<Object[]> rows) {
        TInventory.setModel(TableUtil.readOnlyModel(KOLOM_INVENTORY, rows));
        TableUtil.hideColumn(TInventory, 0);
    }

    private void tampilkanError(boolean masihRelevan, Exception e) {
        if (masihRelevan) {
            JOptionPane.showMessageDialog(this, "Gagal memuat data: " + e.getMessage());
        }
    }
    /**
     * This method is called from within the constructor to initialize the form.
     * WARNING: Do NOT modify this code. The content of this method is always
     * regenerated by the Form Editor.
     */
    @SuppressWarnings("unchecked")
    // <editor-fold defaultstate="collapsed" desc="Generated Code">//GEN-BEGIN:initComponents
    private void initComponents() {
        this.setFont(new java.awt.Font("Segoe UI", 0, 13));
        this.setBackground(new java.awt.Color(255, 255, 255));
        this.setForeground(new java.awt.Color(15, 23, 42));
        this.setOpaque(true);
        this.setBorder(javax.swing.BorderFactory.createEmptyBorder(22, 24, 20, 24));
        this.setLayout(new java.awt.BorderLayout(20, 18));
        panel2 = new javax.swing.JPanel();
        panel2.setFont(new java.awt.Font("sansserif", 0, 12));
        panel2.setBackground(new java.awt.Color(255, 255, 255));
        panel2.setForeground(new java.awt.Color(0, 0, 0));
        panel2.setOpaque(true);
        panel2.setBorder(javax.swing.BorderFactory.createEmptyBorder(0, 0, 20, 0));
        panel2.setLayout(new java.awt.BorderLayout(0, 7));
        label3 = new javax.swing.JLabel();
        label3.setFont(new java.awt.Font("Segoe UI", 1, 23));
        label3.setBackground(new java.awt.Color(214, 217, 223));
        label3.setForeground(new java.awt.Color(15, 23, 42));
        label3.setOpaque(false);
        label3.setText("Dashboard Admin");
        label3.setHorizontalAlignment(10);
        label3.setVerticalAlignment(0);
        panel2.add(label3, "North");
        label4 = new javax.swing.JLabel();
        label4.setFont(new java.awt.Font("Segoe UI", 0, 13));
        label4.setBackground(new java.awt.Color(214, 217, 223));
        label4.setForeground(new java.awt.Color(100, 116, 139));
        label4.setOpaque(false);
        label4.setText("Ringkasan persediaan dan aktivitas operasional gudang.");
        label4.setHorizontalAlignment(10);
        label4.setVerticalAlignment(0);
        panel2.add(label4, "Center");
        this.add(panel2, "North");
        panel5 = new javax.swing.JPanel();
        panel5.setFont(new java.awt.Font("sansserif", 0, 12));
        panel5.setBackground(new java.awt.Color(214, 217, 223));
        panel5.setForeground(new java.awt.Color(0, 0, 0));
        panel5.setOpaque(false);
        panel5.setLayout(new java.awt.BorderLayout(0, 22));
        panel6 = new javax.swing.JPanel();
        panel6.setFont(new java.awt.Font("sansserif", 0, 12));
        panel6.setBackground(new java.awt.Color(214, 217, 223));
        panel6.setForeground(new java.awt.Color(0, 0, 0));
        panel6.setOpaque(false);
        panel6.setLayout(new java.awt.GridLayout(1, 6, 14, 14));
        panel7 = new javax.swing.JPanel();
        panel7.setFont(new java.awt.Font("sansserif", 0, 12));
        panel7.setBackground(new java.awt.Color(248, 250, 252));
        panel7.setForeground(new java.awt.Color(0, 0, 0));
        panel7.setOpaque(true);
        panel7.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createMatteBorder(3, 0, 0, 0, new java.awt.Color(37, 99, 235)), javax.swing.BorderFactory.createEmptyBorder(14, 16, 14, 16)));
        panel7.setLayout(new java.awt.BorderLayout(0, 10));
        label8 = new javax.swing.JLabel();
        label8.setFont(new java.awt.Font("Segoe UI", 0, 12));
        label8.setBackground(new java.awt.Color(214, 217, 223));
        label8.setForeground(new java.awt.Color(100, 116, 139));
        label8.setOpaque(false);
        label8.setText("Pengguna");
        label8.setHorizontalAlignment(10);
        label8.setVerticalAlignment(0);
        panel7.add(label8, "North");
        LUser = new javax.swing.JLabel();
        LUser.setFont(new java.awt.Font("Segoe UI", 1, 28));
        LUser.setBackground(new java.awt.Color(214, 217, 223));
        LUser.setForeground(new java.awt.Color(15, 23, 42));
        LUser.setOpaque(false);
        LUser.setText("\u2014");
        LUser.setHorizontalAlignment(10);
        LUser.setVerticalAlignment(0);
        panel7.add(LUser, "Center");
        panel6.add(panel7);
        panel9 = new javax.swing.JPanel();
        panel9.setFont(new java.awt.Font("sansserif", 0, 12));
        panel9.setBackground(new java.awt.Color(248, 250, 252));
        panel9.setForeground(new java.awt.Color(0, 0, 0));
        panel9.setOpaque(true);
        panel9.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createMatteBorder(3, 0, 0, 0, new java.awt.Color(8, 145, 178)), javax.swing.BorderFactory.createEmptyBorder(14, 16, 14, 16)));
        panel9.setLayout(new java.awt.BorderLayout(0, 10));
        label10 = new javax.swing.JLabel();
        label10.setFont(new java.awt.Font("Segoe UI", 0, 12));
        label10.setBackground(new java.awt.Color(214, 217, 223));
        label10.setForeground(new java.awt.Color(100, 116, 139));
        label10.setOpaque(false);
        label10.setText("Pemasok");
        label10.setHorizontalAlignment(10);
        label10.setVerticalAlignment(0);
        panel9.add(label10, "North");
        LSupplier = new javax.swing.JLabel();
        LSupplier.setFont(new java.awt.Font("Segoe UI", 1, 28));
        LSupplier.setBackground(new java.awt.Color(214, 217, 223));
        LSupplier.setForeground(new java.awt.Color(15, 23, 42));
        LSupplier.setOpaque(false);
        LSupplier.setText("\u2014");
        LSupplier.setHorizontalAlignment(10);
        LSupplier.setVerticalAlignment(0);
        panel9.add(LSupplier, "Center");
        panel6.add(panel9);
        panel11 = new javax.swing.JPanel();
        panel11.setFont(new java.awt.Font("sansserif", 0, 12));
        panel11.setBackground(new java.awt.Color(248, 250, 252));
        panel11.setForeground(new java.awt.Color(0, 0, 0));
        panel11.setOpaque(true);
        panel11.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createMatteBorder(3, 0, 0, 0, new java.awt.Color(79, 70, 229)), javax.swing.BorderFactory.createEmptyBorder(14, 16, 14, 16)));
        panel11.setLayout(new java.awt.BorderLayout(0, 10));
        label12 = new javax.swing.JLabel();
        label12.setFont(new java.awt.Font("Segoe UI", 0, 12));
        label12.setBackground(new java.awt.Color(214, 217, 223));
        label12.setForeground(new java.awt.Color(100, 116, 139));
        label12.setOpaque(false);
        label12.setText("Rak");
        label12.setHorizontalAlignment(10);
        label12.setVerticalAlignment(0);
        panel11.add(label12, "North");
        LLocation = new javax.swing.JLabel();
        LLocation.setFont(new java.awt.Font("Segoe UI", 1, 28));
        LLocation.setBackground(new java.awt.Color(214, 217, 223));
        LLocation.setForeground(new java.awt.Color(15, 23, 42));
        LLocation.setOpaque(false);
        LLocation.setText("\u2014");
        LLocation.setHorizontalAlignment(10);
        LLocation.setVerticalAlignment(0);
        panel11.add(LLocation, "Center");
        panel6.add(panel11);
        panel13 = new javax.swing.JPanel();
        panel13.setFont(new java.awt.Font("sansserif", 0, 12));
        panel13.setBackground(new java.awt.Color(248, 250, 252));
        panel13.setForeground(new java.awt.Color(0, 0, 0));
        panel13.setOpaque(true);
        panel13.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createMatteBorder(3, 0, 0, 0, new java.awt.Color(37, 99, 235)), javax.swing.BorderFactory.createEmptyBorder(14, 16, 14, 16)));
        panel13.setLayout(new java.awt.BorderLayout(0, 10));
        label14 = new javax.swing.JLabel();
        label14.setFont(new java.awt.Font("Segoe UI", 0, 12));
        label14.setBackground(new java.awt.Color(214, 217, 223));
        label14.setForeground(new java.awt.Color(100, 116, 139));
        label14.setOpaque(false);
        label14.setText("Jenis barang");
        label14.setHorizontalAlignment(10);
        label14.setVerticalAlignment(0);
        panel13.add(label14, "North");
        LItem = new javax.swing.JLabel();
        LItem.setFont(new java.awt.Font("Segoe UI", 1, 28));
        LItem.setBackground(new java.awt.Color(214, 217, 223));
        LItem.setForeground(new java.awt.Color(15, 23, 42));
        LItem.setOpaque(false);
        LItem.setText("\u2014");
        LItem.setHorizontalAlignment(10);
        LItem.setVerticalAlignment(0);
        panel13.add(LItem, "Center");
        panel6.add(panel13);
        panel15 = new javax.swing.JPanel();
        panel15.setFont(new java.awt.Font("sansserif", 0, 12));
        panel15.setBackground(new java.awt.Color(248, 250, 252));
        panel15.setForeground(new java.awt.Color(0, 0, 0));
        panel15.setOpaque(true);
        panel15.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createMatteBorder(3, 0, 0, 0, new java.awt.Color(0, 153, 109)), javax.swing.BorderFactory.createEmptyBorder(14, 16, 14, 16)));
        panel15.setLayout(new java.awt.BorderLayout(0, 10));
        label16 = new javax.swing.JLabel();
        label16.setFont(new java.awt.Font("Segoe UI", 0, 12));
        label16.setBackground(new java.awt.Color(214, 217, 223));
        label16.setForeground(new java.awt.Color(100, 116, 139));
        label16.setOpaque(false);
        label16.setText("Barang masuk");
        label16.setHorizontalAlignment(10);
        label16.setVerticalAlignment(0);
        panel15.add(label16, "North");
        LBarangMasuk = new javax.swing.JLabel();
        LBarangMasuk.setFont(new java.awt.Font("Segoe UI", 1, 28));
        LBarangMasuk.setBackground(new java.awt.Color(214, 217, 223));
        LBarangMasuk.setForeground(new java.awt.Color(15, 23, 42));
        LBarangMasuk.setOpaque(false);
        LBarangMasuk.setText("\u2014");
        LBarangMasuk.setHorizontalAlignment(10);
        LBarangMasuk.setVerticalAlignment(0);
        panel15.add(LBarangMasuk, "Center");
        panel6.add(panel15);
        panel17 = new javax.swing.JPanel();
        panel17.setFont(new java.awt.Font("sansserif", 0, 12));
        panel17.setBackground(new java.awt.Color(248, 250, 252));
        panel17.setForeground(new java.awt.Color(0, 0, 0));
        panel17.setOpaque(true);
        panel17.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createMatteBorder(3, 0, 0, 0, new java.awt.Color(79, 70, 229)), javax.swing.BorderFactory.createEmptyBorder(14, 16, 14, 16)));
        panel17.setLayout(new java.awt.BorderLayout(0, 10));
        label18 = new javax.swing.JLabel();
        label18.setFont(new java.awt.Font("Segoe UI", 0, 12));
        label18.setBackground(new java.awt.Color(214, 217, 223));
        label18.setForeground(new java.awt.Color(100, 116, 139));
        label18.setOpaque(false);
        label18.setText("Barang keluar");
        label18.setHorizontalAlignment(10);
        label18.setVerticalAlignment(0);
        panel17.add(label18, "North");
        LBarangKeluar = new javax.swing.JLabel();
        LBarangKeluar.setFont(new java.awt.Font("Segoe UI", 1, 28));
        LBarangKeluar.setBackground(new java.awt.Color(214, 217, 223));
        LBarangKeluar.setForeground(new java.awt.Color(15, 23, 42));
        LBarangKeluar.setOpaque(false);
        LBarangKeluar.setText("\u2014");
        LBarangKeluar.setHorizontalAlignment(10);
        LBarangKeluar.setVerticalAlignment(0);
        panel17.add(LBarangKeluar, "Center");
        panel6.add(panel17);
        panel5.add(panel6, "North");
        tabs19 = new javax.swing.JTabbedPane();
        tabs19.setFont(new java.awt.Font("Segoe UI", 0, 13));
        tabs19.setBackground(new java.awt.Color(248, 250, 252));
        tabs19.setForeground(new java.awt.Color(15, 23, 42));
        tabs19.setOpaque(false);
        panel20 = new javax.swing.JPanel();
        panel20.setFont(new java.awt.Font("sansserif", 0, 12));
        panel20.setBackground(new java.awt.Color(255, 255, 255));
        panel20.setForeground(new java.awt.Color(0, 0, 0));
        panel20.setOpaque(true);
        panel20.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(203, 213, 225), 1, false), javax.swing.BorderFactory.createEmptyBorder(14, 14, 14, 14)));
        panel20.setLayout(new java.awt.BorderLayout(12, 16));
        panel21 = new javax.swing.JPanel();
        panel21.setFont(new java.awt.Font("sansserif", 0, 12));
        panel21.setBackground(new java.awt.Color(255, 255, 255));
        panel21.setForeground(new java.awt.Color(0, 0, 0));
        panel21.setOpaque(true);
        panel21.setBorder(javax.swing.BorderFactory.createEmptyBorder(0, 0, 0, 0));
        panel21.setLayout(new java.awt.BorderLayout(0, 7));
        label22 = new javax.swing.JLabel();
        label22.setFont(new java.awt.Font("Segoe UI", 1, 16));
        label22.setBackground(new java.awt.Color(214, 217, 223));
        label22.setForeground(new java.awt.Color(15, 23, 42));
        label22.setOpaque(false);
        label22.setText("Aktivitas Terbaru");
        label22.setHorizontalAlignment(10);
        label22.setVerticalAlignment(0);
        panel21.add(label22, "North");
        label23 = new javax.swing.JLabel();
        label23.setFont(new java.awt.Font("Segoe UI", 0, 13));
        label23.setBackground(new java.awt.Color(214, 217, 223));
        label23.setForeground(new java.awt.Color(100, 116, 139));
        label23.setOpaque(false);
        label23.setText("Cari data atau pilih baris untuk melihat rinciannya.");
        label23.setHorizontalAlignment(10);
        label23.setVerticalAlignment(0);
        panel21.add(label23, "Center");
        panel20.add(panel21, "North");
        panel24 = new javax.swing.JPanel();
        panel24.setFont(new java.awt.Font("sansserif", 0, 12));
        panel24.setBackground(new java.awt.Color(214, 217, 223));
        panel24.setForeground(new java.awt.Color(0, 0, 0));
        panel24.setOpaque(false);
        panel24.setLayout(new java.awt.BorderLayout(0, 14));
        panel25 = new javax.swing.JPanel();
        panel25.setFont(new java.awt.Font("sansserif", 0, 12));
        panel25.setBackground(new java.awt.Color(214, 217, 223));
        panel25.setForeground(new java.awt.Color(0, 0, 0));
        panel25.setOpaque(false);
        panel25.setLayout(new java.awt.BorderLayout(12, 0));
        panel26 = new javax.swing.JPanel();
        panel26.setFont(new java.awt.Font("sansserif", 0, 12));
        panel26.setBackground(new java.awt.Color(214, 217, 223));
        panel26.setForeground(new java.awt.Color(0, 0, 0));
        panel26.setOpaque(false);
        panel26.setLayout(new java.awt.BorderLayout(8, 0));
        label27 = new javax.swing.JLabel();
        label27.setFont(new java.awt.Font("sansserif", 0, 12));
        label27.setBackground(new java.awt.Color(214, 217, 223));
        label27.setForeground(new java.awt.Color(0, 0, 0));
        label27.setOpaque(false);
        label27.setText("Cari");
        label27.setHorizontalAlignment(10);
        label27.setVerticalAlignment(0);
        panel26.add(label27, "West");
        TSearchActivity = new javax.swing.JTextField();
        TSearchActivity.setFont(new java.awt.Font("Segoe UI", 0, 13));
        TSearchActivity.setBackground(new java.awt.Color(248, 250, 252));
        TSearchActivity.setForeground(new java.awt.Color(15, 23, 42));
        TSearchActivity.setPreferredSize(new java.awt.Dimension(194, 36));
        TSearchActivity.setOpaque(false);
        TSearchActivity.setToolTipText("Ketik kata kunci untuk menyaring aktivitas terbaru.");
        TSearchActivity.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(197, 203, 209), 1, true), javax.swing.BorderFactory.createEmptyBorder(3, 8, 3, 8)));
        TSearchActivity.setText("");
        TSearchActivity.setEditable(true);
        TSearchActivity.setMargin(new java.awt.Insets(3, 8, 3, 8));
        TSearchActivity.setCaretColor(new java.awt.Color(100, 116, 139));
        TSearchActivity.setDisabledTextColor(new java.awt.Color(100, 116, 139));
        TSearchActivity.setColumns(16);
        TSearchActivity.setHorizontalAlignment(10);
        TSearchActivity.addKeyListener(new java.awt.event.KeyAdapter() {
            @Override public void keyReleased(java.awt.event.KeyEvent evt) { TSearchActivityKeyReleased(evt); }
        });
        panel26.add(TSearchActivity, "Center");
        panel25.add(panel26, "Center");
        panel24.add(panel25, "North");
        jScrollPane1 = new javax.swing.JScrollPane();
        jScrollPane1.setFont(new java.awt.Font("sansserif", 0, 12));
        jScrollPane1.setBackground(new java.awt.Color(214, 217, 223));
        jScrollPane1.setForeground(new java.awt.Color(0, 0, 0));
        jScrollPane1.setPreferredSize(new java.awt.Dimension(300, 320));
        jScrollPane1.setMinimumSize(new java.awt.Dimension(150, 120));
        jScrollPane1.setOpaque(false);
        jScrollPane1.setBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(203, 213, 225), 1, false));
        jScrollPane1.setHorizontalScrollBarPolicy(30);
        jScrollPane1.setVerticalScrollBarPolicy(20);
        TAktifitas = new javax.swing.JTable();
        TAktifitas.setFont(new java.awt.Font("sansserif", 0, 12));
        TAktifitas.setBackground(new java.awt.Color(255, 255, 255));
        TAktifitas.setForeground(new java.awt.Color(35, 35, 36));
        TAktifitas.setOpaque(true);
        TAktifitas.setModel(new javax.swing.table.DefaultTableModel(new Object[][]{}, new String[]{"ID", "Jam", "Aktifitas", "Barang", "Lokasi", "Stok Sebelum", "Stok Sesudah"}) {
            @Override public boolean isCellEditable(int row, int column) { return false; }
        });
        TAktifitas.setRowHeight(40);
        TAktifitas.setAutoResizeMode(0);
        TAktifitas.setShowVerticalLines(false);
        TAktifitas.setShowHorizontalLines(true);
        TAktifitas.setSelectionBackground(new java.awt.Color(219, 234, 254));
        TAktifitas.setSelectionForeground(new java.awt.Color(15, 23, 42));
        TAktifitas.setGridColor(new java.awt.Color(226, 232, 240));
        TAktifitas.setFillsViewportHeight(true);
        TAktifitas.getColumnModel().getColumn(0).setMinWidth(0);
        TAktifitas.getColumnModel().getColumn(0).setMaxWidth(0);
        TAktifitas.getColumnModel().getColumn(0).setPreferredWidth(0);
        TAktifitas.getColumnModel().getColumn(0).setResizable(true);
        TAktifitas.getColumnModel().getColumn(1).setMinWidth(15);
        TAktifitas.getColumnModel().getColumn(1).setPreferredWidth(130);
        TAktifitas.getColumnModel().getColumn(1).setResizable(true);
        TAktifitas.getColumnModel().getColumn(2).setMinWidth(15);
        TAktifitas.getColumnModel().getColumn(2).setPreferredWidth(130);
        TAktifitas.getColumnModel().getColumn(2).setResizable(true);
        TAktifitas.getColumnModel().getColumn(3).setMinWidth(15);
        TAktifitas.getColumnModel().getColumn(3).setPreferredWidth(130);
        TAktifitas.getColumnModel().getColumn(3).setResizable(true);
        TAktifitas.getColumnModel().getColumn(4).setMinWidth(15);
        TAktifitas.getColumnModel().getColumn(4).setPreferredWidth(130);
        TAktifitas.getColumnModel().getColumn(4).setResizable(true);
        TAktifitas.getColumnModel().getColumn(5).setMinWidth(15);
        TAktifitas.getColumnModel().getColumn(5).setPreferredWidth(130);
        TAktifitas.getColumnModel().getColumn(5).setResizable(true);
        TAktifitas.getColumnModel().getColumn(6).setMinWidth(15);
        TAktifitas.getColumnModel().getColumn(6).setPreferredWidth(130);
        TAktifitas.getColumnModel().getColumn(6).setResizable(true);
        jScrollPane1.setViewportView(TAktifitas);
        panel24.add(jScrollPane1, "Center");
        panel20.add(panel24, "Center");
        panel28 = new javax.swing.JPanel();
        panel28.setFont(new java.awt.Font("sansserif", 0, 12));
        panel28.setBackground(new java.awt.Color(214, 217, 223));
        panel28.setForeground(new java.awt.Color(0, 0, 0));
        panel28.setOpaque(false);
        panel28.setLayout(new java.awt.BorderLayout(8, 0));
        LPActivity = new javax.swing.JLabel();
        LPActivity.setFont(new java.awt.Font("Segoe UI", 0, 12));
        LPActivity.setBackground(new java.awt.Color(255, 255, 255));
        LPActivity.setForeground(new java.awt.Color(100, 116, 139));
        LPActivity.setOpaque(false);
        LPActivity.setText("Memuat data...");
        LPActivity.setHorizontalAlignment(10);
        LPActivity.setVerticalAlignment(0);
        panel28.add(LPActivity, "Center");
        panel29 = new javax.swing.JPanel();
        panel29.setFont(new java.awt.Font("sansserif", 0, 12));
        panel29.setBackground(new java.awt.Color(214, 217, 223));
        panel29.setForeground(new java.awt.Color(0, 0, 0));
        panel29.setOpaque(false);
        panel29.setLayout(new java.awt.FlowLayout(2, 6, 0));
        BPActivity = new javax.swing.JButton();
        BPActivity.setFont(new java.awt.Font("Segoe UI", 1, 12));
        BPActivity.setBackground(new java.awt.Color(30, 41, 59));
        BPActivity.setForeground(new java.awt.Color(255, 255, 255));
        BPActivity.setOpaque(true);
        BPActivity.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(30, 41, 59), 1, false), javax.swing.BorderFactory.createEmptyBorder(10, 14, 10, 14)));
        BPActivity.setText("Sebelumnya");
        BPActivity.setFocusPainted(true);
        BPActivity.setBorderPainted(false);
        BPActivity.setHorizontalAlignment(0);
        BPActivity.addActionListener(this::BPActivityActionPerformed);
        panel29.add(BPActivity);
        BNActivity = new javax.swing.JButton();
        BNActivity.setFont(new java.awt.Font("Segoe UI", 1, 12));
        BNActivity.setBackground(new java.awt.Color(30, 41, 59));
        BNActivity.setForeground(new java.awt.Color(255, 255, 255));
        BNActivity.setOpaque(true);
        BNActivity.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(30, 41, 59), 1, false), javax.swing.BorderFactory.createEmptyBorder(10, 14, 10, 14)));
        BNActivity.setText("Berikutnya");
        BNActivity.setFocusPainted(true);
        BNActivity.setBorderPainted(false);
        BNActivity.setHorizontalAlignment(0);
        BNActivity.addActionListener(this::BNActivityActionPerformed);
        panel29.add(BNActivity);
        panel28.add(panel29, "East");
        panel20.add(panel28, "South");
        tabs19.addTab("Aktivitas Terbaru", panel20);
        panel30 = new javax.swing.JPanel();
        panel30.setFont(new java.awt.Font("sansserif", 0, 12));
        panel30.setBackground(new java.awt.Color(255, 255, 255));
        panel30.setForeground(new java.awt.Color(0, 0, 0));
        panel30.setOpaque(true);
        panel30.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(203, 213, 225), 1, false), javax.swing.BorderFactory.createEmptyBorder(14, 14, 14, 14)));
        panel30.setLayout(new java.awt.BorderLayout(12, 16));
        panel31 = new javax.swing.JPanel();
        panel31.setFont(new java.awt.Font("sansserif", 0, 12));
        panel31.setBackground(new java.awt.Color(255, 255, 255));
        panel31.setForeground(new java.awt.Color(0, 0, 0));
        panel31.setOpaque(true);
        panel31.setBorder(javax.swing.BorderFactory.createEmptyBorder(0, 0, 0, 0));
        panel31.setLayout(new java.awt.BorderLayout(0, 7));
        label32 = new javax.swing.JLabel();
        label32.setFont(new java.awt.Font("Segoe UI", 1, 16));
        label32.setBackground(new java.awt.Color(214, 217, 223));
        label32.setForeground(new java.awt.Color(15, 23, 42));
        label32.setOpaque(false);
        label32.setText("Inventaris");
        label32.setHorizontalAlignment(10);
        label32.setVerticalAlignment(0);
        panel31.add(label32, "North");
        label33 = new javax.swing.JLabel();
        label33.setFont(new java.awt.Font("Segoe UI", 0, 13));
        label33.setBackground(new java.awt.Color(214, 217, 223));
        label33.setForeground(new java.awt.Color(100, 116, 139));
        label33.setOpaque(false);
        label33.setText("Cari data atau pilih baris untuk melihat rinciannya.");
        label33.setHorizontalAlignment(10);
        label33.setVerticalAlignment(0);
        panel31.add(label33, "Center");
        panel30.add(panel31, "North");
        panel34 = new javax.swing.JPanel();
        panel34.setFont(new java.awt.Font("sansserif", 0, 12));
        panel34.setBackground(new java.awt.Color(214, 217, 223));
        panel34.setForeground(new java.awt.Color(0, 0, 0));
        panel34.setOpaque(false);
        panel34.setLayout(new java.awt.BorderLayout(0, 14));
        panel35 = new javax.swing.JPanel();
        panel35.setFont(new java.awt.Font("sansserif", 0, 12));
        panel35.setBackground(new java.awt.Color(214, 217, 223));
        panel35.setForeground(new java.awt.Color(0, 0, 0));
        panel35.setOpaque(false);
        panel35.setLayout(new java.awt.BorderLayout(12, 0));
        panel36 = new javax.swing.JPanel();
        panel36.setFont(new java.awt.Font("sansserif", 0, 12));
        panel36.setBackground(new java.awt.Color(214, 217, 223));
        panel36.setForeground(new java.awt.Color(0, 0, 0));
        panel36.setOpaque(false);
        panel36.setLayout(new java.awt.BorderLayout(8, 0));
        label37 = new javax.swing.JLabel();
        label37.setFont(new java.awt.Font("sansserif", 0, 12));
        label37.setBackground(new java.awt.Color(214, 217, 223));
        label37.setForeground(new java.awt.Color(0, 0, 0));
        label37.setOpaque(false);
        label37.setText("Cari");
        label37.setHorizontalAlignment(10);
        label37.setVerticalAlignment(0);
        panel36.add(label37, "West");
        TSearchInventory = new javax.swing.JTextField();
        TSearchInventory.setFont(new java.awt.Font("Segoe UI", 0, 13));
        TSearchInventory.setBackground(new java.awt.Color(248, 250, 252));
        TSearchInventory.setForeground(new java.awt.Color(15, 23, 42));
        TSearchInventory.setPreferredSize(new java.awt.Dimension(194, 36));
        TSearchInventory.setOpaque(false);
        TSearchInventory.setToolTipText("Ketik kata kunci untuk menyaring inventaris.");
        TSearchInventory.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(197, 203, 209), 1, true), javax.swing.BorderFactory.createEmptyBorder(3, 8, 3, 8)));
        TSearchInventory.setText("");
        TSearchInventory.setEditable(true);
        TSearchInventory.setMargin(new java.awt.Insets(3, 8, 3, 8));
        TSearchInventory.setCaretColor(new java.awt.Color(100, 116, 139));
        TSearchInventory.setDisabledTextColor(new java.awt.Color(100, 116, 139));
        TSearchInventory.setColumns(16);
        TSearchInventory.setHorizontalAlignment(10);
        panel36.add(TSearchInventory, "Center");
        panel35.add(panel36, "Center");
        panel34.add(panel35, "North");
        jScrollPane2 = new javax.swing.JScrollPane();
        jScrollPane2.setFont(new java.awt.Font("sansserif", 0, 12));
        jScrollPane2.setBackground(new java.awt.Color(214, 217, 223));
        jScrollPane2.setForeground(new java.awt.Color(0, 0, 0));
        jScrollPane2.setPreferredSize(new java.awt.Dimension(300, 320));
        jScrollPane2.setMinimumSize(new java.awt.Dimension(150, 120));
        jScrollPane2.setOpaque(false);
        jScrollPane2.setBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(203, 213, 225), 1, false));
        jScrollPane2.setHorizontalScrollBarPolicy(30);
        jScrollPane2.setVerticalScrollBarPolicy(20);
        TInventory = new javax.swing.JTable();
        TInventory.setFont(new java.awt.Font("Inter", 0, 12));
        TInventory.setBackground(new java.awt.Color(255, 255, 255));
        TInventory.setForeground(new java.awt.Color(35, 35, 36));
        TInventory.setOpaque(true);
        TInventory.setModel(new javax.swing.table.DefaultTableModel(new Object[][]{}, new String[]{"ID", "Nama Barang", "Lokasi", "Stok Terkini"}) {
            @Override public boolean isCellEditable(int row, int column) { return false; }
        });
        TInventory.setRowHeight(40);
        TInventory.setAutoResizeMode(4);
        TInventory.setShowVerticalLines(false);
        TInventory.setShowHorizontalLines(true);
        TInventory.setSelectionBackground(new java.awt.Color(219, 234, 254));
        TInventory.setSelectionForeground(new java.awt.Color(15, 23, 42));
        TInventory.setGridColor(new java.awt.Color(226, 232, 240));
        TInventory.setFillsViewportHeight(true);
        TInventory.getColumnModel().getColumn(0).setMinWidth(0);
        TInventory.getColumnModel().getColumn(0).setMaxWidth(0);
        TInventory.getColumnModel().getColumn(0).setPreferredWidth(0);
        TInventory.getColumnModel().getColumn(0).setResizable(true);
        TInventory.getColumnModel().getColumn(1).setMinWidth(15);
        TInventory.getColumnModel().getColumn(1).setPreferredWidth(190);
        TInventory.getColumnModel().getColumn(1).setResizable(true);
        TInventory.getColumnModel().getColumn(2).setMinWidth(15);
        TInventory.getColumnModel().getColumn(2).setPreferredWidth(130);
        TInventory.getColumnModel().getColumn(2).setResizable(true);
        TInventory.getColumnModel().getColumn(3).setMinWidth(15);
        TInventory.getColumnModel().getColumn(3).setPreferredWidth(130);
        TInventory.getColumnModel().getColumn(3).setResizable(true);
        jScrollPane2.setViewportView(TInventory);
        panel34.add(jScrollPane2, "Center");
        panel30.add(panel34, "Center");
        panel38 = new javax.swing.JPanel();
        panel38.setFont(new java.awt.Font("sansserif", 0, 12));
        panel38.setBackground(new java.awt.Color(214, 217, 223));
        panel38.setForeground(new java.awt.Color(0, 0, 0));
        panel38.setOpaque(false);
        panel38.setLayout(new java.awt.BorderLayout(8, 0));
        LPInventory = new javax.swing.JLabel();
        LPInventory.setFont(new java.awt.Font("Segoe UI", 0, 12));
        LPInventory.setBackground(new java.awt.Color(255, 255, 255));
        LPInventory.setForeground(new java.awt.Color(100, 116, 139));
        LPInventory.setOpaque(false);
        LPInventory.setText("Memuat data...");
        LPInventory.setHorizontalAlignment(10);
        LPInventory.setVerticalAlignment(0);
        panel38.add(LPInventory, "Center");
        panel39 = new javax.swing.JPanel();
        panel39.setFont(new java.awt.Font("sansserif", 0, 12));
        panel39.setBackground(new java.awt.Color(214, 217, 223));
        panel39.setForeground(new java.awt.Color(0, 0, 0));
        panel39.setOpaque(false);
        panel39.setLayout(new java.awt.FlowLayout(2, 6, 0));
        BPInventory = new javax.swing.JButton();
        BPInventory.setFont(new java.awt.Font("Segoe UI", 1, 12));
        BPInventory.setBackground(new java.awt.Color(30, 41, 59));
        BPInventory.setForeground(new java.awt.Color(255, 255, 255));
        BPInventory.setOpaque(true);
        BPInventory.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(30, 41, 59), 1, false), javax.swing.BorderFactory.createEmptyBorder(10, 14, 10, 14)));
        BPInventory.setText("Sebelumnya");
        BPInventory.setFocusPainted(true);
        BPInventory.setBorderPainted(false);
        BPInventory.setHorizontalAlignment(0);
        BPInventory.addActionListener(this::BPInventoryActionPerformed);
        panel39.add(BPInventory);
        BNInventory = new javax.swing.JButton();
        BNInventory.setFont(new java.awt.Font("Segoe UI", 1, 12));
        BNInventory.setBackground(new java.awt.Color(30, 41, 59));
        BNInventory.setForeground(new java.awt.Color(255, 255, 255));
        BNInventory.setOpaque(true);
        BNInventory.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(30, 41, 59), 1, false), javax.swing.BorderFactory.createEmptyBorder(10, 14, 10, 14)));
        BNInventory.setText("Berikutnya");
        BNInventory.setFocusPainted(true);
        BNInventory.setBorderPainted(false);
        BNInventory.setHorizontalAlignment(0);
        BNInventory.addActionListener(this::BNInventoryActionPerformed);
        panel39.add(BNInventory);
        panel38.add(panel39, "East");
        panel30.add(panel38, "South");
        tabs19.addTab("Inventaris", panel30);
        panel5.add(tabs19, "Center");
        this.add(panel5, "Center");
    }// </editor-fold>//GEN-END:initComponents

    private void BNActivityActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BNActivityActionPerformed
        if (currentPageAktifitas < totalPageAktifitas) {
            currentPageAktifitas++;
            loadDataAktifitas();
        }
    }//GEN-LAST:event_BNActivityActionPerformed

    private void BPActivityActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BPActivityActionPerformed
        if (currentPageAktifitas > 1) {
            currentPageAktifitas--;
            loadDataAktifitas();
        }
    }//GEN-LAST:event_BPActivityActionPerformed

    private void BNInventoryActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BNInventoryActionPerformed
        if (currentPageInventory < totalPageInventory) {
            currentPageInventory++;
            loadDataInventory();
        }
    }//GEN-LAST:event_BNInventoryActionPerformed

    private void BPInventoryActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BPInventoryActionPerformed
        if (currentPageInventory > 1) {
            currentPageInventory--;
            loadDataInventory();
        }
    }//GEN-LAST:event_BPInventoryActionPerformed

    private void TSearchActivityKeyReleased(java.awt.event.KeyEvent evt) {//GEN-FIRST:event_TSearchActivityKeyReleased
        // Search ditangani DocumentListener + debounce di constructor
    }//GEN-LAST:event_TSearchActivityKeyReleased

    private void BSearchActivityActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BSearchActivityActionPerformed
        cariActivity();
    }//GEN-LAST:event_BSearchActivityActionPerformed


    // Variables declaration - do not modify//GEN-BEGIN:variables
    private javax.swing.JPanel panel2;
    private javax.swing.JLabel label3;
    private javax.swing.JLabel label4;
    private javax.swing.JPanel panel5;
    private javax.swing.JPanel panel6;
    private javax.swing.JPanel panel7;
    private javax.swing.JLabel label8;
    private javax.swing.JLabel LUser;
    private javax.swing.JPanel panel9;
    private javax.swing.JLabel label10;
    private javax.swing.JLabel LSupplier;
    private javax.swing.JPanel panel11;
    private javax.swing.JLabel label12;
    private javax.swing.JLabel LLocation;
    private javax.swing.JPanel panel13;
    private javax.swing.JLabel label14;
    private javax.swing.JLabel LItem;
    private javax.swing.JPanel panel15;
    private javax.swing.JLabel label16;
    private javax.swing.JLabel LBarangMasuk;
    private javax.swing.JPanel panel17;
    private javax.swing.JLabel label18;
    private javax.swing.JLabel LBarangKeluar;
    private javax.swing.JTabbedPane tabs19;
    private javax.swing.JPanel panel20;
    private javax.swing.JPanel panel21;
    private javax.swing.JLabel label22;
    private javax.swing.JLabel label23;
    private javax.swing.JPanel panel24;
    private javax.swing.JPanel panel25;
    private javax.swing.JPanel panel26;
    private javax.swing.JLabel label27;
    private javax.swing.JTextField TSearchActivity;
    private javax.swing.JScrollPane jScrollPane1;
    private javax.swing.JTable TAktifitas;
    private javax.swing.JPanel panel28;
    private javax.swing.JLabel LPActivity;
    private javax.swing.JPanel panel29;
    private javax.swing.JButton BPActivity;
    private javax.swing.JButton BNActivity;
    private javax.swing.JPanel panel30;
    private javax.swing.JPanel panel31;
    private javax.swing.JLabel label32;
    private javax.swing.JLabel label33;
    private javax.swing.JPanel panel34;
    private javax.swing.JPanel panel35;
    private javax.swing.JPanel panel36;
    private javax.swing.JLabel label37;
    private javax.swing.JTextField TSearchInventory;
    private javax.swing.JScrollPane jScrollPane2;
    private javax.swing.JTable TInventory;
    private javax.swing.JPanel panel38;
    private javax.swing.JLabel LPInventory;
    private javax.swing.JPanel panel39;
    private javax.swing.JButton BPInventory;
    private javax.swing.JButton BNInventory;
    // End of variables declaration//GEN-END:variables
}
