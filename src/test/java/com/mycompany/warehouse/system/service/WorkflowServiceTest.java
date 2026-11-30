package com.mycompany.warehouse.system.service;

import com.mycompany.warehouse.system.model.User;
import com.mycompany.warehouse.system.service.WorkflowService.*;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.sql.*;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.*;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;
import static com.mycompany.warehouse.system.service.WorkflowService.*;

/** Real JDBC transactions against an isolated MySQL-mode database, never the live warehouse. */
class WorkflowServiceTest {
    private String url;
    private WorkflowService service;
    private final User admin=new User(1,"admin","","Admin","admin");
    private final User staff=new User(2,"staff","","Staf","staff");
    private final User other=new User(3,"other","","Staf lain","staff");
    private final User manager=new User(4,"manager","","Manager","manager");
    private final LocalDate day=LocalDate.of(2025,10,1);
    private Evidence proof;

    @BeforeEach void setup() throws Exception {
        url="jdbc:h2:mem:"+UUID.randomUUID()+";MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=10000";
        try(var in=getClass().getResourceAsStream("/legacy-schema.sql")) {
            for(String sql:new String(in.readAllBytes(),StandardCharsets.UTF_8).split(";"))if(!sql.isBlank())execute(sql);
        }
        execute("INSERT INTO users(id,username,password_hash,nama_lengkap,role) VALUES (1,'admin','x','Admin','admin'),(2,'staff','x','Staf','staff'),(3,'other','x','Lain','staff'),(4,'manager','x','Manager','manager')");
        execute("INSERT INTO items(id,kode_item,nama_item,kategori,satuan) VALUES (1,'UPS','UPS 1000 VA','UPS','unit'),(2,'KBL','Kabel','Aksesoris','pcs')");
        execute("INSERT INTO suppliers(id,kode_supplier,nama_supplier) VALUES (1,'S1','Pemasok')");
        execute("INSERT INTO locations(id,kode_lokasi,zona,rak,level_rak) VALUES (1,'RAK-A','A','1','1'),(2,'RAK-B','B','1','1'),(3,'RAK-C','C','1','1')");
        service=new WorkflowService(() -> DriverManager.getConnection(url));
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();ImageIO.write(new BufferedImage(2,2,BufferedImage.TYPE_INT_RGB),"png",bytes);
        proof=new Evidence("bukti.png",bytes.toByteArray());
        service.initialize();
    }
    private void execute(String sql) throws SQLException {try(Connection c=DriverManager.getConnection(url);Statement s=c.createStatement()){s.execute(sql);}}
    private long number(String sql) throws SQLException {try(Connection c=DriverManager.getConnection(url);Statement s=c.createStatement();ResultSet r=s.executeQuery(sql)){r.next();return r.getLong(1);}}
    private long incoming(int item,int qty,int location,LocalDate date) throws Exception {
        return service.create(admin,new Draft(MASUK,item,1,2,qty,location,date,BigDecimal.ZERO,"Baik","","","Terima dan periksa"));
    }
    private long outgoing(int item,int qty) throws Exception {
        return service.create(admin,new Draft(KELUAR,item,0,2,qty,0,day,BigDecimal.ZERO,"Baik","Kantor","Budi","Ambil FIFO","PO-TEST-001",0));
    }
    private Receipt receipt(int qty,int location,LocalDate date,String serials) {return new Receipt(qty,location,date,BigDecimal.TEN,"Baik",serials,"Barang diterima dan diperiksa");}
    private long receive(int item,int qty,int location,LocalDate date,String serials) throws Exception {
        long id=incoming(item,qty,location,date);service.submitReceipt(staff,id,receipt(qty,location,date,serials),proof);
        service.reviewReceipt(admin,id,true,"Foto, jumlah, rak, kondisi dan seri sesuai");return id;
    }
    private void finishOutbound(long id,String notes,Evidence evidence) throws Exception {
        service.submitOutbound(staff,id,notes,evidence);service.reviewTask(admin,id,true,"PO, foto dan rincian sesuai");
    }
    private long transferTask(int item,int from,int to,int qty) throws Exception {
        return service.create(admin,new Draft(TRANSFER,item,0,2,qty,from,day,BigDecimal.ZERO,"Baik","","","Pindahkan sesuai rak",null,to));
    }
    private void finishTransfer(int item,int from,int to,int qty,String notes) throws Exception {
        long id=transferTask(item,from,to,qty);service.submitTransfer(staff,id,notes,null);service.reviewTask(admin,id,true,"Transfer sesuai penugasan");
    }
    private Task task(long id,String kind) throws Exception {return service.tasks(admin,kind,"","").stream().filter(t->t.id()==id).findFirst().orElseThrow();}
    private long stock() throws Exception {return number("SELECT COALESCE(SUM(stok_terkini),0) FROM inventory");}

    @Test void receiptOnlyChangesStockAfterAdminApprovalAndUsesActualQuantity() throws Exception {
        long id=incoming(1,4,1,day);
        service.submitReceipt(staff,id,receipt(2,2,day,"UP-A\nUP-B"),proof);
        assertEquals(PENDING,task(id,MASUK).status());assertEquals(0,stock());
        assertEquals(0,number("SELECT COUNT(*) FROM inbound_transactions"));
        service.reviewReceipt(admin,id,true,"Aktual 2 unit, periksa bukti sesuai");
        assertEquals(2,stock());assertEquals(2,number("SELECT qty FROM inbound_transactions"));
        assertEquals(2,number("SELECT location_id FROM inventory"));
        assertEquals(4,task(id,MASUK).plannedQty());assertEquals(2,task(id,MASUK).actualQty());
        assertThrows(SQLException.class,()->service.reviewReceipt(admin,id,true,"Klik ulang"));assertEquals(2,stock());
    }
    @Test void rejectionAllowsCorrectionAndResubmissionWithoutStockChange() throws Exception {
        long id=incoming(1,2,1,day);service.submitReceipt(staff,id,receipt(2,1,day,"A,B"),proof);
        service.reviewReceipt(admin,id,false,"Rak dan foto perlu diperbaiki");assertEquals(0,stock());
        service.submitReceipt(staff,id,receipt(1,2,day,"A"),proof);service.reviewReceipt(admin,id,true,"Perbaikan sesuai");
        assertEquals(1,stock());assertEquals(0,number("SELECT COUNT(*) FROM ws_serials WHERE serial_no='B'"));
        assertTrue(service.details(admin,id).contains("PENERIMAAN_DITOLAK"));
    }
    @Test void upsRequiresManualUniqueSerialForEveryUnit() throws Exception {
        long id=incoming(1,2,1,day);
        assertThrows(SQLException.class,()->service.submitReceipt(staff,id,receipt(2,1,day,"A"),proof));
        assertThrows(SQLException.class,()->service.submitReceipt(staff,id,receipt(2,1,day,"a\n A "),proof));
        assertEquals(0,number("SELECT COUNT(*) FROM ws_serials"));assertEquals(ASSIGNED,task(id,MASUK).status());
    }
    @Test void pendingAndPreviouslyIssuedSerialsCannotBeReusedAcrossItems() throws Exception {
        long first=incoming(1,1,1,day);service.submitReceipt(staff,first,receipt(1,1,day,"GLOBAL-01"),proof);
        long second=incoming(2,1,1,day);
        assertThrows(SQLException.class,()->service.submitReceipt(staff,second,receipt(1,1,day,"global-01"),proof));
        service.reviewReceipt(admin,first,true,"Sesuai");finishOutbound(outgoing(1,1),"Sudah diserahkan",proof);
        assertThrows(SQLException.class,()->service.submitReceipt(staff,second,receipt(1,1,day,"GLOBAL-01"),proof));
    }
    @Test void fifoAllocatesOldestAcrossRacksAndAssignmentReducesBalanceOnce() throws Exception {
        receive(2,2,2,day.minusDays(10),"");receive(2,3,1,day,"");
        long out=outgoing(2,3);assertEquals(2,stock());
        String detail=service.details(staff,out);assertTrue(detail.indexOf("RAK-B")<detail.indexOf("RAK-A"));
        assertEquals(2,number("SELECT SUM(p.qty) FROM ws_picks p JOIN ws_batches b ON b.id=p.batch_id WHERE b.location_id=2"));
        finishOutbound(out,"Barang keluar sesuai FIFO",proof);assertEquals(2,stock());assertEquals(OUT,task(out,KELUAR).status());
        assertThrows(SQLException.class,()->finishOutbound(out,"Klik ulang",proof));assertEquals(2,stock());
    }
    @Test void reservationStopsOverbookingAndCancellationReleasesStock() throws Exception {
        receive(2,3,1,day,"");long out=outgoing(2,2);
        assertThrows(SQLException.class,()->outgoing(2,2));assertEquals(1,service.tasks(admin,KELUAR,"","").size());
        service.cancel(admin,out,"Pengeluaran tidak jadi");long next=outgoing(2,3);
        assertEquals(0,number("SELECT SUM(reserved_qty) FROM ws_batches"));assertEquals(0,stock());
        finishOutbound(next,"Tuntas",proof);assertEquals(0,stock());
    }
    @Test void concurrentAssignmentsCannotReserveTheSameStock() throws Exception {
        receive(2,3,1,day,"");
        try(ExecutorService pool=Executors.newFixedThreadPool(2)) {
            CountDownLatch gate=new CountDownLatch(1);
            Callable<Boolean> request=()->{gate.await();try{outgoing(2,2);return true;}catch(SQLException ex){return false;}};
            Future<Boolean> a=pool.submit(request),b=pool.submit(request);gate.countDown();
            assertNotEquals(a.get(15,TimeUnit.SECONDS),b.get(15,TimeUnit.SECONDS));
        }
        assertEquals(0,number("SELECT SUM(reserved_qty) FROM ws_batches"));assertEquals(1,stock());
    }
    @Test void onlyAssignedStaffCanReportCompleteOrReadEvidence() throws Exception {
        long in=incoming(2,1,1,day);
        assertThrows(SQLException.class,()->service.submitReceipt(other,in,receipt(1,1,day,""),proof));
        service.submitReceipt(staff,in,receipt(1,1,day,""),proof);
        assertThrows(SQLException.class,()->service.evidence(other,in));
        service.reviewReceipt(admin,in,true,"Sesuai");long out=outgoing(2,1);
        assertThrows(SQLException.class,()->service.completeOutbound(other,out,"Keluar",proof));assertEquals(0,stock());
        assertTrue(service.tasks(other,MASUK,"","").isEmpty());
    }
    @Test void staffAndManagerCannotCreateOrApproveTasksEvenWithForgedRole() throws Exception {
        Draft d=new Draft(MASUK,2,1,2,1,1,day,BigDecimal.ZERO,"Baik","","","");
        assertThrows(SQLException.class,()->service.create(staff,d));assertThrows(SQLException.class,()->service.create(manager,d));
        User forged=new User(2,"staff","","Staf","admin");assertThrows(SQLException.class,()->service.create(forged,d));
        long id=incoming(2,1,1,day);service.submitReceipt(staff,id,receipt(1,1,day,""),proof);
        assertThrows(SQLException.class,()->service.reviewReceipt(staff,id,true,"Sesuai"));
        assertThrows(SQLException.class,()->service.reviewReceipt(manager,id,true,"Sesuai"));assertEquals(0,stock());
    }
    @Test void proofAndReviewReasonAreMandatory() throws Exception {
        long id=incoming(2,1,1,day);
        assertThrows(SQLException.class,()->service.submitReceipt(staff,id,receipt(1,1,day,""),null));
        service.submitReceipt(staff,id,receipt(1,1,day,""),proof);
        assertThrows(SQLException.class,()->service.reviewReceipt(admin,id,false," "));
        assertEquals(PENDING,task(id,MASUK).status());
        assertThrows(IllegalArgumentException.class,()->new Evidence("fake.png",new byte[]{1,2,3}));
        assertArrayEquals(proof.data(),service.evidence(manager,id).data());
    }
    @Test void transferToEmptyRackCreatesBalanceAndPreservesFifoAgeAndSerials() throws Exception {
        receive(1,2,1,day.minusDays(5),"UPS-1,UPS-2");
        finishTransfer(1,1,3,1,"Pindah rak");
        assertEquals(2,stock());assertEquals(1,number("SELECT stok_terkini FROM inventory WHERE location_id=3"));
        assertEquals(1,number("SELECT COUNT(*) FROM ws_batches WHERE location_id=3 AND received_at='2025-09-26 00:00:00'"));
        assertEquals(1,number("SELECT COUNT(*) FROM ws_serials s JOIN ws_batches b ON b.id=s.batch_id WHERE b.location_id=3"));
        assertEquals(2,number("SELECT COUNT(*) FROM stock_history WHERE jenis_transaksi='transfer'"));
        finishOutbound(outgoing(1,2),"Ambil dari kedua rak sesuai seri",proof);assertEquals(0,stock());
    }
    @Test void transferCannotMoveAllocatedStockAndCannotUseSameRack() throws Exception {
        receive(2,3,1,day,"");outgoing(2,2);
        assertThrows(SQLException.class,()->finishTransfer(2,1,2,2,"Pindahkan"));
        assertThrows(SQLException.class,()->finishTransfer(2,1,1,1,"Pindahkan"));
        finishTransfer(2,1,2,1,"Sisa stok bebas");assertEquals(1,stock());
    }
    @Test void downstreamFailureRollsBackStockSerialsStatusHistoryAndEvidenceTogether() throws Exception {
        receive(1,1,1,day,"ROLLBACK-1");long out=outgoing(1,1);
        execute("ALTER TABLE outbound_transactions ADD CONSTRAINT fail_outbound CHECK(qty<0)");
        assertThrows(SQLException.class,()->finishOutbound(out,"Sudah keluar",proof));
        assertEquals(0,stock());assertEquals(PENDING,task(out,KELUAR).status());
        assertEquals(0,number("SELECT SUM(reserved_qty) FROM ws_batches"));
        assertEquals(1,number("SELECT COUNT(*) FROM stock_history WHERE jenis_transaksi='outbound'"));
        assertEquals(1,number("SELECT COUNT(*) FROM ws_evidence WHERE task_id="+out));
        assertEquals(1,number("SELECT COUNT(*) FROM ws_serials WHERE status='RESERVED'"));
    }
    @Test void existingBalancesMigrateOnceAndOpeningUpsNeedsManualSerials() throws Exception {
        execute("INSERT INTO inventory(item_id,location_id,stok_terkini) VALUES (1,1,2)");
        execute("DELETE FROM ws_migrations");
        WorkflowService migrated=new WorkflowService(()->DriverManager.getConnection(url));migrated.initialize();
        service=migrated;assertEquals(2,number("SELECT SUM(qty) FROM ws_batches WHERE legacy_opening=TRUE"));
        new WorkflowService(()->DriverManager.getConnection(url)).initialize();assertEquals(1,number("SELECT COUNT(*) FROM ws_batches"));
        assertThrows(SQLException.class,()->outgoing(1,1));
        long batch=number("SELECT id FROM ws_batches");service.registerOpeningSerials(admin,batch,"OLD-A\nOLD-B","Dicatat manual dari label unit");
        finishOutbound(outgoing(1,1),"Sesuai label",proof);assertEquals(1,stock());
        assertTrue(service.details(admin,number("SELECT id FROM ws_tasks WHERE kind='KELUAR'")).contains("tanggal unit tidak diketahui"));
    }
    @Test void cancelledReceiptReleasesPendingSerialsButKeepsTaskAndAudit() throws Exception {
        long id=incoming(1,1,1,day);service.submitReceipt(staff,id,receipt(1,1,day,"REUSE-PENDING"),proof);
        service.cancel(admin,id,"Penerimaan batal");assertEquals(0,number("SELECT COUNT(*) FROM ws_serials"));
        assertEquals(CANCELLED,task(id,MASUK).status());assertTrue(service.details(admin,id).contains("Penerimaan batal"));
        receive(1,1,1,day,"REUSE-PENDING");assertEquals(1,stock());
    }
    @Test void cancelledOutboundReleasesSerialReservations() throws Exception {
        receive(1,1,1,day,"CANCEL-1");long id=outgoing(1,1);service.cancel(admin,id,"Batal");
        assertEquals(1,number("SELECT COUNT(*) FROM ws_serials WHERE status='IN_STOCK' AND reserved_task_id IS NULL"));
        finishOutbound(outgoing(1,1),"Tugas pengganti",proof);assertEquals(0,stock());
    }
    @Test void deletionNeedsReasonRefusesStockAndRetainsHistoricalMaster() throws Exception {
        assertThrows(SQLException.class,()->service.deactivateItem(admin,2,""));receive(2,1,1,day,"");
        assertThrows(SQLException.class,()->service.deactivateItem(admin,2,"Tidak dipakai"));
        finishOutbound(outgoing(2,1),"Dikeluarkan",proof);service.deactivateItem(admin,2,"Produk dihentikan");
        assertEquals(1,number("SELECT COUNT(*) FROM items WHERE id=2 AND status_aktif=FALSE"));
        assertEquals(2,service.report(manager,"Riwayat stok",day.minusYears(5),LocalDate.now().plusDays(1),"").rows().size());
        assertTrue(service.report(admin,"Riwayat aktivitas",day.minusYears(5),LocalDate.now().plusDays(1),"").rows().stream().anyMatch(r->"Produk dihentikan".equals(r[4])));
    }
    @Test void disabledUsersLoseWriteAccessWithoutLosingAuditNames() throws Exception {
        receive(2,1,1,day,"");service.deactivateMaster(admin,"users",3,"Pindah bagian");
        assertThrows(SQLException.class,()->service.transfer(other,2,1,2,1,"Pindah"));
        assertEquals(1,number("SELECT COUNT(*) FROM users WHERE id=3"));assertEquals(1,service.lookups(admin).staff().size());
        long out=outgoing(2,1);assertThrows(SQLException.class,()->service.deactivateMaster(admin,"users",2,"Nonaktif"));
        service.cancel(admin,out,"Batal");
    }
    @Test void historiesAreCrossYearAndDateBoundsAreInclusive() throws Exception {
        execute("INSERT INTO stock_history(jenis_transaksi,nomor_referensi,item_id,location_id,qty,stock_sebelum,stock_sesudah,waktu_transaksi) VALUES ('inbound','OLD-2024',2,1,1,0,1,'2024-12-31 23:59:59'),('outbound','OLD-2025',2,1,1,1,0,'2025-01-01 00:00:00')");
        assertEquals(2,service.report(manager,"Riwayat stok",LocalDate.of(2024,12,31),LocalDate.of(2025,1,1),"").rows().size());
        assertEquals(1,service.report(manager,"Riwayat stok",LocalDate.of(2024,12,31),LocalDate.of(2024,12,31),"").rows().size());
        incoming(2,1,1,day);assertEquals(1,service.tasks(admin,MASUK,"","2025").size());
    }
    @Test void everyMonitoringViewLoadsAndShowsReservedVersusAvailableStock() throws Exception {
        receive(2,5,1,day,"");outgoing(2,2);
        for(String view:List.of("Stok per rak","Batch FIFO","Nomor seri","Riwayat stok","Riwayat aktivitas"))assertNotNull(service.report(manager,view,day.minusYears(2),LocalDate.now().plusDays(1),""));
        Object[] row=service.report(manager,"Stok per rak",day,LocalDate.now(),"").rows().getFirst();
        assertEquals(3,((Number)row[2]).intValue());assertEquals(0,((Number)row[3]).intValue());assertEquals(3,((Number)row[4]).intValue());assertEquals(2,((Number)row[5]).intValue());
    }
    @Test void outsideStockChangesBlockFurtherWritesWithoutPartialChanges() throws Exception {
        receive(2,2,1,day,"");execute("UPDATE inventory SET stok_terkini=10");
        assertThrows(SQLException.class,()->outgoing(2,1));assertEquals(0,number("SELECT COUNT(*) FROM ws_picks"));
        assertEquals(0,number("SELECT COUNT(*) FROM ws_tasks WHERE kind='KELUAR'"));
    }
    @Test void invalidInputAndInactiveMastersAreRejected() throws Exception {
        assertThrows(SQLException.class,()->incoming(2,0,1,day));
        assertThrows(SQLException.class,()->incoming(2,1,1,LocalDate.now().plusYears(1)));
        execute("UPDATE locations SET status_aktif=FALSE WHERE id=2");assertThrows(SQLException.class,()->incoming(2,1,2,day));
        assertThrows(IllegalArgumentException.class,()->parseSerials("A B"));
    }
    @Test void previewAutomaticallyChoosesOldestReceiptSerialInsteadOfAlphabeticalSerial() throws Exception {
        receive(1,1,2,day.minusDays(10),"ZZ-OLD");
        receive(1,1,1,day,"AA-NEW");
        List<FifoAllocation> preview=service.previewOutbound(admin,1,1);
        assertEquals(List.of("ZZ-OLD"),preview.getFirst().serials());
        assertEquals("RAK-B",preview.getFirst().rack());assertEquals(day.minusDays(10),preview.getFirst().receivedDate());
        assertEquals(0,number("SELECT SUM(reserved_qty) FROM ws_batches"));
        assertEquals(0,number("SELECT COUNT(*) FROM ws_tasks WHERE kind='KELUAR'"));
        long id=outgoing(1,1);
        assertEquals(preview,service.outboundAllocation(staff,id));
        assertEquals(1,stock());
    }
    @Test void transferKeepsOriginalReceiptPriorityEvenForReceiptsOnTheSameDate() throws Exception {
        receive(1,1,1,day,"ZZ-FIRST");receive(1,1,2,day,"AA-SECOND");
        finishTransfer(1,1,3,1,"Pindah stok lama ke rak kosong");
        FifoAllocation selected=service.previewOutbound(admin,1,1).getFirst();
        assertEquals(List.of("ZZ-FIRST"),selected.serials());assertEquals("RAK-C",selected.rack());
        assertEquals(List.of("ZZ-FIRST"),service.outboundAllocation(admin,outgoing(1,1)).getFirst().serials());
    }
    @Test void previewSkipsAssignedAndIssuedUnitsAndSavingRechecksCurrentAvailability() throws Exception {
        receive(1,1,1,day.minusDays(2),"OLD-1");receive(1,1,2,day,"NEW-1");
        assertEquals(List.of("OLD-1"),service.previewOutbound(admin,1,1).getFirst().serials());
        long first=outgoing(1,1);
        long second=outgoing(1,1); // Rechecks the live FIFO plan rather than trusting the previous preview.
        assertEquals(List.of("NEW-1"),service.outboundAllocation(admin,second).getFirst().serials());
        assertThrows(SQLException.class,()->service.previewOutbound(admin,1,1));
        finishOutbound(first,"Keluar sesuai seri",proof);
        service.cancel(admin,second,"Batal pengeluaran kedua");
        assertEquals(List.of("NEW-1"),service.previewOutbound(admin,1,1).getFirst().serials());
        assertThrows(SQLException.class,()->service.previewOutbound(staff,1,1));
    }
    @Test void sameDateUsesReceiptReportTimeRatherThanAdminAssignmentOrder() throws Exception {
        long firstAssignment=receive(1,1,1,day,"FIRST-ASSIGNMENT");
        long secondAssignment=receive(1,1,2,day,"EARLIER-RECEIPT");
        execute("UPDATE ws_tasks SET reported_at='2025-10-01 10:00:00' WHERE id="+firstAssignment);
        execute("UPDATE ws_tasks SET reported_at='2025-10-01 08:00:00' WHERE id="+secondAssignment);
        assertEquals(List.of("EARLIER-RECEIPT"),service.previewOutbound(admin,1,1).getFirst().serials());
        assertEquals(List.of("EARLIER-RECEIPT"),service.outboundAllocation(admin,outgoing(1,1)).getFirst().serials());
    }
    @Test void outboundNeedsPoAndOnlyAdminCanFinalizeAfterStaffReport() throws Exception {
        receive(1,2,1,day,"SWIM-1,SWIM-2");
        Draft missingPo=new Draft(KELUAR,1,0,2,1,0,day,BigDecimal.ZERO,"Baik","Kantor","Budi","Ambil");
        assertThrows(SQLException.class,()->service.create(admin,missingPo));assertEquals(2,stock());
        long id=outgoing(1,1);assertEquals(1,stock());assertTrue(task(id,KELUAR).stockDeducted());
        assertEquals(ASSIGNED,task(id,KELUAR).status());
        assertEquals(1,number("SELECT COUNT(*) FROM ws_serials WHERE status='RESERVED'"));
        service.submitOutbound(staff,id,"Foto sesuai PO",proof);
        assertEquals(PENDING,task(id,KELUAR).status());assertEquals(1,stock());
        assertEquals(0,number("SELECT COUNT(*) FROM outbound_transactions"));
        assertThrows(SQLException.class,()->service.reviewTask(staff,id,true,"Saya setujui"));
        assertThrows(SQLException.class,()->service.reviewTask(manager,id,true,"Saya setujui"));
        service.reviewTask(admin,id,true,"PO, seri dan foto cocok");
        assertEquals(OUT,task(id,KELUAR).status());assertEquals(1,stock());
        assertEquals(1,number("SELECT COUNT(*) FROM outbound_transactions WHERE no_order='PO-TEST-001'"));
        assertEquals(1,number("SELECT COUNT(*) FROM stock_history WHERE jenis_transaksi='outbound'"));
        assertThrows(SQLException.class,()->service.reviewTask(admin,id,true,"Ulang"));assertEquals(1,stock());
    }
    @Test void rejectingOutboundRestoresOriginalRackAndSerialsExactlyOnceWithHistoryRetained() throws Exception {
        receive(1,1,2,day.minusDays(3),"OLDEST-RETURN");receive(1,1,1,day,"NEWEST-KEEP");
        long id=outgoing(1,1);assertEquals(1,stock());
        service.submitOutbound(staff,id,"Bukti perlu diperiksa",proof);
        service.reviewTask(admin,id,false,"Foto tidak sesuai PO");
        assertEquals(REJECTED,task(id,KELUAR).status());assertFalse(task(id,KELUAR).stockDeducted());assertEquals(2,stock());
        assertEquals(1,number("SELECT stok_terkini FROM inventory WHERE location_id=2"));
        assertEquals(List.of("OLDEST-RETURN"),service.previewOutbound(admin,1,1).getFirst().serials());
        assertEquals(List.of("OLDEST-RETURN"),service.outboundAllocation(admin,id).getFirst().serials());
        assertTrue(service.details(admin,id).contains("OLDEST-RETURN"));
        assertEquals(0,number("SELECT COUNT(*) FROM outbound_transactions"));
        assertThrows(SQLException.class,()->service.reviewTask(admin,id,false,"Ulang"));
        assertThrows(SQLException.class,()->service.cancel(admin,id,"Ulang"));
        assertThrows(SQLException.class,()->service.submitOutbound(staff,id,"Kirim ulang tanpa tugas baru",proof));
        assertEquals(2,stock());
    }
    @Test void transferIsAssignedAndDoesNotMoveBalancesUntilAdminApproval() throws Exception {
        receive(1,2,1,day,"TR-1,TR-2");long id=transferTask(1,1,3,1);
        assertEquals(2,number("SELECT stok_terkini FROM inventory WHERE location_id=1"));
        assertEquals(0,number("SELECT COUNT(*) FROM inventory WHERE location_id=3"));
        assertEquals(1,number("SELECT SUM(reserved_qty) FROM ws_batches"));
        assertThrows(SQLException.class,()->service.submitTransfer(other,id,"Sudah dipindahkan",null));
        service.submitTransfer(staff,id,"Dipindahkan ke rak C sesuai penugasan",null);
        assertEquals(PENDING,task(id,TRANSFER).status());assertEquals(2,number("SELECT stok_terkini FROM inventory WHERE location_id=1"));
        assertEquals(0,number("SELECT COUNT(*) FROM transfer_transactions"));
        service.reviewTask(admin,id,true,"Pelaksanaan transfer sesuai");
        assertEquals(TRANSFERRED,task(id,TRANSFER).status());assertEquals(2,stock());
        assertEquals(1,number("SELECT stok_terkini FROM inventory WHERE location_id=1"));
        assertEquals(1,number("SELECT stok_terkini FROM inventory WHERE location_id=3"));
        assertEquals(0,number("SELECT SUM(reserved_qty) FROM ws_batches"));
        assertEquals(List.of("TR-1"),service.outboundAllocation(admin,id).getFirst().serials());
        assertThrows(SQLException.class,()->service.reviewTask(admin,id,true,"Ulang"));
        assertEquals(2,number("SELECT COUNT(*) FROM stock_history WHERE jenis_transaksi='transfer'"));
    }
    @Test void transferRejectionKeepsBothBalancesAndReleasesOnlyItsOwnLocks() throws Exception {
        receive(1,3,1,day,"REJECT-TR-1,REJECT-TR-2,REJECT-TR-3");
        long transfer=transferTask(1,1,2,1),out=outgoing(1,1);
        service.submitTransfer(staff,transfer,"Laporkan transfer",null);
        service.reviewTask(admin,transfer,false,"Rak tujuan tidak sesuai");
        assertEquals(2,stock());assertEquals(2,number("SELECT stok_terkini FROM inventory WHERE location_id=1"));
        assertEquals(0,number("SELECT COUNT(*) FROM inventory WHERE location_id=2"));
        assertEquals(1,number("SELECT COUNT(*) FROM ws_serials WHERE status='RESERVED' AND reserved_task_id="+out));
        assertEquals(0,number("SELECT COUNT(*) FROM ws_serials WHERE status='RESERVED' AND reserved_task_id="+transfer));
        assertEquals(REJECTED,task(transfer,TRANSFER).status());
        assertThrows(SQLException.class,()->service.cancel(admin,transfer,"Ulang"));
        assertEquals(0,number("SELECT COUNT(*) FROM transfer_transactions"));
    }
    @Test void directTransfersAndStaffCreatedAssignmentsAreClosed() throws Exception {
        receive(2,3,1,day,"");
        assertThrows(SQLException.class,()->service.transfer(staff,2,1,2,1,"Langsung"));
        assertThrows(SQLException.class,()->service.transfer(admin,2,1,2,1,"Langsung"));
        Draft draft=new Draft(TRANSFER,2,0,2,1,1,day,BigDecimal.ZERO,"Baik","","","Pindahkan",null,2);
        assertThrows(SQLException.class,()->service.create(staff,draft));assertThrows(SQLException.class,()->service.create(manager,draft));
        assertEquals(3,stock());
    }
    @Test void failedTransferApprovalRollsBackBothRacksAndKeepsReportPending() throws Exception {
        receive(1,2,1,day,"TR-ROLL-1,TR-ROLL-2");long id=transferTask(1,1,2,1);
        service.submitTransfer(staff,id,"Selesai dipindahkan",null);
        execute("ALTER TABLE transfer_transactions ADD CONSTRAINT fail_transfer CHECK(qty<0)");
        assertThrows(SQLException.class,()->service.reviewTask(admin,id,true,"Sesuai"));
        assertEquals(PENDING,task(id,TRANSFER).status());assertEquals(2,stock());
        assertEquals(0,number("SELECT COUNT(*) FROM inventory WHERE location_id=2"));
        assertEquals(1,number("SELECT SUM(reserved_qty) FROM ws_batches"));
        assertEquals(0,number("SELECT COUNT(*) FROM stock_history WHERE jenis_transaksi='transfer'"));
    }
    @Test void staffMaySupplyRelevantSupplierOrChooseInternalOnReceiptReport() throws Exception {
        long id=service.create(admin,new Draft(MASUK,2,0,2,1,1,day,BigDecimal.ZERO,"Baik","","","Pemasok ditentukan staf"));
        service.submitReceipt(staff,id,new Receipt(1,2,day,BigDecimal.ZERO,"Baik","","Penerimaan internal",0),proof);
        service.reviewTask(admin,id,true,"Sesuai");assertEquals(1,stock());
        assertEquals(1,number("SELECT COUNT(*) FROM inbound_transactions t JOIN suppliers s ON s.id=t.supplier_id WHERE s.kode_supplier='INTERNAL'"));
        long second=service.create(admin,new Draft(MASUK,2,0,2,1,1,day,BigDecimal.ZERO,"Baik","","","Pemasok ditentukan staf"));
        service.submitReceipt(staff,second,new Receipt(1,1,day,BigDecimal.ZERO,"Baik","","Dari pemasok utama",1),proof);
        assertEquals(1,task(second,MASUK).supplier());
    }
    @Test void managerSeesPendingOutboundAndTransferStatusButStaffOnlySeesOwnTasks() throws Exception {
        receive(2,4,1,day,"");long id=outgoing(2,1);transferTask(2,1,2,1);
        service.submitOutbound(staff,id,"Bukti terkirim",proof);
        Report out=service.report(manager,"Status barang keluar",day,LocalDate.now(),"PO-TEST");
        assertEquals(1,out.rows().size());assertEquals(PENDING,out.rows().getFirst()[7]);
        assertEquals(3,service.report(manager,"Status penugasan",day,LocalDate.now(),"").rows().size());
        assertTrue(service.report(other,"Status penugasan",day,LocalDate.now(),"").rows().isEmpty());
    }
    @Test void rackWithPendingOutboundCannotBeDeactivatedEvenAfterItsBalanceWasDeducted() throws Exception {
        receive(2,1,1,day,"");outgoing(2,1);assertEquals(0,stock());
        assertThrows(SQLException.class,()->service.deactivateMaster(admin,"locations",1,"Kosong"));
    }
    @Test void upgradingLegacyAssignmentDeductsStockOnceAndPreservesItsSerialSnapshot() throws Exception {
        receive(1,2,1,day,"LEGACY-1,LEGACY-2");long id=outgoing(1,1);
        execute("UPDATE ws_batches SET qty=qty+1,reserved_qty=1 WHERE id=(SELECT batch_id FROM ws_picks WHERE task_id="+id+")");
        execute("UPDATE inventory SET stok_terkini=stok_terkini+1");
        execute("DELETE FROM stock_history WHERE jenis_transaksi='outbound'");
        execute("UPDATE ws_tasks SET status='DITUGASKAN' WHERE id="+id);
        execute("DELETE FROM ws_migrations WHERE version=2");
        execute("DROP TABLE ws_task_serials");
        execute("ALTER TABLE ws_tasks DROP COLUMN stock_deducted");
        execute("ALTER TABLE ws_tasks DROP COLUMN po_reference");
        execute("ALTER TABLE ws_tasks DROP COLUMN destination_location_id");
        service=new WorkflowService(()->DriverManager.getConnection(url));service.initialize();
        assertEquals(1,stock());assertTrue(task(id,KELUAR).stockDeducted());
        assertEquals(List.of("LEGACY-1"),service.outboundAllocation(admin,id).getFirst().serials());
        new WorkflowService(()->DriverManager.getConnection(url)).initialize();assertEquals(1,stock());
        assertEquals(1,number("SELECT COUNT(*) FROM stock_history WHERE jenis_transaksi='outbound'"));
        service.submitOutbound(staff,id,"Foto tugas lama",proof);
        service.reviewTask(admin,id,true,"PO lama dilengkapi","PO-LEGACY-01");
        assertEquals(OUT,task(id,KELUAR).status());assertEquals(1,stock());
    }
    @Test void outboundChecksLegacyColumnLimitsBeforeDeductingAnyStock() throws Exception {
        receive(2,1,1,day,"");
        Draft longPo=new Draft(KELUAR,2,0,2,1,0,day,BigDecimal.ZERO,"Baik","Kantor","Budi","", "P".repeat(51),0);
        assertThrows(SQLException.class,()->service.create(admin,longPo));
        Draft longDestination=new Draft(KELUAR,2,0,2,1,0,day,BigDecimal.ZERO,"Baik","A".repeat(201),"Budi","","PO-VALID",0);
        assertThrows(SQLException.class,()->service.create(admin,longDestination));
        assertEquals(1,stock());assertEquals(0,number("SELECT COUNT(*) FROM ws_tasks WHERE kind='KELUAR'"));
    }
}
