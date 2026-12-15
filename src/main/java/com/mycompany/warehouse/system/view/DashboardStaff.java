/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/GUIForms/JPanel.java to edit this template
 */
package com.mycompany.warehouse.system.view;
import com.mycompany.warehouse.system.service.DashboardService;
import com.mycompany.warehouse.system.util.Debouncer;
import com.mycompany.warehouse.system.util.TableUtil;
import com.mycompany.warehouse.system.util.UiWorker;
import java.util.List;
import javax.swing.JOptionPane;
/**
 *
 * @author ndesc
 */
public class DashboardStaff extends javax.swing.JPanel {
    public static DashboardStaff instance;

    private static final String[] KOLOM_AKTIFITAS =
            {"ID", "Jam", "Aktifitas", "Barang", "Lokasi", "Stok Sebelum", "Stok Sesudah"};

    private static final String SELECT_AKTIFITAS = """
            SELECT sh.id, sh.waktu_transaksi, sh.jenis_transaksi, i.nama_item,
                   l.kode_lokasi, sh.stock_sebelum, sh.stock_sesudah
            FROM stock_history sh
            INNER JOIN items i ON sh.item_id = i.id
            INNER JOIN locations l ON sh.location_id = l.id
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

    // Search dijalankan 350 ms setelah user berhenti mengetik (bukan per huruf)
    private final Debouncer searchDebouncer = new Debouncer(350, this::cariActivity);
    private final LiveRefresh.Query aktifitasQuery = new LiveRefresh.Query();

    private int currentPage = 1;
    private final int dataPerPage = 10;
    private int totalPage = 0;
    /**
     * Creates new form DashboardStaff
     */
    public DashboardStaff() {this(true);}
    DashboardStaff(boolean load) {
        initComponents();
        WarehouseTheme.install(this);
        instance = this;

        // Sembunyikan tombol Cari (search sudah realtime)


        TSearchActivity.getDocument().addDocumentListener(TableUtil.onChange(searchDebouncer::trigger));
        TableUtil.disablePagination(BPActivity, BNActivity);

        // Semua data dimuat di background, UI tetap responsif
        TAktifitas.setModel(TableUtil.readOnlyModel(KOLOM_AKTIFITAS,java.util.List.of()));
        TableUtil.hideColumn(TAktifitas,0);

        if (load) {
            loadDataAktifitas();
            loadDataCount();
            LiveRefresh.transactions(this, () -> {
                loadDataCount(true);
                loadDataAktifitas(true);
            });
        }
    }

    private final LiveRefresh.Query countQuery = new LiveRefresh.Query();

    public final void loadDataCount() { loadDataCount(false); }

    private void loadDataCount(boolean automatic) {
        countQuery.run(this, automatic, DashboardService::getStaffCounts, c -> {
            LTotalBarang.setText(String.valueOf(c.inventory()));
            LBarangMasuk.setText(String.valueOf(c.barangMasukHariIni()));
            LBarangKeluar.setText(String.valueOf(c.barangKeluarHariIni()));
            LBarangHampirHabis.setText(String.valueOf(c.hampirHabis()));
        }, null);
    }

    /** Memuat halaman aktifitas saat ini (async). */
    public final void loadDataAktifitas() { loadDataAktifitas(false); }

    private void loadDataAktifitas(boolean automatic) {
        if (!TSearchActivity.getText().trim().isEmpty()) {
            cariActivity(automatic);
            return;
        }
        final int page = currentPage;
        aktifitasQuery.run(TAktifitas, automatic,
                () -> TableUtil.queryPage(
                        "SELECT COUNT(*) FROM stock_history",
                        SELECT_AKTIFITAS + " ORDER BY sh.id DESC LIMIT ? OFFSET ?",
                        page, dataPerPage, MAP_AKTIFITAS),
                result -> {
                    currentPage = result.page();
                    totalPage = result.totalPages();
                    tampilkanAktifitas(result.rows());
                    LPActivity.setText(TableUtil.pageLabel(currentPage, totalPage));
                    TableUtil.updatePagination(BPActivity, BNActivity, currentPage, totalPage);
                },
                this::tampilkanError);
    }

    private void cariActivity() { loadDataAktifitas(); }

    private void cariActivity(boolean automatic) {
        String keyword = TSearchActivity.getText().trim();
        if (keyword.isEmpty()) {
            loadDataAktifitas();
            return;
        }
        final String pola = TableUtil.like(keyword);
        aktifitasQuery.run(TAktifitas, automatic,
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
                    tampilkanAktifitas(rows);
                    LPActivity.setText("Hasil pencarian: " + rows.size());
                    TableUtil.disablePagination(BPActivity, BNActivity);
                },
                this::tampilkanError);
    }

    private void tampilkanAktifitas(List<Object[]> rows) {
        LiveRefresh.updateRows(TAktifitas, null, rows, () -> {
            TAktifitas.setModel(TableUtil.readOnlyModel(KOLOM_AKTIFITAS, rows));
            TableUtil.hideColumn(TAktifitas, 0);
        });
    }

    private void tampilkanError(Exception e) {
        JOptionPane.showMessageDialog(this, "Gagal memuat data: " + e.getMessage());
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
        label3.setText("Dashboard Staf");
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
        panel6.setLayout(new java.awt.GridLayout(1, 4, 14, 14));
        panel7 = new javax.swing.JPanel();
        panel7.setFont(new java.awt.Font("sansserif", 0, 12));
        panel7.setBackground(new java.awt.Color(248, 250, 252));
        panel7.setForeground(new java.awt.Color(0, 0, 0));
        panel7.setOpaque(true);
        panel7.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createMatteBorder(3, 0, 0, 0, new java.awt.Color(37, 99, 235)), javax.swing.BorderFactory.createEmptyBorder(14, 16, 14, 16)));
        panel7.setLayout(new java.awt.BorderLayout(0, 10));
        label9 = new javax.swing.JLabel();
        label9.setFont(new java.awt.Font("Segoe UI", 0, 12));
        label9.setBackground(new java.awt.Color(214, 217, 223));
        label9.setForeground(new java.awt.Color(100, 116, 139));
        label9.setOpaque(false);
        label9.setText("Total persediaan");
        label9.setHorizontalAlignment(10);
        label9.setVerticalAlignment(0);
        panel7.add(label9, "North");
        LTotalBarang = new javax.swing.JLabel();
        LTotalBarang.setFont(new java.awt.Font("Segoe UI", 1, 28));
        LTotalBarang.setBackground(new java.awt.Color(214, 217, 223));
        LTotalBarang.setForeground(new java.awt.Color(15, 23, 42));
        LTotalBarang.setOpaque(false);
        LTotalBarang.setText("\u2014");
        LTotalBarang.setHorizontalAlignment(2);
        LTotalBarang.setVerticalAlignment(0);
        panel7.add(LTotalBarang, "Center");
        panel6.add(panel7);
        panel10 = new javax.swing.JPanel();
        panel10.setFont(new java.awt.Font("sansserif", 0, 12));
        panel10.setBackground(new java.awt.Color(248, 250, 252));
        panel10.setForeground(new java.awt.Color(0, 0, 0));
        panel10.setOpaque(true);
        panel10.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createMatteBorder(3, 0, 0, 0, new java.awt.Color(0, 153, 109)), javax.swing.BorderFactory.createEmptyBorder(14, 16, 14, 16)));
        panel10.setLayout(new java.awt.BorderLayout(0, 10));
        label11 = new javax.swing.JLabel();
        label11.setFont(new java.awt.Font("Segoe UI", 0, 12));
        label11.setBackground(new java.awt.Color(214, 217, 223));
        label11.setForeground(new java.awt.Color(100, 116, 139));
        label11.setOpaque(false);
        label11.setText("Masuk hari ini");
        label11.setHorizontalAlignment(10);
        label11.setVerticalAlignment(0);
        panel10.add(label11, "North");
        LBarangMasuk = new javax.swing.JLabel();
        LBarangMasuk.setFont(new java.awt.Font("Segoe UI", 1, 28));
        LBarangMasuk.setBackground(new java.awt.Color(214, 217, 223));
        LBarangMasuk.setForeground(new java.awt.Color(15, 23, 42));
        LBarangMasuk.setOpaque(false);
        LBarangMasuk.setText("\u2014");
        LBarangMasuk.setHorizontalAlignment(10);
        LBarangMasuk.setVerticalAlignment(0);
        panel10.add(LBarangMasuk, "Center");
        panel6.add(panel10);
        panel12 = new javax.swing.JPanel();
        panel12.setFont(new java.awt.Font("sansserif", 0, 12));
        panel12.setBackground(new java.awt.Color(248, 250, 252));
        panel12.setForeground(new java.awt.Color(0, 0, 0));
        panel12.setOpaque(true);
        panel12.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createMatteBorder(3, 0, 0, 0, new java.awt.Color(79, 70, 229)), javax.swing.BorderFactory.createEmptyBorder(14, 16, 14, 16)));
        panel12.setLayout(new java.awt.BorderLayout(0, 10));
        label13 = new javax.swing.JLabel();
        label13.setFont(new java.awt.Font("Segoe UI", 0, 12));
        label13.setBackground(new java.awt.Color(214, 217, 223));
        label13.setForeground(new java.awt.Color(100, 116, 139));
        label13.setOpaque(false);
        label13.setText("Keluar hari ini");
        label13.setHorizontalAlignment(10);
        label13.setVerticalAlignment(0);
        panel12.add(label13, "North");
        LBarangKeluar = new javax.swing.JLabel();
        LBarangKeluar.setFont(new java.awt.Font("Segoe UI", 1, 28));
        LBarangKeluar.setBackground(new java.awt.Color(214, 217, 223));
        LBarangKeluar.setForeground(new java.awt.Color(15, 23, 42));
        LBarangKeluar.setOpaque(false);
        LBarangKeluar.setText("\u2014");
        LBarangKeluar.setHorizontalAlignment(10);
        LBarangKeluar.setVerticalAlignment(0);
        panel12.add(LBarangKeluar, "Center");
        panel6.add(panel12);
        panel14 = new javax.swing.JPanel();
        panel14.setFont(new java.awt.Font("sansserif", 0, 12));
        panel14.setBackground(new java.awt.Color(248, 250, 252));
        panel14.setForeground(new java.awt.Color(0, 0, 0));
        panel14.setOpaque(true);
        panel14.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createMatteBorder(3, 0, 0, 0, new java.awt.Color(217, 119, 6)), javax.swing.BorderFactory.createEmptyBorder(14, 16, 14, 16)));
        panel14.setLayout(new java.awt.BorderLayout(0, 10));
        label15 = new javax.swing.JLabel();
        label15.setFont(new java.awt.Font("Segoe UI", 0, 12));
        label15.setBackground(new java.awt.Color(214, 217, 223));
        label15.setForeground(new java.awt.Color(100, 116, 139));
        label15.setOpaque(false);
        label15.setText("Stok hampir habis");
        label15.setHorizontalAlignment(10);
        label15.setVerticalAlignment(0);
        panel14.add(label15, "North");
        LBarangHampirHabis = new javax.swing.JLabel();
        LBarangHampirHabis.setFont(new java.awt.Font("Segoe UI", 1, 28));
        LBarangHampirHabis.setBackground(new java.awt.Color(214, 217, 223));
        LBarangHampirHabis.setForeground(new java.awt.Color(15, 23, 42));
        LBarangHampirHabis.setOpaque(false);
        LBarangHampirHabis.setText("\u2014");
        LBarangHampirHabis.setHorizontalAlignment(10);
        LBarangHampirHabis.setVerticalAlignment(0);
        panel14.add(LBarangHampirHabis, "Center");
        panel6.add(panel14);
        panel5.add(panel6, "North");
        tabs16 = new javax.swing.JTabbedPane();
        tabs16.setFont(new java.awt.Font("Segoe UI", 0, 13));
        tabs16.setBackground(new java.awt.Color(248, 250, 252));
        tabs16.setForeground(new java.awt.Color(15, 23, 42));
        tabs16.setOpaque(false);
        panel17 = new javax.swing.JPanel();
        panel17.setFont(new java.awt.Font("sansserif", 0, 12));
        panel17.setBackground(new java.awt.Color(255, 255, 255));
        panel17.setForeground(new java.awt.Color(0, 0, 0));
        panel17.setOpaque(true);
        panel17.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(203, 213, 225), 1, false), javax.swing.BorderFactory.createEmptyBorder(14, 14, 14, 14)));
        panel17.setLayout(new java.awt.BorderLayout(12, 16));
        panel18 = new javax.swing.JPanel();
        panel18.setFont(new java.awt.Font("sansserif", 0, 12));
        panel18.setBackground(new java.awt.Color(255, 255, 255));
        panel18.setForeground(new java.awt.Color(0, 0, 0));
        panel18.setOpaque(true);
        panel18.setBorder(javax.swing.BorderFactory.createEmptyBorder(0, 0, 0, 0));
        panel18.setLayout(new java.awt.BorderLayout(0, 7));
        label19 = new javax.swing.JLabel();
        label19.setFont(new java.awt.Font("Segoe UI", 1, 16));
        label19.setBackground(new java.awt.Color(214, 217, 223));
        label19.setForeground(new java.awt.Color(15, 23, 42));
        label19.setOpaque(false);
        label19.setText("Aktivitas Terbaru");
        label19.setHorizontalAlignment(10);
        label19.setVerticalAlignment(0);
        panel18.add(label19, "North");
        label20 = new javax.swing.JLabel();
        label20.setFont(new java.awt.Font("Segoe UI", 0, 13));
        label20.setBackground(new java.awt.Color(214, 217, 223));
        label20.setForeground(new java.awt.Color(100, 116, 139));
        label20.setOpaque(false);
        label20.setText("Cari data atau pilih baris untuk melihat rinciannya.");
        label20.setHorizontalAlignment(10);
        label20.setVerticalAlignment(0);
        panel18.add(label20, "Center");
        panel17.add(panel18, "North");
        panel21 = new javax.swing.JPanel();
        panel21.setFont(new java.awt.Font("sansserif", 0, 12));
        panel21.setBackground(new java.awt.Color(214, 217, 223));
        panel21.setForeground(new java.awt.Color(0, 0, 0));
        panel21.setOpaque(false);
        panel21.setLayout(new java.awt.BorderLayout(0, 14));
        panel22 = new javax.swing.JPanel();
        panel22.setFont(new java.awt.Font("sansserif", 0, 12));
        panel22.setBackground(new java.awt.Color(214, 217, 223));
        panel22.setForeground(new java.awt.Color(0, 0, 0));
        panel22.setOpaque(false);
        panel22.setLayout(new java.awt.BorderLayout(12, 0));
        panel23 = new javax.swing.JPanel();
        panel23.setFont(new java.awt.Font("sansserif", 0, 12));
        panel23.setBackground(new java.awt.Color(214, 217, 223));
        panel23.setForeground(new java.awt.Color(0, 0, 0));
        panel23.setOpaque(false);
        panel23.setLayout(new java.awt.BorderLayout(8, 0));
        label24 = new javax.swing.JLabel();
        label24.setFont(new java.awt.Font("sansserif", 0, 12));
        label24.setBackground(new java.awt.Color(214, 217, 223));
        label24.setForeground(new java.awt.Color(0, 0, 0));
        label24.setOpaque(false);
        label24.setText("Cari");
        label24.setHorizontalAlignment(10);
        label24.setVerticalAlignment(0);
        panel23.add(label24, "West");
        TSearchActivity = new javax.swing.JTextField();
        TSearchActivity.setFont(new java.awt.Font("Segoe UI", 0, 13));
        TSearchActivity.setBackground(new java.awt.Color(248, 250, 252));
        TSearchActivity.setForeground(new java.awt.Color(15, 23, 42));
        TSearchActivity.setPreferredSize(new java.awt.Dimension(194, 36));
        TSearchActivity.setOpaque(false);
        TSearchActivity.setToolTipText("Ketik kata kunci untuk menyaring aktivitas terbaru.");
        TSearchActivity.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(225, 228, 231), 1, true), javax.swing.BorderFactory.createEmptyBorder(4, 8, 4, 8)));
        TSearchActivity.setText("");
        TSearchActivity.setEditable(true);
        TSearchActivity.setMargin(new java.awt.Insets(3, 8, 3, 8));
        TSearchActivity.setCaretColor(new java.awt.Color(100, 116, 139));
        TSearchActivity.setDisabledTextColor(new java.awt.Color(100, 116, 139));
        TSearchActivity.setColumns(16);
        TSearchActivity.setHorizontalAlignment(2);
        TSearchActivity.addActionListener(this::TSearchActivityActionPerformed);
        TSearchActivity.addKeyListener(new java.awt.event.KeyAdapter() {
            @Override public void keyReleased(java.awt.event.KeyEvent evt) { TSearchActivityKeyReleased(evt); }
        });
        panel23.add(TSearchActivity, "Center");
        panel22.add(panel23, "Center");
        panel21.add(panel22, "North");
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
        TAktifitas.setFont(new java.awt.Font("Inter", 0, 12));
        TAktifitas.setBackground(new java.awt.Color(255, 255, 255));
        TAktifitas.setForeground(new java.awt.Color(33, 37, 41));
        TAktifitas.setOpaque(true);
        TAktifitas.setBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(225, 228, 231), 1, false));
        TAktifitas.setModel(new javax.swing.table.DefaultTableModel(new Object[][]{}, new String[]{"ID", "Jam", "Aktifitas", "Barang", "Lokasi", "Stok Sebelum", "Stok Sesudah"}) {
            @Override public boolean isCellEditable(int row, int column) { return false; }
        });
        TAktifitas.setRowHeight(40);
        TAktifitas.setAutoResizeMode(4);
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
        panel21.add(jScrollPane1, "Center");
        panel17.add(panel21, "Center");
        panel25 = new javax.swing.JPanel();
        panel25.setFont(new java.awt.Font("sansserif", 0, 12));
        panel25.setBackground(new java.awt.Color(214, 217, 223));
        panel25.setForeground(new java.awt.Color(0, 0, 0));
        panel25.setOpaque(false);
        panel25.setLayout(new java.awt.BorderLayout(8, 0));
        LPActivity = new javax.swing.JLabel();
        LPActivity.setFont(new java.awt.Font("Segoe UI", 0, 12));
        LPActivity.setBackground(new java.awt.Color(255, 255, 255));
        LPActivity.setForeground(new java.awt.Color(100, 116, 139));
        LPActivity.setOpaque(false);
        LPActivity.setText("Memuat data...");
        LPActivity.setHorizontalAlignment(10);
        LPActivity.setVerticalAlignment(0);
        panel25.add(LPActivity, "Center");
        panel26 = new javax.swing.JPanel();
        panel26.setFont(new java.awt.Font("sansserif", 0, 12));
        panel26.setBackground(new java.awt.Color(214, 217, 223));
        panel26.setForeground(new java.awt.Color(0, 0, 0));
        panel26.setOpaque(false);
        panel26.setLayout(new java.awt.FlowLayout(2, 6, 0));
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
        panel26.add(BPActivity);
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
        panel26.add(BNActivity);
        panel25.add(panel26, "East");
        panel17.add(panel25, "South");
        tabs16.addTab("Aktivitas Terbaru", panel17);
        panel5.add(tabs16, "Center");
        this.add(panel5, "Center");
    }// </editor-fold>//GEN-END:initComponents

    private void TSearchActivityActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_TSearchActivityActionPerformed
        // Enter: cari langsung tanpa menunggu debounce
        searchDebouncer.cancel();
        cariActivity();
    }//GEN-LAST:event_TSearchActivityActionPerformed

    private void BPActivityActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BPActivityActionPerformed
        if (currentPage > 1) {
            currentPage--;
            loadDataAktifitas();
        }
    }//GEN-LAST:event_BPActivityActionPerformed

    private void BNActivityActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BNActivityActionPerformed
        if (currentPage < totalPage) {
            currentPage++;
            loadDataAktifitas();
        }
    }//GEN-LAST:event_BNActivityActionPerformed

    private void TSearchActivityKeyReleased(java.awt.event.KeyEvent evt) {//GEN-FIRST:event_TSearchActivityKeyReleased
        // Search ditangani DocumentListener + debounce di constructor
    }//GEN-LAST:event_TSearchActivityKeyReleased

    private void btnSearchActivityActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnSearchActivityActionPerformed
        cariActivity();
    }//GEN-LAST:event_btnSearchActivityActionPerformed


    // Variables declaration - do not modify//GEN-BEGIN:variables
    private javax.swing.JPanel panel2;
    private javax.swing.JLabel label3;
    private javax.swing.JLabel label4;
    private javax.swing.JPanel panel5;
    private javax.swing.JPanel panel6;
    private javax.swing.JPanel panel7;
    private javax.swing.JLabel label9;
    private javax.swing.JLabel LTotalBarang;
    private javax.swing.JPanel panel10;
    private javax.swing.JLabel label11;
    private javax.swing.JLabel LBarangMasuk;
    private javax.swing.JPanel panel12;
    private javax.swing.JLabel label13;
    private javax.swing.JLabel LBarangKeluar;
    private javax.swing.JPanel panel14;
    private javax.swing.JLabel label15;
    private javax.swing.JLabel LBarangHampirHabis;
    private javax.swing.JTabbedPane tabs16;
    private javax.swing.JPanel panel17;
    private javax.swing.JPanel panel18;
    private javax.swing.JLabel label19;
    private javax.swing.JLabel label20;
    private javax.swing.JPanel panel21;
    private javax.swing.JPanel panel22;
    private javax.swing.JPanel panel23;
    private javax.swing.JLabel label24;
    private javax.swing.JTextField TSearchActivity;
    private javax.swing.JScrollPane jScrollPane1;
    private javax.swing.JTable TAktifitas;
    private javax.swing.JPanel panel25;
    private javax.swing.JLabel LPActivity;
    private javax.swing.JPanel panel26;
    private javax.swing.JButton BPActivity;
    private javax.swing.JButton BNActivity;
    // End of variables declaration//GEN-END:variables
}
