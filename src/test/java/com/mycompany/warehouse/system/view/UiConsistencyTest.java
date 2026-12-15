package com.mycompany.warehouse.system.view;

import com.mycompany.warehouse.system.service.DashboardService.LowStockItem;
import com.mycompany.warehouse.system.service.DashboardService.PendingVerifications;
import java.awt.*;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.lang.reflect.*;
import java.nio.file.*;
import java.util.List;
import javax.imageio.ImageIO;
import javax.swing.*;
import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;

/** Exercises the real layouts and local data binding without accessing the warehouse. */
class UiConsistencyTest {
    @BeforeAll static void theme() throws Exception {
        SwingUtilities.invokeAndWait(()->{
            try{UIManager.setLookAndFeel("javax.swing.plaf.nimbus.NimbusLookAndFeel");}
            catch(Exception ex){throw new IllegalStateException(ex);}
        });
    }

    @Test void allPagesRenderAtTheAvailableContentSizeWithoutDatabaseAccess() throws Exception {
        Assumptions.assumeFalse(GraphicsEnvironment.isHeadless(),"Legacy NetBeans forms include AWT Label components.");
        SwingUtilities.invokeAndWait(()->{
            try {
                JPanel[] panels={new BarangPanel(false),new UserPanel(false),new SupplierPanel(false),new RakPanel(false),
                    new DashboardAdmin(false),new DashboardManager(false),new DashboardStaff(false),new MonitoringPanel()};
                String[] names={"barang","pengguna","pemasok","rak","dashboard-admin","dashboard-manager","dashboard-staf","pemantauan"};
                for(int i=0;i<panels.length;i++) {
                    JPanel panel=panels[i];panel.setSize(1060,740);layout(panel);layout(panel);
                    assertEquals(Color.WHITE,panel.getBackground());
                    assertTrue(panel.getLayout() instanceof BorderLayout);
                    assertTrue(panel.getComponentCount()>=2);
                    assertTablesHaveRoom(panel);
                    render(panel,names[i]);
                    panel.setSize(890,640);layout(panel);layout(panel);assertTablesHaveRoom(panel);
                }
            }catch(Exception ex){throw new RuntimeException(ex);}
        });
    }

    @Test void tablesFillLargeViewportsAcrossRolesIncludingInactiveTabs() throws Exception {
        Assumptions.assumeFalse(GraphicsEnvironment.isHeadless());
        SwingUtilities.invokeAndWait(() -> {
            try {
                for (JPanel panel : List.of(new DashboardAdmin(false),new DashboardManager(false),
                        new DashboardStaff(false),new UserPanel(false),new RakPanel(false),
                        new BarangPanel(false),new SupplierPanel(false),new MonitoringPanel(),new WorkflowPanel())) {
                    if (panel instanceof MonitoringPanel) {
                        ((JTable)field(panel,"table")).setModel(new javax.swing.table.DefaultTableModel(
                                new String[]{"Rak","Barang","Stok"},1));
                    }
                    for (int width : new int[]{1060,1650,2300}) {
                        panel.setSize(width,800);
                        layout(panel); layout(panel); layout(panel);
                        checkTableWidths(panel);
                    }
                }
            } catch (Exception ex) { throw new RuntimeException(ex); }
        });
    }

    private static void checkTableWidths(Component component) {
        if (component instanceof JTable table) assertFullWidth(table);
        else if (component instanceof Container parent)
            for (Component child : parent.getComponents()) checkTableWidths(child);
    }

    private static void assertFullWidth(JTable table) {
        int viewport = ((JViewport)table.getParent()).getExtentSize().width;
        assertTrue(viewport > 0);
        assertEquals(viewport,table.getWidth(),table.getColumnName(0));
        assertEquals(viewport,table.getColumnModel().getTotalColumnWidth(),table.getColumnName(0));
    }

    @Test void liveUpdatesRetainSelectionByIdAndLeaveUnchangedModelsAlone() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            JTable table = new JTable();
            String[] columns = {"ID","Barang"};
            table.setAutoCreateRowSorter(true);
            var original = List.of(new Object[]{1,"Zeta"},new Object[]{2,"Alpha"});
            table.setModel(com.mycompany.warehouse.system.util.TableUtil.readOnlyModel(columns,original));
            table.getRowSorter().toggleSortOrder(1);
            table.setRowSelectionInterval(0,0);
            LiveRefresh.updateRows(table,null,original,() -> fail("Unchanged table was replaced"));
            var changed = List.of(new Object[]{3,"Abu"},new Object[]{2,"Alpha"},new Object[]{1,"Zeta"});
            LiveRefresh.updateRows(table,null,changed,() -> table.setModel(
                    com.mycompany.warehouse.system.util.TableUtil.readOnlyModel(columns,changed)));
            assertEquals(1,table.getSelectedRow());
            assertEquals(2,table.getValueAt(table.getSelectedRow(),0));
            assertEquals(1,table.getRowSorter().getSortKeys().get(0).getColumn());
        });
    }

    @Test void masterEditorsStaySeparateAndCancelWithoutReloading() throws Exception {
        Assumptions.assumeFalse(GraphicsEnvironment.isHeadless());
        SwingUtilities.invokeAndWait(() -> {
            try {
                for (JPanel panel : List.of(new BarangPanel(false), new UserPanel(false),
                        new SupplierPanel(false), new RakPanel(false))) {
                    JPanel editor = (JPanel)field(panel, "panel6");
                    assertNull(editor.getParent());
                    ((JButton)field(panel, "addButton")).doClick();
                    editor.setSize(editor.getPreferredSize());
                    layout(editor);
                    layout(editor);
                    JButton save = (JButton)field(panel, panel instanceof SupplierPanel ? "jButton2" : "btnSimpan");
                    JButton cancel = (JButton)field(panel, panel instanceof SupplierPanel ? "jButton5" : "btnReset");
                    assertTrue(save.isVisible() && save.isEnabled());
                    assertTrue(cancel.getX()+cancel.getWidth() <= cancel.getParent().getWidth());
                    assertFalse(((JButton)field(panel, panel instanceof BarangPanel ? "btnDelete" : "btnHapus")).isVisible());
                    render(editor, "form-" + panel.getClass().getSimpleName());
                    cancel.doClick();
                    assertEquals(-1,field(panel,"selectedId"));
                }
                BarangPanel panel = new BarangPanel(false);
                Method load = BarangPanel.class.getDeclaredMethod("tampilkanTabel",List.class);
                load.setAccessible(true);
                load.invoke(panel,List.<Object[]>of(new Object[]{42,"ITM-001","UPS","Listrik","unit"}));
                JTable table = (JTable)field(panel,"tableBarang");
                for (int width : new int[]{890, 1280}) {
                    panel.setSize(width,640);
                    layout(panel);
                    layout(panel);
                    assertEquals(0,table.getColumnModel().getColumn(0).getWidth());
                    assertEquals(table.getParent().getWidth(),table.getColumnModel().getTotalColumnWidth());
                    assertTrue(table.getWidth() > width * 0.85);
                }
                render(panel,"barang-terisi");
            } catch (Exception ex) { throw new RuntimeException(ex); }
        });
    }

    @Test
    @org.junit.jupiter.api.condition.EnabledIfSystemProperty(named="warehouse.testDialogs",matches="true")
    void modalEditorCanCloseViaWindowAndEscapeAndReopen() throws Exception {
        Assumptions.assumeFalse(GraphicsEnvironment.isHeadless());
        SwingUtilities.invokeAndWait(() -> {
            JFrame frame = new JFrame("Pengujian pop-up");
            try {
                BarangPanel panel = new BarangPanel(false);
                frame.setContentPane(panel);
                frame.setSize(890,640);
                frame.setLocationRelativeTo(null);
                frame.setVisible(true);
                JPanel editor = (JPanel)field(panel,"panel6");
                JTextField input = (JTextField)field(panel,"inputNama");
                JButton add = (JButton)field(panel,"addButton");
                for (boolean escape : new boolean[]{false,true}) {
                    var checked = new java.util.concurrent.atomic.AtomicBoolean();
                    Timer close = new Timer(150, e -> {
                        if (SwingUtilities.getWindowAncestor(editor) instanceof JDialog dialog) {
                            checked.set(dialog.isModal() && dialog.isShowing() && input.getText().isEmpty());
                            input.setText("Batal");
                            if (escape) {
                                JRootPane root = dialog.getRootPane();
                                var action = root.getActionForKeyStroke(KeyStroke.getKeyStroke("ESCAPE"));
                                if (action != null) action.actionPerformed(new java.awt.event.ActionEvent(root,0,"escape"));
                            } else {
                                dialog.dispatchEvent(new java.awt.event.WindowEvent(dialog,java.awt.event.WindowEvent.WINDOW_CLOSING));
                            }
                            if (dialog.isShowing()) dialog.dispose();
                        }
                    });
                    close.setRepeats(false);
                    close.start();
                    add.doClick(0);
                    close.stop();
                    assertTrue(checked.get());
                    assertEquals("",input.getText());
                    assertNull(editor.getParent());
                }
            } catch (Exception ex) { throw new RuntimeException(ex); }
            finally { frame.dispose(); }
        });
    }

    @Test void verificationNotificationsOpenOnlyPendingKindsAndClear() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try {
                DashboardAdmin dashboard = new DashboardAdmin(false);
                var opened = new java.util.ArrayList<String>();
                dashboard.onVerification(opened::add);
                dashboard.showVerifications(new PendingVerifications(1, 3, 2));
                dashboard.setSize(890,640);
                layout(dashboard);
                layout(dashboard);
                JLabel status = (JLabel)field(dashboard,"verificationStatus");
                assertEquals("6 laporan menunggu verifikasi",status.getText());
                assertTrue(status.getWidth() >= status.getPreferredSize().width);
                JButton outbound = (JButton)field(dashboard,"outboundButton");
                assertEquals("Barang keluar (3)",outbound.getText());
                outbound.doClick();
                ((JButton)field(dashboard,"inboundButton")).doClick();
                ((JButton)field(dashboard,"transferButton")).doClick();
                assertEquals(List.of("KELUAR","MASUK","TRANSFER"),opened);
                assertTablesHaveRoom(dashboard);
                render(dashboard,"dashboard-verifikasi");
                dashboard.showVerifications(new PendingVerifications(1,0,0));
                assertFalse(outbound.isVisible());
                dashboard.showVerifications(new PendingVerifications(0,0,0));
                assertFalse(((JPanel)field(dashboard,"verificationActions")).isVisible());
                assertTrue(status.getText().startsWith("Tidak ada"));
            } catch (Exception ex) { throw new RuntimeException(ex); }
        });
    }

    @Test void sortedAndFilteredUserSelectionStillPopulatesTheCorrectRecord() throws Exception {
        Assumptions.assumeFalse(GraphicsEnvironment.isHeadless());
        SwingUtilities.invokeAndWait(()->{
            try {
                UserPanel panel=new UserPanel(false);
                Method load=UserPanel.class.getDeclaredMethod("tampilkanData",List.class);load.setAccessible(true);
                load.invoke(panel,List.of(new Object[]{1,"zeta","Zeta Staff","zeta@example.test","staff"},
                        new Object[]{2,"alpha","Alpha Admin","alpha@example.test","admin"}));
                JTable table=(JTable)field(panel,"jTable1");
                table.getRowSorter().toggleSortOrder(0);table.setRowSelectionInterval(0,0);
                assertEquals("alpha",((JTextField)field(panel,"txtUsername")).getText());
                assertEquals(2,field(panel,"selectedId"));
                assertTrue(((JButton)field(panel,"btnHapus")).isEnabled());
                ((JTextField)field(panel,"txtSearch")).setText("zeta");
                assertEquals(1,table.getRowCount());table.setRowSelectionInterval(0,0);
                assertEquals("zeta",((JTextField)field(panel,"txtUsername")).getText());
                assertEquals(1,field(panel,"selectedId"));
                table.getActionMap().get("editSelection").actionPerformed(null);
                JPanel editor = (JPanel)field(panel,"panel6");
                editor.setSize(editor.getPreferredSize());
                layout(editor);layout(editor);
                render(editor,"pengguna-terpilih");
                assertTrue(((JButton)field(panel,"btnHapus")).isVisible());
                ((JButton)field(panel,"btnReset")).doClick();
                assertEquals(-1,field(panel,"selectedId"));
                assertEquals("zeta",((JTextField)field(panel,"txtSearch")).getText());
            }catch(Exception ex){throw new RuntimeException(ex);}
        });
    }

    @Test void supplierColumnsFitContentUpToTheFormLimits() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try {
                SupplierPanel panel = new SupplierPanel(false);
                Method load = SupplierPanel.class.getDeclaredMethod("tampilkanData", List.class);
                load.setAccessible(true);
                JTable table = (JTable) field(panel, "jTable4");
                JScrollPane scroll = (JScrollPane) field(panel, "jScrollPane5");
                String address = "Jalan Raya Bekasi km 25, Gedung Gudang Timur, Blok A nomor 128, Jakarta Timur";
                List<Object[]> rows = List.of(
                        new Object[]{1, "SUP-001", "CV Sinar Jaya Abadi", "02188005678",
                            "order@sinarjaya.example.com", "Rina Lestari", address},
                        new Object[]{2, "SUP-002", "PT Lestari Indah", "081234567890",
                            "ptindahlestari@example.com", "Bagus", "Jakarta"});
                load.invoke(panel, rows);
                panel.setSize(890, 640);
                layout(panel);
                layout(panel);

                assertEquals(JTable.AUTO_RESIZE_OFF, table.getAutoResizeMode());
                int expectedCodeWidth = table.prepareRenderer(table.getCellRenderer(0, 0), 0, 0)
                        .getPreferredSize().width + table.getColumnModel().getColumnMargin();
                assertTrue(table.getColumnModel().getColumn(0).getWidth() >= expectedCodeWidth);
                assertEquals(260, table.getColumnModel().getColumn(5).getWidth());
                assertTrue(scroll.getHorizontalScrollBar().isVisible());
                assertTablesHaveRoom(panel);

                Rectangle addressCell = table.getCellRect(0, 5, false);
                MouseEvent hover = new MouseEvent(table, MouseEvent.MOUSE_MOVED, 0, 0,
                        addressCell.x + 2, addressCell.y + 2, 0, false);
                assertEquals(address, table.getToolTipText(hover));
                render(panel, "pemasok-lebar-kolom");

                JTextField search = (JTextField) field(panel, "jTextField8");
                search.setText("SUP-002");
                assertEquals(1, table.getRowCount());
                assertEquals(260, table.getColumnModel().getColumn(5).getWidth());

                load.invoke(panel, List.<Object[]>of(rows.get(1)));
                assertTrue(table.getColumnModel().getColumn(5).getPreferredWidth() < 260);

                assertEquals("PT Lestari Indah", table.getValueAt(0, 1));
                for (int width : new int[]{1650,1060,2300,890}) {
                    panel.setSize(width,640);
                    layout(panel); layout(panel); layout(panel);
                    assertFullWidth(table);
                }
                panel.setSize(1650,680);
                search.setText("");
                load.invoke(panel,rows);
                layout(panel); layout(panel); layout(panel);
                assertFullWidth(table);
                render(panel,"pemasok-full");
            } catch (Exception ex) {
                throw new RuntimeException(ex);
            }
        });
    }

    @Test void loginCanTogglePasswordVisibilityAndPreservesActionBinding() throws Exception {
        SwingUtilities.invokeAndWait(()->{
            try {
                LoginPanel panel=new LoginPanel();
                JTextField username=panel.usernameField();JPasswordField password=panel.passwordField();JButton submit=panel.submitButton();
                java.util.concurrent.atomic.AtomicInteger clicks=new java.util.concurrent.atomic.AtomicInteger();
                submit.addActionListener(e->clicks.incrementAndGet());
                char echo=password.getEchoChar();
                JCheckBox toggle=(JCheckBox)field(panel,"showPassword");toggle.doClick();assertEquals(0,password.getEchoChar());
                toggle.doClick();assertEquals(echo,password.getEchoChar());submit.doClick();assertEquals(1,clicks.get());
                panel.busy(true);assertFalse(username.isEnabled());assertFalse(password.isEnabled());assertFalse(toggle.isEnabled());
                panel.busy(false);panel.status("Lengkapi username dan password untuk masuk.",true);
                panel.setSize(960,640);layout(panel);layout(panel);render(panel,"login");
            }catch(Exception ex){throw new RuntimeException(ex);}
        });
    }

    @Test void reportActionsAreAboveTheMonitoringTable() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try {
                MonitoringPanel panel = new MonitoringPanel();
                panel.setSize(890, 640);
                layout(panel);
                JPanel actions = (JPanel) field(panel, "actionsPanel");
                for (String name : List.of("exportButton", "printButton", "serialButton")) {
                    assertSame(actions, ((JButton) field(panel, name)).getParent());
                }
                JScrollPane table = (JScrollPane) field(panel, "tableScroll");
                int actionsBottom = SwingUtilities.convertPoint(actions, 0, actions.getHeight(), panel).y;
                int tableTop = SwingUtilities.convertPoint(table, 0, 0, panel).y;
                assertTrue(actionsBottom <= tableTop);
                assertTablesHaveRoom(panel);
            } catch (Exception ex) {
                throw new RuntimeException(ex);
            }
        });
    }

    @Test void adminStockNotificationOpensTheEditableDetailsTab() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try {
                DashboardAdmin panel = new DashboardAdmin(false);
                Method showLowStock = DashboardAdmin.class.getDeclaredMethod("showLowStock", List.class);
                showLowStock.setAccessible(true);
                JTable table = (JTable) field(panel, "lowStockTable");
                JLabel status = (JLabel) field(panel, "lowStockStatus");
                JTabbedPane tabs = (JTabbedPane) field(panel, "tabs19");

                table.getColumnModel().getColumn(1).setPreferredWidth(240);
                showLowStock.invoke(panel, List.of(new LowStockItem("LOW", "Kabel", 9, "pcs")));
                assertEquals("1 barang memiliki stok di bawah 10.", status.getText());
                assertEquals(9L, table.getValueAt(0, 2));
                assertEquals(240, table.getColumnModel().getColumn(1).getPreferredWidth());
                assertFalse(table.isCellEditable(0, 2));

                ((JButton) field(panel, "lowStockDetailsButton")).doClick();
                assertSame(field(panel, "lowStockScrollPane"), tabs.getSelectedComponent());
                panel.setSize(890, 640);
                layout(panel);
                layout(panel);
                assertTablesHaveRoom(panel);
                render(panel, "dashboard-admin-stok-rendah");

                showLowStock.invoke(panel, List.of());
                assertEquals("Tidak ada barang dengan stok di bawah 10.", status.getText());
                assertEquals(0, table.getRowCount());
            } catch (Exception ex) {
                throw new RuntimeException(ex);
            }
        });
    }

    private static Object field(Object object,String name)throws Exception {
        Field field=object.getClass().getDeclaredField(name);field.setAccessible(true);return field.get(object);
    }
    private static void assertTablesHaveRoom(Component component) {
        if(!component.isVisible())return;
        if(component instanceof JScrollPane scroll && scroll.getViewport().getView() instanceof JTable) {
            assertTrue(scroll.getWidth()>250,"Table viewport is too narrow: "+scroll.getWidth());
            assertTrue(scroll.getHeight()>100,"Table viewport is too short: "+scroll.getHeight());
        }
        if(component instanceof Container parent)for(Component child:parent.getComponents())assertTablesHaveRoom(child);
    }
    private static void layout(Component component) {
        if(component instanceof Container parent){parent.doLayout();for(Component child:parent.getComponents())layout(child);}
    }
    private static void render(JPanel panel,String name)throws Exception {
        if(!Boolean.getBoolean("warehouse.preview"))return;
        BufferedImage image=new BufferedImage(panel.getWidth(),panel.getHeight(),BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics=image.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        panel.printAll(graphics);graphics.dispose();Path path=Path.of("target","preview-"+name+".png");
        Files.createDirectories(path.getParent());ImageIO.write(image,"png",path.toFile());
    }
}
