/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/GUIForms/JPanel.java to edit this template
 */
package com.mycompany.warehouse.system.view;

import com.mycompany.warehouse.system.DatabaseConfig;
import com.mycompany.warehouse.system.service.DashboardService;
import com.mycompany.warehouse.system.util.Debouncer;
import com.mycompany.warehouse.system.util.TableUtil;
import com.mycompany.warehouse.system.util.UiWorker;
import java.io.InputStream;
import java.sql.Connection;
import java.sql.Timestamp;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import javax.swing.JButton;
import javax.swing.JOptionPane;
import net.sf.jasperreports.engine.JasperFillManager;
import net.sf.jasperreports.engine.JasperPrint;
import net.sf.jasperreports.view.JasperViewer;
/**
 *
 * @author ndesc
 */
public class DashboardManager extends javax.swing.JPanel {
public static DashboardManager instance;

    private static final String[] KOLOM_AKTIFITAS =
            {"ID", "Waktu", "Aktifitas", "Barang", "Lokasi", "Stok Sebelum", "Stok Sesudah"};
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
            SELECT sh.id, i.nama_item, l.kode_lokasi, sh.stok_terkini
            FROM inventory sh
            INNER JOIN items i ON sh.item_id = i.id
            INNER JOIN locations l ON sh.location_id = l.id
            """;

    private static final DateTimeFormatter FORMAT_WAKTU = DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm");

    private static final TableUtil.RowMapper MAP_AKTIFITAS = rs -> {
        Timestamp waktu = rs.getTimestamp("waktu_transaksi");
        return new Object[]{
            rs.getInt("id"),
            waktu != null ? FORMAT_WAKTU.format(waktu.toLocalDateTime()) : "",
            rs.getString("jenis_transaksi"),
            rs.getString("nama_item"),
            rs.getString("kode_lokasi"),
            rs.getString("stock_sebelum"),
            rs.getString("stock_sesudah")
        };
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
    private int requestActivity = 0;
    private int requestInventory = 0;

//--------ACTIVITY------------
private int currentPageActivity = 1;
private final int dataPerPageActivity = 10;
private int totalPageActivity = 0;

//--------INVENTORY------------
private int currentPageInventory = 1;
private final int dataPerPageInventory = 10;
private int totalPageInventory = 0;
    /**
     * Creates new form DashboardManager
     */
    public DashboardManager() {this(true);}
    DashboardManager(boolean load) {
        initComponents();
        WarehouseTheme.install(this);
        instance = this;

        // Sembunyikan tombol Cari (search sudah realtime)



        // Search realtime (dengan debounce)
        txtSearchInventory.getDocument().addDocumentListener(TableUtil.onChange(searchInventoryDebouncer::trigger));
        txtSearchActivity.getDocument().addDocumentListener(TableUtil.onChange(searchActivityDebouncer::trigger));

        TableUtil.disablePagination(BPInventory, BNInventory);
        TableUtil.disablePagination(BPActivity, BNActivity);

        // Semua data dimuat di background, UI tetap responsif
        TActivity.setModel(TableUtil.readOnlyModel(KOLOM_AKTIFITAS,java.util.List.of()));
        TInventory.setModel(TableUtil.readOnlyModel(KOLOM_INVENTORY,java.util.List.of()));
        TableUtil.hideColumn(TActivity,0);TableUtil.hideColumn(TInventory,0);

        if(load){loadDataCount();loadDataInventory();loadDataAktifitas();}
    }

    /** Memuat angka kartu ringkasan (1 query, async). */
    public final void loadDataCount() {
        UiWorker.run(DashboardService::getManagerCounts, c -> {
            LInventory.setText(String.valueOf(c.inventory()));
            LBarangMasuk.setText(String.valueOf(c.barangMasuk()));
            LBarangKeluar.setText(String.valueOf(c.barangKeluar()));
        }, null);
    }

    /** Memuat halaman aktifitas saat ini (async). */
    public final void loadDataAktifitas() {
        if (!txtSearchActivity.getText().trim().isEmpty()) {
            cariActivity();
            return;
        }
        final int request = ++requestActivity;
        final int page = currentPageActivity;
        UiWorker.run(
                () -> TableUtil.queryPage(
                        "SELECT COUNT(*) FROM stock_history",
                        SELECT_AKTIFITAS + " ORDER BY sh.id DESC LIMIT ? OFFSET ?",
                        page, dataPerPageActivity, MAP_AKTIFITAS),
                result -> {
                    if (request != requestActivity) {
                        return;
                    }
                    currentPageActivity = result.page();
                    totalPageActivity = result.totalPages();
                    tampilkanAktifitas(result.rows());
                    LPActivity.setText(TableUtil.pageLabel(currentPageActivity, totalPageActivity));
                    TableUtil.updatePagination(BPActivity, BNActivity, currentPageActivity, totalPageActivity);
                },
                e -> tampilkanError(request == requestActivity, e));
    }

    private void cariActivity() {
        String keyword = txtSearchActivity.getText().trim();
        if (keyword.isEmpty()) {
            loadDataAktifitas();
            return;
        }
        final int request = ++requestActivity;
        final String pola = TableUtil.like(keyword);
        UiWorker.run(
                () -> TableUtil.query(
                        SELECT_AKTIFITAS + """
                         WHERE sh.jenis_transaksi LIKE ?
                            OR i.nama_item LIKE ?
                            OR l.kode_lokasi LIKE ?
                         ORDER BY sh.id DESC
                         LIMIT 25
                        """,
                        MAP_AKTIFITAS, pola, pola, pola),
                rows -> {
                    if (request != requestActivity) {
                        return;
                    }
                    tampilkanAktifitas(rows);
                    LPActivity.setText("Hasil pencarian: " + rows.size());
                    TableUtil.disablePagination(BPActivity, BNActivity);
                },
                e -> tampilkanError(request == requestActivity, e));
    }

    private void tampilkanAktifitas(List<Object[]> rows) {
        TActivity.setModel(TableUtil.readOnlyModel(KOLOM_AKTIFITAS, rows));
        TableUtil.hideColumn(TActivity, 0);

        // Atur ukuran kolom panjang (Waktu Transaksi & Nama Item)
        TActivity.getColumnModel().getColumn(1).setPreferredWidth(145); // waktu_transaksi
        TActivity.getColumnModel().getColumn(3).setPreferredWidth(150); // nama_item
        // Kolom pendek agar sama rata (Jenis Transaksi, Stock Sebelum, Stock Sesudah)
        TActivity.getColumnModel().getColumn(2).setPreferredWidth(85);  // jenis_transaksi
        TActivity.getColumnModel().getColumn(5).setPreferredWidth(85);  // stock_sebelum
        TActivity.getColumnModel().getColumn(6).setPreferredWidth(85);  // stock_sesudah
        TActivity.getColumnModel().getColumn(4).setPreferredWidth(100); // kode_lokasi
    }

    /** Memuat halaman inventory saat ini (async, dengan pagination). */
    public final void loadDataInventory() {
        if (!txtSearchInventory.getText().trim().isEmpty()) {
            cariInventory();
            return;
        }
        final int request = ++requestInventory;
        final int page = currentPageInventory;
        UiWorker.run(
                () -> TableUtil.queryPage(
                        "SELECT COUNT(*) FROM inventory sh "
                        + "INNER JOIN items i ON sh.item_id = i.id "
                        + "INNER JOIN locations l ON sh.location_id = l.id",
                        SELECT_INVENTORY + " ORDER BY sh.id DESC LIMIT ? OFFSET ?",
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
        String keyword = txtSearchInventory.getText().trim();
        if (keyword.isEmpty()) {
            loadDataInventory();
            return;
        }
        final int request = ++requestInventory;
        final String pola = TableUtil.like(keyword);
        UiWorker.run(
                () -> TableUtil.query(
                        SELECT_INVENTORY + """
                         WHERE i.nama_item LIKE ?
                            OR l.kode_lokasi LIKE ?
                         ORDER BY sh.id DESC
                         LIMIT 25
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

    private void tampilkanInventory(List<Object[]> rows) {
        TInventory.setModel(TableUtil.readOnlyModel(KOLOM_INVENTORY, rows));
        TableUtil.hideColumn(TInventory, 0);
    }

    private void tampilkanError(boolean masihRelevan, Exception e) {
        if (masihRelevan) {
            JOptionPane.showMessageDialog(this, "Gagal memuat data: " + e.getMessage());
        }
    }

    /**
     * Membuat laporan Jasper di background (query + fill bisa beberapa detik),
     * lalu menampilkan viewer di EDT. Koneksi selalu dikembalikan ke pool.
     */
    private void tampilkanReport(String resourcePath, JButton tombol) {
        tombol.setEnabled(false);
        setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.WAIT_CURSOR));
        UiWorker.run(() -> {
            try (InputStream reportStream = getClass().getResourceAsStream(resourcePath)) {
                if (reportStream == null) {
                    throw new IllegalStateException("File report tidak ditemukan: " + resourcePath);
                }
                try (Connection conn = DatabaseConfig.getConnection()) {
                    return JasperFillManager.fillReport(reportStream, new HashMap<>(), conn);
                }
            }
        }, (JasperPrint print) -> {
            selesaiReport(tombol);
            JasperViewer.viewReport(print, false);
        }, e -> {
            selesaiReport(tombol);
            JOptionPane.showMessageDialog(this, "Gagal membuat report: " + e.getMessage());
        });
    }

    private void selesaiReport(JButton tombol) {
        tombol.setEnabled(true);
        setCursor(java.awt.Cursor.getDefaultCursor());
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
        label3.setText("Dashboard Manager");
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
        panel6.setLayout(new java.awt.GridLayout(1, 3, 14, 14));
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
        label8.setText("Total persediaan");
        label8.setHorizontalAlignment(10);
        label8.setVerticalAlignment(0);
        panel7.add(label8, "North");
        LInventory = new javax.swing.JLabel();
        LInventory.setFont(new java.awt.Font("Segoe UI", 1, 28));
        LInventory.setBackground(new java.awt.Color(214, 217, 223));
        LInventory.setForeground(new java.awt.Color(15, 23, 42));
        LInventory.setOpaque(false);
        LInventory.setText("\u2014");
        LInventory.setHorizontalAlignment(10);
        LInventory.setVerticalAlignment(0);
        panel7.add(LInventory, "Center");
        panel6.add(panel7);
        panel9 = new javax.swing.JPanel();
        panel9.setFont(new java.awt.Font("sansserif", 0, 12));
        panel9.setBackground(new java.awt.Color(248, 250, 252));
        panel9.setForeground(new java.awt.Color(0, 0, 0));
        panel9.setOpaque(true);
        panel9.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createMatteBorder(3, 0, 0, 0, new java.awt.Color(0, 153, 109)), javax.swing.BorderFactory.createEmptyBorder(14, 16, 14, 16)));
        panel9.setLayout(new java.awt.BorderLayout(0, 10));
        label10 = new javax.swing.JLabel();
        label10.setFont(new java.awt.Font("Segoe UI", 0, 12));
        label10.setBackground(new java.awt.Color(214, 217, 223));
        label10.setForeground(new java.awt.Color(100, 116, 139));
        label10.setOpaque(false);
        label10.setText("Barang masuk");
        label10.setHorizontalAlignment(10);
        label10.setVerticalAlignment(0);
        panel9.add(label10, "North");
        LBarangMasuk = new javax.swing.JLabel();
        LBarangMasuk.setFont(new java.awt.Font("Segoe UI", 1, 28));
        LBarangMasuk.setBackground(new java.awt.Color(214, 217, 223));
        LBarangMasuk.setForeground(new java.awt.Color(15, 23, 42));
        LBarangMasuk.setOpaque(false);
        LBarangMasuk.setText("\u2014");
        LBarangMasuk.setHorizontalAlignment(10);
        LBarangMasuk.setVerticalAlignment(0);
        panel9.add(LBarangMasuk, "Center");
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
        label12.setText("Barang keluar");
        label12.setHorizontalAlignment(10);
        label12.setVerticalAlignment(0);
        panel11.add(label12, "North");
        LBarangKeluar = new javax.swing.JLabel();
        LBarangKeluar.setFont(new java.awt.Font("Segoe UI", 1, 28));
        LBarangKeluar.setBackground(new java.awt.Color(214, 217, 223));
        LBarangKeluar.setForeground(new java.awt.Color(15, 23, 42));
        LBarangKeluar.setOpaque(false);
        LBarangKeluar.setText("\u2014");
        LBarangKeluar.setHorizontalAlignment(10);
        LBarangKeluar.setVerticalAlignment(0);
        panel11.add(LBarangKeluar, "Center");
        panel6.add(panel11);
        panel5.add(panel6, "North");
        tabs13 = new javax.swing.JTabbedPane();
        tabs13.setFont(new java.awt.Font("Segoe UI", 0, 13));
        tabs13.setBackground(new java.awt.Color(248, 250, 252));
        tabs13.setForeground(new java.awt.Color(15, 23, 42));
        tabs13.setOpaque(false);
        panel14 = new javax.swing.JPanel();
        panel14.setFont(new java.awt.Font("sansserif", 0, 12));
        panel14.setBackground(new java.awt.Color(255, 255, 255));
        panel14.setForeground(new java.awt.Color(0, 0, 0));
        panel14.setOpaque(true);
        panel14.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(203, 213, 225), 1, false), javax.swing.BorderFactory.createEmptyBorder(14, 14, 14, 14)));
        panel14.setLayout(new java.awt.BorderLayout(12, 16));
        panel15 = new javax.swing.JPanel();
        panel15.setFont(new java.awt.Font("sansserif", 0, 12));
        panel15.setBackground(new java.awt.Color(255, 255, 255));
        panel15.setForeground(new java.awt.Color(0, 0, 0));
        panel15.setOpaque(true);
        panel15.setBorder(javax.swing.BorderFactory.createEmptyBorder(0, 0, 0, 0));
        panel15.setLayout(new java.awt.BorderLayout(0, 7));
        label16 = new javax.swing.JLabel();
        label16.setFont(new java.awt.Font("Segoe UI", 1, 16));
        label16.setBackground(new java.awt.Color(214, 217, 223));
        label16.setForeground(new java.awt.Color(15, 23, 42));
        label16.setOpaque(false);
        label16.setText("Inventaris");
        label16.setHorizontalAlignment(10);
        label16.setVerticalAlignment(0);
        panel15.add(label16, "North");
        label17 = new javax.swing.JLabel();
        label17.setFont(new java.awt.Font("Segoe UI", 0, 13));
        label17.setBackground(new java.awt.Color(214, 217, 223));
        label17.setForeground(new java.awt.Color(100, 116, 139));
        label17.setOpaque(false);
        label17.setText("Cari data atau pilih baris untuk melihat rinciannya.");
        label17.setHorizontalAlignment(10);
        label17.setVerticalAlignment(0);
        panel15.add(label17, "Center");
        panel14.add(panel15, "North");
        panel18 = new javax.swing.JPanel();
        panel18.setFont(new java.awt.Font("sansserif", 0, 12));
        panel18.setBackground(new java.awt.Color(214, 217, 223));
        panel18.setForeground(new java.awt.Color(0, 0, 0));
        panel18.setOpaque(false);
        panel18.setLayout(new java.awt.BorderLayout(0, 14));
        panel19 = new javax.swing.JPanel();
        panel19.setFont(new java.awt.Font("sansserif", 0, 12));
        panel19.setBackground(new java.awt.Color(214, 217, 223));
        panel19.setForeground(new java.awt.Color(0, 0, 0));
        panel19.setOpaque(false);
        panel19.setLayout(new java.awt.BorderLayout(12, 0));
        panel20 = new javax.swing.JPanel();
        panel20.setFont(new java.awt.Font("sansserif", 0, 12));
        panel20.setBackground(new java.awt.Color(214, 217, 223));
        panel20.setForeground(new java.awt.Color(0, 0, 0));
        panel20.setOpaque(false);
        panel20.setLayout(new java.awt.BorderLayout(8, 0));
        label21 = new javax.swing.JLabel();
        label21.setFont(new java.awt.Font("sansserif", 0, 12));
        label21.setBackground(new java.awt.Color(214, 217, 223));
        label21.setForeground(new java.awt.Color(0, 0, 0));
        label21.setOpaque(false);
        label21.setText("Cari");
        label21.setHorizontalAlignment(10);
        label21.setVerticalAlignment(0);
        panel20.add(label21, "West");
        txtSearchInventory = new javax.swing.JTextField();
        txtSearchInventory.setFont(new java.awt.Font("Segoe UI", 0, 13));
        txtSearchInventory.setBackground(new java.awt.Color(248, 250, 252));
        txtSearchInventory.setForeground(new java.awt.Color(15, 23, 42));
        txtSearchInventory.setPreferredSize(new java.awt.Dimension(194, 36));
        txtSearchInventory.setOpaque(false);
        txtSearchInventory.setToolTipText("Ketik kata kunci untuk menyaring inventaris.");
        txtSearchInventory.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(197, 203, 209), 1, true), javax.swing.BorderFactory.createEmptyBorder(3, 8, 3, 8)));
        txtSearchInventory.setText("");
        txtSearchInventory.setEditable(true);
        txtSearchInventory.setMargin(new java.awt.Insets(3, 8, 3, 8));
        txtSearchInventory.setCaretColor(new java.awt.Color(100, 116, 139));
        txtSearchInventory.setDisabledTextColor(new java.awt.Color(100, 116, 139));
        txtSearchInventory.setColumns(16);
        txtSearchInventory.setHorizontalAlignment(10);
        txtSearchInventory.addActionListener(this::txtSearchInventoryActionPerformed);
        txtSearchInventory.addKeyListener(new java.awt.event.KeyAdapter() {
            @Override public void keyReleased(java.awt.event.KeyEvent evt) { txtSearchInventoryKeyReleased(evt); }
        });
        panel20.add(txtSearchInventory, "Center");
        panel19.add(panel20, "Center");
        BReportInventory = new javax.swing.JButton();
        BReportInventory.setFont(new java.awt.Font("Segoe UI", 1, 12));
        BReportInventory.setBackground(new java.awt.Color(30, 41, 59));
        BReportInventory.setForeground(new java.awt.Color(255, 255, 255));
        BReportInventory.setOpaque(true);
        BReportInventory.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(30, 41, 59), 1, false), javax.swing.BorderFactory.createEmptyBorder(10, 14, 10, 14)));
        BReportInventory.setText("Cetak laporan");
        BReportInventory.setFocusPainted(true);
        BReportInventory.setBorderPainted(false);
        BReportInventory.setHorizontalAlignment(0);
        BReportInventory.addActionListener(this::BReportInventoryActionPerformed);
        panel19.add(BReportInventory, "East");
        panel18.add(panel19, "North");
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
        TInventory = new javax.swing.JTable();
        TInventory.setFont(new java.awt.Font("sansserif", 0, 12));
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
        jScrollPane1.setViewportView(TInventory);
        panel18.add(jScrollPane1, "Center");
        panel14.add(panel18, "Center");
        panel22 = new javax.swing.JPanel();
        panel22.setFont(new java.awt.Font("sansserif", 0, 12));
        panel22.setBackground(new java.awt.Color(214, 217, 223));
        panel22.setForeground(new java.awt.Color(0, 0, 0));
        panel22.setOpaque(false);
        panel22.setLayout(new java.awt.BorderLayout(8, 0));
        LPInventory = new javax.swing.JLabel();
        LPInventory.setFont(new java.awt.Font("Segoe UI", 0, 12));
        LPInventory.setBackground(new java.awt.Color(255, 255, 255));
        LPInventory.setForeground(new java.awt.Color(100, 116, 139));
        LPInventory.setOpaque(false);
        LPInventory.setText("Memuat data...");
        LPInventory.setHorizontalAlignment(10);
        LPInventory.setVerticalAlignment(0);
        panel22.add(LPInventory, "Center");
        panel23 = new javax.swing.JPanel();
        panel23.setFont(new java.awt.Font("sansserif", 0, 12));
        panel23.setBackground(new java.awt.Color(214, 217, 223));
        panel23.setForeground(new java.awt.Color(0, 0, 0));
        panel23.setOpaque(false);
        panel23.setLayout(new java.awt.FlowLayout(2, 6, 0));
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
        panel23.add(BPInventory);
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
        panel23.add(BNInventory);
        panel22.add(panel23, "East");
        panel14.add(panel22, "South");
        tabs13.addTab("Inventaris", panel14);
        panel24 = new javax.swing.JPanel();
        panel24.setFont(new java.awt.Font("sansserif", 0, 12));
        panel24.setBackground(new java.awt.Color(255, 255, 255));
        panel24.setForeground(new java.awt.Color(0, 0, 0));
        panel24.setOpaque(true);
        panel24.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(203, 213, 225), 1, false), javax.swing.BorderFactory.createEmptyBorder(14, 14, 14, 14)));
        panel24.setLayout(new java.awt.BorderLayout(12, 16));
        panel25 = new javax.swing.JPanel();
        panel25.setFont(new java.awt.Font("sansserif", 0, 12));
        panel25.setBackground(new java.awt.Color(255, 255, 255));
        panel25.setForeground(new java.awt.Color(0, 0, 0));
        panel25.setOpaque(true);
        panel25.setBorder(javax.swing.BorderFactory.createEmptyBorder(0, 0, 0, 0));
        panel25.setLayout(new java.awt.BorderLayout(0, 7));
        label26 = new javax.swing.JLabel();
        label26.setFont(new java.awt.Font("Segoe UI", 1, 16));
        label26.setBackground(new java.awt.Color(214, 217, 223));
        label26.setForeground(new java.awt.Color(15, 23, 42));
        label26.setOpaque(false);
        label26.setText("Aktivitas Terbaru");
        label26.setHorizontalAlignment(10);
        label26.setVerticalAlignment(0);
        panel25.add(label26, "North");
        label27 = new javax.swing.JLabel();
        label27.setFont(new java.awt.Font("Segoe UI", 0, 13));
        label27.setBackground(new java.awt.Color(214, 217, 223));
        label27.setForeground(new java.awt.Color(100, 116, 139));
        label27.setOpaque(false);
        label27.setText("Cari data atau pilih baris untuk melihat rinciannya.");
        label27.setHorizontalAlignment(10);
        label27.setVerticalAlignment(0);
        panel25.add(label27, "Center");
        panel24.add(panel25, "North");
        panel28 = new javax.swing.JPanel();
        panel28.setFont(new java.awt.Font("sansserif", 0, 12));
        panel28.setBackground(new java.awt.Color(214, 217, 223));
        panel28.setForeground(new java.awt.Color(0, 0, 0));
        panel28.setOpaque(false);
        panel28.setLayout(new java.awt.BorderLayout(0, 14));
        panel29 = new javax.swing.JPanel();
        panel29.setFont(new java.awt.Font("sansserif", 0, 12));
        panel29.setBackground(new java.awt.Color(214, 217, 223));
        panel29.setForeground(new java.awt.Color(0, 0, 0));
        panel29.setOpaque(false);
        panel29.setLayout(new java.awt.BorderLayout(12, 0));
        panel30 = new javax.swing.JPanel();
        panel30.setFont(new java.awt.Font("sansserif", 0, 12));
        panel30.setBackground(new java.awt.Color(214, 217, 223));
        panel30.setForeground(new java.awt.Color(0, 0, 0));
        panel30.setOpaque(false);
        panel30.setLayout(new java.awt.BorderLayout(8, 0));
        label31 = new javax.swing.JLabel();
        label31.setFont(new java.awt.Font("sansserif", 0, 12));
        label31.setBackground(new java.awt.Color(214, 217, 223));
        label31.setForeground(new java.awt.Color(0, 0, 0));
        label31.setOpaque(false);
        label31.setText("Cari");
        label31.setHorizontalAlignment(10);
        label31.setVerticalAlignment(0);
        panel30.add(label31, "West");
        txtSearchActivity = new javax.swing.JTextField();
        txtSearchActivity.setFont(new java.awt.Font("Segoe UI", 0, 13));
        txtSearchActivity.setBackground(new java.awt.Color(248, 250, 252));
        txtSearchActivity.setForeground(new java.awt.Color(15, 23, 42));
        txtSearchActivity.setPreferredSize(new java.awt.Dimension(194, 36));
        txtSearchActivity.setOpaque(false);
        txtSearchActivity.setToolTipText("Ketik kata kunci untuk menyaring aktivitas terbaru.");
        txtSearchActivity.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(197, 203, 209), 1, true), javax.swing.BorderFactory.createEmptyBorder(3, 8, 3, 8)));
        txtSearchActivity.setText("");
        txtSearchActivity.setEditable(true);
        txtSearchActivity.setMargin(new java.awt.Insets(3, 8, 3, 8));
        txtSearchActivity.setCaretColor(new java.awt.Color(100, 116, 139));
        txtSearchActivity.setDisabledTextColor(new java.awt.Color(100, 116, 139));
        txtSearchActivity.setColumns(16);
        txtSearchActivity.setHorizontalAlignment(10);
        txtSearchActivity.addActionListener(this::txtSearchActivityActionPerformed);
        txtSearchActivity.addKeyListener(new java.awt.event.KeyAdapter() {
            @Override public void keyReleased(java.awt.event.KeyEvent evt) { txtSearchActivityKeyReleased(evt); }
        });
        panel30.add(txtSearchActivity, "Center");
        panel29.add(panel30, "Center");
        BReportActivity = new javax.swing.JButton();
        BReportActivity.setFont(new java.awt.Font("Segoe UI", 1, 12));
        BReportActivity.setBackground(new java.awt.Color(30, 41, 59));
        BReportActivity.setForeground(new java.awt.Color(255, 255, 255));
        BReportActivity.setOpaque(true);
        BReportActivity.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(30, 41, 59), 1, false), javax.swing.BorderFactory.createEmptyBorder(10, 14, 10, 14)));
        BReportActivity.setText("Cetak laporan");
        BReportActivity.setFocusPainted(true);
        BReportActivity.setBorderPainted(false);
        BReportActivity.setHorizontalAlignment(0);
        BReportActivity.addActionListener(this::BReportActivityActionPerformed);
        panel29.add(BReportActivity, "East");
        panel28.add(panel29, "North");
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
        TActivity = new javax.swing.JTable();
        TActivity.setFont(new java.awt.Font("sansserif", 0, 12));
        TActivity.setBackground(new java.awt.Color(255, 255, 255));
        TActivity.setForeground(new java.awt.Color(35, 35, 36));
        TActivity.setOpaque(true);
        TActivity.setModel(new javax.swing.table.DefaultTableModel(new Object[][]{}, new String[]{"ID", "Waktu", "Aktifitas", "Barang", "Lokasi", "Stok Sebelum", "Stok Sesudah"}) {
            @Override public boolean isCellEditable(int row, int column) { return false; }
        });
        TActivity.setRowHeight(40);
        TActivity.setAutoResizeMode(0);
        TActivity.setShowVerticalLines(false);
        TActivity.setShowHorizontalLines(true);
        TActivity.setSelectionBackground(new java.awt.Color(219, 234, 254));
        TActivity.setSelectionForeground(new java.awt.Color(15, 23, 42));
        TActivity.setGridColor(new java.awt.Color(226, 232, 240));
        TActivity.setFillsViewportHeight(true);
        TActivity.getColumnModel().getColumn(0).setMinWidth(0);
        TActivity.getColumnModel().getColumn(0).setMaxWidth(0);
        TActivity.getColumnModel().getColumn(0).setPreferredWidth(0);
        TActivity.getColumnModel().getColumn(0).setResizable(true);
        TActivity.getColumnModel().getColumn(1).setMinWidth(15);
        TActivity.getColumnModel().getColumn(1).setPreferredWidth(130);
        TActivity.getColumnModel().getColumn(1).setResizable(true);
        TActivity.getColumnModel().getColumn(2).setMinWidth(15);
        TActivity.getColumnModel().getColumn(2).setPreferredWidth(130);
        TActivity.getColumnModel().getColumn(2).setResizable(true);
        TActivity.getColumnModel().getColumn(3).setMinWidth(15);
        TActivity.getColumnModel().getColumn(3).setPreferredWidth(130);
        TActivity.getColumnModel().getColumn(3).setResizable(true);
        TActivity.getColumnModel().getColumn(4).setMinWidth(15);
        TActivity.getColumnModel().getColumn(4).setPreferredWidth(130);
        TActivity.getColumnModel().getColumn(4).setResizable(true);
        TActivity.getColumnModel().getColumn(5).setMinWidth(15);
        TActivity.getColumnModel().getColumn(5).setPreferredWidth(130);
        TActivity.getColumnModel().getColumn(5).setResizable(true);
        TActivity.getColumnModel().getColumn(6).setMinWidth(15);
        TActivity.getColumnModel().getColumn(6).setPreferredWidth(130);
        TActivity.getColumnModel().getColumn(6).setResizable(true);
        jScrollPane2.setViewportView(TActivity);
        panel28.add(jScrollPane2, "Center");
        panel24.add(panel28, "Center");
        panel32 = new javax.swing.JPanel();
        panel32.setFont(new java.awt.Font("sansserif", 0, 12));
        panel32.setBackground(new java.awt.Color(214, 217, 223));
        panel32.setForeground(new java.awt.Color(0, 0, 0));
        panel32.setOpaque(false);
        panel32.setLayout(new java.awt.BorderLayout(8, 0));
        LPActivity = new javax.swing.JLabel();
        LPActivity.setFont(new java.awt.Font("Segoe UI", 0, 12));
        LPActivity.setBackground(new java.awt.Color(255, 255, 255));
        LPActivity.setForeground(new java.awt.Color(100, 116, 139));
        LPActivity.setOpaque(false);
        LPActivity.setText("Memuat data...");
        LPActivity.setHorizontalAlignment(10);
        LPActivity.setVerticalAlignment(0);
        panel32.add(LPActivity, "Center");
        panel33 = new javax.swing.JPanel();
        panel33.setFont(new java.awt.Font("sansserif", 0, 12));
        panel33.setBackground(new java.awt.Color(214, 217, 223));
        panel33.setForeground(new java.awt.Color(0, 0, 0));
        panel33.setOpaque(false);
        panel33.setLayout(new java.awt.FlowLayout(2, 6, 0));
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
        panel33.add(BPActivity);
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
        panel33.add(BNActivity);
        panel32.add(panel33, "East");
        panel24.add(panel32, "South");
        tabs13.addTab("Aktivitas Terbaru", panel24);
        panel5.add(tabs13, "Center");
        this.add(panel5, "Center");
    }// </editor-fold>//GEN-END:initComponents

    private void txtSearchInventoryActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_txtSearchInventoryActionPerformed
        // Enter: cari langsung tanpa menunggu debounce
        searchInventoryDebouncer.cancel();
        cariInventory();
    }//GEN-LAST:event_txtSearchInventoryActionPerformed

    private void BReportInventoryActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BReportInventoryActionPerformed
        tampilkanReport("/report/ReportInventory.jasper", BReportInventory);
    }//GEN-LAST:event_BReportInventoryActionPerformed

    private void BReportActivityActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BReportActivityActionPerformed
        tampilkanReport("/report/ReportHistory.jasper", BReportActivity);
    }//GEN-LAST:event_BReportActivityActionPerformed

    private void txtSearchActivityActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_txtSearchActivityActionPerformed
        // Enter: cari langsung tanpa menunggu debounce
        searchActivityDebouncer.cancel();
        cariActivity();
    }//GEN-LAST:event_txtSearchActivityActionPerformed

    private void BPInventoryActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BPInventoryActionPerformed
        if (currentPageInventory > 1) {
            currentPageInventory--;
            loadDataInventory();
        }
    }//GEN-LAST:event_BPInventoryActionPerformed

    private void BNInventoryActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BNInventoryActionPerformed
        if (currentPageInventory < totalPageInventory) {
            currentPageInventory++;
            loadDataInventory();
        }
    }//GEN-LAST:event_BNInventoryActionPerformed

    private void BPActivityActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BPActivityActionPerformed
        if (currentPageActivity > 1) {
            currentPageActivity--;
            loadDataAktifitas();
        }
    }//GEN-LAST:event_BPActivityActionPerformed

    private void BNActivityActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BNActivityActionPerformed
        if (currentPageActivity < totalPageActivity) {
            currentPageActivity++;
            loadDataAktifitas();
        }
    }//GEN-LAST:event_BNActivityActionPerformed

    private void BSearchInventoryActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BSearchInventoryActionPerformed
        cariInventory();
    }//GEN-LAST:event_BSearchInventoryActionPerformed

    private void BSearchActivityActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BSearchActivityActionPerformed
        cariActivity();
    }//GEN-LAST:event_BSearchActivityActionPerformed

    private void txtSearchInventoryKeyReleased(java.awt.event.KeyEvent evt) {//GEN-FIRST:event_txtSearchInventoryKeyReleased
        // Search ditangani DocumentListener + debounce di constructor
    }//GEN-LAST:event_txtSearchInventoryKeyReleased

    private void txtSearchActivityKeyReleased(java.awt.event.KeyEvent evt) {//GEN-FIRST:event_txtSearchActivityKeyReleased
        // Search ditangani DocumentListener + debounce di constructor
    }//GEN-LAST:event_txtSearchActivityKeyReleased

    // Variables declaration - do not modify//GEN-BEGIN:variables
    private javax.swing.JPanel panel2;
    private javax.swing.JLabel label3;
    private javax.swing.JLabel label4;
    private javax.swing.JPanel panel5;
    private javax.swing.JPanel panel6;
    private javax.swing.JPanel panel7;
    private javax.swing.JLabel label8;
    private javax.swing.JLabel LInventory;
    private javax.swing.JPanel panel9;
    private javax.swing.JLabel label10;
    private javax.swing.JLabel LBarangMasuk;
    private javax.swing.JPanel panel11;
    private javax.swing.JLabel label12;
    private javax.swing.JLabel LBarangKeluar;
    private javax.swing.JTabbedPane tabs13;
    private javax.swing.JPanel panel14;
    private javax.swing.JPanel panel15;
    private javax.swing.JLabel label16;
    private javax.swing.JLabel label17;
    private javax.swing.JPanel panel18;
    private javax.swing.JPanel panel19;
    private javax.swing.JPanel panel20;
    private javax.swing.JLabel label21;
    private javax.swing.JTextField txtSearchInventory;
    private javax.swing.JButton BReportInventory;
    private javax.swing.JScrollPane jScrollPane1;
    private javax.swing.JTable TInventory;
    private javax.swing.JPanel panel22;
    private javax.swing.JLabel LPInventory;
    private javax.swing.JPanel panel23;
    private javax.swing.JButton BPInventory;
    private javax.swing.JButton BNInventory;
    private javax.swing.JPanel panel24;
    private javax.swing.JPanel panel25;
    private javax.swing.JLabel label26;
    private javax.swing.JLabel label27;
    private javax.swing.JPanel panel28;
    private javax.swing.JPanel panel29;
    private javax.swing.JPanel panel30;
    private javax.swing.JLabel label31;
    private javax.swing.JTextField txtSearchActivity;
    private javax.swing.JButton BReportActivity;
    private javax.swing.JScrollPane jScrollPane2;
    private javax.swing.JTable TActivity;
    private javax.swing.JPanel panel32;
    private javax.swing.JLabel LPActivity;
    private javax.swing.JPanel panel33;
    private javax.swing.JButton BPActivity;
    private javax.swing.JButton BNActivity;
    // End of variables declaration//GEN-END:variables
}
