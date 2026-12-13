import com.mycompany.warehouse.system.DatabaseConfig;
import java.sql.*;

/** Read-only diagnostic: prints column definitions, never application data. */
class InspectSchema {
    public static void main(String[] args) throws Exception {
        try (Connection c = DatabaseConfig.getConnection()) {
            for (String table : args.length>0?args:new String[]{"users", "items", "suppliers", "locations", "inventory",
                    "inbound_transactions", "outbound_transactions", "transfer_transactions", "stock_history"}) {
                System.out.println("TABLE " + table);
                try (ResultSet r = c.getMetaData().getColumns(c.getCatalog(), null, table, null)) {
                    while (r.next()) System.out.println(r.getString("COLUMN_NAME") + " "
                            + r.getString("TYPE_NAME") + " size="+r.getInt("COLUMN_SIZE")+" null=" + r.getInt("NULLABLE")
                            + " default=" + r.getString("COLUMN_DEF"));
                }
            }
        }
        System.exit(0);
    }
}
