/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/GUIForms/JPanel.java to edit this template
 */
package com.mycompany.warehouse.system.view;
import com.mycompany.warehouse.system.DatabaseConfig;
import com.mycompany.warehouse.system.util.Debouncer;
import com.mycompany.warehouse.system.util.TableUtil;
import com.mycompany.warehouse.system.util.UiWorker;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.PreparedStatement; // Diperlukan untuk Simpan/Edit/Hapus
import java.util.List;
import javax.swing.JOptionPane;


/**
 *
 * @author ndesc
 */
public class BarangPanel extends javax.swing.JPanel {
    private final EditorPopup popup;
    private int selectedId = -1;

    private static final String[] KOLOM = {"ID", "Kode", "Nama", "Kategori", "Satuan"};
    private static final TableUtil.RowMapper MAP_BARANG = rs -> new Object[]{
        rs.getInt("id"),
        rs.getString("kode_item"),
        rs.getString("nama_item"),
        rs.getString("kategori"),
        rs.getString("satuan")
    };

    // Search dijalankan 350 ms setelah user berhenti mengetik (bukan per huruf)
    private final Debouncer searchDebouncer = new Debouncer(350, this::cariBarang);
    private final LiveRefresh.Query tabelQuery = new LiveRefresh.Query();

    private int currentPage = 1;
    private final int dataPerPage = 10;
    private int totalPage = 0;
    /**
     * Creates new form BarangPanel
     */
    public BarangPanel() {this(true);}
    BarangPanel(boolean load) {
        initComponents();
        WarehouseTheme.install(this);
        popup = new EditorPopup(this, panel6, btnReset);
        addButton.addActionListener(event -> {
            resetFields();
            openEditor();
        });
        DesignerSupport.bindRowEditor(tableBarang, () -> tableBarangMouseClicked(null), false);
        DesignerSupport.bindMaster(tableBarang,formTitleLabel,btnDelete,btnEdit);
        tableBarang.setModel(TableUtil.readOnlyModel(KOLOM,java.util.List.of()));
        TableUtil.hideColumn(tableBarang,0);

        tableBarang.getSelectionModel().addListSelectionListener(event -> selectedId = -1);
        // Search realtime (dengan debounce), termasuk saat paste
        TSearchBarang.getDocument().addDocumentListener(TableUtil.onChange(searchDebouncer::trigger));
        TableUtil.disablePagination(BPBarang, BNBarang);
        if (load) {
            loadData();
            LiveRefresh.master(this, () -> loadData(true));
        }
    }

    public javax.swing.JScrollPane asScrollable() {
        javax.swing.JScrollPane sp = new javax.swing.JScrollPane(this);
        sp.setBorder(javax.swing.BorderFactory.createEmptyBorder());
        sp.getVerticalScrollBar().setUnitIncrement(16);
        sp.setHorizontalScrollBarPolicy(javax.swing.ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        sp.setVerticalScrollBarPolicy(javax.swing.ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED);
        return sp;
    }

    private void cariBarang() { loadData(); }

    private void cariBarang(boolean automatic) {
        String keyword = TSearchBarang.getText().trim();
        if (keyword.isEmpty()) {
            loadData();
            return;
        }
        final String pola = TableUtil.like(keyword);
        tabelQuery.run(tableBarang, automatic,
                () -> TableUtil.query("""
                        SELECT id, kode_item, nama_item, kategori, satuan
                        FROM items
                        WHERE status_aktif = 1
                          AND (kode_item LIKE ? OR nama_item LIKE ? OR kategori LIKE ? OR satuan LIKE ?)
                        ORDER BY id DESC
                        LIMIT 50
                        """, MAP_BARANG, pola, pola, pola, pola),
                rows -> {
                    tampilkanTabel(rows);
                    LPBarang.setText("Hasil pencarian: " + rows.size());
                    TableUtil.disablePagination(BPBarang, BNBarang);
                },
                this::tampilkanError);
    }

    /** Memuat halaman data barang saat ini (async). Jika kolom search terisi, menjalankan pencarian. */
    public final void loadData() { loadData(false); }

    private void loadData(boolean automatic) {
        if (!TSearchBarang.getText().trim().isEmpty()) {
            cariBarang(automatic);
            return;
        }
        final int page = currentPage;
        tabelQuery.run(tableBarang, automatic,
                () -> TableUtil.queryPage(
                        "SELECT COUNT(*) FROM items WHERE status_aktif = 1",
                        """
                        SELECT id, kode_item, nama_item, kategori, satuan
                        FROM items
                        WHERE status_aktif = 1
                        ORDER BY id DESC
                        LIMIT ? OFFSET ?
                        """,
                        page, dataPerPage, MAP_BARANG),
                result -> {
                    currentPage = result.page();
                    totalPage = result.totalPages();
                    tampilkanTabel(result.rows());
                    LPBarang.setText(TableUtil.pageLabel(currentPage, totalPage));
                    TableUtil.updatePagination(BPBarang, BNBarang, currentPage, totalPage);
                },
                this::tampilkanError);
    }

    private void tampilkanTabel(List<Object[]> rows) {
        if (panel6.isShowing()) return;
        LiveRefresh.updateRows(tableBarang, null, rows, () -> {
            tableBarang.setModel(TableUtil.readOnlyModel(KOLOM, rows));
            TableUtil.hideColumn(tableBarang, 0);
        });
    }

    private void tampilkanError(Exception e) {
        JOptionPane.showMessageDialog(javax.swing.SwingUtilities.getWindowAncestor(this), e.getMessage());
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
        label3.setText("Manajemen Barang");
        label3.setHorizontalAlignment(10);
        label3.setVerticalAlignment(0);
        panel2.add(label3, "North");
        label4 = new javax.swing.JLabel();
        label4.setFont(new java.awt.Font("Segoe UI", 0, 13));
        label4.setBackground(new java.awt.Color(214, 217, 223));
        label4.setForeground(new java.awt.Color(100, 116, 139));
        label4.setOpaque(false);
        label4.setText("Kelola katalog, ukuran, satuan, dan batas minimum stok.");
        label4.setHorizontalAlignment(10);
        label4.setVerticalAlignment(0);
        panel2.add(label4, "Center");
        this.add(panel2, "North");
        panel5 = new javax.swing.JPanel();
        panel5.setFont(new java.awt.Font("sansserif", 0, 12));
        panel5.setBackground(new java.awt.Color(214, 217, 223));
        panel5.setForeground(new java.awt.Color(0, 0, 0));
        panel5.setOpaque(false);
        panel5.setLayout(new java.awt.BorderLayout(20, 0));
        panel6 = new javax.swing.JPanel();
        panel6.setFont(new java.awt.Font("sansserif", 0, 12));
        panel6.setBackground(new java.awt.Color(255, 255, 255));
        panel6.setForeground(new java.awt.Color(0, 0, 0));
        panel6.setPreferredSize(new java.awt.Dimension(520, 730));
        panel6.setMinimumSize(new java.awt.Dimension(460, 380));
        panel6.setOpaque(true);
        panel6.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(203, 213, 225), 1, false), javax.swing.BorderFactory.createEmptyBorder(14, 14, 14, 14)));
        panel6.setLayout(new java.awt.BorderLayout(12, 16));
        panel7 = new javax.swing.JPanel();
        panel7.setFont(new java.awt.Font("sansserif", 0, 12));
        panel7.setBackground(new java.awt.Color(255, 255, 255));
        panel7.setForeground(new java.awt.Color(0, 0, 0));
        panel7.setOpaque(true);
        panel7.setBorder(javax.swing.BorderFactory.createEmptyBorder(0, 0, 0, 0));
        panel7.setLayout(new java.awt.BorderLayout(0, 7));
        formTitleLabel = new javax.swing.JLabel();
        formTitleLabel.setFont(new java.awt.Font("Segoe UI", 1, 16));
        formTitleLabel.setBackground(new java.awt.Color(214, 217, 223));
        formTitleLabel.setForeground(new java.awt.Color(15, 23, 42));
        formTitleLabel.setOpaque(false);
        formTitleLabel.setText("Tambah data baru");
        formTitleLabel.setHorizontalAlignment(10);
        formTitleLabel.setVerticalAlignment(0);
        panel7.add(formTitleLabel, "North");
        label9 = new javax.swing.JLabel();
        label9.setFont(new java.awt.Font("Segoe UI", 0, 13));
        label9.setBackground(new java.awt.Color(214, 217, 223));
        label9.setForeground(new java.awt.Color(100, 116, 139));
        label9.setOpaque(false);
        label9.setText("Lengkapi identitas, ukuran, dan batas stok barang.");
        label9.setHorizontalAlignment(10);
        label9.setVerticalAlignment(0);
        panel7.add(label9, "Center");
        panel6.add(panel7, "North");
        scroll10 = new javax.swing.JScrollPane();
        scroll10.setFont(new java.awt.Font("sansserif", 0, 12));
        scroll10.setBackground(new java.awt.Color(214, 217, 223));
        scroll10.setForeground(new java.awt.Color(0, 0, 0));
        scroll10.setOpaque(false);
        scroll10.setBorder(javax.swing.BorderFactory.createEmptyBorder(0, 0, 0, 0));
        scroll10.setHorizontalScrollBarPolicy(31);
        scroll10.setVerticalScrollBarPolicy(20);
        panel11 = new javax.swing.JPanel();
        panel11.setFont(new java.awt.Font("sansserif", 0, 12));
        panel11.setBackground(new java.awt.Color(255, 255, 255));
        panel11.setForeground(new java.awt.Color(0, 0, 0));
        panel11.setOpaque(true);
        panel11.setLayout(new java.awt.GridBagLayout());
        label12 = new javax.swing.JLabel();
        label12.setFont(new java.awt.Font("Segoe UI", 1, 12));
        label12.setBackground(new java.awt.Color(214, 217, 223));
        label12.setForeground(new java.awt.Color(15, 23, 42));
        label12.setOpaque(false);
        label12.setText("Nama barang");
        label12.setHorizontalAlignment(10);
        label12.setVerticalAlignment(0);
        java.awt.GridBagConstraints label12Constraints = new java.awt.GridBagConstraints();
        label12Constraints.gridx = 0;
        label12Constraints.gridy = 0;
        label12Constraints.gridwidth = 1;
        label12Constraints.gridheight = 1;
        label12Constraints.weightx = 1.0;
        label12Constraints.weighty = 0.0;
        label12Constraints.fill = 2;
        label12Constraints.anchor = 18;
        label12Constraints.ipadx = 0;
        label12Constraints.ipady = 0;
        label12Constraints.insets = new java.awt.Insets(0, 0, 5, 0);
        panel11.add(label12, label12Constraints);
        inputNama = new javax.swing.JTextField();
        inputNama.setFont(new java.awt.Font("Segoe UI", 0, 13));
        inputNama.setBackground(new java.awt.Color(248, 250, 252));
        inputNama.setForeground(new java.awt.Color(15, 23, 42));
        inputNama.setPreferredSize(new java.awt.Dimension(270, 36));
        inputNama.setOpaque(false);
        inputNama.setText("");
        inputNama.setEditable(true);
        inputNama.setMargin(new java.awt.Insets(3, 8, 3, 8));
        inputNama.setCaretColor(new java.awt.Color(100, 116, 139));
        inputNama.setDisabledTextColor(new java.awt.Color(100, 116, 139));
        inputNama.setColumns(0);
        inputNama.setHorizontalAlignment(10);
        inputNama.addActionListener(this::inputNamaActionPerformed);
        java.awt.GridBagConstraints inputNamaConstraints = new java.awt.GridBagConstraints();
        inputNamaConstraints.gridx = 0;
        inputNamaConstraints.gridy = 1;
        inputNamaConstraints.gridwidth = 1;
        inputNamaConstraints.gridheight = 1;
        inputNamaConstraints.weightx = 1.0;
        inputNamaConstraints.weighty = 0.0;
        inputNamaConstraints.fill = 2;
        inputNamaConstraints.anchor = 18;
        inputNamaConstraints.ipadx = 0;
        inputNamaConstraints.ipady = 0;
        inputNamaConstraints.insets = new java.awt.Insets(0, 0, 14, 0);
        panel11.add(inputNama, inputNamaConstraints);
        label13 = new javax.swing.JLabel();
        label13.setFont(new java.awt.Font("Segoe UI", 1, 12));
        label13.setBackground(new java.awt.Color(214, 217, 223));
        label13.setForeground(new java.awt.Color(15, 23, 42));
        label13.setOpaque(false);
        label13.setText("Kategori");
        label13.setHorizontalAlignment(10);
        label13.setVerticalAlignment(0);
        java.awt.GridBagConstraints label13Constraints = new java.awt.GridBagConstraints();
        label13Constraints.gridx = 0;
        label13Constraints.gridy = 2;
        label13Constraints.gridwidth = 1;
        label13Constraints.gridheight = 1;
        label13Constraints.weightx = 1.0;
        label13Constraints.weighty = 0.0;
        label13Constraints.fill = 2;
        label13Constraints.anchor = 18;
        label13Constraints.ipadx = 0;
        label13Constraints.ipady = 0;
        label13Constraints.insets = new java.awt.Insets(0, 0, 5, 0);
        panel11.add(label13, label13Constraints);
        inputKategori = new javax.swing.JTextField();
        inputKategori.setFont(new java.awt.Font("Segoe UI", 0, 13));
        inputKategori.setBackground(new java.awt.Color(248, 250, 252));
        inputKategori.setForeground(new java.awt.Color(15, 23, 42));
        inputKategori.setPreferredSize(new java.awt.Dimension(270, 36));
        inputKategori.setOpaque(false);
        inputKategori.setText("");
        inputKategori.setEditable(true);
        inputKategori.setMargin(new java.awt.Insets(3, 8, 3, 8));
        inputKategori.setCaretColor(new java.awt.Color(100, 116, 139));
        inputKategori.setDisabledTextColor(new java.awt.Color(100, 116, 139));
        inputKategori.setColumns(0);
        inputKategori.setHorizontalAlignment(10);
        inputKategori.addActionListener(this::inputKategoriActionPerformed);
        java.awt.GridBagConstraints inputKategoriConstraints = new java.awt.GridBagConstraints();
        inputKategoriConstraints.gridx = 0;
        inputKategoriConstraints.gridy = 3;
        inputKategoriConstraints.gridwidth = 1;
        inputKategoriConstraints.gridheight = 1;
        inputKategoriConstraints.weightx = 1.0;
        inputKategoriConstraints.weighty = 0.0;
        inputKategoriConstraints.fill = 2;
        inputKategoriConstraints.anchor = 18;
        inputKategoriConstraints.ipadx = 0;
        inputKategoriConstraints.ipady = 0;
        inputKategoriConstraints.insets = new java.awt.Insets(0, 0, 14, 0);
        panel11.add(inputKategori, inputKategoriConstraints);
        label14 = new javax.swing.JLabel();
        label14.setFont(new java.awt.Font("Segoe UI", 1, 12));
        label14.setBackground(new java.awt.Color(214, 217, 223));
        label14.setForeground(new java.awt.Color(15, 23, 42));
        label14.setOpaque(false);
        label14.setText("Satuan");
        label14.setHorizontalAlignment(10);
        label14.setVerticalAlignment(0);
        java.awt.GridBagConstraints label14Constraints = new java.awt.GridBagConstraints();
        label14Constraints.gridx = 0;
        label14Constraints.gridy = 4;
        label14Constraints.gridwidth = 1;
        label14Constraints.gridheight = 1;
        label14Constraints.weightx = 1.0;
        label14Constraints.weighty = 0.0;
        label14Constraints.fill = 2;
        label14Constraints.anchor = 18;
        label14Constraints.ipadx = 0;
        label14Constraints.ipady = 0;
        label14Constraints.insets = new java.awt.Insets(0, 0, 5, 0);
        panel11.add(label14, label14Constraints);
        inputSatuan = new javax.swing.JTextField();
        inputSatuan.setFont(new java.awt.Font("Segoe UI", 0, 13));
        inputSatuan.setBackground(new java.awt.Color(248, 250, 252));
        inputSatuan.setForeground(new java.awt.Color(15, 23, 42));
        inputSatuan.setPreferredSize(new java.awt.Dimension(270, 36));
        inputSatuan.setOpaque(false);
        inputSatuan.setText("");
        inputSatuan.setEditable(true);
        inputSatuan.setMargin(new java.awt.Insets(3, 8, 3, 8));
        inputSatuan.setCaretColor(new java.awt.Color(100, 116, 139));
        inputSatuan.setDisabledTextColor(new java.awt.Color(100, 116, 139));
        inputSatuan.setColumns(0);
        inputSatuan.setHorizontalAlignment(10);
        java.awt.GridBagConstraints inputSatuanConstraints = new java.awt.GridBagConstraints();
        inputSatuanConstraints.gridx = 0;
        inputSatuanConstraints.gridy = 5;
        inputSatuanConstraints.gridwidth = 1;
        inputSatuanConstraints.gridheight = 1;
        inputSatuanConstraints.weightx = 1.0;
        inputSatuanConstraints.weighty = 0.0;
        inputSatuanConstraints.fill = 2;
        inputSatuanConstraints.anchor = 18;
        inputSatuanConstraints.ipadx = 0;
        inputSatuanConstraints.ipady = 0;
        inputSatuanConstraints.insets = new java.awt.Insets(0, 0, 14, 0);
        panel11.add(inputSatuan, inputSatuanConstraints);
        label15 = new javax.swing.JLabel();
        label15.setFont(new java.awt.Font("Segoe UI", 1, 12));
        label15.setBackground(new java.awt.Color(214, 217, 223));
        label15.setForeground(new java.awt.Color(15, 23, 42));
        label15.setOpaque(false);
        label15.setText("Berat");
        label15.setHorizontalAlignment(10);
        label15.setVerticalAlignment(0);
        java.awt.GridBagConstraints label15Constraints = new java.awt.GridBagConstraints();
        label15Constraints.gridx = 0;
        label15Constraints.gridy = 6;
        label15Constraints.gridwidth = 1;
        label15Constraints.gridheight = 1;
        label15Constraints.weightx = 1.0;
        label15Constraints.weighty = 0.0;
        label15Constraints.fill = 2;
        label15Constraints.anchor = 18;
        label15Constraints.ipadx = 0;
        label15Constraints.ipady = 0;
        label15Constraints.insets = new java.awt.Insets(0, 0, 5, 0);
        panel11.add(label15, label15Constraints);
        inputBerat = new javax.swing.JSpinner();
        inputBerat.setFont(new java.awt.Font("Segoe UI", 0, 13));
        inputBerat.setBackground(new java.awt.Color(214, 217, 223));
        inputBerat.setForeground(new java.awt.Color(15, 23, 42));
        inputBerat.setPreferredSize(new java.awt.Dimension(270, 36));
        inputBerat.setOpaque(false);
        inputBerat.setModel(new javax.swing.SpinnerNumberModel(Integer.valueOf(0), null, Integer.valueOf(99999), Integer.valueOf(1)));
        java.awt.GridBagConstraints inputBeratConstraints = new java.awt.GridBagConstraints();
        inputBeratConstraints.gridx = 0;
        inputBeratConstraints.gridy = 7;
        inputBeratConstraints.gridwidth = 1;
        inputBeratConstraints.gridheight = 1;
        inputBeratConstraints.weightx = 1.0;
        inputBeratConstraints.weighty = 0.0;
        inputBeratConstraints.fill = 2;
        inputBeratConstraints.anchor = 18;
        inputBeratConstraints.ipadx = 0;
        inputBeratConstraints.ipady = 0;
        inputBeratConstraints.insets = new java.awt.Insets(0, 0, 14, 0);
        panel11.add(inputBerat, inputBeratConstraints);
        label16 = new javax.swing.JLabel();
        label16.setFont(new java.awt.Font("Segoe UI", 1, 12));
        label16.setBackground(new java.awt.Color(214, 217, 223));
        label16.setForeground(new java.awt.Color(15, 23, 42));
        label16.setOpaque(false);
        label16.setText("Panjang");
        label16.setHorizontalAlignment(10);
        label16.setVerticalAlignment(0);
        java.awt.GridBagConstraints label16Constraints = new java.awt.GridBagConstraints();
        label16Constraints.gridx = 0;
        label16Constraints.gridy = 8;
        label16Constraints.gridwidth = 1;
        label16Constraints.gridheight = 1;
        label16Constraints.weightx = 1.0;
        label16Constraints.weighty = 0.0;
        label16Constraints.fill = 2;
        label16Constraints.anchor = 18;
        label16Constraints.ipadx = 0;
        label16Constraints.ipady = 0;
        label16Constraints.insets = new java.awt.Insets(0, 0, 5, 0);
        panel11.add(label16, label16Constraints);
        inputPanjang = new javax.swing.JSpinner();
        inputPanjang.setFont(new java.awt.Font("Segoe UI", 0, 13));
        inputPanjang.setBackground(new java.awt.Color(214, 217, 223));
        inputPanjang.setForeground(new java.awt.Color(15, 23, 42));
        inputPanjang.setPreferredSize(new java.awt.Dimension(270, 36));
        inputPanjang.setOpaque(false);
        inputPanjang.setModel(new javax.swing.SpinnerNumberModel(Integer.valueOf(0), null, Integer.valueOf(99999), Integer.valueOf(1)));
        java.awt.GridBagConstraints inputPanjangConstraints = new java.awt.GridBagConstraints();
        inputPanjangConstraints.gridx = 0;
        inputPanjangConstraints.gridy = 9;
        inputPanjangConstraints.gridwidth = 1;
        inputPanjangConstraints.gridheight = 1;
        inputPanjangConstraints.weightx = 1.0;
        inputPanjangConstraints.weighty = 0.0;
        inputPanjangConstraints.fill = 2;
        inputPanjangConstraints.anchor = 18;
        inputPanjangConstraints.ipadx = 0;
        inputPanjangConstraints.ipady = 0;
        inputPanjangConstraints.insets = new java.awt.Insets(0, 0, 14, 0);
        panel11.add(inputPanjang, inputPanjangConstraints);
        label17 = new javax.swing.JLabel();
        label17.setFont(new java.awt.Font("Segoe UI", 1, 12));
        label17.setBackground(new java.awt.Color(214, 217, 223));
        label17.setForeground(new java.awt.Color(15, 23, 42));
        label17.setOpaque(false);
        label17.setText("Lebar");
        label17.setHorizontalAlignment(10);
        label17.setVerticalAlignment(0);
        java.awt.GridBagConstraints label17Constraints = new java.awt.GridBagConstraints();
        label17Constraints.gridx = 0;
        label17Constraints.gridy = 10;
        label17Constraints.gridwidth = 1;
        label17Constraints.gridheight = 1;
        label17Constraints.weightx = 1.0;
        label17Constraints.weighty = 0.0;
        label17Constraints.fill = 2;
        label17Constraints.anchor = 18;
        label17Constraints.ipadx = 0;
        label17Constraints.ipady = 0;
        label17Constraints.insets = new java.awt.Insets(0, 0, 5, 0);
        panel11.add(label17, label17Constraints);
        inputLebar = new javax.swing.JSpinner();
        inputLebar.setFont(new java.awt.Font("Segoe UI", 0, 13));
        inputLebar.setBackground(new java.awt.Color(214, 217, 223));
        inputLebar.setForeground(new java.awt.Color(15, 23, 42));
        inputLebar.setPreferredSize(new java.awt.Dimension(270, 36));
        inputLebar.setOpaque(false);
        inputLebar.setModel(new javax.swing.SpinnerNumberModel(Integer.valueOf(0), null, Integer.valueOf(99999), Integer.valueOf(1)));
        java.awt.GridBagConstraints inputLebarConstraints = new java.awt.GridBagConstraints();
        inputLebarConstraints.gridx = 0;
        inputLebarConstraints.gridy = 11;
        inputLebarConstraints.gridwidth = 1;
        inputLebarConstraints.gridheight = 1;
        inputLebarConstraints.weightx = 1.0;
        inputLebarConstraints.weighty = 0.0;
        inputLebarConstraints.fill = 2;
        inputLebarConstraints.anchor = 18;
        inputLebarConstraints.ipadx = 0;
        inputLebarConstraints.ipady = 0;
        inputLebarConstraints.insets = new java.awt.Insets(0, 0, 14, 0);
        panel11.add(inputLebar, inputLebarConstraints);
        label18 = new javax.swing.JLabel();
        label18.setFont(new java.awt.Font("Segoe UI", 1, 12));
        label18.setBackground(new java.awt.Color(214, 217, 223));
        label18.setForeground(new java.awt.Color(15, 23, 42));
        label18.setOpaque(false);
        label18.setText("Tinggi");
        label18.setHorizontalAlignment(10);
        label18.setVerticalAlignment(0);
        java.awt.GridBagConstraints label18Constraints = new java.awt.GridBagConstraints();
        label18Constraints.gridx = 0;
        label18Constraints.gridy = 12;
        label18Constraints.gridwidth = 1;
        label18Constraints.gridheight = 1;
        label18Constraints.weightx = 1.0;
        label18Constraints.weighty = 0.0;
        label18Constraints.fill = 2;
        label18Constraints.anchor = 18;
        label18Constraints.ipadx = 0;
        label18Constraints.ipady = 0;
        label18Constraints.insets = new java.awt.Insets(0, 0, 5, 0);
        panel11.add(label18, label18Constraints);
        inputTinggi = new javax.swing.JSpinner();
        inputTinggi.setFont(new java.awt.Font("Segoe UI", 0, 13));
        inputTinggi.setBackground(new java.awt.Color(214, 217, 223));
        inputTinggi.setForeground(new java.awt.Color(15, 23, 42));
        inputTinggi.setPreferredSize(new java.awt.Dimension(270, 36));
        inputTinggi.setOpaque(false);
        inputTinggi.setModel(new javax.swing.SpinnerNumberModel(Integer.valueOf(0), null, Integer.valueOf(99999), Integer.valueOf(1)));
        java.awt.GridBagConstraints inputTinggiConstraints = new java.awt.GridBagConstraints();
        inputTinggiConstraints.gridx = 0;
        inputTinggiConstraints.gridy = 13;
        inputTinggiConstraints.gridwidth = 1;
        inputTinggiConstraints.gridheight = 1;
        inputTinggiConstraints.weightx = 1.0;
        inputTinggiConstraints.weighty = 0.0;
        inputTinggiConstraints.fill = 2;
        inputTinggiConstraints.anchor = 18;
        inputTinggiConstraints.ipadx = 0;
        inputTinggiConstraints.ipady = 0;
        inputTinggiConstraints.insets = new java.awt.Insets(0, 0, 14, 0);
        panel11.add(inputTinggi, inputTinggiConstraints);
        label19 = new javax.swing.JLabel();
        label19.setFont(new java.awt.Font("Segoe UI", 1, 12));
        label19.setBackground(new java.awt.Color(214, 217, 223));
        label19.setForeground(new java.awt.Color(15, 23, 42));
        label19.setOpaque(false);
        label19.setText("Minimum stok");
        label19.setHorizontalAlignment(10);
        label19.setVerticalAlignment(0);
        java.awt.GridBagConstraints label19Constraints = new java.awt.GridBagConstraints();
        label19Constraints.gridx = 0;
        label19Constraints.gridy = 14;
        label19Constraints.gridwidth = 1;
        label19Constraints.gridheight = 1;
        label19Constraints.weightx = 1.0;
        label19Constraints.weighty = 0.0;
        label19Constraints.fill = 2;
        label19Constraints.anchor = 18;
        label19Constraints.ipadx = 0;
        label19Constraints.ipady = 0;
        label19Constraints.insets = new java.awt.Insets(0, 0, 5, 0);
        panel11.add(label19, label19Constraints);
        inputMinimumStok = new javax.swing.JSpinner();
        inputMinimumStok.setFont(new java.awt.Font("Segoe UI", 0, 13));
        inputMinimumStok.setBackground(new java.awt.Color(214, 217, 223));
        inputMinimumStok.setForeground(new java.awt.Color(15, 23, 42));
        inputMinimumStok.setPreferredSize(new java.awt.Dimension(270, 36));
        inputMinimumStok.setOpaque(false);
        inputMinimumStok.setModel(new javax.swing.SpinnerNumberModel(Integer.valueOf(0), null, Integer.valueOf(99999), Integer.valueOf(1)));
        java.awt.GridBagConstraints inputMinimumStokConstraints = new java.awt.GridBagConstraints();
        inputMinimumStokConstraints.gridx = 0;
        inputMinimumStokConstraints.gridy = 15;
        inputMinimumStokConstraints.gridwidth = 1;
        inputMinimumStokConstraints.gridheight = 1;
        inputMinimumStokConstraints.weightx = 1.0;
        inputMinimumStokConstraints.weighty = 0.0;
        inputMinimumStokConstraints.fill = 2;
        inputMinimumStokConstraints.anchor = 18;
        inputMinimumStokConstraints.ipadx = 0;
        inputMinimumStokConstraints.ipady = 0;
        inputMinimumStokConstraints.insets = new java.awt.Insets(0, 0, 14, 0);
        panel11.add(inputMinimumStok, inputMinimumStokConstraints);
        panel20 = new javax.swing.JPanel();
        panel20.setFont(new java.awt.Font("sansserif", 0, 12));
        panel20.setBackground(new java.awt.Color(255, 255, 255));
        panel20.setForeground(new java.awt.Color(0, 0, 0));
        panel20.setPreferredSize(new java.awt.Dimension(0, 0));
        panel20.setMinimumSize(new java.awt.Dimension(0, 0));
        panel20.setMaximumSize(new java.awt.Dimension(0, 32767));
        panel20.setOpaque(false);
        panel20.setLayout(new java.awt.FlowLayout(0, 0, 0));
        java.awt.GridBagConstraints panel20Constraints = new java.awt.GridBagConstraints();
        panel20Constraints.gridx = -1;
        panel20Constraints.gridy = 16;
        panel20Constraints.gridwidth = 1;
        panel20Constraints.gridheight = 1;
        panel20Constraints.weightx = 0.0;
        panel20Constraints.weighty = 1.0;
        panel20Constraints.fill = 0;
        panel20Constraints.anchor = 10;
        panel20Constraints.ipadx = 0;
        panel20Constraints.ipady = 0;
        panel20Constraints.insets = new java.awt.Insets(0, 0, 0, 0);
        panel11.add(panel20, panel20Constraints);
        scroll10.setViewportView(panel11);
        panel6.add(scroll10, "Center");
        panel21 = new javax.swing.JPanel();
        panel21.setFont(new java.awt.Font("sansserif", 0, 12));
        panel21.setBackground(new java.awt.Color(214, 217, 223));
        panel21.setForeground(new java.awt.Color(0, 0, 0));
        panel21.setOpaque(false);
        panel21.setLayout(new java.awt.FlowLayout(2, 8, 0));
        btnSimpan = new javax.swing.JButton();
        btnSimpan.setFont(new java.awt.Font("Segoe UI", 1, 12));
        btnSimpan.setBackground(new java.awt.Color(37, 99, 235));
        btnSimpan.setForeground(new java.awt.Color(255, 255, 255));
        btnSimpan.setOpaque(true);
        btnSimpan.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(37, 99, 235), 1, false), javax.swing.BorderFactory.createEmptyBorder(10, 14, 10, 14)));
        btnSimpan.setText("Simpan data");
        btnSimpan.setFocusPainted(true);
        btnSimpan.setBorderPainted(false);
        btnSimpan.setHorizontalAlignment(0);
        btnSimpan.addActionListener(this::btnSimpanActionPerformed);
        panel21.add(btnSimpan);
        btnEdit = new javax.swing.JButton();
        btnEdit.setFont(new java.awt.Font("Segoe UI", 1, 12));
        btnEdit.setBackground(new java.awt.Color(37, 99, 235));
        btnEdit.setForeground(new java.awt.Color(255, 255, 255));
        btnEdit.setOpaque(true);
        btnEdit.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(37, 99, 235), 1, false), javax.swing.BorderFactory.createEmptyBorder(10, 14, 10, 14)));
        btnEdit.setText("Simpan perubahan");
        btnEdit.setFocusPainted(true);
        btnEdit.setBorderPainted(false);
        btnEdit.setHorizontalAlignment(0);
        btnEdit.addActionListener(this::btnEditActionPerformed);
        panel21.add(btnEdit);
        btnReset = new javax.swing.JButton();
        btnReset.setFont(new java.awt.Font("Segoe UI", 1, 12));
        btnReset.setBackground(new java.awt.Color(30, 41, 59));
        btnReset.setForeground(new java.awt.Color(255, 255, 255));
        btnReset.setOpaque(true);
        btnReset.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(30, 41, 59), 1, false), javax.swing.BorderFactory.createEmptyBorder(10, 14, 10, 14)));
        btnReset.setText("Batal");
        btnReset.setFocusPainted(true);
        btnReset.setBorderPainted(false);
        btnReset.setHorizontalAlignment(0);
        btnReset.addActionListener(this::btnResetActionPerformed);
        panel21.add(btnReset);
        btnDelete = new javax.swing.JButton();
        btnDelete.setFont(new java.awt.Font("Segoe UI", 1, 12));
        btnDelete.setBackground(new java.awt.Color(190, 18, 60));
        btnDelete.setForeground(new java.awt.Color(255, 255, 255));
        btnDelete.setOpaque(true);
        btnDelete.setToolTipText("Nonaktifkan data terpilih; riwayat tetap tersimpan.");
        btnDelete.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(190, 18, 60), 1, false), javax.swing.BorderFactory.createEmptyBorder(10, 14, 10, 14)));
        btnDelete.setText("Nonaktifkan");
        btnDelete.setFocusPainted(true);
        btnDelete.setBorderPainted(false);
        btnDelete.setHorizontalAlignment(0);
        btnDelete.addActionListener(this::btnDeleteActionPerformed);
        panel21.add(btnDelete);
        panel6.add(panel21, "South");
        panel22 = new javax.swing.JPanel();
        panel22.setFont(new java.awt.Font("sansserif", 0, 12));
        panel22.setBackground(new java.awt.Color(255, 255, 255));
        panel22.setForeground(new java.awt.Color(0, 0, 0));
        panel22.setOpaque(true);
        panel22.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(203, 213, 225), 1, false), javax.swing.BorderFactory.createEmptyBorder(14, 14, 14, 14)));
        panel22.setLayout(new java.awt.BorderLayout(12, 16));
        panel23 = new javax.swing.JPanel();
        panel23.setFont(new java.awt.Font("sansserif", 0, 12));
        panel23.setBackground(new java.awt.Color(255, 255, 255));
        panel23.setForeground(new java.awt.Color(0, 0, 0));
        panel23.setOpaque(true);
        panel23.setBorder(javax.swing.BorderFactory.createEmptyBorder(0, 0, 0, 0));
        panel23.setLayout(new java.awt.BorderLayout(0, 7));
        label24 = new javax.swing.JLabel();
        label24.setFont(new java.awt.Font("Segoe UI", 1, 16));
        label24.setBackground(new java.awt.Color(214, 217, 223));
        label24.setForeground(new java.awt.Color(15, 23, 42));
        label24.setOpaque(false);
        label24.setText("Daftar barang");
        label24.setHorizontalAlignment(10);
        label24.setVerticalAlignment(0);
        panel23.add(label24, "North");
        label25 = new javax.swing.JLabel();
        label25.setFont(new java.awt.Font("Segoe UI", 0, 13));
        label25.setBackground(new java.awt.Color(214, 217, 223));
        label25.setForeground(new java.awt.Color(100, 116, 139));
        label25.setOpaque(false);
        label25.setText("Klik baris atau tekan Enter untuk mengubah data.");
        label25.setHorizontalAlignment(10);
        label25.setVerticalAlignment(0);
        panel23.add(label25, "Center");
        panel22.add(panel23, "North");
        panel26 = new javax.swing.JPanel();
        panel26.setFont(new java.awt.Font("sansserif", 0, 12));
        panel26.setBackground(new java.awt.Color(214, 217, 223));
        panel26.setForeground(new java.awt.Color(0, 0, 0));
        panel26.setOpaque(false);
        panel26.setLayout(new java.awt.BorderLayout(0, 14));
        panel27 = new javax.swing.JPanel();
        panel27.setFont(new java.awt.Font("sansserif", 0, 12));
        panel27.setBackground(new java.awt.Color(214, 217, 223));
        panel27.setForeground(new java.awt.Color(0, 0, 0));
        panel27.setOpaque(false);
        panel27.setLayout(new java.awt.BorderLayout(12, 0));
        panel28 = new javax.swing.JPanel();
        panel28.setFont(new java.awt.Font("sansserif", 0, 12));
        panel28.setBackground(new java.awt.Color(214, 217, 223));
        panel28.setForeground(new java.awt.Color(0, 0, 0));
        panel28.setOpaque(false);
        panel28.setLayout(new java.awt.BorderLayout(8, 0));
        label29 = new javax.swing.JLabel();
        label29.setFont(new java.awt.Font("sansserif", 0, 12));
        label29.setBackground(new java.awt.Color(214, 217, 223));
        label29.setForeground(new java.awt.Color(0, 0, 0));
        label29.setOpaque(false);
        label29.setText("Cari");
        label29.setHorizontalAlignment(10);
        label29.setVerticalAlignment(0);
        panel28.add(label29, "West");
        TSearchBarang = new javax.swing.JTextField();
        TSearchBarang.setFont(new java.awt.Font("Segoe UI", 0, 13));
        TSearchBarang.setBackground(new java.awt.Color(248, 250, 252));
        TSearchBarang.setForeground(new java.awt.Color(15, 23, 42));
        TSearchBarang.setPreferredSize(new java.awt.Dimension(194, 36));
        TSearchBarang.setOpaque(false);
        TSearchBarang.setToolTipText("Ketik kata kunci untuk menyaring daftar barang.");
        TSearchBarang.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(225, 228, 231), 1, true), javax.swing.BorderFactory.createEmptyBorder(4, 8, 4, 8)));
        TSearchBarang.setText("");
        TSearchBarang.setEditable(true);
        TSearchBarang.setMargin(new java.awt.Insets(3, 8, 3, 8));
        TSearchBarang.setCaretColor(new java.awt.Color(100, 116, 139));
        TSearchBarang.setDisabledTextColor(new java.awt.Color(100, 116, 139));
        TSearchBarang.setColumns(16);
        TSearchBarang.setHorizontalAlignment(2);
        TSearchBarang.addActionListener(this::TSearchBarangActionPerformed);
        TSearchBarang.addKeyListener(new java.awt.event.KeyAdapter() {
            @Override public void keyReleased(java.awt.event.KeyEvent evt) { TSearchBarangKeyReleased(evt); }
        });
        panel28.add(TSearchBarang, "Center");
        addButton = new javax.swing.JButton();
        addButton.setFont(new java.awt.Font("Segoe UI", 1, 12));
        addButton.setBackground(new java.awt.Color(37, 99, 235));
        addButton.setForeground(new java.awt.Color(255, 255, 255));
        addButton.setOpaque(true);
        addButton.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(37, 99, 235), 1, false), javax.swing.BorderFactory.createEmptyBorder(10, 14, 10, 14)));
        addButton.setText("+ Tambah barang");
        addButton.setFocusPainted(true);
        addButton.setBorderPainted(false);
        addButton.setHorizontalAlignment(0);
        panel28.add(addButton, "East");
        panel27.add(panel28, "Center");
        panel26.add(panel27, "North");
        jScrollPane2 = new javax.swing.JScrollPane();
        jScrollPane2.setFont(new java.awt.Font("Segoe UI", 0, 13));
        jScrollPane2.setBackground(new java.awt.Color(214, 217, 223));
        jScrollPane2.setForeground(new java.awt.Color(15, 23, 42));
        jScrollPane2.setPreferredSize(new java.awt.Dimension(300, 320));
        jScrollPane2.setMinimumSize(new java.awt.Dimension(150, 120));
        jScrollPane2.setOpaque(false);
        jScrollPane2.setBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(203, 213, 225), 1, false));
        jScrollPane2.setHorizontalScrollBarPolicy(30);
        jScrollPane2.setVerticalScrollBarPolicy(20);
        tableBarang = new javax.swing.JTable();
        tableBarang.setFont(new java.awt.Font("Segoe UI", 0, 13));
        tableBarang.setBackground(new java.awt.Color(255, 255, 255));
        tableBarang.setForeground(new java.awt.Color(15, 23, 42));
        tableBarang.setOpaque(true);
        tableBarang.setModel(new javax.swing.table.DefaultTableModel(new Object[][]{}, new String[]{"ID", "Kode", "Nama", "Kategori", "Satuan"}) {
            @Override public boolean isCellEditable(int row, int column) { return false; }
        });
        tableBarang.setRowHeight(40);
        tableBarang.setAutoResizeMode(4);
        tableBarang.setShowVerticalLines(false);
        tableBarang.setShowHorizontalLines(true);
        tableBarang.setSelectionBackground(new java.awt.Color(219, 234, 254));
        tableBarang.setSelectionForeground(new java.awt.Color(15, 23, 42));
        tableBarang.setGridColor(new java.awt.Color(226, 232, 240));
        tableBarang.setFillsViewportHeight(true);
        tableBarang.getColumnModel().getColumn(0).setMinWidth(0);
        tableBarang.getColumnModel().getColumn(0).setMaxWidth(0);
        tableBarang.getColumnModel().getColumn(0).setPreferredWidth(0);
        tableBarang.getColumnModel().getColumn(0).setResizable(true);
        tableBarang.getColumnModel().getColumn(1).setMinWidth(15);
        tableBarang.getColumnModel().getColumn(1).setPreferredWidth(130);
        tableBarang.getColumnModel().getColumn(1).setResizable(true);
        tableBarang.getColumnModel().getColumn(2).setMinWidth(15);
        tableBarang.getColumnModel().getColumn(2).setPreferredWidth(190);
        tableBarang.getColumnModel().getColumn(2).setResizable(true);
        tableBarang.getColumnModel().getColumn(3).setMinWidth(15);
        tableBarang.getColumnModel().getColumn(3).setPreferredWidth(130);
        tableBarang.getColumnModel().getColumn(3).setResizable(true);
        tableBarang.getColumnModel().getColumn(4).setMinWidth(15);
        tableBarang.getColumnModel().getColumn(4).setPreferredWidth(130);
        tableBarang.getColumnModel().getColumn(4).setResizable(true);
        tableBarang.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override public void mouseClicked(java.awt.event.MouseEvent evt) { tableBarangMouseClicked(evt); }
        });
        jScrollPane2.setViewportView(tableBarang);
        panel26.add(jScrollPane2, "Center");
        panel22.add(panel26, "Center");
        panel30 = new javax.swing.JPanel();
        panel30.setFont(new java.awt.Font("sansserif", 0, 12));
        panel30.setBackground(new java.awt.Color(214, 217, 223));
        panel30.setForeground(new java.awt.Color(0, 0, 0));
        panel30.setOpaque(false);
        panel30.setLayout(new java.awt.BorderLayout(8, 0));
        LPBarang = new javax.swing.JLabel();
        LPBarang.setFont(new java.awt.Font("Segoe UI", 0, 12));
        LPBarang.setBackground(new java.awt.Color(255, 255, 255));
        LPBarang.setForeground(new java.awt.Color(100, 116, 139));
        LPBarang.setOpaque(false);
        LPBarang.setText("Memuat data...");
        LPBarang.setHorizontalAlignment(10);
        LPBarang.setVerticalAlignment(0);
        panel30.add(LPBarang, "Center");
        panel31 = new javax.swing.JPanel();
        panel31.setFont(new java.awt.Font("sansserif", 0, 12));
        panel31.setBackground(new java.awt.Color(214, 217, 223));
        panel31.setForeground(new java.awt.Color(0, 0, 0));
        panel31.setOpaque(false);
        panel31.setLayout(new java.awt.FlowLayout(2, 6, 0));
        BPBarang = new javax.swing.JButton();
        BPBarang.setFont(new java.awt.Font("Segoe UI", 1, 12));
        BPBarang.setBackground(new java.awt.Color(30, 41, 59));
        BPBarang.setForeground(new java.awt.Color(255, 255, 255));
        BPBarang.setOpaque(true);
        BPBarang.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(30, 41, 59), 1, false), javax.swing.BorderFactory.createEmptyBorder(10, 14, 10, 14)));
        BPBarang.setText("Sebelumnya");
        BPBarang.setFocusPainted(true);
        BPBarang.setBorderPainted(false);
        BPBarang.setHorizontalAlignment(0);
        BPBarang.addActionListener(this::BPBarangActionPerformed);
        panel31.add(BPBarang);
        BNBarang = new javax.swing.JButton();
        BNBarang.setFont(new java.awt.Font("Segoe UI", 1, 12));
        BNBarang.setBackground(new java.awt.Color(30, 41, 59));
        BNBarang.setForeground(new java.awt.Color(255, 255, 255));
        BNBarang.setOpaque(true);
        BNBarang.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(30, 41, 59), 1, false), javax.swing.BorderFactory.createEmptyBorder(10, 14, 10, 14)));
        BNBarang.setText("Berikutnya");
        BNBarang.setFocusPainted(true);
        BNBarang.setBorderPainted(false);
        BNBarang.setHorizontalAlignment(0);
        BNBarang.addActionListener(this::BNBarangActionPerformed);
        panel31.add(BNBarang);
        panel30.add(panel31, "East");
        panel22.add(panel30, "South");
        panel5.add(panel22, "Center");
        this.add(panel5, "Center");
    }// </editor-fold>//GEN-END:initComponents

    private void inputNamaActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_inputNamaActionPerformed
        // TODO add your handling code here:
    }//GEN-LAST:event_inputNamaActionPerformed
private String generateKodeItem(Connection conn)
        throws SQLException {

    /*
     =====================================
     AMBIL KODE ITEM TERAKHIR
     =====================================
     */
    String sql = """
            SELECT kode_item
            FROM items
            ORDER BY kode_item DESC
            LIMIT 1
            """;
    PreparedStatement ps =
            conn.prepareStatement(sql);

    ResultSet rs = ps.executeQuery();
    /*
     =====================================
     DEFAULT NOMOR AWAL
     =====================================
     */
    int urutan = 1;

    /*
     =====================================
     JIKA DATA SUDAH ADA
     =====================================
     */
    if (rs.next()) {

        String lastKode =
                rs.getString("kode_item");
        /*
         =====================================
         VALIDASI FORMAT
         CONTOH:
         ITM-011
         =====================================
         */
        if (lastKode != null
                && lastKode.startsWith("ITM-")) {

            /*
             AMBIL ANGKA:
             ITM-011 -> 011
             */
            String angka =
                    lastKode.substring(4);

            /*
             CONVERT KE INTEGER
             */
            urutan =
                    Integer.parseInt(angka) + 1;
        }
    }

    
    return String.format(
            "ITM-%03d",
            urutan
    );
}
    private void btnSimpanActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnSimpanActionPerformed
        if(!com.mycompany.warehouse.system.service.AccessControl.admin(panel6))return;
        // --- 1. VALIDASI INPUT TIDAK BOLEH KOSONG ---
            if (inputNama.getText().trim().isEmpty()) {
                JOptionPane.showMessageDialog(panel6, "Nama barang tidak boleh kosong!");
                inputNama.requestFocus(); // Arahkan kursor ke input yang kosong
                return;
            }

            if (inputSatuan.getText().trim().isEmpty()) {
                JOptionPane.showMessageDialog(panel6, "Satuan barang tidak boleh kosong! (Contoh: Pcs, Box)");
                inputSatuan.requestFocus();
                return;
            }

            // Validasi tambahan: Cek jika JSpinner masih bernilai 0 (Opsional)
            if ((int) inputMinimumStok.getValue() <= 0) {
                int opsi = JOptionPane.showConfirmDialog(panel6,
                    "Minimum stok bernilai 0 atau kurang. Tetap simpan?", 
                    "Peringatan", JOptionPane.YES_NO_OPTION);
                if (opsi != JOptionPane.YES_OPTION) return;
            }

            // --- 2. PROSES DATABASE ---
            String sql = "INSERT INTO items (kode_item, nama_item, kategori, satuan, berat, panjang, lebar, tinggi, minimum_stok, status_aktif) "
                       + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";

            try (Connection conn = DatabaseConfig.getConnection()) {

                String kodeOtomatis =  generateKodeItem(conn);

                // --- B. EKSEKUSI INSERT ---
                try (PreparedStatement ps = conn.prepareStatement(sql)) {
                    ps.setString(1, kodeOtomatis);
                    ps.setString(2, inputNama.getText().trim());
                    ps.setString(3, inputKategori.getText().trim());
                    ps.setString(4, inputSatuan.getText().trim());

                    // Konversi Spinner ke Double/Integer secara aman
                    ps.setDouble(5, Double.parseDouble(inputBerat.getValue().toString()));
                    ps.setDouble(6, Double.parseDouble(inputPanjang.getValue().toString()));
                    ps.setDouble(7, Double.parseDouble(inputLebar.getValue().toString()));
                    ps.setDouble(8, Double.parseDouble(inputTinggi.getValue().toString()));

                    ps.setInt(9, (int) inputMinimumStok.getValue());
                    ps.setInt(10, 1); // status_aktif default 1

                    ps.executeUpdate();
                    JOptionPane.showMessageDialog(panel6, "Data Berhasil Disimpan dengan Kode: " + kodeOtomatis);

                    clearForm(); // Mengosongkan form + refresh JTable (async)
                }
            } catch (SQLException e) {
                JOptionPane.showMessageDialog(panel6, "Gagal simpan ke Database: " + e.getMessage());
            }
    }//GEN-LAST:event_btnSimpanActionPerformed


    private void btnEditActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnEditActionPerformed
        if(!com.mycompany.warehouse.system.service.AccessControl.admin(panel6))return;
      // 1. Validasi: Pastikan ada data yang dipilih (ID tidak -1)
        if (selectedId == -1) {
            JOptionPane.showMessageDialog(panel6, "Pilih data di tabel yang ingin diubah!");
            return;
        }

        // 2. Validasi input kosong
        if (inputNama.getText().trim().isEmpty()) {
            JOptionPane.showMessageDialog(panel6, "Nama tidak boleh kosong!");
            return;
        }

        String sql = "UPDATE items SET nama_item=?, kategori=?, satuan=?, berat=?, panjang=?, lebar=?, tinggi=?, minimum_stok=? WHERE id=?";

        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            // 3. Masukkan data dari form ke query
            ps.setString(1, inputNama.getText().trim());
            ps.setString(2, inputKategori.getText().trim());
            ps.setString(3, inputSatuan.getText().trim());

            // Mengambil nilai Spinner
            ps.setInt(4, (int) inputBerat.getValue());
            ps.setInt(5, (int) inputPanjang.getValue());
            ps.setInt(6, (int) inputLebar.getValue());
            ps.setInt(7, (int) inputTinggi.getValue());
            ps.setInt(8, (int) inputMinimumStok.getValue());

            // Parameter WHERE id
            ps.setInt(9, selectedId);

            // 4. Eksekusi Update
            int rowsUpdated = ps.executeUpdate();
            if (rowsUpdated > 0) {
                JOptionPane.showMessageDialog(panel6, "Data berhasil diperbarui!");

                // 5. Kembalikan kondisi form
                clearForm();
            }

        } catch (SQLException e) {
            JOptionPane.showMessageDialog(panel6, "Error Update: " + e.getMessage());
        }
    }//GEN-LAST:event_btnEditActionPerformed

    private void btnDeleteActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnDeleteActionPerformed
        if(!com.mycompany.warehouse.system.service.AccessControl.admin(panel6))return;
        if(selectedId<0){JOptionPane.showMessageDialog(panel6,"Pilih barang dari tabel.");return;}
        int id=selectedId;
        String reason=JOptionPane.showInputDialog(panel6,"Alasan penghapusan barang (riwayat tetap disimpan):");
        if(reason==null)return;
        var actor=com.mycompany.warehouse.system.service.Session.getUser();
        setDeactivating(true);
        UiWorker.run(() -> {com.mycompany.warehouse.system.service.WorkflowService.INSTANCE.deactivateItem(actor,id,reason);return null;},v -> {
            setDeactivating(false);
            clearForm();JOptionPane.showMessageDialog(this,"Barang dinonaktifkan. Alasan tercatat di riwayat aktivitas.");
        }, ex -> {
            setDeactivating(false);
            JOptionPane.showMessageDialog(panel6, ex.getMessage());
        });
    }//GEN-LAST:event_btnDeleteActionPerformed

    private void tableBarangMouseClicked(java.awt.event.MouseEvent evt) {//GEN-FIRST:event_tableBarangMouseClicked
        if (evt != null && (!javax.swing.SwingUtilities.isLeftMouseButton(evt)
                || tableBarang.rowAtPoint(evt.getPoint()) < 0)) return;
        int row = tableBarang.getSelectedRow();
        if (row == -1) {
            return;
        }

        // 1. Ambil ID dari kolom pertama (index 0)
        final int id = Integer.parseInt(tableBarang.getValueAt(row, 0).toString());
        selectedId = id;

        // 2. Ambil data lengkap berdasarkan ID di background (UI tidak freeze)
        UiWorker.run(() -> {
            try (Connection conn = DatabaseConfig.getConnection();
                 PreparedStatement ps = conn.prepareStatement(
                         "SELECT nama_item, kategori, satuan, berat, panjang, lebar, tinggi, minimum_stok FROM items WHERE id = ?")) {
                ps.setInt(1, id);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        return null;
                    }
                    return new Object[]{
                        rs.getString("nama_item"), rs.getString("kategori"), rs.getString("satuan"),
                        rs.getInt("berat"), rs.getInt("panjang"), rs.getInt("lebar"), rs.getInt("tinggi"),
                        rs.getInt("minimum_stok")
                    };
                }
            }
        }, data -> {
            // Abaikan jika user sudah memilih baris lain / mereset form
            if (data == null || selectedId != id || panel6.isShowing()) {
                return;
            }
            // 3. Set data ke Form Input
            inputNama.setText((String) data[0]);
            inputKategori.setText((String) data[1]);
            inputSatuan.setText((String) data[2]);
            inputBerat.setValue(data[3]);
            inputPanjang.setValue(data[4]);
            inputLebar.setValue(data[5]);
            inputTinggi.setValue(data[6]);
            inputMinimumStok.setValue(data[7]);

            openEditor();
        }, e -> JOptionPane.showMessageDialog(this, "Error ambil data: " + e.getMessage()));
    }//GEN-LAST:event_tableBarangMouseClicked

    private void btnResetActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnResetActionPerformed
        popup.close();
        resetFields();
    }//GEN-LAST:event_btnResetActionPerformed

    private void inputKategoriActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_inputKategoriActionPerformed
        // TODO add your handling code here:
    }//GEN-LAST:event_inputKategoriActionPerformed

    private void TSearchBarangActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_TSearchBarangActionPerformed
        // TODO add your handling code here:
    }//GEN-LAST:event_TSearchBarangActionPerformed

    private void TSearchBarangKeyReleased(java.awt.event.KeyEvent evt) {//GEN-FIRST:event_TSearchBarangKeyReleased
        // Search ditangani DocumentListener + debounce di constructor
    }//GEN-LAST:event_TSearchBarangKeyReleased

    private void BPBarangActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BPBarangActionPerformed
        if (currentPage > 1) {
            currentPage--;
            loadData();
        }
    }//GEN-LAST:event_BPBarangActionPerformed

    private void BNBarangActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BNBarangActionPerformed
        if (currentPage < totalPage) {
            currentPage++;
            loadData();
        }
    }//GEN-LAST:event_BNBarangActionPerformed

    private void openEditor() {
        scroll10.getVerticalScrollBar().setValue(0);
        btnSimpan.setVisible(selectedId < 0);
        btnEdit.setVisible(selectedId >= 0);
        btnDelete.setVisible(selectedId >= 0);
        javax.swing.SwingUtilities.invokeLater(() -> inputNama.requestFocusInWindow());
        popup.open(formTitleLabel.getText() + " - Barang");
    }

    private void setDeactivating(boolean busy) {
        btnDelete.setEnabled(!busy);
        btnReset.setEnabled(!busy);
        btnSimpan.setEnabled(!busy);
        btnEdit.setEnabled(!busy);
    }

    private void clearForm() {
        popup.close();
        resetFields();
        loadData();
    }

    private void resetFields() {
        tableBarang.clearSelection();
        inputNama.setText("");
        inputSatuan.setText("");
        inputKategori.setText("");
        inputBerat.setValue(0);
        inputPanjang.setValue(0);
        inputLebar.setValue(0);
        inputTinggi.setValue(0);
        inputMinimumStok.setValue(0);
        selectedId = -1; // Reset ID pilihan
    }

    // Variables declaration - do not modify//GEN-BEGIN:variables
    private javax.swing.JButton addButton;
    private javax.swing.JPanel panel2;
    private javax.swing.JLabel label3;
    private javax.swing.JLabel label4;
    private javax.swing.JPanel panel5;
    private javax.swing.JPanel panel6;
    private javax.swing.JPanel panel7;
    private javax.swing.JLabel formTitleLabel;
    private javax.swing.JLabel label9;
    private javax.swing.JScrollPane scroll10;
    private javax.swing.JPanel panel11;
    private javax.swing.JLabel label12;
    private javax.swing.JTextField inputNama;
    private javax.swing.JLabel label13;
    private javax.swing.JTextField inputKategori;
    private javax.swing.JLabel label14;
    private javax.swing.JTextField inputSatuan;
    private javax.swing.JLabel label15;
    private javax.swing.JSpinner inputBerat;
    private javax.swing.JLabel label16;
    private javax.swing.JSpinner inputPanjang;
    private javax.swing.JLabel label17;
    private javax.swing.JSpinner inputLebar;
    private javax.swing.JLabel label18;
    private javax.swing.JSpinner inputTinggi;
    private javax.swing.JLabel label19;
    private javax.swing.JSpinner inputMinimumStok;
    private javax.swing.JPanel panel20;
    private javax.swing.JPanel panel21;
    private javax.swing.JButton btnSimpan;
    private javax.swing.JButton btnEdit;
    private javax.swing.JButton btnReset;
    private javax.swing.JButton btnDelete;
    private javax.swing.JPanel panel22;
    private javax.swing.JPanel panel23;
    private javax.swing.JLabel label24;
    private javax.swing.JLabel label25;
    private javax.swing.JPanel panel26;
    private javax.swing.JPanel panel27;
    private javax.swing.JPanel panel28;
    private javax.swing.JLabel label29;
    private javax.swing.JTextField TSearchBarang;
    private javax.swing.JScrollPane jScrollPane2;
    private javax.swing.JTable tableBarang;
    private javax.swing.JPanel panel30;
    private javax.swing.JLabel LPBarang;
    private javax.swing.JPanel panel31;
    private javax.swing.JButton BPBarang;
    private javax.swing.JButton BNBarang;
    // End of variables declaration//GEN-END:variables

    private void loadDataAktifitas() {
        // TODO: implementasi pagination data barang
        loadData();
    }
}
