package com.mycompany.warehouse.system.service;

import com.mycompany.warehouse.system.DatabaseConfig;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

public class DashboardService {

    private static final Logger logger = Logger.getLogger(DashboardService.class.getName());

    public static final int ADMIN_LOW_STOCK_LIMIT = 10;
    private static final String SELECT_ADMIN_LOW_STOCK = """
            SELECT i.kode_item, i.nama_item, i.satuan,
                   COALESCE(SUM(inv.stok_terkini), 0) AS total_stok
            FROM items i
            LEFT JOIN inventory inv ON inv.item_id = i.id
            WHERE i.status_aktif = 1
            GROUP BY i.id, i.kode_item, i.nama_item, i.satuan
            HAVING COALESCE(SUM(inv.stok_terkini), 0) < ?
            ORDER BY total_stok, i.nama_item, i.kode_item
            """;

    // Sub-query COUNT yang dipakai dashboard (konstanta, tanpa input user)
    private static final String COUNT_USERS = "SELECT COUNT(*) FROM users";
    private static final String COUNT_SUPPLIERS = "SELECT COUNT(*) FROM suppliers WHERE status_aktif = 1";
    private static final String COUNT_LOCATIONS = "SELECT COUNT(*) FROM locations WHERE status_aktif = 1";
    private static final String COUNT_ITEMS = "SELECT COUNT(*) FROM items WHERE status_aktif = 1";
    private static final String COUNT_MASUK = "SELECT COUNT(*) FROM inbound_transactions";
    private static final String COUNT_KELUAR = "SELECT COUNT(*) FROM outbound_transactions";
    private static final String COUNT_HAMPIR_HABIS = "SELECT COUNT(*) FROM inventory WHERE stok_terkini <= 10";
    // Rentang tanggal (bukan DATE(created_at)) agar index pada created_at bisa dipakai; hasilnya sama.
    private static final String COUNT_MASUK_HARI_INI = "SELECT COUNT(*) FROM inbound_transactions "
            + "WHERE created_at >= CURDATE() AND created_at < CURDATE() + INTERVAL 1 DAY";
    private static final String COUNT_KELUAR_HARI_INI = "SELECT COUNT(*) FROM outbound_transactions "
            + "WHERE created_at >= CURDATE() AND created_at < CURDATE() + INTERVAL 1 DAY";
    private static final String COUNT_INVENTORY = "SELECT COUNT(*) FROM inventory WHERE stok_terkini > 0";

    /** Ringkasan kartu DashboardAdmin. */
    public record AdminCounts(int users, int items, int suppliers, int locations,
            int barangMasuk, int barangKeluar) {}

    public record LowStockItem(String code, String name, long quantity, String unit) {}

    public record PendingVerifications(int inbound, int outbound, int transfer) {
        public int total() { return inbound + outbound + transfer; }
    }

    public static PendingVerifications getPendingVerifications() throws SQLException {
        try (Connection conn = DatabaseConfig.getConnection()) {
            return getPendingVerifications(conn);
        }
    }

    static PendingVerifications getPendingVerifications(Connection conn) throws SQLException {
        int inbound = 0, outbound = 0, transfer = 0;
        try (PreparedStatement statement = conn.prepareStatement(
                "SELECT kind, COUNT(*) FROM ws_tasks WHERE status = ? GROUP BY kind")) {
            statement.setString(1, WorkflowService.PENDING);
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    switch (rows.getString(1)) {
                        case WorkflowService.MASUK -> inbound = rows.getInt(2);
                        case WorkflowService.KELUAR -> outbound = rows.getInt(2);
                        case WorkflowService.TRANSFER -> transfer = rows.getInt(2);
                    }
                }
            }
        }
        return new PendingVerifications(inbound, outbound, transfer);
    }

    /** Ringkasan kartu DashboardManager. */
    public record ManagerCounts(int inventory, int barangMasuk, int barangKeluar) {}

    /** Ringkasan kartu DashboardStaff. */
    public record StaffCounts(int inventory, int barangMasukHariIni, int barangKeluarHariIni,
            int hampirHabis) {}

    // method umum
    public static int getCount(String query) {
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement stmt = conn.prepareStatement(query);
             ResultSet rs = stmt.executeQuery()) {

            if (rs.next()) {
                return rs.getInt(1);
            }

        } catch (SQLException e) {
            logger.log(Level.SEVERE, "Gagal menghitung data dashboard", e);
        }

        return 0;
    }

    /**
     * Menjalankan beberapa COUNT dalam SATU query (satu round trip ke TiDB Cloud),
     * bukan satu query/koneksi per angka. Jika gagal, pertahankan angka terakhir di layar.
     */
    private static int[] getCounts(String... countQueries) throws SQLException {
        StringBuilder sql = new StringBuilder("SELECT ");
        for (int i = 0; i < countQueries.length; i++) {
            if (i > 0) {
                sql.append(", ");
            }
            sql.append('(').append(countQueries[i]).append(')');
        }

        int[] result = new int[countQueries.length];
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql.toString());
             ResultSet rs = stmt.executeQuery()) {

            if (rs.next()) {
                for (int i = 0; i < result.length; i++) {
                    result[i] = rs.getInt(i + 1);
                }
            }

        }
        return result;
    }

    /** Semua angka DashboardAdmin dalam satu query. */
    public static AdminCounts getAdminCounts() throws SQLException {
        int[] c = getCounts(COUNT_USERS, COUNT_ITEMS, COUNT_SUPPLIERS, COUNT_LOCATIONS,
                COUNT_MASUK, COUNT_KELUAR);
        return new AdminCounts(c[0], c[1], c[2], c[3], c[4], c[5]);
    }

    public static List<LowStockItem> getAdminLowStock() throws SQLException {
        try (Connection conn = DatabaseConfig.getConnection()) {
            return getAdminLowStock(conn);
        }
    }

    static List<LowStockItem> getAdminLowStock(Connection conn) throws SQLException {
        List<LowStockItem> items = new ArrayList<>();
        try (PreparedStatement stmt = conn.prepareStatement(SELECT_ADMIN_LOW_STOCK)) {
            stmt.setInt(1, ADMIN_LOW_STOCK_LIMIT);
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    items.add(new LowStockItem(rs.getString("kode_item"), rs.getString("nama_item"),
                            rs.getLong("total_stok"), rs.getString("satuan")));
                }
            }
        }
        return items;
    }

    /** Semua angka DashboardManager dalam satu query. */
    public static ManagerCounts getManagerCounts() throws SQLException {
        int[] c = getCounts(COUNT_INVENTORY, COUNT_MASUK, COUNT_KELUAR);
        return new ManagerCounts(c[0], c[1], c[2]);
    }

    /** Semua angka DashboardStaff dalam satu query. */
    public static StaffCounts getStaffCounts() throws SQLException {
        int[] c = getCounts(COUNT_INVENTORY, COUNT_MASUK_HARI_INI, COUNT_KELUAR_HARI_INI,
                COUNT_HAMPIR_HABIS);
        return new StaffCounts(c[0], c[1], c[2], c[3]);
    }

    // 🔹 method khusus (lebih rapi dipakai di UI)
    public static int getTotalUsers() {
        return getCount(COUNT_USERS);
    }

    public static int getTotalSuppliers() {
        return getCount(COUNT_SUPPLIERS);
    }

    public static int getTotalLocations() {
        return getCount(COUNT_LOCATIONS);
    }

    public static int getTotalItems() {
        return getCount(COUNT_ITEMS);
    }

    public static int getTotalItemsMasuk() {
        return getCount(COUNT_MASUK);
    }

    public static int getTotalItemsKeluar() {
        return getCount(COUNT_KELUAR);
    }

    public static int getTotalItemsHampirHabis() {
        return getCount(COUNT_HAMPIR_HABIS);
    }

    public static int getTotalItemsMasukHariIni() {
        return getCount(COUNT_MASUK_HARI_INI);
    }

    public static int getTotalItemsKeluarHariIni() {
        return getCount(COUNT_KELUAR_HARI_INI);
    }

    public static int getTotalItemsInventory() {
        return getCount(COUNT_INVENTORY);
    }
}
