package com.mycompany.warehouse.system.view;

import com.mycompany.warehouse.system.model.User;
import com.mycompany.warehouse.system.service.WorkflowService;
import com.mycompany.warehouse.system.service.WorkflowService.*;
import com.mycompany.warehouse.system.util.Debouncer;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.lang.reflect.*;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.sql.*;
import java.time.LocalDate;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.imageio.ImageIO;
import javax.swing.*;
import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;
import static com.mycompany.warehouse.system.service.WorkflowService.*;

/** Exercises real asynchronous Swing binding against isolated inventory, not the live warehouse. */
@Timeout(15)
class WorkflowRackBindingTest {
    @BeforeAll static void useApplicationLookAndFeel() throws Exception {
        SwingUtilities.invokeAndWait(()->{
            try {UIManager.setLookAndFeel("javax.swing.plaf.nimbus.NimbusLookAndFeel");}
            catch(Exception ex){throw new IllegalStateException(ex);}
        });
    }
    private static final String FIRST_RACK="LOC-2-2-2",CABLE_RACK="LOC-ZONA1-RAK1-LEVEL1";
    private final User admin=new User(1,"admin","","Admin","admin"),staff=new User(2,"staff","","Staff","staff");
    private final LocalDate day=LocalDate.of(2025,10,1);
    private String url;
    private WorkflowService service;
    private Evidence proof;
    private WorkflowPanel panel;
    private final AtomicBoolean blockNext=new AtomicBoolean();
    private final CountDownLatch entered=new CountDownLatch(1),release=new CountDownLatch(1),oldClosed=new CountDownLatch(1);

    @BeforeEach void setup() throws Exception {
        url="jdbc:h2:mem:"+UUID.randomUUID()+";MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=5000";
        try(var input=getClass().getResourceAsStream("/legacy-schema.sql")) {
            for(String sql:new String(input.readAllBytes(),StandardCharsets.UTF_8).split(";"))if(!sql.isBlank())execute(sql);
        }
        execute("INSERT INTO users(id,username,password_hash,nama_lengkap,role) VALUES (1,'admin','unused','Admin','admin'),(2,'staff','unused','Staff','staff')");
        execute("INSERT INTO items(id,kode_item,nama_item,kategori,satuan) VALUES (1,'ITM-003','Kabel NYA 1.5mm 100m','Aksesoris','pcs'),(2,'ITM-004','Gelas Kopi','Aksesoris','pcs')");
        execute("INSERT INTO locations(id,kode_lokasi,zona,rak,level_rak) VALUES (1,'"+FIRST_RACK+"','2','2','2'),(2,'"+CABLE_RACK+"','ZONA1','RAK1','LEVEL1')");
        execute("INSERT INTO suppliers(id,kode_supplier,nama_supplier) VALUES (1,'SUP-1','Pemasok')");
        service=new WorkflowService(this::connection);
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(2,2,BufferedImage.TYPE_INT_RGB),"png",bytes);proof=new Evidence("bukti.png",bytes.toByteArray());
        receive(1,200,2,day);receive(2,70,1,day);
    }
    @AfterEach void cleanup() throws Exception {
        release.countDown();
        if(panel!=null)edt(()->{((Debouncer)field("fifoDebouncer")).cancel();return null;});
    }
    private Connection connection() throws SQLException {
        if(!blockNext.compareAndSet(true,false))return DriverManager.getConnection(url);
        entered.countDown();
        try {if(!release.await(6,TimeUnit.SECONDS))throw new SQLException("Preview gate timed out.");}
        catch(InterruptedException ex){Thread.currentThread().interrupt();throw new SQLException(ex);}
        Connection actual=DriverManager.getConnection(url);
        return (Connection)Proxy.newProxyInstance(getClass().getClassLoader(),new Class<?>[]{Connection.class},(proxy,method,args)->{
            try{return method.invoke(actual,args);}
            catch(InvocationTargetException ex){throw ex.getCause();}
            finally{if(method.getName().equals("close"))oldClosed.countDown();}
        });
    }
    private void execute(String sql) throws SQLException {
        try(Connection c=DriverManager.getConnection(url);Statement s=c.createStatement()){s.execute(sql);}
    }
    private void receive(int item,int qty,int rack,LocalDate date) throws Exception {
        long id=service.create(admin,new Draft(MASUK,item,1,2,qty,rack,date,BigDecimal.ZERO,"Baik","","","Penerimaan"));
        service.submitReceipt(staff,id,new Receipt(qty,rack,date,BigDecimal.ZERO,"Baik","","Diterima"),proof);
        service.reviewTask(admin,id,true,"Sesuai");
    }
    private void open(String kind) throws Exception {
        panel=edt(()->new WorkflowPanel(admin,kind,service));
        await(()->!((boolean)field("busy"))&&box("itemInput").getItemCount()==2);
        edt(()->{
            assertTrue(((JPanel)field("listPanel")).isVisible());
            ((JButton)field("newButton")).doClick();
            assertTrue(((JPanel)field("editorPanel")).isVisible());
            return null;
        });
        await(()->(boolean)field("fifoReady"));
    }
    private Object field(String name) throws Exception {
        Field f=WorkflowPanel.class.getDeclaredField(name);f.setAccessible(true);return f.get(panel);
    }
    @SuppressWarnings("unchecked") private JComboBox<String> box(String name) throws Exception {return (JComboBox<String>)field(name);}
    private String rack() throws Exception {
        Object value=box("locationInput").getSelectedItem();return value==null?"":value.toString();
    }
    private void selectItem(int id) throws Exception {
        edt(()->{JComboBox<String> items=box("itemInput");for(int i=0;i<items.getItemCount();i++)if(items.getItemAt(i).startsWith(id+" | ")){items.setSelectedIndex(i);return null;}throw new AssertionError("Item missing");});
    }
    private void quantity(int qty) throws Exception {edt(()->{((JSpinner)field("qtyInput")).setValue(qty);return null;});}
    private void readyAt(String rack) throws Exception {await(()->(boolean)field("fifoReady")&&rack().contains(rack));}
    private void await(Callable<Boolean> condition) throws Exception {
        long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(6);
        do {if(edt(condition))return;Thread.sleep(20);}while(System.nanoTime()<deadline);
        fail("UI condition timed out");
    }
    private static <T>T edt(Callable<T> action) throws Exception {
        FutureTask<T> task=new FutureTask<>(action);SwingUtilities.invokeAndWait(task);return task.get();
    }

    @Test void outgoingShowsTheChosenItemsActualRackAndClearsUnusedDestination() throws Exception {
        open(KELUAR);selectItem(1);readyAt(CABLE_RACK);
        edt(()->{
            assertFalse(rack().contains(FIRST_RACK));
            assertTrue(((JTextArea)field("serialInput")).getText().contains(CABLE_RACK));
            assertEquals(0,box("destinationLocationInput").getItemCount());
            ((JSpinner)field("qtyInput")).setValue(2);
            assertEquals("",rack());assertFalse(((JButton)field("createButton")).isEnabled());return null;
        });
        readyAt(CABLE_RACK);selectItem(2);readyAt(FIRST_RACK);
        edt(()->{assertFalse(rack().contains(CABLE_RACK));return null;});
    }
    @Test void outgoingShowsAllFifoRacksWithAggregatedQuantitiesForUnserializedGoods() throws Exception {
        receive(1,1,1,day.minusDays(2));receive(1,2,1,day.minusDays(1));
        open(KELUAR);selectItem(1);quantity(4);readyAt(CABLE_RACK);
        edt(()->{
            assertTrue(rack().contains(FIRST_RACK+" (Ambil: 3)"));
            assertTrue(rack().contains(CABLE_RACK+" (Ambil: 1)"));
            String text=((JTextArea)field("serialInput")).getText();
            assertTrue(text.contains(FIRST_RACK));assertTrue(text.contains(CABLE_RACK));return null;
        });
    }
    @Test void failedPreviewNeverLeavesThePreviousRackVisible() throws Exception {
        open(KELUAR);selectItem(1);readyAt(CABLE_RACK);quantity(201);
        await(()->((JLabel)field("infoLabel")).getText().contains("Stok bebas tidak cukup"));
        edt(()->{assertEquals("",rack());assertEquals("",((JTextArea)field("serialInput")).getText());
            assertFalse(((JButton)field("createButton")).isEnabled());return null;});
        quantity(1);readyAt(CABLE_RACK);
    }
    @Test void transferOriginsFollowTheItemAndExcludeZeroOrFullyLockedStock() throws Exception {
        open(TRANSFER);selectItem(1);readyAt(CABLE_RACK);
        edt(()->{assertEquals(1,box("locationInput").getItemCount());assertEquals(2,box("destinationLocationInput").getItemCount());return null;});
        selectItem(2);readyAt(FIRST_RACK);
        service.create(admin,new Draft(TRANSFER,1,0,2,200,2,day,BigDecimal.ZERO,"Baik","","","Pindah",null,1));
        selectItem(1);await(()->((JLabel)field("infoLabel")).getText().contains("Tidak ada stok bebas"));
        edt(()->{assertEquals(0,box("locationInput").getItemCount());assertFalse(((JButton)field("createButton")).isEnabled());return null;});
    }
    @Test void savedOutgoingTaskShowsItsOriginalRackEvenWhenAssignmentUsedAllStock() throws Exception {
        long id=service.create(admin,new Draft(KELUAR,1,0,2,200,0,day,BigDecimal.ZERO,"Baik","Kantor","Penerima","Keluar","PO-1",0));
        open(KELUAR);
        edt(()->{selectRow(id);return null;});
        await(()->rack().contains(CABLE_RACK));
        edt(()->{assertTrue(rack().contains("Ambil: 200"));assertFalse(rack().contains(FIRST_RACK));return null;});
    }
    @Test void slowOldPreviewCannotOverwriteTheRackOfANewerItemSelection() throws Exception {
        open(KELUAR);selectItem(1);readyAt(CABLE_RACK);
        blockNext.set(true);quantity(2);assertTrue(entered.await(3,TimeUnit.SECONDS));
        selectItem(2);readyAt(FIRST_RACK);
        release.countDown();assertTrue(oldClosed.await(3,TimeUnit.SECONDS));
        CountDownLatch callbacks=new CountDownLatch(1);
        edt(()->{Timer timer=new Timer(150,e->callbacks.countDown());timer.setRepeats(false);timer.start();return null;});
        assertTrue(callbacks.await(2,TimeUnit.SECONDS));
        edt(()->{assertTrue(rack().contains(FIRST_RACK));assertFalse(rack().contains(CABLE_RACK));return null;});
    }

    @Test void staffOpensAssignedReceiptAndCanReportWithoutSeeingAdminActions() throws Exception {
        long id=service.create(admin,new Draft(MASUK,1,1,2,3,2,day,BigDecimal.ZERO,"Baik","","","Periksa unit"));
        panel=edt(()->new WorkflowPanel(staff,MASUK,service));
        await(()->!(boolean)field("busy") && ((JTable)field("table")).getRowCount()>0);
        edt(()->{
            assertTrue(((JPanel)field("listPanel")).isVisible());
            assertFalse(((JPanel)field("editorPanel")).isVisible());
            assertFalse(((JButton)field("newButton")).isVisible());
            selectRow(id);
            JTable table=(JTable)field("table");
            assertEquals(Boolean.class,table.getColumnClass(0));
            int selectedRow=table.getSelectedRow();
            assertTrue(((JCheckBox)table.prepareRenderer(table.getCellRenderer(selectedRow,0),selectedRow,0)).isSelected());
            ((JButton)field("openTaskButton")).doClick();
            assertTrue(((JPanel)field("editorPanel")).isVisible());
            assertTrue(((JButton)field("submitButton")).isEnabled());
            assertTrue(((JPanel)field("fieldGroup14")).isVisible());
            assertTrue(((JButton)field("browseButton")).isEnabled());
            assertFalse(((JButton)field("createButton")).isVisible());
            assertFalse(((JButton)field("approveButton")).isVisible());
            assertTrue(((JTextArea)field("serialInput")).isEditable());
            assertFalse(((JTextField)field("poInput")).isVisible());
            render("staff-masuk");
            panel.refresh();
            assertTrue(((JPanel)field("listPanel")).isVisible());
            return null;
        });
    }

    @Test
    @org.junit.jupiter.api.condition.EnabledIfSystemProperty(named="warehouse.testDialogs",matches="true")
    void openAdminListFollowsStaffReportAndReviewWithoutLosingSelection() throws Exception {
        long id = service.create(admin,new Draft(KELUAR,1,0,2,2,0,day,BigDecimal.ZERO,
                "Baik","Service","Penerima","Periksa unit","PO-LIVE",0));
        JFrame frame = edt(() -> {
            panel = new WorkflowPanel(admin,KELUAR,service);
            JFrame window = new JFrame("Pengujian sinkronisasi tugas");
            window.setContentPane(panel);
            window.setSize(1000,640);
            window.setVisible(true);
            return window;
        });
        try {
            await(() -> !(boolean)field("busy") && ((JTable)field("table")).getRowCount()==1);
            edt(() -> {
                ((JTable)field("table")).getRowSorter().toggleSortOrder(1);
                selectRow(id);
                ((JTextField)field("searchInput")).setText("teks belum diterapkan");
                return null;
            });
            long previous = service.lastEventId();
            service.submitOutbound(staff,id,"Selesai",proof);
            assertTrue(service.lastEventId() > previous);
            await(() -> PENDING.equals(((JTable)field("table")).getValueAt(0,7)));
            service.reviewTask(admin,id,true,"Sesuai");
            await(() -> OUT.equals(((JTable)field("table")).getValueAt(0,7)));
            edt(() -> {
                assertEquals(0,((JTable)field("table")).getSelectedRow());
                assertEquals(1,((JTable)field("table")).getRowSorter().getSortKeys().get(0).getColumn());
                assertEquals(id,((Task)field("selected")).id());
                assertEquals("teks belum diterapkan",((JTextField)field("searchInput")).getText());
                return null;
            });
        } finally {
            edt(() -> { frame.dispose(); return null; });
        }
    }

    @Test void dashboardShortcutFiltersExistingAndNewOutgoingLists() throws Exception {
        long id = service.create(admin,new Draft(KELUAR,1,0,2,2,0,day,BigDecimal.ZERO,
                "Baik","Service","Penerima","Periksa unit","PO-PENDING",0));
        service.submitOutbound(staff,id,"Selesai",proof);
        service.create(admin,new Draft(KELUAR,1,0,2,2,0,day,BigDecimal.ZERO,
                "Baik","Service","Penerima","Belum dilaporkan","PO-OTHER",0));
        panel=edt(()->new WorkflowPanel(admin,KELUAR,service,true));
        await(()->!(boolean)field("busy"));
        edt(()->{
            JTable table=(JTable)field("table");
            assertEquals(1,table.getRowCount());
            assertEquals(PENDING,table.getValueAt(0,7));
            ((JTextField)field("searchInput")).setText("PO-OTHER");
            box("statusInput").setSelectedIndex(0);
            panel.showPending();
            return null;
        });
        await(()->!(boolean)field("busy"));
        edt(()->{
            assertEquals("",((JTextField)field("searchInput")).getText());
            assertEquals(PENDING,box("statusInput").getSelectedItem());
            assertEquals(1,((JTable)field("table")).getRowCount());
            selectRow(id);
            return null;
        });
    }

    @Test void adminOpensPendingReportWithProofAndVerificationActions() throws Exception {
        long id=service.create(admin,new Draft(MASUK,1,1,2,3,2,day,BigDecimal.ZERO,"Baik","","","Periksa unit"));
        service.submitReceipt(staff,id,new Receipt(3,2,day,BigDecimal.ZERO,"Baik","","Diterima"),proof);
        panel=edt(()->new WorkflowPanel(admin,MASUK,service));
        await(()->!(boolean)field("busy") && ((JTable)field("table")).getRowCount()>0);
        edt(()->{selectRow(id);((JButton)field("openTaskButton")).doClick();return null;});
        await(()->((JLabel)field("proofPreview")).getIcon()!=null);
        edt(()->{
            assertTrue(((JButton)field("approveButton")).isEnabled());
            assertTrue(((JButton)field("rejectButton")).isEnabled());
            assertFalse(((JButton)field("createButton")).isVisible());
            assertFalse(((JTextArea)field("serialInput")).isEditable());
            assertFalse(((JPanel)field("fieldGroup14")).isVisible());
            assertTrue(((JLabel)field("titleLabel")).getText().contains("Verifikasi"));
            render("admin-verifikasi");return null;
        });
    }

    @Test void outgoingVerificationSeparatesInstructionsAndEvidenceAndMutesUnavailableActions() throws Exception {
        long id=service.create(admin,new Draft(KELUAR,1,0,2,3,0,day,BigDecimal.ZERO,
                "Baik","Service","Penerima","Periksa unit","PO-TEST",0));
        service.submitOutbound(staff,id,"Selesai",proof);
        service.reviewTask(admin,id,true,"Sesuai");
        panel=edt(()->new WorkflowPanel(admin,KELUAR,service));
        await(()->!(boolean)field("busy") && ((JTable)field("table")).getRowCount()>0);
        edt(()->{selectRow(id);((JButton)field("openTaskButton")).doClick();return null;});
        await(()->((JLabel)field("proofPreview")).getIcon()!=null);
        edt(()->{
            JPanel editor = (JPanel)field("taskPopup");
            editor.setSize(890,490);
            layout(editor);
            JLabel rules=(JLabel)field("rulesLabel");
            JScrollPane details=(JScrollPane)field("detailsAreaScroll");
            assertTrue(rules.getText().contains("Keputusan verifikasi"));
            assertTrue(rules.getY()+rules.getHeight()<=details.getY());
            assertTrue(details.getViewport().getHeight()>0);
            assertFalse(((JPanel)field("fieldGroup14")).isVisible());

            for(String action:java.util.List.of("approveButton","rejectButton","cancelButton")) {
                JButton button=(JButton)field(action);
                assertFalse(button.isEnabled());
                assertFalse(button.isBorderPainted());
                BufferedImage image=new BufferedImage(button.getWidth(),button.getHeight(),BufferedImage.TYPE_INT_RGB);
                var graphics=image.createGraphics();
                button.printAll(graphics);graphics.dispose();
                assertEquals(new java.awt.Color(226,232,240).getRGB(),image.getRGB(3,3));
            }

            JTabbedPane context=(JTabbedPane)field("contextTabs");
            JPanel proof=(JPanel)field("proofPanel");
            assertTrue(context.isEnabledAt(context.indexOfComponent(proof)));
            assertFalse(proof.isVisible());
            context.setSelectedComponent(proof);
            layout(editor);
            assertTrue(proof.isVisible());
            assertTrue(((JLabel)field("proofPreview")).getHeight()>0);
            render("admin-keluar-foto");
            ((JButton)field("backButton")).doClick();
            assertFalse(((JPanel)field("editorPanel")).isVisible());
            assertTrue(((JPanel)field("listPanel")).isVisible());
            return null;
        });
    }

    @Test void creationUsesActualRackBalancesAndOnlyFieldsForItsTransactionKind() throws Exception {
        open(TRANSFER);selectItem(1);readyAt(CABLE_RACK);
        edt(()->{
            JTable balances=(JTable)field("rackTable");
            assertEquals(1,balances.getRowCount());assertEquals(CABLE_RACK,balances.getValueAt(0,0));
            assertTrue(box("destinationLocationInput").isVisible());assertFalse(box("supplierInput").isVisible());
            render("admin-transfer");
            JTabbedPane context=(JTabbedPane)field("contextTabs");
            JScrollPane rackScroll=(JScrollPane)field("rackScroll");
            context.setSelectedComponent(rackScroll);
            JPanel editor = (JPanel)field("taskPopup");
            editor.setSize(890,490);
            layout(editor);
            assertTrue(rackScroll.getViewport().getHeight()>=3*balances.getRowHeight());
            assertEquals(rackScroll.getViewport().getWidth(),balances.getColumnModel().getTotalColumnWidth());
            int rackNameWidth=balances.prepareRenderer(balances.getCellRenderer(0,0),0,0).getPreferredSize().width;
            assertTrue(balances.getCellRect(0,0,false).width>=rackNameWidth);
            render("admin-saldo-rak");
            ((JButton)field("backButton")).doClick();
            render("daftar-penugasan");
            return null;
        });
    }

    private void selectRow(long id) throws Exception {
        if(((JPanel)field("editorPanel")).isVisible())((JButton)field("backButton")).doClick();
        @SuppressWarnings("unchecked") var tasks=(java.util.List<Task>)field("tasks");
        JTable table=(JTable)field("table");
        for(int i=0;i<tasks.size();i++)if(tasks.get(i).id()==id) {
            int row=table.convertRowIndexToView(i);table.setRowSelectionInterval(row,row);return;
        }
        throw new AssertionError("Task missing: "+id);
    }

    private void render(String name) throws Exception {
        if(!Boolean.getBoolean("warehouse.preview"))return;
        JPanel page = ((JPanel)field("editorPanel")).isVisible() ? (JPanel)field("taskPopup") : panel;
        page.setSize(1160,800);layout(page);
        BufferedImage image=new BufferedImage(1160,800,BufferedImage.TYPE_INT_RGB);
        var graphics=image.createGraphics();
        graphics.setRenderingHint(java.awt.RenderingHints.KEY_TEXT_ANTIALIASING,java.awt.RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        graphics.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING,java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
        page.printAll(graphics);graphics.dispose();
        var path=java.nio.file.Path.of("target","preview-"+name+".png");ImageIO.write(image,"png",path.toFile());
    }
    private static void layout(java.awt.Component component) {
        if(component instanceof java.awt.Container container) {
            container.doLayout();for(var child:container.getComponents())layout(child);
        }
    }
}
