package com.mycompany.warehouse.system.view;

import com.mycompany.warehouse.system.model.User;
import com.mycompany.warehouse.system.service.Session;
import com.mycompany.warehouse.system.service.WorkflowService;
import com.mycompany.warehouse.system.service.WorkflowService.Report;
import com.mycompany.warehouse.system.service.InventoryReportService;
import com.mycompany.warehouse.system.util.TableUtil;
import com.mycompany.warehouse.system.util.UiWorker;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneId;
import javax.swing.*;

/** Inventory, serials and cross-year audit history; editable in NetBeans Design. */
public class MonitoringPanel extends JPanel {
    private final User actor;
    private Report report;
    private boolean busy;
    private String loadedType;
    private String loadedFilter;
    private record Filter(String type, LocalDate from, LocalDate to, String search) {}
    private Filter applied;
    private final LiveRefresh.Query reportQuery = new LiveRefresh.Query();
    public MonitoringPanel() {this(null);}
    public MonitoringPanel(User actor) {
        this.actor=actor;initComponents();

        typeInput.setModel(new DefaultComboBoxModel<>(new String[]{"Stok per rak","Status barang keluar","Status penugasan","Batch FIFO","Nomor seri","Riwayat stok","Riwayat aktivitas"}));
        fromInput.setDateFormatString("yyyy-MM-dd");toInput.setDateFormatString("yyyy-MM-dd");
        fromInput.setDate(java.sql.Date.valueOf(LocalDate.of(2000,1,1)));
        toInput.setDate(java.sql.Date.valueOf(LocalDate.now(ZoneId.of("Asia/Jakarta")))) ;
        fromInput.getDateEditor().setEnabled(false);toInput.getDateEditor().setEnabled(false);
        table.setAutoCreateRowSorter(true);table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.getSelectionModel().addListSelectionListener(e -> controls());
        refreshButton.addActionListener(e -> refresh());typeInput.addActionListener(e -> refresh());
        printButton.addActionListener(e -> printReport());
        searchInput.addActionListener(e -> refresh());exportButton.addActionListener(e -> export());
        serialButton.addActionListener(e -> registerSerials());
        serialButton.setVisible(actor!=null && "admin".equalsIgnoreCase(actor.getRole()));
        configurePresentation();
        controls();
        if (actor != null) {
            refresh();
            LiveRefresh.transactions(this, this::refreshReport);
        }
    }
    private void configurePresentation() {
        WarehouseTheme.install(this);
    }
    private void controls() {
        refreshButton.setEnabled(!busy);exportButton.setEnabled(!busy && report!=null);
        printButton.setEnabled(!busy && report!=null);
        serialButton.setEnabled(!busy && "Batch FIFO".equals(loadedType) && table.getSelectedRow()>=0);
        table.setEnabled(!busy);
    }
    public final void refresh() {
        if(actor==null || busy)return;
        try {
            String type=(String)typeInput.getSelectedItem(),search=searchInput.getText().trim();
            if(fromInput.getDate()==null || toInput.getDate()==null)throw new IllegalArgumentException("Lengkapi rentang tanggal.");
            LocalDate from=new java.sql.Date(fromInput.getDate().getTime()).toLocalDate();
            LocalDate to=new java.sql.Date(toInput.getDate().getTime()).toLocalDate();
            busy=true;controls();infoLabel.setText("Memuat data...");
            reportQuery.run(table, false, () -> WorkflowService.INSTANCE.report(actor,type,from,to,search), result -> {
                applied = new Filter(type,from,to,search);
                report=result;loadedType=type;table.setModel(TableUtil.readOnlyModel(result.columns(),result.rows()));
                loadedFilter=(type.startsWith("Status")||type.startsWith("Riwayat")?"Periode "+from+" s.d. "+to:"Kondisi terkini")+" | Pencarian: "+(search.isBlank()?"semua":search);
                busy=false;controls();infoLabel.setText(result.rows().size()+" baris | "+type+" | Tanggal memfilter riwayat; saldo dan seri menampilkan kondisi terkini.");
            },ex->{busy=false;controls();error(ex);});
        }catch(Exception ex){error(ex);}
    }
    private void refreshReport() {
        if (busy || applied == null) return;
        Filter filter = applied;
        reportQuery.run(table, true, () -> WorkflowService.INSTANCE.report(actor,
                filter.type(), filter.from(), filter.to(), filter.search()), result -> {
            if (busy || filter != applied) return;
            // A product can occupy multiple racks, and timestamps can repeat in history.
            int keyColumns = switch (filter.type()) {
                case "Stok per rak" -> 2;
                case "Riwayat stok", "Riwayat aktivitas" -> result.columns().length;
                default -> 1;
            };
            LiveRefresh.updateRows(table, null, result.rows(), keyColumns, () -> {
                report = result;
                table.setModel(TableUtil.readOnlyModel(result.columns(),result.rows()));
                infoLabel.setText(result.rows().size()+" baris | "+loadedType+" | Tanggal memfilter riwayat; saldo dan seri menampilkan kondisi terkini.");
            });
        }, null);
    }

    private void registerSerials() {
        if(table.getSelectedRow()<0 || report==null || !"Batch FIFO".equals(loadedType))return;
        int row=table.convertRowIndexToModel(table.getSelectedRow());long batch=((Number)report.rows().get(row)[0]).longValue();
        JTextArea input=new JTextArea(10,36);input.setLineWrap(true);
        int answer=JOptionPane.showConfirmDialog(this,new Object[]{"Nomor seri manual saldo awal batch #"+batch+" (satu per baris):",new JScrollPane(input)},"Registrasi seri saldo awal",JOptionPane.OK_CANCEL_OPTION);
        if(answer!=JOptionPane.OK_OPTION)return;String serials=input.getText();
        String reason=JOptionPane.showInputDialog(this,"Catatan sumber nomor seri saldo awal:");if(reason==null)return;
        if(Session.getUser()==null || Session.getUser().getId()!=actor.getId()){error(new IllegalArgumentException("Silakan login kembali."));return;}
        busy=true;controls();UiWorker.run(() -> {WorkflowService.INSTANCE.registerOpeningSerials(actor,batch,serials,reason);return null;},v->{busy=false;refresh();},ex->{busy=false;controls();error(ex);});
    }
    private void export() {
        if(report==null)return;
        JFileChooser chooser=new JFileChooser();chooser.setSelectedFile(new java.io.File("laporan-gudang.csv"));
        if(chooser.showSaveDialog(this)!=JFileChooser.APPROVE_OPTION)return;
        Path path=chooser.getSelectedFile().toPath();
        if(Files.exists(path) && JOptionPane.showConfirmDialog(this,"Timpa berkas yang sudah ada?","Ekspor laporan",JOptionPane.YES_NO_OPTION)!=JOptionPane.YES_OPTION)return;
        Report snapshot=report;busy=true;controls();
        UiWorker.run(() -> {
            StringBuilder csv=new StringBuilder("\uFEFF");appendRow(csv,snapshot.columns());
            for(Object[] row:snapshot.rows())appendRow(csv,row);
            Files.writeString(path,csv,StandardCharsets.UTF_8);return null;
        },v->{busy=false;controls();JOptionPane.showMessageDialog(this,"Laporan disimpan: "+path);},ex->{busy=false;controls();error(ex);});
    }
    private void printReport() {
        if(report==null || busy)return;
        Report snapshot=report;String title=loadedType,filter=loadedFilter;
        busy=true;controls();
        UiWorker.run(() -> InventoryReportService.build(snapshot,title,filter),print -> {
            busy=false;controls();net.sf.jasperreports.view.JasperViewer.viewReport(print,false);
        },ex -> {busy=false;controls();error(ex);});
    }
    private static void appendRow(StringBuilder out,Object[] row) {
        for(int i=0;i<row.length;i++) {
            if(i>0)out.append(',');String value=row[i]==null ? "" : row[i].toString();
            if(row[i] instanceof String && value.matches("^[\\s]*[=+@-].*"))value="'"+value;
            out.append('"').append(value.replace("\"","\"\"")).append('"');
        }
        out.append("\r\n");
    }
    private void error(Exception ex) {JOptionPane.showMessageDialog(this,ex.getMessage(),"Pemantauan gudang",JOptionPane.ERROR_MESSAGE);}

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
        label3.setText("Pemantauan & Riwayat");
        label3.setHorizontalAlignment(10);
        label3.setVerticalAlignment(0);
        panel2.add(label3, "North");
        label4 = new javax.swing.JLabel();
        label4.setFont(new java.awt.Font("Segoe UI", 0, 13));
        label4.setBackground(new java.awt.Color(214, 217, 223));
        label4.setForeground(new java.awt.Color(100, 116, 139));
        label4.setOpaque(false);
        label4.setText("Telusuri persediaan, FIFO, nomor seri, dan pergerakan stok lintas tahun.");
        label4.setHorizontalAlignment(10);
        label4.setVerticalAlignment(0);
        panel2.add(label4, "Center");
        this.add(panel2, "North");
        panel5 = new javax.swing.JPanel();
        panel5.setFont(new java.awt.Font("sansserif", 0, 12));
        panel5.setBackground(new java.awt.Color(255, 255, 255));
        panel5.setForeground(new java.awt.Color(0, 0, 0));
        panel5.setOpaque(true);
        panel5.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(203, 213, 225), 1, false), javax.swing.BorderFactory.createEmptyBorder(14, 14, 14, 14)));
        panel5.setLayout(new java.awt.BorderLayout(12, 16));
        panel6 = new javax.swing.JPanel();
        panel6.setFont(new java.awt.Font("sansserif", 0, 12));
        panel6.setBackground(new java.awt.Color(255, 255, 255));
        panel6.setForeground(new java.awt.Color(0, 0, 0));
        panel6.setOpaque(true);
        panel6.setBorder(javax.swing.BorderFactory.createEmptyBorder(0, 0, 0, 0));
        panel6.setLayout(new java.awt.BorderLayout(0, 7));
        label7 = new javax.swing.JLabel();
        label7.setFont(new java.awt.Font("Segoe UI", 1, 16));
        label7.setBackground(new java.awt.Color(214, 217, 223));
        label7.setForeground(new java.awt.Color(15, 23, 42));
        label7.setOpaque(false);
        label7.setText("Data inventaris");
        label7.setHorizontalAlignment(10);
        label7.setVerticalAlignment(0);
        panel6.add(label7, "North");
        label8 = new javax.swing.JLabel();
        label8.setFont(new java.awt.Font("Segoe UI", 0, 13));
        label8.setBackground(new java.awt.Color(214, 217, 223));
        label8.setForeground(new java.awt.Color(100, 116, 139));
        label8.setOpaque(false);
        label8.setText("Pilih jenis data, periode, dan kata kunci untuk menampilkan laporan.");
        label8.setHorizontalAlignment(10);
        label8.setVerticalAlignment(0);
        panel6.add(label8, "Center");
        panel5.add(panel6, "North");
        panel9 = new javax.swing.JPanel();
        panel9.setFont(new java.awt.Font("sansserif", 0, 12));
        panel9.setBackground(new java.awt.Color(214, 217, 223));
        panel9.setForeground(new java.awt.Color(0, 0, 0));
        panel9.setOpaque(false);
        panel9.setLayout(new java.awt.BorderLayout(0, 16));
        panel10 = new javax.swing.JPanel();
        panel10.setFont(new java.awt.Font("sansserif", 0, 12));
        panel10.setBackground(new java.awt.Color(214, 217, 223));
        panel10.setForeground(new java.awt.Color(0, 0, 0));
        panel10.setOpaque(false);
        panel10.setLayout(new java.awt.GridLayout(3, 1, 0, 12));
        panel11 = new javax.swing.JPanel();
        panel11.setFont(new java.awt.Font("sansserif", 0, 12));
        panel11.setBackground(new java.awt.Color(214, 217, 223));
        panel11.setForeground(new java.awt.Color(0, 0, 0));
        panel11.setOpaque(false);
        panel11.setLayout(new java.awt.FlowLayout(0, 8, 0));
        label12 = new javax.swing.JLabel();
        label12.setFont(new java.awt.Font("sansserif", 0, 12));
        label12.setBackground(new java.awt.Color(214, 217, 223));
        label12.setForeground(new java.awt.Color(0, 0, 0));
        label12.setOpaque(false);
        label12.setText("Jenis data");
        label12.setHorizontalAlignment(10);
        label12.setVerticalAlignment(0);
        panel11.add(label12);
        typeInput = new javax.swing.JComboBox<String>();
        typeInput.setFont(new java.awt.Font("Segoe UI", 0, 13));
        typeInput.setBackground(new java.awt.Color(248, 250, 252));
        typeInput.setForeground(new java.awt.Color(15, 23, 42));
        typeInput.setPreferredSize(new java.awt.Dimension(200, 34));
        typeInput.setOpaque(false);
        typeInput.setModel(new javax.swing.DefaultComboBoxModel<String>(new String[]{"Stok per rak", "Status barang keluar", "Status penugasan", "Batch FIFO", "Nomor seri", "Riwayat stok", "Riwayat aktivitas"}));
        panel11.add(typeInput);
        fromLabel = new javax.swing.JLabel();
        fromLabel.setFont(new java.awt.Font("Segoe UI", 0, 13));
        fromLabel.setBackground(new java.awt.Color(214, 217, 223));
        fromLabel.setForeground(new java.awt.Color(100, 116, 139));
        fromLabel.setOpaque(false);
        fromLabel.setText("Dari:");
        fromLabel.setHorizontalAlignment(10);
        fromLabel.setVerticalAlignment(0);
        panel11.add(fromLabel);
        fromInput = new com.toedter.calendar.JDateChooser();
        fromInput.setFont(new java.awt.Font("Segoe UI", 0, 13));
        fromInput.setBackground(new java.awt.Color(255, 255, 255));
        fromInput.setForeground(new java.awt.Color(15, 23, 42));
        fromInput.setPreferredSize(new java.awt.Dimension(140, 36));
        fromInput.setOpaque(true);
        fromInput.setDateFormatString("yyyy-MM-dd");
        panel11.add(fromInput);
        toLabel = new javax.swing.JLabel();
        toLabel.setFont(new java.awt.Font("Segoe UI", 0, 13));
        toLabel.setBackground(new java.awt.Color(214, 217, 223));
        toLabel.setForeground(new java.awt.Color(100, 116, 139));
        toLabel.setOpaque(false);
        toLabel.setText("Sampai:");
        toLabel.setHorizontalAlignment(10);
        toLabel.setVerticalAlignment(0);
        panel11.add(toLabel);
        toInput = new com.toedter.calendar.JDateChooser();
        toInput.setFont(new java.awt.Font("Segoe UI", 0, 13));
        toInput.setBackground(new java.awt.Color(255, 255, 255));
        toInput.setForeground(new java.awt.Color(15, 23, 42));
        toInput.setPreferredSize(new java.awt.Dimension(140, 36));
        toInput.setOpaque(true);
        toInput.setDateFormatString("yyyy-MM-dd");
        panel11.add(toInput);
        panel10.add(panel11);
        panel13 = new javax.swing.JPanel();
        panel13.setFont(new java.awt.Font("sansserif", 0, 12));
        panel13.setBackground(new java.awt.Color(214, 217, 223));
        panel13.setForeground(new java.awt.Color(0, 0, 0));
        panel13.setOpaque(false);
        panel13.setLayout(new java.awt.BorderLayout(12, 0));
        label14 = new javax.swing.JLabel();
        label14.setFont(new java.awt.Font("sansserif", 0, 12));
        label14.setBackground(new java.awt.Color(214, 217, 223));
        label14.setForeground(new java.awt.Color(0, 0, 0));
        label14.setOpaque(false);
        label14.setText("Kata kunci");
        label14.setHorizontalAlignment(10);
        label14.setVerticalAlignment(0);
        panel13.add(label14, "West");
        searchInput = new javax.swing.JTextField();
        searchInput.setFont(new java.awt.Font("Segoe UI", 0, 13));
        searchInput.setBackground(new java.awt.Color(248, 250, 252));
        searchInput.setForeground(new java.awt.Color(15, 23, 42));
        searchInput.setPreferredSize(new java.awt.Dimension(204, 36));
        searchInput.setOpaque(false);
        searchInput.setText("");
        searchInput.setEditable(true);
        searchInput.setMargin(new java.awt.Insets(3, 8, 3, 8));
        searchInput.setCaretColor(new java.awt.Color(100, 116, 139));
        searchInput.setDisabledTextColor(new java.awt.Color(100, 116, 139));
        searchInput.setColumns(16);
        searchInput.setHorizontalAlignment(10);
        panel13.add(searchInput, "Center");
        refreshButton = new javax.swing.JButton();
        refreshButton.setFont(new java.awt.Font("Segoe UI", 1, 12));
        refreshButton.setBackground(new java.awt.Color(37, 99, 235));
        refreshButton.setForeground(new java.awt.Color(255, 255, 255));
        refreshButton.setOpaque(true);
        refreshButton.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(37, 99, 235), 1, false), javax.swing.BorderFactory.createEmptyBorder(10, 14, 10, 14)));
        refreshButton.setText("Tampilkan");
        refreshButton.setFocusPainted(true);
        refreshButton.setBorderPainted(true);
        refreshButton.setHorizontalAlignment(0);
        panel13.add(refreshButton, "East");
        panel10.add(panel13);
        actionsPanel = new javax.swing.JPanel();
        actionsPanel.setFont(new java.awt.Font("Segoe UI", 0, 13));
        actionsPanel.setBackground(new java.awt.Color(255, 255, 255));
        actionsPanel.setForeground(new java.awt.Color(15, 23, 42));
        actionsPanel.setOpaque(true);
        actionsPanel.setLayout(new java.awt.FlowLayout(0, 8, 4));
        exportButton = new javax.swing.JButton();
        exportButton.setFont(new java.awt.Font("Segoe UI", 1, 12));
        exportButton.setBackground(new java.awt.Color(30, 41, 59));
        exportButton.setForeground(new java.awt.Color(255, 255, 255));
        exportButton.setOpaque(true);
        exportButton.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(30, 41, 59), 1, false), javax.swing.BorderFactory.createEmptyBorder(10, 14, 10, 14)));
        exportButton.setText("Ekspor CSV");
        exportButton.setFocusPainted(true);
        exportButton.setBorderPainted(true);
        exportButton.setHorizontalAlignment(0);
        actionsPanel.add(exportButton);
        printButton = new javax.swing.JButton();
        printButton.setFont(new java.awt.Font("Segoe UI", 1, 12));
        printButton.setBackground(new java.awt.Color(37, 99, 235));
        printButton.setForeground(new java.awt.Color(255, 255, 255));
        printButton.setOpaque(true);
        printButton.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(37, 99, 235), 1, false), javax.swing.BorderFactory.createEmptyBorder(10, 14, 10, 14)));
        printButton.setText("Cetak / Tinjau laporan");
        printButton.setFocusPainted(true);
        printButton.setBorderPainted(true);
        printButton.setHorizontalAlignment(0);
        actionsPanel.add(printButton);
        serialButton = new javax.swing.JButton();
        serialButton.setFont(new java.awt.Font("Segoe UI", 1, 12));
        serialButton.setBackground(new java.awt.Color(8, 145, 178));
        serialButton.setForeground(new java.awt.Color(255, 255, 255));
        serialButton.setOpaque(true);
        serialButton.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(8, 145, 178), 1, false), javax.swing.BorderFactory.createEmptyBorder(10, 14, 10, 14)));
        serialButton.setText("Daftarkan seri saldo awal");
        serialButton.setFocusPainted(true);
        serialButton.setBorderPainted(true);
        serialButton.setHorizontalAlignment(0);
        actionsPanel.add(serialButton);
        panel10.add(actionsPanel);
        panel9.add(panel10, "North");
        tableScroll = new javax.swing.JScrollPane();
        tableScroll.setFont(new java.awt.Font("Segoe UI", 0, 13));
        tableScroll.setBackground(new java.awt.Color(214, 217, 223));
        tableScroll.setForeground(new java.awt.Color(15, 23, 42));
        tableScroll.setOpaque(false);
        tableScroll.setBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(203, 213, 225), 1, false));
        tableScroll.setHorizontalScrollBarPolicy(30);
        tableScroll.setVerticalScrollBarPolicy(20);
        table = new javax.swing.JTable();
        table.setFont(new java.awt.Font("Segoe UI", 0, 13));
        table.setBackground(new java.awt.Color(255, 255, 255));
        table.setForeground(new java.awt.Color(15, 23, 42));
        table.setOpaque(true);
        table.setModel(new javax.swing.table.DefaultTableModel(new Object[][]{}, new String[]{}) {
            @Override public boolean isCellEditable(int row, int column) { return false; }
        });
        table.setRowHeight(40);
        table.setAutoResizeMode(2);
        table.setShowVerticalLines(false);
        table.setShowHorizontalLines(false);
        table.setSelectionBackground(new java.awt.Color(219, 234, 254));
        table.setSelectionForeground(new java.awt.Color(15, 23, 42));
        table.setGridColor(new java.awt.Color(226, 232, 240));
        table.setFillsViewportHeight(true);
        tableScroll.setViewportView(table);
        panel9.add(tableScroll, "Center");
        panel5.add(panel9, "Center");
        this.add(panel5, "Center");
        panel15 = new javax.swing.JPanel();
        panel15.setFont(new java.awt.Font("sansserif", 0, 12));
        panel15.setBackground(new java.awt.Color(255, 255, 255));
        panel15.setForeground(new java.awt.Color(0, 0, 0));
        panel15.setOpaque(true);
        panel15.setLayout(new java.awt.BorderLayout(0, 10));
        infoLabel = new javax.swing.JLabel();
        infoLabel.setFont(new java.awt.Font("Segoe UI", 0, 13));
        infoLabel.setBackground(new java.awt.Color(214, 217, 223));
        infoLabel.setForeground(new java.awt.Color(100, 116, 139));
        infoLabel.setOpaque(false);
        infoLabel.setText("Siap");
        infoLabel.setHorizontalAlignment(10);
        infoLabel.setVerticalAlignment(0);
        panel15.add(infoLabel, "North");
        openingLabel = new javax.swing.JLabel();
        openingLabel.setFont(new java.awt.Font("Segoe UI", 0, 11));
        openingLabel.setBackground(new java.awt.Color(214, 217, 223));
        openingLabel.setForeground(new java.awt.Color(100, 116, 139));
        openingLabel.setOpaque(false);
        openingLabel.setText("SALDO AWAL: tanggal unit lama tidak diketahui; diprioritaskan sebelum penerimaan baru.");
        openingLabel.setHorizontalAlignment(10);
        openingLabel.setVerticalAlignment(0);
        panel15.add(openingLabel, "South");
        this.add(panel15, "South");
    }// </editor-fold>//GEN-END:initComponents
    // Variables declaration - do not modify//GEN-BEGIN:variables
    private javax.swing.JPanel panel2;
    private javax.swing.JLabel label3;
    private javax.swing.JLabel label4;
    private javax.swing.JPanel panel5;
    private javax.swing.JPanel panel6;
    private javax.swing.JLabel label7;
    private javax.swing.JLabel label8;
    private javax.swing.JPanel panel9;
    private javax.swing.JPanel panel10;
    private javax.swing.JPanel panel11;
    private javax.swing.JLabel label12;
    private javax.swing.JComboBox<String> typeInput;
    private javax.swing.JLabel fromLabel;
    private com.toedter.calendar.JDateChooser fromInput;
    private javax.swing.JLabel toLabel;
    private com.toedter.calendar.JDateChooser toInput;
    private javax.swing.JPanel panel13;
    private javax.swing.JLabel label14;
    private javax.swing.JTextField searchInput;
    private javax.swing.JButton refreshButton;
    private javax.swing.JScrollPane tableScroll;
    private javax.swing.JTable table;
    private javax.swing.JPanel panel15;
    private javax.swing.JLabel infoLabel;
    private javax.swing.JPanel actionsPanel;
    private javax.swing.JButton exportButton;
    private javax.swing.JButton printButton;
    private javax.swing.JButton serialButton;
    private javax.swing.JLabel openingLabel;
    // End of variables declaration//GEN-END:variables
}
