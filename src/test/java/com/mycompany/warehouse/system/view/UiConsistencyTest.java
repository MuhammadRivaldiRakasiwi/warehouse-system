package com.mycompany.warehouse.system.view;

import java.awt.*;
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
                panel.setSize(1060,740);layout(panel);layout(panel);render(panel,"pengguna-terpilih");
            }catch(Exception ex){throw new RuntimeException(ex);}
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
