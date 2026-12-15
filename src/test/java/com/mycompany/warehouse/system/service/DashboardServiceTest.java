package com.mycompany.warehouse.system.service;

import com.mycompany.warehouse.system.service.DashboardService.LowStockItem;
import java.nio.charset.StandardCharsets;
import java.sql.DriverManager;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class DashboardServiceTest {
    @Test void pendingCountsFollowReportsAndDecisionsAcrossAllKinds() throws Exception {
        try (var conn = DriverManager.getConnection("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL");
             var stmt = conn.createStatement()) {
            stmt.execute("CREATE TABLE ws_tasks(kind VARCHAR(20), status VARCHAR(60))");
            assertEquals(0, DashboardService.getPendingVerifications(conn).total());
            stmt.executeUpdate("""
                    INSERT INTO ws_tasks VALUES
                    ('MASUK','MENUNGGU_VERIFIKASI_ADMIN'), ('KELUAR','MENUNGGU_VERIFIKASI_ADMIN'),
                    ('KELUAR','MENUNGGU_VERIFIKASI_ADMIN'), ('TRANSFER','MENUNGGU_VERIFIKASI_ADMIN'),
                    ('KELUAR','MENUNGGU_PELAKSANAAN'), ('MASUK','DITOLAK'), ('TRANSFER','SELESAI_TRANSFER')
                    """);
            assertEquals(new DashboardService.PendingVerifications(1,2,1),
                    DashboardService.getPendingVerifications(conn));
            stmt.executeUpdate("UPDATE ws_tasks SET status='SUDAH_KELUAR' WHERE kind='KELUAR'");
            assertEquals(new DashboardService.PendingVerifications(1,0,1),
                    DashboardService.getPendingVerifications(conn));
        }
    }

    @Test
    void adminLowStockCountsActiveItemsAcrossRacksAndExcludesExactlyTen() throws Exception {
        String url = "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DATABASE_TO_LOWER=TRUE";
        try (var conn = DriverManager.getConnection(url);
             var stmt = conn.createStatement();
             var schema = getClass().getResourceAsStream("/legacy-schema.sql")) {
            for (String sql : new String(schema.readAllBytes(), StandardCharsets.UTF_8).split(";")) {
                if (!sql.isBlank()) {
                    stmt.execute(sql);
                }
            }
            stmt.executeUpdate("""
                    INSERT INTO items (id, kode_item, nama_item, kategori, satuan, status_aktif)
                    VALUES (1, 'LOW', 'Kabel', 'Aksesoris', 'pcs', TRUE),
                           (2, 'LIMIT', 'Adaptor', 'Aksesoris', 'pcs', TRUE),
                           (3, 'ZERO', 'Baterai', 'Aksesoris', 'pcs', TRUE),
                           (4, 'UNSTOCKED', 'UPS Baru', 'UPS', 'unit', TRUE),
                           (5, 'INACTIVE', 'Barang Nonaktif', 'Aksesoris', 'pcs', FALSE),
                           (6, 'ENOUGH', 'Stop Kontak', 'Aksesoris', 'pcs', TRUE)
                    """);
            stmt.executeUpdate("""
                    INSERT INTO locations (id, kode_lokasi, zona, rak, level_rak)
                    VALUES (1, 'RAK-A', 'A', '1', '1'), (2, 'RAK-B', 'B', '2', '1')
                    """);
            stmt.executeUpdate("""
                    INSERT INTO inventory (item_id, location_id, stok_terkini)
                    VALUES (1, 1, 4), (1, 2, 5), (2, 1, 5), (2, 2, 5),
                           (3, 1, 0), (5, 1, 2), (6, 1, 8), (6, 2, 3)
                    """);

            LowStockItem empty = new LowStockItem("ZERO", "Baterai", 0, "pcs");
            LowStockItem unstocked = new LowStockItem("UNSTOCKED", "UPS Baru", 0, "unit");
            LowStockItem low = new LowStockItem("LOW", "Kabel", 9, "pcs");
            assertEquals(List.of(empty, unstocked, low), DashboardService.getAdminLowStock(conn));

            stmt.executeUpdate("UPDATE inventory SET stok_terkini = 6 WHERE item_id = 1 AND location_id = 2");
            assertEquals(List.of(empty, unstocked), DashboardService.getAdminLowStock(conn));
        }
    }
}
