package com.mycompany.warehouse.system.service;

import com.mycompany.warehouse.system.DatabaseConfig;
import com.mycompany.warehouse.system.model.User;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.sql.*;
import java.time.LocalDate;
import java.util.*;

/** Transaction boundary for assignments, receipt approval, FIFO, evidence and transfers. */
public final class WorkflowService {
    public static final WorkflowService INSTANCE = new WorkflowService(DatabaseConfig::getConnection);
    public static final String MASUK = "MASUK", KELUAR = "KELUAR", TRANSFER = "TRANSFER";
    public static final String ASSIGNED = "MENUNGGU_PELAKSANAAN", PENDING = "MENUNGGU_VERIFIKASI_ADMIN",
            REJECTED = "DITOLAK", APPROVED = "DISETUJUI", OUT = "SUDAH_KELUAR", CANCELLED = "DIBATALKAN",
            TRANSFERRED = "SELESAI_TRANSFER";
    public static final int MAX_EVIDENCE_BYTES = 8 * 1024 * 1024;
    private static final String FIFO_ORDER = "b.received_at,COALESCE(receipt.reported_at,receipt.created_at,b.received_at),COALESCE(receipt.id,b.id),b.id";
    private static final String ACTIVE_TASK = "(status IN ('"+ASSIGNED+"','"+PENDING+"') OR (kind='MASUK' AND status='DITOLAK'))";

    @FunctionalInterface public interface Connections { Connection open() throws SQLException; }
    @FunctionalInterface private interface Work<T> { T run(Connection c) throws Exception; }
    private final Connections connections;
    private volatile boolean initialized;

    public WorkflowService(Connections connections) { this.connections = connections; }

    public record Choice(int id, String label) {
        @Override public String toString() { return id + " | " + label; }
    }
    public record Lookups(List<Choice> items, List<Choice> suppliers, List<Choice> locations, List<Choice> staff) {}
    public record SourceLocation(int id, String rack, int balance, int available) {
        @Override public String toString() { return id+" | "+rack+" (Bebas: "+available+"; saldo: "+balance+")"; }
    }
    public record Draft(String kind, int item, int supplier, int staff, int qty, int location,
            LocalDate date, BigDecimal price, String condition, String destination, String recipient, String notes,
            String poReference, int destinationLocation) {
        public Draft(String kind, int item, int supplier, int staff, int qty, int location,
                LocalDate date, BigDecimal price, String condition, String destination, String recipient, String notes) {
            this(kind,item,supplier,staff,qty,location,date,price,condition,destination,recipient,notes,null,0);
        }
    }
    public record Receipt(int qty, int location, LocalDate date, BigDecimal price,
            String condition, String serials, String notes, int supplier) {
        public Receipt(int qty, int location, LocalDate date, BigDecimal price, String condition, String serials, String notes) {
            this(qty,location,date,price,condition,serials,notes,-1);
        }
    }
    public record Evidence(String name, byte[] data) {
        public Evidence {
            require(name != null && !name.isBlank() && name.length() <= 255, "Nama berkas bukti tidak valid.");
            require(data != null && data.length > 0 && data.length <= MAX_EVIDENCE_BYTES, "Bukti wajib diisi, maksimum 8 MB.");
            // Validate actual image bytes, not just the extension.
            try {
                require(javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(data)) != null,
                        "Bukti harus berupa foto PNG/JPG yang dapat dibuka.");
            } catch (IOException ex) { throw new IllegalArgumentException("Foto bukti tidak dapat dibaca.", ex); }
            data = data.clone();
        }
        @Override public byte[] data() { return data.clone(); }
    }
    public record Task(long id, String reference, String kind, String status, int item, int supplier,
            int staff, int creator, int plannedQty, Integer actualQty, int location, LocalDate date,
            BigDecimal price, String condition, String destination, String recipient, String notes,
            String reportNotes, String reviewNotes, String serials, String itemName, String staffName,
            String createdAt, String reportedAt, String completedAt, String poReference,
            int destinationLocation, boolean stockDeducted) {}
    public record Report(String[] columns, List<Object[]> rows) {}
    public record FifoAllocation(long batchId, String rack, String receipt, LocalDate receivedDate,
            boolean opening, int qty, List<String> serials) {
        public FifoAllocation { serials = List.copyOf(serials); }
    }

    /** Idempotent startup migration; DDL never runs inside a business transaction. */
    public synchronized void initialize() throws SQLException {
        if (initialized) return;
        try (Connection c = connections.open()) {
            try (var in = WorkflowService.class.getResourceAsStream("/db/workflow.sql")) {
                if (in == null) throw new SQLException("Resource db/workflow.sql tidak ditemukan.");
                String script = new String(in.readAllBytes(), StandardCharsets.UTF_8).replaceAll("(?m)^--.*$", "");
                for (String sql : script.split(";")) if (!sql.isBlank()) {
                    try (Statement s = c.createStatement()) { s.execute(sql); }
                }
            } catch (IOException ex) { throw new SQLException("Gagal membaca migrasi.", ex); }
            ensureColumn(c,"po_reference","VARCHAR(64)");
            ensureColumn(c,"destination_location_id","INT");
            ensureColumn(c,"stock_deducted","BOOLEAN NOT NULL DEFAULT FALSE");
            try { update(c, "INSERT INTO ws_lock(id) VALUES (1)"); }
            catch (SQLException ex) { if (!duplicate(ex)) throw ex; }
            c.setAutoCommit(false);
            try {
                lock(c);
                if (scalar(c, "SELECT COUNT(*) FROM ws_migrations WHERE version=1") == 0) {
                    require(scalar(c, "SELECT COUNT(*) FROM inventory WHERE stok_terkini < 0") == 0,
                            "Saldo lama negatif; periksa data sebelum mengaktifkan alur baru.");
                    require(scalar(c, "SELECT COUNT(*) FROM (SELECT item_id, location_id FROM inventory GROUP BY item_id, location_id HAVING COUNT(*)>1) d") == 0,
                            "Saldo lama memiliki pasangan barang/rak ganda; periksa data sebelum migrasi.");
                    // Unknown legacy receipt dates are explicit opening balances, prioritized before new receipts.
                    update(c, """
                        INSERT INTO ws_batches(item_id,location_id,receipt_ref,received_at,qty,reserved_qty,legacy_opening)
                        SELECT item_id,location_id,'SALDO-AWAL','1970-01-02 00:00:00',stok_terkini,0,TRUE
                        FROM inventory WHERE stok_terkini>0
                        """);
                    update(c, "INSERT INTO ws_migrations(version) VALUES (1)");
                }
                migrateVerificationFlow(c);
                c.commit();
            } catch (Exception ex) { c.rollback(); throw sqlException(ex); }
            finally { c.setAutoCommit(true); }
        }
        initialized = true;
    }

    private static void ensureColumn(Connection c,String column,String definition) throws SQLException {
        try(ResultSet columns=c.getMetaData().getColumns(c.getCatalog(),null,"ws_tasks",column)) {
            if(columns.next())return;
        }
        try(Statement statement=c.createStatement()) {
            statement.execute("ALTER TABLE ws_tasks ADD COLUMN "+column+" "+definition);
        }catch(SQLException ex) {
            // Another app instance may have completed the same additive DDL.
            try(ResultSet columns=c.getMetaData().getColumns(c.getCatalog(),null,"ws_tasks",column)) {
                if(!columns.next())throw ex;
            }
        }
    }

    private static void migrateVerificationFlow(Connection c) throws SQLException {
        if(scalar(c,"SELECT COUNT(*) FROM ws_migrations WHERE version=2")>0)return;
        update(c,"UPDATE ws_tasks SET status=? WHERE status='DITUGASKAN'",ASSIGNED);
        update(c,"UPDATE ws_tasks SET status=? WHERE status='MENUNGGU_PERSETUJUAN'",PENDING);
        update(c,"UPDATE ws_tasks SET stock_deducted=TRUE WHERE kind=? AND status=?",KELUAR,OUT);
        update(c,"""
            INSERT INTO ws_task_serials(task_id,batch_id,serial_no)
            SELECT s.reserved_task_id,s.batch_id,s.serial_no FROM ws_serials s
            WHERE s.reserved_task_id IS NOT NULL AND s.batch_id IS NOT NULL
            AND NOT EXISTS (SELECT 1 FROM ws_task_serials h WHERE h.task_id=s.reserved_task_id AND h.serial_no=s.serial_no)
            """);
        List<Long> active=new ArrayList<>();
        try(PreparedStatement p=prepared(c,"SELECT id FROM ws_tasks WHERE kind=? AND status IN (?,?) AND stock_deducted=FALSE",KELUAR,ASSIGNED,PENDING);ResultSet r=p.executeQuery()) {
            while(r.next())active.add(r.getLong(1));
        }
        for(long id:active) {
            Task t=task(c,id);
            deductOutbound(c,t);
            User creator=new User();creator.setId(t.creator);
            event(c,creator,id,t.reference,"MIGRASI_PENUGASAN_KELUAR","Saldo dikurangi sesuai penugasan pada alur verifikasi Admin. Nomor seri tetap dikunci.");
        }
        update(c,"INSERT INTO ws_migrations(version) VALUES (2)");
    }

    private <T> T transaction(User actor, String roles, Work<T> work) throws SQLException {
        initialize();
        try (Connection c = connections.open()) {
            c.setAutoCommit(false);
            try {
                lock(c); // One DB row also serializes competing app instances, not just Java threads.
                authorize(c, actor, roles);
                T result = work.run(c);
                c.commit();
                return result;
            } catch (Exception ex) { c.rollback(); throw sqlException(ex); }
            finally { c.setAutoCommit(true); }
        }
    }

    private static void lock(Connection c) throws SQLException {
        try (PreparedStatement p = c.prepareStatement("SELECT id FROM ws_lock WHERE id=1 FOR UPDATE"); ResultSet r = p.executeQuery()) {
            if (!r.next()) throw new SQLException("Kunci transaksi belum tersedia.");
        }
    }

    private static void authorize(Connection c, User actor, String roles) throws SQLException {
        require(actor != null, "Silakan login kembali.");
        String role = string(c, "SELECT LOWER(role) FROM users WHERE id=?", actor.getId());
        require(scalar(c,"SELECT COUNT(*) FROM ws_disabled_users WHERE user_id=?",actor.getId())==0,"Akun pengguna sudah dinonaktifkan.");
        require(role != null && Arrays.asList(roles.split(",")).contains(role), "Peran Anda tidak diizinkan melakukan tindakan ini.");
    }

    public Lookups lookups(User actor) throws SQLException {
        initialize();
        try (Connection c = connections.open()) {
            authorize(c, actor, "admin,staff,manager");
            return new Lookups(choices(c, "SELECT id,CONCAT(kode_item,' - ',nama_item) FROM items WHERE status_aktif=1 ORDER BY nama_item"),
                    choices(c, "SELECT id,nama_supplier FROM suppliers WHERE status_aktif=1 ORDER BY nama_supplier"),
                    choices(c, "SELECT id,kode_lokasi FROM locations WHERE status_aktif=1 ORDER BY kode_lokasi"),
                    choices(c, "SELECT id,nama_lengkap FROM users WHERE LOWER(role)='staff' AND NOT EXISTS (SELECT 1 FROM ws_disabled_users d WHERE d.user_id=users.id) ORDER BY nama_lengkap"));
        }
    }

    /** Transfer origins must contain free stock of the chosen item; destinations remain all active racks. */
    public List<SourceLocation> sourceLocations(User actor,int item) throws SQLException {
        initialize();
        try(Connection c=connections.open()) {
            authorize(c,actor,"admin");active(c,"items",item);
            List<SourceLocation> result=new ArrayList<>();
            try(PreparedStatement p=prepared(c,"""
                SELECT l.id,l.kode_lokasi,v.stok_terkini,
                  COALESCE((SELECT SUM(b.qty-b.reserved_qty) FROM ws_batches b
                    WHERE b.item_id=v.item_id AND b.location_id=v.location_id),0) AS free_qty
                FROM inventory v JOIN locations l ON l.id=v.location_id
                WHERE v.item_id=? AND v.stok_terkini>0 AND l.status_aktif=1
                ORDER BY l.kode_lokasi
                """,item);ResultSet r=p.executeQuery()) {
                while(r.next())if(r.getInt("free_qty")>0)result.add(new SourceLocation(r.getInt("id"),
                        r.getString("kode_lokasi"),r.getInt("stok_terkini"),r.getInt("free_qty")));
            }
            return List.copyOf(result);
        }
    }

    public long create(User actor, Draft d) throws SQLException {
        return transaction(actor, "admin", c -> {
            require(Set.of(MASUK,KELUAR,TRANSFER).contains(d.kind), "Jenis transaksi tidak valid.");
            positive(d.qty); validateDate(d.date); price(d.price);
            active(c, "items", d.item); require("staff".equalsIgnoreCase(string(c, "SELECT role FROM users WHERE id=?", d.staff)), "Pilih staf pelaksana.");
            require(scalar(c,"SELECT COUNT(*) FROM ws_disabled_users WHERE user_id=?",d.staff)==0,"Staf sudah dinonaktifkan.");
            if (MASUK.equals(d.kind)) {
                if(d.supplier>0)active(c,"suppliers",d.supplier);
                if(d.location>0)active(c,"locations",d.location);
            } else if(KELUAR.equals(d.kind)) {
                text(d.destination,"Tujuan");text(d.recipient,"Penerima");validatePo(d.poReference);
                require(d.destination.length()<=200 && d.recipient.length()<=200,"Tujuan dan penerima masing-masing maksimum 200 karakter.");
            } else {
                active(c,"locations",d.location);active(c,"locations",d.destinationLocation);
                require(d.location!=d.destinationLocation,"Rak asal dan tujuan harus berbeda.");
            }
            String prefix=MASUK.equals(d.kind)?"BM-":KELUAR.equals(d.kind)?"BK-":"TR-";
            String reference = prefix + d.date.getYear() + "-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase(Locale.ROOT);
            long id = insert(c, """
                INSERT INTO ws_tasks(reference_no,kind,status,item_id,supplier_id,assigned_to,created_by,
                planned_qty,location_id,transaction_date,unit_price,item_condition,destination,recipient,notes,
                po_reference,destination_location_id)
                VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                """, reference, d.kind, ASSIGNED, d.item, MASUK.equals(d.kind) && d.supplier>0 ? d.supplier : null,
                    d.staff, actor.getId(), d.qty, !KELUAR.equals(d.kind) && d.location>0 ? d.location : null,
                    java.sql.Date.valueOf(d.date), d.price, condition(d.condition), d.destination, d.recipient, d.notes,
                    KELUAR.equals(d.kind)?d.poReference.trim():null,TRANSFER.equals(d.kind)?d.destinationLocation:null);
            if (KELUAR.equals(d.kind)) {
                reserve(c,id,d.item,d.qty,null);
                deductOutbound(c,task(c,id));
            } else if(TRANSFER.equals(d.kind))reserve(c,id,d.item,d.qty,d.location);
            event(c, actor, id, reference, "PENUGASAN", "Ditugaskan ke staf #" + d.staff + "; jumlah rencana " + d.qty + ". " + safe(d.notes)
                    +(KELUAR.equals(d.kind)?" | PO: "+d.poReference.trim()+". Saldo dikurangi dan nomor seri dikunci.":TRANSFER.equals(d.kind)?" | Saldo rak tetap sampai verifikasi Admin; unit transfer dikunci.":""));
            return id;
        });
    }

    public void submitReceipt(User actor, long id, Receipt report, Evidence evidence) throws SQLException {
        transaction(actor, "staff", c -> {
            Task t = task(c, id); assigned(t, actor); require(MASUK.equals(t.kind), "Tugas bukan penerimaan.");
            require(Set.of(ASSIGNED, REJECTED).contains(t.status), "Laporan sudah dikirim atau tugas telah selesai.");
            positive(report.qty); validateDate(report.date); price(report.price); active(c, "locations", report.location);
            int supplier=report.supplier<0?t.supplier:report.supplier;
            if(supplier>0)active(c,"suppliers",supplier);
            text(report.notes, "Keterangan penerimaan"); Objects.requireNonNull(evidence, "Foto bukti wajib dilampirkan.");
            List<String> serials = parseSerials(report.serials);
            boolean required = serialRequired(c, t.item);
            require(!required || serials.size() == report.qty, "Barang UPS wajib memiliki satu nomor seri manual per unit.");
            require(serials.isEmpty() || serials.size() == report.qty, "Jumlah nomor seri harus sama dengan jumlah barang.");
            update(c, "DELETE FROM ws_serials WHERE receipt_task_id=? AND status='PENDING'", id);
            for (String serial : serials) {
                require(scalar(c, "SELECT COUNT(*) FROM ws_serials WHERE serial_no=?", serial) == 0, "Nomor seri sudah terdaftar: " + serial);
                update(c, "INSERT INTO ws_serials(serial_no,item_id,receipt_task_id,status) VALUES (?,?,?,'PENDING')", serial, t.item, id);
            }
            update(c, """
                UPDATE ws_tasks SET actual_qty=?,location_id=?,transaction_date=?,unit_price=?,item_condition=?,
                serial_text=?,report_notes=?,status=?,supplier_id=?,reported_at=CURRENT_TIMESTAMP,review_notes=NULL WHERE id=?
                """, report.qty, report.location, java.sql.Date.valueOf(report.date), report.price, condition(report.condition),
                    String.join("\n", serials), report.notes, PENDING, supplier>0?supplier:null, id);
            saveEvidence(c, actor, id, evidence);
            event(c, actor, id, t.reference, "LAPORAN_PENERIMAAN", "Menunggu persetujuan Admin. Jumlah aktual " + report.qty + ". " + report.notes);
            return null;
        });
    }

    /** Compatibility entry point; all three report types use the same Admin verification boundary. */
    public void reviewReceipt(User actor,long id,boolean approve,String reason) throws SQLException {
        reviewTask(actor,id,approve,reason);
    }

    public void reviewTask(User actor,long id,boolean approve,String reason) throws SQLException {
        reviewTask(actor,id,approve,reason,null);
    }

    public void reviewTask(User actor,long id,boolean approve,String reason,String suppliedPo) throws SQLException {
        transaction(actor,"admin",c -> {
            Task t=task(c,id);
            require(PENDING.equals(t.status),"Hanya laporan Menunggu Verifikasi Admin yang dapat diperiksa.");
            text(reason,"Catatan pemeriksaan");
            if(!TRANSFER.equals(t.kind))require(scalar(c,"SELECT COUNT(*) FROM ws_evidence WHERE task_id=?",id)==1,"Foto bukti belum tersedia.");
            String result=REJECTED;
            if(approve) {
                active(c,"items",t.item);
                if(MASUK.equals(t.kind)) {
                    approveReceipt(c,t,reason);result=APPROVED;
                } else if(KELUAR.equals(t.kind)) {
                    String po=suppliedPo==null?t.poReference:suppliedPo.trim();validatePo(po);
                    require(t.stockDeducted,"Saldo penugasan keluar belum dialokasikan.");
                    validateLockedSerials(c,t.id);
                    update(c,"UPDATE ws_tasks SET po_reference=? WHERE id=?",po,id);
                    update(c,"""
                        INSERT INTO outbound_transactions(nomor_pengeluaran,no_order,tanggal_keluar,tujuan,penerima_requestor,item_id,qty,catatan)
                        VALUES (?,?,(SELECT DATE(reported_at) FROM ws_tasks WHERE id=?),?,?,?,?,?)
                        """,t.reference,po,id,t.destination,t.recipient,t.item,t.plannedQty,safe(t.reportNotes)+" | "+reason);
                    update(c,"UPDATE ws_serials SET status='OUT' WHERE reserved_task_id=? AND status='RESERVED'",id);
                    result=OUT;
                } else if(TRANSFER.equals(t.kind)) {
                    approveTransfer(c,t);result=TRANSFERRED;
                } else throw new IllegalArgumentException("Jenis tugas tidak dikenal.");
            } else if(KELUAR.equals(t.kind))restoreOutbound(c,t);
            else if(TRANSFER.equals(t.kind))releaseReservation(c,t);
            update(c,"UPDATE ws_tasks SET status=?,review_notes=?,reviewed_by=?,reviewed_at=CURRENT_TIMESTAMP,completed_at=? WHERE id=?",
                    result,reason,actor.getId(),approve?new Timestamp(System.currentTimeMillis()):null,id);
            String action=MASUK.equals(t.kind)?"PENERIMAAN":KELUAR.equals(t.kind)?"PENGELUARAN":"TRANSFER";
            event(c,actor,id,t.reference,action+(approve?"_DISETUJUI":"_DITOLAK"),reason+
                    (!approve&&KELUAR.equals(t.kind)?" | Saldo rak asal dikembalikan dan nomor seri tersedia kembali.":""));
            return null;
        });
    }

    private static void approveReceipt(Connection c,Task t,String reason) throws SQLException {
        active(c,"locations",t.location);positive(t.actualQty);assertBalance(c,t.item);
        int supplier=t.supplier;
        if(supplier<=0) {
            supplier=(int)scalar(c,"SELECT id FROM suppliers WHERE kode_supplier='INTERNAL'");
            if(supplier==0)supplier=(int)insert(c,"INSERT INTO suppliers(kode_supplier,nama_supplier,status_aktif) VALUES ('INTERNAL','Internal / pemasok tidak relevan',1)");
        } else active(c,"suppliers",supplier);
        long batch=insert(c,"INSERT INTO ws_batches(item_id,location_id,receipt_ref,received_at,qty) VALUES (?,?,?,?,?)",
                t.item,t.location,t.reference,Timestamp.valueOf(t.date.atStartOfDay()),t.actualQty);
        update(c,"UPDATE ws_serials SET batch_id=?,status='IN_STOCK' WHERE receipt_task_id=? AND status='PENDING'",batch,t.id);
        update(c,"""
            INSERT INTO inbound_transactions(nomor_penerimaan,tanggal_terima,supplier_id,item_id,qty,satuan,
            harga_satuan,no_batch_lot,kondisi_barang,location_id,catatan,status)
            VALUES (?,?,?,?,?,(SELECT satuan FROM items WHERE id=?),?,?,?,?,?,?)
            """,t.reference,java.sql.Date.valueOf(t.date),supplier,t.item,t.actualQty,t.item,t.price,t.reference,
                t.condition,t.location,safe(t.reportNotes)+" | "+reason,APPROVED);
        changeStock(c,t.item,t.location,t.actualQty,"inbound",t.reference);
    }

    /** Staff submits evidence; only Admin may establish the final Sudah Keluar status. */
    public void completeOutbound(User actor,long id,String notes,Evidence evidence) throws SQLException {
        submitOutbound(actor,id,notes,evidence);
    }

    public void submitOutbound(User actor,long id,String notes,Evidence evidence) throws SQLException {
        submitCompletion(actor,id,KELUAR,notes,evidence);
    }

    public void submitTransfer(User actor,long id,String notes,Evidence evidence) throws SQLException {
        submitCompletion(actor,id,TRANSFER,notes,evidence);
    }

    private void submitCompletion(User actor,long id,String kind,String notes,Evidence evidence) throws SQLException {
        transaction(actor,"staff",c -> {
            Task t=task(c,id);assigned(t,actor);
            require(kind.equals(t.kind)&&ASSIGNED.equals(t.status),"Tugas sudah dilaporkan, ditolak, atau selesai.");
            text(notes,"Keterangan pelaksanaan");
            if(KELUAR.equals(kind)) {
                Objects.requireNonNull(evidence,"Foto bukti pengeluaran wajib dilampirkan.");
                require(t.stockDeducted,"Saldo penugasan keluar belum dikurangi.");
            }
            validateLockedSerials(c,id);
            if(evidence!=null)saveEvidence(c,actor,id,evidence);
            update(c,"UPDATE ws_tasks SET status=?,actual_qty=planned_qty,report_notes=?,reported_at=CURRENT_TIMESTAMP WHERE id=?",PENDING,notes,id);
            event(c,actor,id,t.reference,"LAPORAN_"+kind,"Menunggu Verifikasi Admin. "+notes);
            return null;
        });
    }

    private static void deductOutbound(Connection c,Task t) throws SQLException {
        require(!t.stockDeducted,"Saldo tugas ini sudah dikurangi.");assertBalance(c,t.item);
        List<long[]> allocation=picks(c,t.id);
        require(allocation.stream().mapToLong(p->p[2]).sum()==t.plannedQty,"Alokasi FIFO tidak lengkap.");
        for(long[] p:allocation) {
            require(update(c,"UPDATE ws_batches SET qty=qty-?,reserved_qty=reserved_qty-? WHERE id=? AND qty>=? AND reserved_qty>=?",
                    p[2],p[2],p[0],p[2],p[2])==1,"Alokasi stok telah berubah.");
            changeStock(c,t.item,(int)p[1],-(int)p[2],"outbound",t.reference);
        }
        update(c,"UPDATE ws_tasks SET stock_deducted=TRUE WHERE id=?",t.id);
    }

    private static void validateLockedSerials(Connection c,long task) throws SQLException {
        Task t=task(c,task);
        long snapshot=scalar(c,"SELECT COUNT(*) FROM ws_task_serials WHERE task_id=?",task);
        require(!serialRequired(c,t.item)||snapshot==t.plannedQty,"Daftar nomor seri penugasan tidak lengkap.");
        require(snapshot==scalar(c,"SELECT COUNT(*) FROM ws_serials WHERE reserved_task_id=? AND status='RESERVED'",task),"Jumlah nomor seri terkunci tidak sesuai rincian penugasan.");
        require(scalar(c,"""
            SELECT COUNT(*) FROM ws_task_serials h LEFT JOIN ws_serials s ON s.serial_no=h.serial_no
            WHERE h.task_id=? AND (s.serial_no IS NULL OR s.reserved_task_id IS NULL OR s.reserved_task_id<>?
            OR s.status<>'RESERVED' OR s.batch_id IS NULL OR s.batch_id<>h.batch_id)
            """,task,task)==0,"Nomor seri penugasan telah berubah. Periksa data sebelum melanjutkan.");
    }

    private static void restoreOutbound(Connection c,Task t) throws SQLException {
        require(t.stockDeducted,"Saldo tugas sudah dikembalikan.");assertBalance(c,t.item);validateLockedSerials(c,t.id);
        for(long[] p:picks(c,t.id)) {
            update(c,"UPDATE ws_batches SET qty=qty+? WHERE id=?",p[2],p[0]);
            changeStock(c,t.item,(int)p[1],(int)p[2],"outbound",t.reference+"-RET");
        }
        update(c,"UPDATE ws_serials SET status='IN_STOCK',reserved_task_id=NULL WHERE reserved_task_id=? AND status='RESERVED'",t.id);
        update(c,"UPDATE ws_tasks SET stock_deducted=FALSE WHERE id=?",t.id);
    }

    private static void releaseReservation(Connection c,Task t) throws SQLException {
        for(long[] p:picks(c,t.id))require(update(c,"UPDATE ws_batches SET reserved_qty=reserved_qty-? WHERE id=? AND reserved_qty>=?",p[2],p[0],p[2])==1,"Alokasi tugas sudah berubah.");
        update(c,"UPDATE ws_serials SET status='IN_STOCK',reserved_task_id=NULL WHERE reserved_task_id=? AND status='RESERVED'",t.id);
    }

    private static void approveTransfer(Connection c,Task t) throws SQLException {
        active(c,"locations",t.location);active(c,"locations",t.destinationLocation);assertBalance(c,t.item);validateLockedSerials(c,t.id);
        require(t.location!=t.destinationLocation,"Rak asal dan tujuan harus berbeda.");
        List<long[]> allocation=picks(c,t.id);
        require(allocation.stream().mapToLong(p->p[2]).sum()==t.plannedQty,"Alokasi transfer tidak lengkap.");
        for(long[] p:allocation) {
            require(p[1]==t.location,"Rak asal alokasi transfer tidak sesuai.");
            long next=insert(c,"""
                INSERT INTO ws_batches(item_id,location_id,receipt_ref,received_at,qty,legacy_opening)
                SELECT item_id,?,receipt_ref,received_at,?,legacy_opening FROM ws_batches WHERE id=?
                """,t.destinationLocation,p[2],p[0]);
            require(update(c,"UPDATE ws_batches SET qty=qty-?,reserved_qty=reserved_qty-? WHERE id=? AND qty>=? AND reserved_qty>=?",
                    p[2],p[2],p[0],p[2],p[2])==1,"Stok rak asal tidak mencukupi.");
            update(c,"UPDATE ws_serials SET batch_id=?,status='IN_STOCK',reserved_task_id=NULL WHERE batch_id=? AND reserved_task_id=? AND status='RESERVED'",next,p[0],t.id);
        }
        changeStock(c,t.item,t.location,-t.plannedQty,"transfer",t.reference);
        changeStock(c,t.item,t.destinationLocation,t.plannedQty,"transfer",t.reference);
        update(c,"INSERT INTO transfer_transactions(nomor_transfer,item_id,location_from_id,location_to_id,qty,catatan) VALUES (?,?,?,?,?,?)",
                t.reference,t.item,t.location,t.destinationLocation,t.plannedQty,t.reportNotes);
    }

    public void cancel(User actor,long id,String reason) throws SQLException {
        transaction(actor,"admin",c -> {
            Task t=task(c,id);text(reason,"Alasan pembatalan");
            require(Set.of(ASSIGNED,PENDING).contains(t.status)||(MASUK.equals(t.kind)&&REJECTED.equals(t.status)),"Transaksi sudah selesai atau saldo sudah dikembalikan.");
            if(KELUAR.equals(t.kind))restoreOutbound(c,t);
            else if(TRANSFER.equals(t.kind))releaseReservation(c,t);
            else update(c,"DELETE FROM ws_serials WHERE receipt_task_id=? AND status='PENDING'",id);
            update(c,"UPDATE ws_tasks SET status=?,review_notes=? WHERE id=?",CANCELLED,reason,id);
            event(c,actor,id,t.reference,CANCELLED,reason);return null;
        });
    }

    /** Direct transfers are intentionally closed; the active UI creates and verifies assignments. */
    public String transfer(User actor,int item,int from,int to,int qty,String notes) throws SQLException {
        throw new SQLException("Transfer harus dibuat sebagai penugasan oleh Admin, dilaporkan staf, lalu diverifikasi Admin melalui menu Transfer Barang.");
    }

    /** Opening stock UPS serials are entered manually before any outbound allocation. */
    public void registerOpeningSerials(User actor, long batch, String text, String reason) throws SQLException {
        transaction(actor, "admin", c -> {
            text(reason, "Catatan registrasi seri saldo awal");
            int item = (int)scalar(c, "SELECT item_id FROM ws_batches WHERE id=? AND legacy_opening=TRUE", batch);
            require(item > 0, "Pilih batch saldo awal.");
            int qty = (int)scalar(c, "SELECT qty FROM ws_batches WHERE id=?", batch);
            require(scalar(c, "SELECT reserved_qty FROM ws_batches WHERE id=?", batch) == 0, "Batch sedang dialokasikan.");
            require(scalar(c, "SELECT COUNT(*) FROM ws_serials WHERE batch_id=?", batch) == 0, "Nomor seri batch ini sudah didaftarkan.");
            List<String> serials = parseSerials(text); require(serials.size() == qty, "Masukkan satu seri untuk setiap unit saldo batch (" + qty + ").");
            for (String serial : serials) {
                require(scalar(c, "SELECT COUNT(*) FROM ws_serials WHERE serial_no=?", serial) == 0, "Nomor seri sudah terdaftar: " + serial);
                update(c, "INSERT INTO ws_serials(serial_no,item_id,receipt_task_id,batch_id,status) VALUES (?,?,0,?,'IN_STOCK')", serial, item, batch);
            }
            event(c, actor, null, "SALDO-AWAL", "REGISTRASI_SERI", "Batch #" + batch + "; " + reason);
            return null;
        });
    }

    public void deactivateItem(User actor, int id, String reason) throws SQLException {
        transaction(actor, "admin", c -> {
            text(reason, "Alasan penghapusan barang"); active(c, "items", id);
            require(scalar(c, "SELECT COALESCE(SUM(stok_terkini),0) FROM inventory WHERE item_id=?", id) == 0, "Barang masih memiliki stok.");
            require(scalar(c, "SELECT COUNT(*) FROM ws_tasks WHERE item_id=? AND "+ACTIVE_TASK, id) == 0, "Barang masih memiliki tugas aktif.");
            update(c, "UPDATE items SET status_aktif=0 WHERE id=?", id);
            event(c, actor, null, "ITEM-" + id, "HAPUS_BARANG", reason);
            return null;
        });
    }

    public void deactivateMaster(User actor, String type, int id, String reason) throws SQLException {
        require(Set.of("suppliers","locations","users").contains(type),"Jenis master tidak valid.");
        transaction(actor,"admin",c -> {
            text(reason,"Alasan penghapusan");
            if("users".equals(type)) {
                require(id!=actor.getId(),"Akun yang sedang digunakan tidak dapat dihapus.");
                require(scalar(c,"SELECT COUNT(*) FROM users WHERE id=?",id)==1,"Pengguna tidak ditemukan.");
                require(scalar(c,"SELECT COUNT(*) FROM ws_tasks WHERE assigned_to=? AND "+ACTIVE_TASK,id)==0,"Pengguna masih memiliki tugas aktif.");
                require(scalar(c,"SELECT COUNT(*) FROM ws_disabled_users WHERE user_id=?",id)==0,"Pengguna sudah dinonaktifkan.");
                update(c,"INSERT INTO ws_disabled_users(user_id,reason,disabled_by) VALUES (?,?,?)",id,reason,actor.getId());
            } else {
                active(c,type,id);
                if("locations".equals(type)) {
                    require(scalar(c,"SELECT COALESCE(SUM(stok_terkini),0) FROM inventory WHERE location_id=?",id)==0,"Rak masih berisi stok.");
                    require(scalar(c,"SELECT COUNT(*) FROM ws_tasks WHERE (location_id=? OR destination_location_id=? OR id IN (SELECT p.task_id FROM ws_picks p JOIN ws_batches b ON b.id=p.batch_id WHERE b.location_id=?)) AND "+ACTIVE_TASK,id,id,id)==0,"Rak masih digunakan pada tugas aktif.");
                } else require(scalar(c,"SELECT COUNT(*) FROM ws_tasks WHERE supplier_id=? AND "+ACTIVE_TASK,id)==0,"Pemasok masih digunakan pada tugas aktif.");
                update(c,"UPDATE "+type+" SET status_aktif=0 WHERE id=?",id);
            }
            event(c,actor,null,type.toUpperCase(Locale.ROOT)+"-"+id,"HAPUS_MASTER",reason);
            return null;
        });
    }

    private static void reserve(Connection c, long task, int item, int qty, Integer location) throws SQLException {
        for (FifoAllocation pick : fifoPlan(c, item, qty,location)) {
            update(c, "INSERT INTO ws_picks(task_id,batch_id,qty) VALUES (?,?,?)", task, pick.batchId, pick.qty);
            update(c, "UPDATE ws_batches SET reserved_qty=reserved_qty+? WHERE id=?", pick.qty, pick.batchId);
            for (String serial : pick.serials) {
                update(c, "UPDATE ws_serials SET status='RESERVED',reserved_task_id=? WHERE serial_no=?", task, serial);
                update(c,"INSERT INTO ws_task_serials(task_id,batch_id,serial_no) VALUES (?,?,?)",task,pick.batchId,serial);
            }
        }
    }

    /** Preview and committed reservations share the same FIFO rules. Preview reserves nothing. */
    public List<FifoAllocation> previewOutbound(User actor, int item, int qty) throws SQLException {
        return transaction(actor, "admin", c -> {
            active(c, "items", item);
            return fifoPlan(c, item, qty);
        });
    }
    public List<FifoAllocation> previewTransfer(User actor,int item,int location,int qty) throws SQLException {
        return transaction(actor,"admin",c -> {
            active(c,"items",item);active(c,"locations",location);
            return fifoPlan(c,item,qty,location);
        });
    }

    private static List<FifoAllocation> fifoPlan(Connection c, int item, int qty) throws SQLException {
        return fifoPlan(c,item,qty,null);
    }
    private static List<FifoAllocation> fifoPlan(Connection c, int item, int qty,Integer location) throws SQLException {
        positive(qty);
        assertBalance(c, item);
        List<long[]> batches = available(c, item, location);
        require(batches.stream().mapToLong(b -> b[1]).sum() >= qty, "Stok bebas tidak cukup (stok tugas lain sudah dialokasikan).");
        boolean required = serialRequired(c, item);
        List<FifoAllocation> result = new ArrayList<>();
        int remaining = qty;
        for (long[] b : batches) {
            int n = Math.min(remaining, (int)b[1]); if (n == 0) break;
            List<String> serials = strings(c, "SELECT serial_no FROM ws_serials WHERE batch_id=? AND status='IN_STOCK' ORDER BY serial_no", b[0]);
            // Prevent partial serial coverage for a batch, even for non-UPS items with optional serials.
            require(!required || serials.size() == b[1], "Lengkapi nomor seri manual saldo awal UPS pada menu Pemantauan sebelum membuat tugas keluar.");
            require(serials.isEmpty() || serials.size() == b[1], "Jumlah seri batch tidak sesuai stok bebas.");
            result.add(allocation(c, b[0], n, serials.subList(0, Math.min(n, serials.size()))));
            remaining -= n;
        }
        return List.copyOf(result);
    }

    private static FifoAllocation allocation(Connection c, long batch, int qty, List<String> serials) throws SQLException {
        try (PreparedStatement p = prepared(c, "SELECT l.kode_lokasi,b.receipt_ref,b.received_at,b.legacy_opening FROM ws_batches b JOIN locations l ON l.id=b.location_id WHERE b.id=?", batch);
                ResultSet r = p.executeQuery()) {
            require(r.next(), "Batch FIFO tidak ditemukan.");
            return new FifoAllocation(batch, r.getString(1), r.getString(2), r.getDate(3).toLocalDate(), r.getBoolean(4), qty, serials);
        }
    }

    public List<FifoAllocation> outboundAllocation(User actor, long taskId) throws SQLException {
        initialize();
        try (Connection c = connections.open()) {
            canReadTask(c, actor, taskId);
            List<FifoAllocation> result = new ArrayList<>();
            for (long[] pick : picks(c, taskId)) {
                List<String> serials = strings(c, "SELECT serial_no FROM ws_task_serials WHERE task_id=? AND batch_id=? ORDER BY serial_no", taskId, pick[0]);
                result.add(allocation(c, pick[0], (int)pick[2], serials));
            }
            return List.copyOf(result);
        }
    }

    private static List<long[]> available(Connection c, int item, Integer location) throws SQLException {
        // Receipt identity survives rack transfers; a new transfer batch ID must not reset FIFO priority.
        String sql = "SELECT b.id,b.qty-b.reserved_qty FROM ws_batches b LEFT JOIN ws_tasks receipt ON receipt.reference_no=b.receipt_ref "
                + "WHERE b.item_id=? AND b.qty>b.reserved_qty"
                + (location == null ? "" : " AND b.location_id=?") + " ORDER BY " + FIFO_ORDER;
        List<long[]> result = new ArrayList<>();
        try (PreparedStatement p = prepared(c, sql, location == null ? new Object[]{item} : new Object[]{item,location}); ResultSet r = p.executeQuery()) {
            while (r.next()) result.add(new long[]{r.getLong(1),r.getLong(2)});
        }
        return result;
    }
    private static List<long[]> picks(Connection c, long task) throws SQLException {
        List<long[]> result = new ArrayList<>();
        try (PreparedStatement p = prepared(c, "SELECT b.id,b.location_id,p.qty FROM ws_picks p JOIN ws_batches b ON b.id=p.batch_id LEFT JOIN ws_tasks receipt ON receipt.reference_no=b.receipt_ref WHERE p.task_id=? ORDER BY " + FIFO_ORDER, task); ResultSet r = p.executeQuery()) {
            while(r.next()) result.add(new long[]{r.getLong(1),r.getLong(2),r.getLong(3)});
        }
        return result;
    }

    private static void assertBalance(Connection c, int item) throws SQLException {
        require(scalar(c, """
            SELECT COUNT(*) FROM inventory v WHERE v.item_id=? AND v.stok_terkini <>
            (SELECT COALESCE(SUM(b.qty),0) FROM ws_batches b WHERE b.item_id=v.item_id AND b.location_id=v.location_id)
            """, item) == 0, "Saldo berubah di luar alur baru; periksa sinkronisasi data sebelum melanjutkan.");
        require(scalar(c, """
            SELECT COUNT(*) FROM ws_batches b WHERE b.item_id=? AND
            (b.qty<0 OR b.reserved_qty<0 OR b.reserved_qty>b.qty OR NOT EXISTS
            (SELECT 1 FROM inventory v WHERE v.item_id=b.item_id AND v.location_id=b.location_id))
            """, item) == 0, "Saldo batch tidak konsisten.");
    }

    private static void changeStock(Connection c, int item, int location, int delta, String kind, String reference) throws SQLException {
        int before = (int)scalar(c, "SELECT COALESCE(SUM(stok_terkini),0) FROM inventory WHERE item_id=? AND location_id=?", item, location);
        int after = Math.addExact(before, delta); require(after >= 0, "Saldo stok tidak mencukupi.");
        int n = update(c, "UPDATE inventory SET stok_terkini=?,updated_at=CURRENT_TIMESTAMP WHERE item_id=? AND location_id=?", after, item, location);
        if (n == 0) update(c, "INSERT INTO inventory(item_id,location_id,stok_terkini) VALUES (?,?,?)", item, location, after);
        update(c, "INSERT INTO stock_history(jenis_transaksi,nomor_referensi,item_id,location_id,qty,stock_sebelum,stock_sesudah) VALUES (?,?,?,?,?,?,?)",
                kind, reference, item, location, Math.abs(delta), before, after);
    }

    private static void saveEvidence(Connection c, User actor, long id, Evidence evidence) throws SQLException {
        update(c, "DELETE FROM ws_evidence WHERE task_id=?", id);
        update(c, "INSERT INTO ws_evidence(task_id,file_name,file_data,uploaded_by) VALUES (?,?,?,?)", id, evidence.name, evidence.data, actor.getId());
    }
    private static void event(Connection c, User actor, Long task, String reference, String action, String detail) throws SQLException {
        update(c, "INSERT INTO ws_events(task_id,reference_no,actor_id,action,detail) VALUES (?,?,?,?,?)", task, reference, actor.getId(), action, detail);
    }
    private static void assigned(Task task, User actor) { require(task.staff == actor.getId(), "Tugas ini diberikan kepada staf lain."); }
    private static boolean serialRequired(Connection c, int item) throws SQLException {
        String value = string(c, "SELECT CONCAT(nama_item,' ',kategori) FROM items WHERE id=?", item);
        return value != null && value.toUpperCase(Locale.ROOT).matches("(?s).*\\bUPS\\b.*");
    }
    public static List<String> parseSerials(String value) {
        if (value == null || value.isBlank()) return List.of();
        List<String> result = new ArrayList<>(); Set<String> seen = new HashSet<>();
        for (String s : value.split("[,;\\r\\n]+")) {
            String serial = s.trim().toUpperCase(Locale.ROOT);
            if (serial.isEmpty()) continue;
            require(serial.matches("[A-Z0-9][A-Z0-9._/-]{0,119}"), "Nomor seri hanya boleh berisi huruf, angka, titik, garis miring, garis bawah atau tanda minus.");
            require(seen.add(serial), "Nomor seri duplikat dalam isian: " + serial); result.add(serial);
        }
        return result;
    }
    private static void active(Connection c, String table, int id) throws SQLException {
        // table is supplied by private call sites only.
        require(scalar(c, "SELECT COUNT(*) FROM " + table + " WHERE id=? AND status_aktif=1", id) == 1, "Pilih data master aktif (" + table + ").");
    }
    private static void positive(int qty) { require(qty > 0, "Jumlah harus lebih dari nol."); }
    private static void validatePo(String po) {
        text(po,"Referensi PO");require(po.trim().length()<=50,"Referensi PO maksimum 50 karakter sesuai database transaksi.");
        require(!po.trim().matches("(?s).*[\\p{Cntrl}].*"),"Referensi PO harus berupa satu baris teks.");
    }
    private static void validateDate(LocalDate date) { require(date != null && !date.isAfter(LocalDate.now(java.time.ZoneId.of("Asia/Jakarta"))), "Tanggal wajib diisi dan tidak boleh di masa depan."); }
    private static void price(BigDecimal price) { require(price != null && price.signum() >= 0 && price.scale() <= 2 && price.precision() <= 18, "Harga harus berupa angka positif/nol, maksimum dua desimal."); }
    private static String condition(String value) { require(Set.of("Baik","Cacat","Rusak").contains(value), "Pilih kondisi barang."); return value; }
    private static void text(String value, String field) { require(value != null && !value.isBlank(), field + " wajib diisi."); }
    private static String safe(String value) { return value == null ? "" : value; }
    private static void require(boolean yes, String message) { if (!yes) throw new IllegalArgumentException(message); }
    private static SQLException sqlException(Exception ex) { return ex instanceof SQLException s ? s : new SQLException(ex.getMessage(), ex); }
    private static boolean duplicate(SQLException e) { return e.getErrorCode() == 1062 || "23505".equals(e.getSQLState()); }

    private static PreparedStatement prepared(Connection c, String sql, Object... args) throws SQLException {
        PreparedStatement p = c.prepareStatement(sql);
        try { for (int i=0;i<args.length;i++) p.setObject(i+1,args[i]); return p; }
        catch(SQLException ex) { p.close(); throw ex; }
    }
    private static int update(Connection c, String sql, Object... args) throws SQLException {
        try (PreparedStatement p = prepared(c, sql, args)) { return p.executeUpdate(); }
    }
    private static long insert(Connection c, String sql, Object... args) throws SQLException {
        try (PreparedStatement p = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            for (int i=0;i<args.length;i++) p.setObject(i+1,args[i]); p.executeUpdate();
            try (ResultSet r = p.getGeneratedKeys()) { if (r.next()) return r.getLong(1); }
            throw new SQLException("ID transaksi tidak tersedia.");
        }
    }
    private static long scalar(Connection c, String sql, Object... args) throws SQLException {
        try (PreparedStatement p = prepared(c, sql, args); ResultSet r = p.executeQuery()) { return r.next() ? r.getLong(1) : 0; }
    }
    private static String string(Connection c, String sql, Object... args) throws SQLException {
        try (PreparedStatement p = prepared(c, sql, args); ResultSet r = p.executeQuery()) { return r.next() ? r.getString(1) : null; }
    }
    private static List<String> strings(Connection c, String sql, Object... args) throws SQLException {
        List<String> list = new ArrayList<>();
        try (PreparedStatement p = prepared(c, sql, args); ResultSet r = p.executeQuery()) { while(r.next()) list.add(r.getString(1)); }
        return list;
    }
    private static List<Choice> choices(Connection c, String sql) throws SQLException {
        List<Choice> result = new ArrayList<>();
        try (PreparedStatement p = c.prepareStatement(sql); ResultSet r = p.executeQuery()) { while(r.next()) result.add(new Choice(r.getInt(1),r.getString(2))); }
        return result;
    }

    private static final String TASK_SELECT = "SELECT t.*,i.nama_item,u.nama_lengkap AS staff_name FROM ws_tasks t JOIN items i ON i.id=t.item_id JOIN users u ON u.id=t.assigned_to ";
    private static Task task(Connection c, long id) throws SQLException {
        try (PreparedStatement p = prepared(c, TASK_SELECT + "WHERE t.id=?", id); ResultSet r = p.executeQuery()) {
            require(r.next(), "Tugas tidak ditemukan."); return mapTask(r);
        }
    }
    private static Task mapTask(ResultSet r) throws SQLException {
        return new Task(r.getLong("id"), r.getString("reference_no"), r.getString("kind"),r.getString("status"),
                r.getInt("item_id"),r.getInt("supplier_id"),r.getInt("assigned_to"),r.getInt("created_by"),r.getInt("planned_qty"),
                (Integer)r.getObject("actual_qty"),r.getInt("location_id"),r.getDate("transaction_date").toLocalDate(),
                r.getBigDecimal("unit_price"),r.getString("item_condition"),r.getString("destination"),r.getString("recipient"),
                r.getString("notes"),r.getString("report_notes"),r.getString("review_notes"),r.getString("serial_text"),
                r.getString("nama_item"),r.getString("staff_name"),r.getString("created_at"),r.getString("reported_at"),r.getString("completed_at"),
                r.getString("po_reference"),r.getInt("destination_location_id"),r.getBoolean("stock_deducted"));
    }

    /** Non-sensitive change marker committed with stock and task operations. */
    public long lastEventId() throws SQLException {
        initialize();
        try (Connection connection = connections.open();
             PreparedStatement statement = connection.prepareStatement("SELECT MAX(id) FROM ws_events");
             ResultSet rows = statement.executeQuery()) {
            return rows.next() ? rows.getLong(1) : 0L;
        }
    }

    public List<Task> tasks(User actor, String kind, String status, String keyword) throws SQLException {
        initialize();
        try (Connection c = connections.open()) {
            authorize(c, actor, "admin,staff,manager");
            String role = string(c, "SELECT LOWER(role) FROM users WHERE id=?", actor.getId());
            String sql = TASK_SELECT + "WHERE t.kind=?"; List<Object> args = new ArrayList<>(); args.add(kind);
            if ("staff".equals(role)) { sql += " AND t.assigned_to=?"; args.add(actor.getId()); }
            if (status != null && !status.isBlank()) { sql += " AND t.status=?"; args.add(status); }
            sql += " AND (t.reference_no LIKE ? OR i.nama_item LIKE ? OR u.nama_lengkap LIKE ? OR CAST(t.transaction_date AS CHAR) LIKE ?) ORDER BY t.id DESC";
            for(int i=0;i<4;i++) args.add("%" + safe(keyword).trim() + "%");
            List<Task> result = new ArrayList<>();
            try (PreparedStatement p = prepared(c, sql, args.toArray()); ResultSet r = p.executeQuery()) { while(r.next()) result.add(mapTask(r)); }
            return result;
        }
    }

    private static void canReadTask(Connection c, User actor, long id) throws SQLException {
        authorize(c, actor, "admin,staff,manager"); Task t = task(c,id);
        if ("staff".equalsIgnoreCase(string(c,"SELECT role FROM users WHERE id=?",actor.getId()))) {
            if(t.staff()!=actor.getId())throw new SQLException("Tugas ini diberikan kepada staf lain.");
        }
    }
    public String details(User actor, long id) throws SQLException {
        initialize();
        try (Connection c = connections.open()) {
            canReadTask(c,actor,id); Task t = task(c,id);
            StringBuilder text = new StringBuilder("No: " + t.reference + " | " + t.status + "\nPenugasan: " + t.createdAt
                    + " | Laporan: " + safe(t.reportedAt) + " | Keluar: " + safe(t.completedAt)
                    + "\nRencana: " + t.plannedQty + " | Aktual: " + t.actualQty + "\nInstruksi Admin: " + safe(t.notes)
                    + "\nLaporan staf: " + safe(t.reportNotes) + "\nPemeriksaan: " + safe(t.reviewNotes) + "\nSeri penerimaan: " + safe(t.serials) + "\n");
            try (PreparedStatement p = prepared(c,"SELECT l.kode_lokasi,b.receipt_ref,b.received_at,p.qty,b.legacy_opening FROM ws_picks p JOIN ws_batches b ON b.id=p.batch_id JOIN locations l ON l.id=b.location_id LEFT JOIN ws_tasks receipt ON receipt.reference_no=b.receipt_ref WHERE p.task_id=? ORDER BY " + FIFO_ORDER,id); ResultSet r=p.executeQuery()) {
                while(r.next()) text.append("FIFO: rak ").append(r.getString(1)).append(" | batch ").append(r.getString(2))
                        .append(" | ").append(r.getBoolean(5) ? "SALDO AWAL (tanggal unit tidak diketahui)" : r.getString(3))
                        .append(" | ambil ").append(r.getInt(4)).append("\n");
            }
            text.append("Referensi PO: ").append(safe(t.poReference)).append("\n");
            if(TRANSFER.equals(t.kind))text.append("Transfer: ").append(string(c,"SELECT kode_lokasi FROM locations WHERE id=?",t.location))
                    .append(" -> ").append(string(c,"SELECT kode_lokasi FROM locations WHERE id=?",t.destinationLocation)).append("\n");
            if(KELUAR.equals(t.kind))text.append("Saldo keluar: ").append(t.stockDeducted?"sudah dikurangi saat penugasan":"belum dikurangi / sudah dikembalikan").append("\n");
            text.append("Seri penugasan: ").append(String.join(", ",strings(c,"SELECT serial_no FROM ws_task_serials WHERE task_id=? ORDER BY serial_no",id))).append("\n");
            try(PreparedStatement p=prepared(c,"SELECT e.created_at,u.nama_lengkap,e.action,e.detail FROM ws_events e JOIN users u ON u.id=e.actor_id WHERE task_id=? ORDER BY e.id",id);ResultSet r=p.executeQuery()) {
                while(r.next()) text.append(r.getString(1)).append(" | ").append(r.getString(2)).append(" | ").append(r.getString(3)).append(" | ").append(r.getString(4)).append("\n");
            }
            return text.toString();
        }
    }
    public Evidence evidence(User actor, long id) throws SQLException {
        initialize();
        try(Connection c=connections.open()) {
            canReadTask(c,actor,id);
            try(PreparedStatement p=prepared(c,"SELECT file_name,file_data FROM ws_evidence WHERE task_id=?",id);ResultSet r=p.executeQuery()) {
                require(r.next(),"Belum ada foto bukti pada tugas ini."); return new Evidence(r.getString(1),r.getBytes(2));
            }
        }
    }

    public Report report(User actor, String type, LocalDate from, LocalDate to, String keyword) throws SQLException {
        initialize(); require(from!=null && to!=null && !from.isAfter(to),"Rentang tanggal tidak valid.");
        try(Connection c=connections.open()) {
            authorize(c,actor,"admin,staff,manager");
            String sql; String[] columns; List<Object> args=new ArrayList<>();
            switch(type) {
                case "Stok per rak" -> { columns=new String[]{"Barang","Rak","Saldo tercatat","Dikunci untuk transfer","Bebas dialokasikan","Menunggu pengeluaran"};
                    sql="SELECT i.nama_item,l.kode_lokasi,v.stok_terkini,COALESCE((SELECT SUM(reserved_qty) FROM ws_batches b WHERE b.item_id=v.item_id AND b.location_id=v.location_id),0),v.stok_terkini-COALESCE((SELECT SUM(reserved_qty) FROM ws_batches b WHERE b.item_id=v.item_id AND b.location_id=v.location_id),0),COALESCE((SELECT SUM(p.qty) FROM ws_picks p JOIN ws_batches b ON b.id=p.batch_id JOIN ws_tasks t ON t.id=p.task_id WHERE b.item_id=v.item_id AND b.location_id=v.location_id AND t.kind='KELUAR' AND t.stock_deducted=TRUE AND t.status IN ('"+ASSIGNED+"','"+PENDING+"')),0) FROM inventory v JOIN items i ON i.id=v.item_id JOIN locations l ON l.id=v.location_id WHERE i.nama_item LIKE ? ORDER BY i.nama_item,l.kode_lokasi"; args.add("%"+safe(keyword)+"%"); }
                case "Status barang keluar", "Status penugasan" -> {
                    columns=new String[]{"Referensi","Jenis","PO","Tanggal","Barang","Jumlah","Staf","Status","Selesai"};
                    sql="SELECT t.reference_no,t.kind,t.po_reference,t.transaction_date,i.nama_item,t.planned_qty,u.nama_lengkap,t.status,t.completed_at FROM ws_tasks t JOIN items i ON i.id=t.item_id JOIN users u ON u.id=t.assigned_to WHERE t.transaction_date>=? AND t.transaction_date<=?";
                    args.add(java.sql.Date.valueOf(from));args.add(java.sql.Date.valueOf(to));
                    if("Status barang keluar".equals(type)){sql+=" AND t.kind=?";args.add(KELUAR);}
                    if("staff".equalsIgnoreCase(string(c,"SELECT role FROM users WHERE id=?",actor.getId()))){sql+=" AND t.assigned_to=?";args.add(actor.getId());}
                    sql+=" AND (t.reference_no LIKE ? OR i.nama_item LIKE ? OR t.po_reference LIKE ?) ORDER BY t.id DESC";
                    for(int i=0;i<3;i++)args.add("%"+safe(keyword)+"%");
                }
                case "Batch FIFO" -> { columns=new String[]{"ID batch","Barang","Rak","Referensi masuk","Tanggal masuk (saldo awal: tidak diketahui)","Stok","Dialokasikan","Saldo awal"};
                    sql="SELECT b.id,i.nama_item,l.kode_lokasi,b.receipt_ref,b.received_at,b.qty,b.reserved_qty,b.legacy_opening FROM ws_batches b JOIN items i ON i.id=b.item_id JOIN locations l ON l.id=b.location_id WHERE b.qty>0 AND i.nama_item LIKE ? ORDER BY b.received_at,b.id"; args.add("%"+safe(keyword)+"%"); }
                case "Nomor seri" -> { columns=new String[]{"Nomor seri","Barang","Rak","Status","Tugas masuk","Tugas keluar"};
                    sql="SELECT s.serial_no,i.nama_item,l.kode_lokasi,s.status,s.receipt_task_id,s.reserved_task_id FROM ws_serials s JOIN items i ON i.id=s.item_id LEFT JOIN ws_batches b ON b.id=s.batch_id LEFT JOIN locations l ON l.id=b.location_id WHERE (s.serial_no LIKE ? OR i.nama_item LIKE ?) ORDER BY s.serial_no"; args.add("%"+safe(keyword)+"%");args.add("%"+safe(keyword)+"%"); }
                case "Riwayat stok" -> { columns=new String[]{"Waktu","Jenis","Referensi","Barang","Rak","Jumlah","Sebelum","Sesudah"};
                    sql="SELECT h.waktu_transaksi,h.jenis_transaksi,h.nomor_referensi,i.nama_item,l.kode_lokasi,h.qty,h.stock_sebelum,h.stock_sesudah FROM stock_history h JOIN items i ON i.id=h.item_id JOIN locations l ON l.id=h.location_id WHERE h.waktu_transaksi>=? AND h.waktu_transaksi<? AND (i.nama_item LIKE ? OR h.nomor_referensi LIKE ?) ORDER BY h.waktu_transaksi DESC,h.id DESC";
                    args.add(Timestamp.valueOf(from.atStartOfDay()));args.add(Timestamp.valueOf(to.plusDays(1).atStartOfDay()));args.add("%"+safe(keyword)+"%");args.add("%"+safe(keyword)+"%"); }
                default -> { columns=new String[]{"Waktu","Referensi","Pengguna","Aktivitas","Detail"};
                    sql="SELECT e.created_at,e.reference_no,u.nama_lengkap,e.action,e.detail FROM ws_events e JOIN users u ON u.id=e.actor_id WHERE e.created_at>=? AND e.created_at<? AND (e.reference_no LIKE ? OR e.detail LIKE ?) ORDER BY e.id DESC";
                    args.add(Timestamp.valueOf(from.atStartOfDay()));args.add(Timestamp.valueOf(to.plusDays(1).atStartOfDay()));args.add("%"+safe(keyword)+"%");args.add("%"+safe(keyword)+"%"); }
            }
            List<Object[]> rows=new ArrayList<>();
            try(PreparedStatement p=prepared(c,sql,args.toArray());ResultSet r=p.executeQuery()) {
                while(r.next()) { Object[] row=new Object[columns.length];for(int i=0;i<row.length;i++)row[i]=r.getObject(i+1);rows.add(row); }
            }
            return new Report(columns,rows);
        }
    }
}
