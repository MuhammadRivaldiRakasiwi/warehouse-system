import com.mycompany.warehouse.system.DatabaseConfig;
import com.mycompany.warehouse.system.service.WorkflowService;
import java.sql.*;
import com.mycompany.warehouse.system.model.User;
import java.time.LocalDate;
import java.time.ZoneId;

/** Applies the same idempotent startup migration used by login; never creates business transactions. */
class InitializeWorkflow {
    public static void main(String[] args) throws Exception {
        WorkflowService.INSTANCE.initialize();
        try(Connection c=DatabaseConfig.getConnection();Statement s=c.createStatement()) {
            try(ResultSet r=s.executeQuery("SELECT COUNT(*),COALESCE(SUM(stok_terkini),0) FROM inventory")) {
                r.next();System.out.println("Inventory rows: "+r.getLong(1)+"; total balance: "+r.getLong(2));
            }
            try(ResultSet r=s.executeQuery("SELECT COUNT(*),COALESCE(SUM(qty),0) FROM ws_batches")) {
                r.next();System.out.println("FIFO batches: "+r.getLong(1)+"; total batch balance: "+r.getLong(2));
            }
            try(ResultSet r=s.executeQuery("SELECT COUNT(*) FROM inventory v WHERE v.stok_terkini<>(SELECT COALESCE(SUM(qty),0) FROM ws_batches b WHERE b.item_id=v.item_id AND b.location_id=v.location_id)")) {
                r.next();if(r.getLong(1)!=0)throw new SQLException("Inventory and FIFO batches differ.");
            }
            System.out.println("Workflow migration ready; inventory and FIFO batch balances match.");
            try(ResultSet r=s.executeQuery("SELECT id,role FROM users WHERE LOWER(role) IN ('admin','manager') AND NOT EXISTS (SELECT 1 FROM ws_disabled_users d WHERE d.user_id=users.id) ORDER BY id LIMIT 1")) {
                if(r.next()) {
                    User actor=new User();actor.setId(r.getInt(1));actor.setRole(r.getString(2));
                    WorkflowService.INSTANCE.lookups(actor);
                    WorkflowService.INSTANCE.tasks(actor,WorkflowService.MASUK,"","");
                    WorkflowService.INSTANCE.tasks(actor,WorkflowService.KELUAR,"","");
                    WorkflowService.INSTANCE.tasks(actor,WorkflowService.TRANSFER,"","");
                    for(String type:new String[]{"Stok per rak","Status barang keluar","Status penugasan","Batch FIFO","Nomor seri","Riwayat stok","Riwayat aktivitas"}) {
                        WorkflowService.INSTANCE.report(actor,type,LocalDate.of(2000,1,1),LocalDate.now(ZoneId.of("Asia/Jakarta")),"");
                    }
                    System.out.println("All assignment and monitoring queries verified on the configured database.");
                }
            }
        }
        System.exit(0);
    }
}
