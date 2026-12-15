/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/GUIForms/JPanel.java to edit this template
 */
package com.mycompany.warehouse.system.view;

import com.mycompany.warehouse.system.DatabaseConfig;
import com.mycompany.warehouse.system.service.PasswordHashGenerator;
import com.mycompany.warehouse.system.util.TableUtil;
import com.mycompany.warehouse.system.util.UiWorker;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import javax.swing.JOptionPane;
import javax.swing.RowFilter;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableRowSorter;

/**
 * @author ndesc
 */
public class UserPanel extends javax.swing.JPanel {
    private final EditorPopup popup;

    private int selectedId = -1;
    private TableRowSorter<DefaultTableModel> rowSorter;
    private final java.util.List<Integer> userIds = new java.util.ArrayList<>();

    public UserPanel() {this(true);}
    UserPanel(boolean load) {
        initComponents();
        WarehouseTheme.install(this);
        popup = new EditorPopup(this, panel6, btnReset);
        addButton.addActionListener(event -> {
            resetFields();
            openEditor();
        });
        DesignerSupport.bindRowEditor(jTable1, this::openEditor, true);
        DesignerSupport.bindMaster(jTable1,formTitleLabel,btnHapus,null);
        setupSearch();
        setupTable();

        txtPassword.setToolTipText("Saat mengubah pengguna, kosongkan untuk mempertahankan password.");
        txtSearch.setText("");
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
        return sp;
    }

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
        label3.setText("Manajemen Pengguna");
        label3.setHorizontalAlignment(10);
        label3.setVerticalAlignment(0);
        panel2.add(label3, "North");
        label4 = new javax.swing.JLabel();
        label4.setFont(new java.awt.Font("Segoe UI", 0, 13));
        label4.setBackground(new java.awt.Color(214, 217, 223));
        label4.setForeground(new java.awt.Color(100, 116, 139));
        label4.setOpaque(false);
        label4.setText("Kelola akun, identitas, dan peran pengguna aplikasi.");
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
        panel6.setPreferredSize(new java.awt.Dimension(520, 580));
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
        label9.setText("Lengkapi identitas dan hak akses pengguna.");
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
        label12.setText("Username");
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
        txtUsername = new javax.swing.JTextField();
        txtUsername.setFont(new java.awt.Font("Segoe UI", 0, 13));
        txtUsername.setBackground(new java.awt.Color(248, 250, 252));
        txtUsername.setForeground(new java.awt.Color(15, 23, 42));
        txtUsername.setPreferredSize(new java.awt.Dimension(270, 36));
        txtUsername.setOpaque(false);
        txtUsername.setText("");
        txtUsername.setEditable(true);
        txtUsername.setMargin(new java.awt.Insets(3, 8, 3, 8));
        txtUsername.setCaretColor(new java.awt.Color(100, 116, 139));
        txtUsername.setDisabledTextColor(new java.awt.Color(100, 116, 139));
        txtUsername.setColumns(0);
        txtUsername.setHorizontalAlignment(10);
        java.awt.GridBagConstraints txtUsernameConstraints = new java.awt.GridBagConstraints();
        txtUsernameConstraints.gridx = 0;
        txtUsernameConstraints.gridy = 1;
        txtUsernameConstraints.gridwidth = 1;
        txtUsernameConstraints.gridheight = 1;
        txtUsernameConstraints.weightx = 1.0;
        txtUsernameConstraints.weighty = 0.0;
        txtUsernameConstraints.fill = 2;
        txtUsernameConstraints.anchor = 18;
        txtUsernameConstraints.ipadx = 0;
        txtUsernameConstraints.ipady = 0;
        txtUsernameConstraints.insets = new java.awt.Insets(0, 0, 14, 0);
        panel11.add(txtUsername, txtUsernameConstraints);
        label13 = new javax.swing.JLabel();
        label13.setFont(new java.awt.Font("Segoe UI", 1, 12));
        label13.setBackground(new java.awt.Color(214, 217, 223));
        label13.setForeground(new java.awt.Color(15, 23, 42));
        label13.setOpaque(false);
        label13.setText("Password");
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
        txtPassword = new javax.swing.JPasswordField();
        txtPassword.setFont(new java.awt.Font("Segoe UI", 0, 13));
        txtPassword.setBackground(new java.awt.Color(248, 250, 252));
        txtPassword.setForeground(new java.awt.Color(15, 23, 42));
        txtPassword.setPreferredSize(new java.awt.Dimension(270, 36));
        txtPassword.setOpaque(false);
        txtPassword.setToolTipText("Saat mengubah pengguna, kosongkan untuk mempertahankan password.");
        txtPassword.setText("");
        txtPassword.setEditable(true);
        txtPassword.setMargin(new java.awt.Insets(3, 8, 3, 8));
        txtPassword.setCaretColor(new java.awt.Color(100, 116, 139));
        txtPassword.setDisabledTextColor(new java.awt.Color(100, 116, 139));
        txtPassword.setColumns(0);
        txtPassword.setHorizontalAlignment(10);
        java.awt.GridBagConstraints txtPasswordConstraints = new java.awt.GridBagConstraints();
        txtPasswordConstraints.gridx = 0;
        txtPasswordConstraints.gridy = 3;
        txtPasswordConstraints.gridwidth = 1;
        txtPasswordConstraints.gridheight = 1;
        txtPasswordConstraints.weightx = 1.0;
        txtPasswordConstraints.weighty = 0.0;
        txtPasswordConstraints.fill = 2;
        txtPasswordConstraints.anchor = 18;
        txtPasswordConstraints.ipadx = 0;
        txtPasswordConstraints.ipady = 0;
        txtPasswordConstraints.insets = new java.awt.Insets(0, 0, 14, 0);
        panel11.add(txtPassword, txtPasswordConstraints);
        label14 = new javax.swing.JLabel();
        label14.setFont(new java.awt.Font("Segoe UI", 1, 12));
        label14.setBackground(new java.awt.Color(214, 217, 223));
        label14.setForeground(new java.awt.Color(15, 23, 42));
        label14.setOpaque(false);
        label14.setText("Nama lengkap");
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
        txtNamaLengkap = new javax.swing.JTextField();
        txtNamaLengkap.setFont(new java.awt.Font("Segoe UI", 0, 13));
        txtNamaLengkap.setBackground(new java.awt.Color(248, 250, 252));
        txtNamaLengkap.setForeground(new java.awt.Color(15, 23, 42));
        txtNamaLengkap.setPreferredSize(new java.awt.Dimension(270, 36));
        txtNamaLengkap.setOpaque(false);
        txtNamaLengkap.setText("");
        txtNamaLengkap.setEditable(true);
        txtNamaLengkap.setMargin(new java.awt.Insets(3, 8, 3, 8));
        txtNamaLengkap.setCaretColor(new java.awt.Color(100, 116, 139));
        txtNamaLengkap.setDisabledTextColor(new java.awt.Color(100, 116, 139));
        txtNamaLengkap.setColumns(0);
        txtNamaLengkap.setHorizontalAlignment(10);
        java.awt.GridBagConstraints txtNamaLengkapConstraints = new java.awt.GridBagConstraints();
        txtNamaLengkapConstraints.gridx = 0;
        txtNamaLengkapConstraints.gridy = 5;
        txtNamaLengkapConstraints.gridwidth = 1;
        txtNamaLengkapConstraints.gridheight = 1;
        txtNamaLengkapConstraints.weightx = 1.0;
        txtNamaLengkapConstraints.weighty = 0.0;
        txtNamaLengkapConstraints.fill = 2;
        txtNamaLengkapConstraints.anchor = 18;
        txtNamaLengkapConstraints.ipadx = 0;
        txtNamaLengkapConstraints.ipady = 0;
        txtNamaLengkapConstraints.insets = new java.awt.Insets(0, 0, 14, 0);
        panel11.add(txtNamaLengkap, txtNamaLengkapConstraints);
        label15 = new javax.swing.JLabel();
        label15.setFont(new java.awt.Font("Segoe UI", 1, 12));
        label15.setBackground(new java.awt.Color(214, 217, 223));
        label15.setForeground(new java.awt.Color(15, 23, 42));
        label15.setOpaque(false);
        label15.setText("Email");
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
        txtEmail = new javax.swing.JTextField();
        txtEmail.setFont(new java.awt.Font("Segoe UI", 0, 13));
        txtEmail.setBackground(new java.awt.Color(248, 250, 252));
        txtEmail.setForeground(new java.awt.Color(15, 23, 42));
        txtEmail.setPreferredSize(new java.awt.Dimension(270, 36));
        txtEmail.setOpaque(false);
        txtEmail.setText("");
        txtEmail.setEditable(true);
        txtEmail.setMargin(new java.awt.Insets(3, 8, 3, 8));
        txtEmail.setCaretColor(new java.awt.Color(100, 116, 139));
        txtEmail.setDisabledTextColor(new java.awt.Color(100, 116, 139));
        txtEmail.setColumns(0);
        txtEmail.setHorizontalAlignment(10);
        java.awt.GridBagConstraints txtEmailConstraints = new java.awt.GridBagConstraints();
        txtEmailConstraints.gridx = 0;
        txtEmailConstraints.gridy = 7;
        txtEmailConstraints.gridwidth = 1;
        txtEmailConstraints.gridheight = 1;
        txtEmailConstraints.weightx = 1.0;
        txtEmailConstraints.weighty = 0.0;
        txtEmailConstraints.fill = 2;
        txtEmailConstraints.anchor = 18;
        txtEmailConstraints.ipadx = 0;
        txtEmailConstraints.ipady = 0;
        txtEmailConstraints.insets = new java.awt.Insets(0, 0, 14, 0);
        panel11.add(txtEmail, txtEmailConstraints);
        label16 = new javax.swing.JLabel();
        label16.setFont(new java.awt.Font("Segoe UI", 1, 12));
        label16.setBackground(new java.awt.Color(214, 217, 223));
        label16.setForeground(new java.awt.Color(15, 23, 42));
        label16.setOpaque(false);
        label16.setText("Peran pengguna");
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
        cmbRole = new javax.swing.JComboBox<String>();
        cmbRole.setFont(new java.awt.Font("Segoe UI", 0, 13));
        cmbRole.setBackground(new java.awt.Color(248, 250, 252));
        cmbRole.setForeground(new java.awt.Color(15, 23, 42));
        cmbRole.setPreferredSize(new java.awt.Dimension(270, 36));
        cmbRole.setOpaque(false);
        cmbRole.setModel(new javax.swing.DefaultComboBoxModel<String>(new String[]{"", "admin", "staff", "manager"}));
        java.awt.GridBagConstraints cmbRoleConstraints = new java.awt.GridBagConstraints();
        cmbRoleConstraints.gridx = 0;
        cmbRoleConstraints.gridy = 9;
        cmbRoleConstraints.gridwidth = 1;
        cmbRoleConstraints.gridheight = 1;
        cmbRoleConstraints.weightx = 1.0;
        cmbRoleConstraints.weighty = 0.0;
        cmbRoleConstraints.fill = 2;
        cmbRoleConstraints.anchor = 18;
        cmbRoleConstraints.ipadx = 0;
        cmbRoleConstraints.ipady = 0;
        cmbRoleConstraints.insets = new java.awt.Insets(0, 0, 14, 0);
        panel11.add(cmbRole, cmbRoleConstraints);
        panel17 = new javax.swing.JPanel();
        panel17.setFont(new java.awt.Font("sansserif", 0, 12));
        panel17.setBackground(new java.awt.Color(255, 255, 255));
        panel17.setForeground(new java.awt.Color(0, 0, 0));
        panel17.setPreferredSize(new java.awt.Dimension(0, 0));
        panel17.setMinimumSize(new java.awt.Dimension(0, 0));
        panel17.setMaximumSize(new java.awt.Dimension(0, 32767));
        panel17.setOpaque(false);
        panel17.setLayout(new java.awt.FlowLayout(0, 0, 0));
        java.awt.GridBagConstraints panel17Constraints = new java.awt.GridBagConstraints();
        panel17Constraints.gridx = -1;
        panel17Constraints.gridy = 10;
        panel17Constraints.gridwidth = 1;
        panel17Constraints.gridheight = 1;
        panel17Constraints.weightx = 0.0;
        panel17Constraints.weighty = 1.0;
        panel17Constraints.fill = 0;
        panel17Constraints.anchor = 10;
        panel17Constraints.ipadx = 0;
        panel17Constraints.ipady = 0;
        panel17Constraints.insets = new java.awt.Insets(0, 0, 0, 0);
        panel11.add(panel17, panel17Constraints);
        scroll10.setViewportView(panel11);
        panel6.add(scroll10, "Center");
        panel18 = new javax.swing.JPanel();
        panel18.setFont(new java.awt.Font("sansserif", 0, 12));
        panel18.setBackground(new java.awt.Color(214, 217, 223));
        panel18.setForeground(new java.awt.Color(0, 0, 0));
        panel18.setOpaque(false);
        panel18.setLayout(new java.awt.FlowLayout(2, 8, 0));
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
        panel18.add(btnSimpan);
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
        panel18.add(btnReset);
        btnHapus = new javax.swing.JButton();
        btnHapus.setFont(new java.awt.Font("Segoe UI", 1, 12));
        btnHapus.setBackground(new java.awt.Color(190, 18, 60));
        btnHapus.setForeground(new java.awt.Color(255, 255, 255));
        btnHapus.setOpaque(true);
        btnHapus.setToolTipText("Nonaktifkan data terpilih; riwayat tetap tersimpan.");
        btnHapus.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(190, 18, 60), 1, false), javax.swing.BorderFactory.createEmptyBorder(10, 14, 10, 14)));
        btnHapus.setText("Nonaktifkan");
        btnHapus.setFocusPainted(true);
        btnHapus.setBorderPainted(false);
        btnHapus.setHorizontalAlignment(0);
        btnHapus.addActionListener(this::btnHapusActionPerformed);
        panel18.add(btnHapus);
        panel6.add(panel18, "South");
        panel19 = new javax.swing.JPanel();
        panel19.setFont(new java.awt.Font("sansserif", 0, 12));
        panel19.setBackground(new java.awt.Color(255, 255, 255));
        panel19.setForeground(new java.awt.Color(0, 0, 0));
        panel19.setOpaque(true);
        panel19.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(203, 213, 225), 1, false), javax.swing.BorderFactory.createEmptyBorder(14, 14, 14, 14)));
        panel19.setLayout(new java.awt.BorderLayout(12, 16));
        panel20 = new javax.swing.JPanel();
        panel20.setFont(new java.awt.Font("sansserif", 0, 12));
        panel20.setBackground(new java.awt.Color(255, 255, 255));
        panel20.setForeground(new java.awt.Color(0, 0, 0));
        panel20.setOpaque(true);
        panel20.setBorder(javax.swing.BorderFactory.createEmptyBorder(0, 0, 0, 0));
        panel20.setLayout(new java.awt.BorderLayout(0, 7));
        label21 = new javax.swing.JLabel();
        label21.setFont(new java.awt.Font("Segoe UI", 1, 16));
        label21.setBackground(new java.awt.Color(214, 217, 223));
        label21.setForeground(new java.awt.Color(15, 23, 42));
        label21.setOpaque(false);
        label21.setText("Daftar pengguna");
        label21.setHorizontalAlignment(10);
        label21.setVerticalAlignment(0);
        panel20.add(label21, "North");
        label22 = new javax.swing.JLabel();
        label22.setFont(new java.awt.Font("Segoe UI", 0, 13));
        label22.setBackground(new java.awt.Color(214, 217, 223));
        label22.setForeground(new java.awt.Color(100, 116, 139));
        label22.setOpaque(false);
        label22.setText("Klik baris atau tekan Enter untuk mengubah data.");
        label22.setHorizontalAlignment(10);
        label22.setVerticalAlignment(0);
        panel20.add(label22, "Center");
        panel19.add(panel20, "North");
        panel23 = new javax.swing.JPanel();
        panel23.setFont(new java.awt.Font("sansserif", 0, 12));
        panel23.setBackground(new java.awt.Color(214, 217, 223));
        panel23.setForeground(new java.awt.Color(0, 0, 0));
        panel23.setOpaque(false);
        panel23.setLayout(new java.awt.BorderLayout(0, 14));
        panel24 = new javax.swing.JPanel();
        panel24.setFont(new java.awt.Font("sansserif", 0, 12));
        panel24.setBackground(new java.awt.Color(214, 217, 223));
        panel24.setForeground(new java.awt.Color(0, 0, 0));
        panel24.setOpaque(false);
        panel24.setLayout(new java.awt.BorderLayout(12, 0));
        panel25 = new javax.swing.JPanel();
        panel25.setFont(new java.awt.Font("sansserif", 0, 12));
        panel25.setBackground(new java.awt.Color(214, 217, 223));
        panel25.setForeground(new java.awt.Color(0, 0, 0));
        panel25.setOpaque(false);
        panel25.setLayout(new java.awt.BorderLayout(8, 0));
        label26 = new javax.swing.JLabel();
        label26.setFont(new java.awt.Font("sansserif", 0, 12));
        label26.setBackground(new java.awt.Color(214, 217, 223));
        label26.setForeground(new java.awt.Color(0, 0, 0));
        label26.setOpaque(false);
        label26.setText("Cari");
        label26.setHorizontalAlignment(10);
        label26.setVerticalAlignment(0);
        panel25.add(label26, "West");
        txtSearch = new javax.swing.JTextField();
        txtSearch.setFont(new java.awt.Font("Segoe UI", 0, 13));
        txtSearch.setBackground(new java.awt.Color(248, 250, 252));
        txtSearch.setForeground(new java.awt.Color(15, 23, 42));
        txtSearch.setPreferredSize(new java.awt.Dimension(198, 36));
        txtSearch.setOpaque(false);
        txtSearch.setToolTipText("Ketik kata kunci untuk menyaring daftar pengguna.");
        txtSearch.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(225, 228, 231), 1, true), javax.swing.BorderFactory.createEmptyBorder(6, 10, 6, 10)));
        txtSearch.setText("");
        txtSearch.setEditable(true);
        txtSearch.setMargin(new java.awt.Insets(3, 8, 3, 8));
        txtSearch.setCaretColor(new java.awt.Color(100, 116, 139));
        txtSearch.setDisabledTextColor(new java.awt.Color(100, 116, 139));
        txtSearch.setColumns(16);
        txtSearch.setHorizontalAlignment(10);
        panel25.add(txtSearch, "Center");
        addButton = new javax.swing.JButton();
        addButton.setFont(new java.awt.Font("Segoe UI", 1, 12));
        addButton.setBackground(new java.awt.Color(37, 99, 235));
        addButton.setForeground(new java.awt.Color(255, 255, 255));
        addButton.setOpaque(true);
        addButton.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(37, 99, 235), 1, false), javax.swing.BorderFactory.createEmptyBorder(10, 14, 10, 14)));
        addButton.setText("+ Tambah pengguna");
        addButton.setFocusPainted(true);
        addButton.setBorderPainted(false);
        addButton.setHorizontalAlignment(0);
        panel25.add(addButton, "East");
        panel24.add(panel25, "Center");
        panel23.add(panel24, "North");
        jScrollPane1 = new javax.swing.JScrollPane();
        jScrollPane1.setFont(new java.awt.Font("Segoe UI", 0, 13));
        jScrollPane1.setBackground(new java.awt.Color(214, 217, 223));
        jScrollPane1.setForeground(new java.awt.Color(15, 23, 42));
        jScrollPane1.setPreferredSize(new java.awt.Dimension(300, 320));
        jScrollPane1.setMinimumSize(new java.awt.Dimension(150, 120));
        jScrollPane1.setOpaque(false);
        jScrollPane1.setBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(203, 213, 225), 1, false));
        jScrollPane1.setHorizontalScrollBarPolicy(30);
        jScrollPane1.setVerticalScrollBarPolicy(20);
        jTable1 = new javax.swing.JTable();
        jTable1.setFont(new java.awt.Font("Segoe UI", 0, 13));
        jTable1.setBackground(new java.awt.Color(255, 255, 255));
        jTable1.setForeground(new java.awt.Color(15, 23, 42));
        jTable1.setOpaque(true);
        jTable1.setModel(new javax.swing.table.DefaultTableModel(new Object[][]{}, new String[]{"Username", "Nama Lengkap", "Email", "Role"}) {
            @Override public boolean isCellEditable(int row, int column) { return false; }
        });
        jTable1.setRowHeight(40);
        jTable1.setAutoResizeMode(4);
        jTable1.setShowVerticalLines(false);
        jTable1.setShowHorizontalLines(true);
        jTable1.setSelectionBackground(new java.awt.Color(219, 234, 254));
        jTable1.setSelectionForeground(new java.awt.Color(15, 23, 42));
        jTable1.setGridColor(new java.awt.Color(226, 232, 240));
        jTable1.setFillsViewportHeight(true);
        jTable1.getColumnModel().getColumn(0).setMinWidth(15);
        jTable1.getColumnModel().getColumn(0).setPreferredWidth(130);
        jTable1.getColumnModel().getColumn(0).setResizable(true);
        jTable1.getColumnModel().getColumn(1).setMinWidth(15);
        jTable1.getColumnModel().getColumn(1).setPreferredWidth(190);
        jTable1.getColumnModel().getColumn(1).setResizable(true);
        jTable1.getColumnModel().getColumn(2).setMinWidth(15);
        jTable1.getColumnModel().getColumn(2).setPreferredWidth(190);
        jTable1.getColumnModel().getColumn(2).setResizable(true);
        jTable1.getColumnModel().getColumn(3).setMinWidth(15);
        jTable1.getColumnModel().getColumn(3).setPreferredWidth(130);
        jTable1.getColumnModel().getColumn(3).setResizable(true);
        jScrollPane1.setViewportView(jTable1);
        panel23.add(jScrollPane1, "Center");
        panel19.add(panel23, "Center");
        panel27 = new javax.swing.JPanel();
        panel27.setFont(new java.awt.Font("sansserif", 0, 12));
        panel27.setBackground(new java.awt.Color(214, 217, 223));
        panel27.setForeground(new java.awt.Color(0, 0, 0));
        panel27.setOpaque(false);
        panel27.setLayout(new java.awt.BorderLayout(8, 0));
        labelInfo = new java.awt.Label();
        labelInfo.setFont(new java.awt.Font("Segoe UI", 0, 12));
        labelInfo.setBackground(new java.awt.Color(255, 255, 255));
        labelInfo.setForeground(new java.awt.Color(100, 116, 139));
        labelInfo.setText("Memuat data...");
        labelInfo.setAlignment(0);
        panel27.add(labelInfo, "Center");
        panel19.add(panel27, "South");
        panel5.add(panel19, "Center");
        this.add(panel5, "Center");
    }// </editor-fold>//GEN-END:initComponents

    private void btnSimpanActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnSimpanActionPerformed
        simpanData();
    }//GEN-LAST:event_btnSimpanActionPerformed
    private void btnResetActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnResetActionPerformed
        popup.close();
        resetFields();
    }//GEN-LAST:event_btnResetActionPerformed
    private void btnHapusActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnHapusActionPerformed
        hapusData();
    }//GEN-LAST:event_btnHapusActionPerformed

    // ============================================================
    // BUSINESS LOGIC
    // ============================================================

    private final LiveRefresh.Query masterQuery = new LiveRefresh.Query();

    /** Memuat data user di background, lalu menampilkan ke tabel di EDT. */
    public final void loadData() { loadData(false); }

    private void loadData(boolean automatic) {
        masterQuery.run(jTable1, automatic,
                () -> TableUtil.query(
                        "SELECT id, username, nama_lengkap, email, role FROM users WHERE NOT EXISTS (SELECT 1 FROM ws_disabled_users d WHERE d.user_id=users.id) ORDER BY id ASC",
                        rs -> new Object[]{
                            rs.getInt("id"),
                            rs.getString("username"),
                            rs.getString("nama_lengkap"),
                            rs.getString("email"),
                            rs.getString("role")
                        }),
                rows -> {
                    if (panel6.isShowing()) return;
                    if (automatic) LiveRefresh.updateRows(jTable1, userIds, rows, () -> tampilkanData(rows));
                    else tampilkanData(rows);
                },
                e -> JOptionPane.showMessageDialog(this, "Gagal memuat data: " + e.getMessage()));
    }

    private void tampilkanData(java.util.List<Object[]> rows) {
        DefaultTableModel model = new DefaultTableModel(
                new String[]{"Username", "Nama Lengkap", "Email", "Role"}, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        userIds.clear();
        for (Object[] r : rows) {
            userIds.add((Integer) r[0]);
            model.addRow(java.util.Arrays.copyOfRange(r, 1, r.length));
        }
        jTable1.setModel(model);
        rowSorter = new TableRowSorter<>(model);
        jTable1.setRowSorter(rowSorter);
        filter(); // pertahankan kata kunci pencarian setelah data dimuat ulang
        jTable1.setAutoResizeMode(javax.swing.JTable.AUTO_RESIZE_ALL_COLUMNS);

        WarehouseTheme.decorateTable(jTable1);
        revalidate();

        labelInfo.setText("Total " + model.getRowCount() + " data user.");
    }

    private void simpanData() {
        if(!com.mycompany.warehouse.system.service.AccessControl.admin(panel6))return;
        String username = txtUsername.getText().trim();
        String password = new String(txtPassword.getPassword()).trim();
        String namaLengkap = txtNamaLengkap.getText().trim();
        String email = txtEmail.getText().trim();
        String role = cmbRole.getSelectedItem() != null ? cmbRole.getSelectedItem().toString() : "";

        if (username.isEmpty() || role.isEmpty()) {
            JOptionPane.showMessageDialog(panel6, "Username dan Role tidak boleh kosong!");
            return;
        }

        try (Connection conn = DatabaseConfig.getConnection()) {
            if (selectedId == -1) {
                if (password.isEmpty()) { JOptionPane.showMessageDialog(panel6, "Password tidak boleh kosong!"); return; }
                String hash = PasswordHashGenerator.hashPassword(password);
                PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO users (username, password_hash, nama_lengkap, email, role, created_at, updated_at) VALUES (?,?,?,?,?,NOW(),NOW())");
                ps.setString(1, username); ps.setString(2, hash); ps.setString(3, namaLengkap);
                ps.setString(4, email); ps.setString(5, role);
                ps.executeUpdate();
                JOptionPane.showMessageDialog(panel6, "User berhasil ditambahkan!");
            } else {
                String sql = "UPDATE users SET username=?, nama_lengkap=?, email=?, role=?, updated_at=NOW()";
                if (!password.isEmpty()) sql += ", password_hash=?";
                sql += " WHERE id=?";
                PreparedStatement ps = conn.prepareStatement(sql);
                ps.setString(1, username); ps.setString(2, namaLengkap);
                ps.setString(3, email); ps.setString(4, role);
                if (!password.isEmpty()) {
                    ps.setString(5, PasswordHashGenerator.hashPassword(password));
                    ps.setInt(6, selectedId);
                } else {
                    ps.setInt(5, selectedId);
                }
                ps.executeUpdate();
                JOptionPane.showMessageDialog(panel6, "User berhasil diupdate!");
            }
            clearForm();
        } catch (SQLException e) {
            JOptionPane.showMessageDialog(panel6, "Gagal menyimpan: " + e.getMessage());
        }
    }

    private void hapusData() {
        if(!com.mycompany.warehouse.system.service.AccessControl.admin(panel6))return;
        if(selectedId<0){JOptionPane.showMessageDialog(panel6,"Pilih data dari tabel.");return;}
        String reason=JOptionPane.showInputDialog(panel6,"Alasan penghapusan (riwayat tetap disimpan):");
        if(reason==null)return;
        final int id=selectedId;
        var actor=com.mycompany.warehouse.system.service.Session.getUser();
        setDeactivating(true);
        UiWorker.run(() -> {com.mycompany.warehouse.system.service.WorkflowService.INSTANCE.deactivateMaster(actor,"users",id,reason);return null;},v -> {
            setDeactivating(false);
            clearForm();JOptionPane.showMessageDialog(this,"Data dinonaktifkan dan alasan penghapusan tercatat.");
        }, ex -> {
            setDeactivating(false);
            JOptionPane.showMessageDialog(panel6, ex.getMessage());
        });
    }

    private void openEditor() {
        scroll10.getVerticalScrollBar().setValue(0);
        btnHapus.setVisible(selectedId >= 0);
        javax.swing.SwingUtilities.invokeLater(() -> txtUsername.requestFocusInWindow());
        popup.open(formTitleLabel.getText() + " - Pengguna");
    }

    private void setDeactivating(boolean busy) {
        btnHapus.setEnabled(!busy);
        btnReset.setEnabled(!busy);
        btnSimpan.setEnabled(!busy);
    }

    private void clearForm() {
        popup.close();
        resetFields();
        loadData();
    }

    private void resetFields() {
        jTable1.clearSelection();
        txtUsername.setText(""); txtPassword.setText(""); txtNamaLengkap.setText("");
        txtEmail.setText(""); cmbRole.setSelectedIndex(0);
        selectedId = -1; btnSimpan.setText("Simpan data");
    }

    private void setupSearch() {
        final String ph = "Cari data..";
        txtSearch.setForeground(new java.awt.Color(150, 150, 150));
        txtSearch.addFocusListener(new java.awt.event.FocusAdapter() {
            @Override public void focusGained(java.awt.event.FocusEvent e) {
                if (txtSearch.getText().equals(ph)) { txtSearch.setText(""); txtSearch.setForeground(java.awt.Color.BLACK); }
            }
            @Override public void focusLost(java.awt.event.FocusEvent e) {
                if (txtSearch.getText().isEmpty()) { txtSearch.setText(ph); txtSearch.setForeground(new java.awt.Color(150,150,150)); }
            }
        });
        txtSearch.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
            @Override public void insertUpdate(javax.swing.event.DocumentEvent e) { filter(); }
            @Override public void removeUpdate(javax.swing.event.DocumentEvent e) { filter(); }
            @Override public void changedUpdate(javax.swing.event.DocumentEvent e) { filter(); }
        });
    }

    private void filter() {
        String kw = txtSearch.getText();
        if (kw.equals("Cari data..")) kw = "";
        if (rowSorter != null) rowSorter.setRowFilter(kw.trim().isEmpty() ? null :
                RowFilter.regexFilter("(?i)" + java.util.regex.Pattern.quote(kw)));
    }

    private void setupTable() {
        jTable1.getSelectionModel().addListSelectionListener(e -> {
                if(e.getValueIsAdjusting())return;
                int vr = jTable1.getSelectedRow(); if (vr < 0) return;
                int row = jTable1.convertRowIndexToModel(vr);
                if (row >= 0 && row < userIds.size()) {
                    selectedId = userIds.get(row);
                    javax.swing.table.TableModel m = jTable1.getModel();
                    txtUsername.setText(String.valueOf(m.getValueAt(row, 0)));
                    txtNamaLengkap.setText(String.valueOf(m.getValueAt(row, 1)));
                    txtEmail.setText(String.valueOf(m.getValueAt(row, 2)));
                    cmbRole.setSelectedItem(String.valueOf(m.getValueAt(row, 3)));
                    txtPassword.setText("");
                    btnSimpan.setText("Simpan perubahan");
                }
        });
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
    private javax.swing.JTextField txtUsername;
    private javax.swing.JLabel label13;
    private javax.swing.JPasswordField txtPassword;
    private javax.swing.JLabel label14;
    private javax.swing.JTextField txtNamaLengkap;
    private javax.swing.JLabel label15;
    private javax.swing.JTextField txtEmail;
    private javax.swing.JLabel label16;
    private javax.swing.JComboBox<String> cmbRole;
    private javax.swing.JPanel panel17;
    private javax.swing.JPanel panel18;
    private javax.swing.JButton btnSimpan;
    private javax.swing.JButton btnReset;
    private javax.swing.JButton btnHapus;
    private javax.swing.JPanel panel19;
    private javax.swing.JPanel panel20;
    private javax.swing.JLabel label21;
    private javax.swing.JLabel label22;
    private javax.swing.JPanel panel23;
    private javax.swing.JPanel panel24;
    private javax.swing.JPanel panel25;
    private javax.swing.JLabel label26;
    private javax.swing.JTextField txtSearch;
    private javax.swing.JScrollPane jScrollPane1;
    private javax.swing.JTable jTable1;
    private javax.swing.JPanel panel27;
    private java.awt.Label labelInfo;
    // End of variables declaration//GEN-END:variables
}
