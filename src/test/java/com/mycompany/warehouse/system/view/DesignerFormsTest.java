package com.mycompany.warehouse.system.view;

import java.awt.*;
import java.nio.file.*;
import java.util.Map;
import javax.swing.*;
import javax.xml.parsers.DocumentBuilderFactory;
import org.junit.jupiter.api.*;
import org.w3c.dom.*;
import static org.junit.jupiter.api.Assertions.*;

class DesignerFormsTest {
    @Test void runtimeKeepsTheSameComponentParentsAndLayoutsAsDesigner() throws Exception {
        Assumptions.assumeFalse(GraphicsEnvironment.isHeadless());
        SwingUtilities.invokeAndWait(()->{
            try {
                JPanel[] forms={new BarangPanel(false),new UserPanel(false),new SupplierPanel(false),new RakPanel(false),
                    new DashboardAdmin(false),new DashboardManager(false),new DashboardStaff(false),new MonitoringPanel(),new WorkflowPanel(),new LoginPanel()};
                for(JPanel form:forms) {
                    Path path=Path.of("src/main/java/com/mycompany/warehouse/system/view",form.getClass().getSimpleName()+".form");
                    var factory=DocumentBuilderFactory.newInstance();factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl",true);
                    Element xml=factory.newDocumentBuilder().parse(path.toFile()).getDocumentElement();
                    verify(xml,form,form);
                    Element detached=direct(xml,"NonVisualComponents");
                    if(detached!=null) {
                        for(Node node=detached.getFirstChild();node!=null;node=node.getNextSibling()) {
                            if(node instanceof Element child && child.getTagName().equals("Container")) {
                                JPanel editor=(JPanel)field(form,child.getAttribute("name"));
                                assertNull(editor.getParent());
                                verify(child,editor,form);
                            }
                        }
                    }
                }
            }catch(Exception ex){throw new RuntimeException(ex);}
        });
    }

    @Test void designerColorsSizesAndGridConstraintsSurviveRuntimeStateUpdates() throws Exception {
        SwingUtilities.invokeAndWait(()->{
            try {
                WorkflowPanel form=new WorkflowPanel();
                JButton button=(JButton)field(form,"createButton");
                JPanel fields=(JPanel)field(form,"formPanel");Component group=(Component)field(form,"fieldGroup0");
                GridBagLayout layout=(GridBagLayout)fields.getLayout();GridBagConstraints constraints=layout.getConstraints(group);
                constraints.insets=new Insets(17,19,23,29);layout.setConstraints(group,constraints);
                Color custom=new Color(91,33,182);Dimension size=new Dimension(310,47);Font font=new Font("Segoe UI",Font.BOLD,15);
                button.setBackground(custom);button.setPreferredSize(size);button.setFont(font);
                WarehouseTheme.install(form);
                var update=WorkflowPanel.class.getDeclaredMethod("updateControls");update.setAccessible(true);update.invoke(form);
                assertEquals(custom,button.getBackground());assertEquals(size,button.getPreferredSize());assertEquals(font,button.getFont());
                assertEquals(constraints.insets,layout.getConstraints(group).insets);
                assertSame(fields,group.getParent());
            }catch(Exception ex){throw new RuntimeException(ex);}
        });
    }

    @Test void designerColumnWidthsSurviveDataModelReloads() throws Exception {
        SwingUtilities.invokeAndWait(()->{
            JTable table=new JTable(new javax.swing.table.DefaultTableModel(new String[]{"Nama","Status"},0));
            table.getColumnModel().getColumn(0).setPreferredWidth(237);
            DesignerSupport.preserveColumnSettings(table);
            table.setModel(new javax.swing.table.DefaultTableModel(new String[]{"Nama","Status"},0));
            assertEquals(237,table.getColumnModel().getColumn(0).getPreferredWidth());
        });
    }

    @Test void descriptorsRetainActionHandlersAndCardNames() throws Exception {
        for(String name:new String[]{"BarangPanel","UserPanel","SupplierPanel","RakPanel","DashboardAdmin","DashboardManager","DashboardStaff","ContentFrame"}) {
            Path dir=Path.of("src/main/java/com/mycompany/warehouse/system/view");
            var document=DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(dir.resolve(name+".form").toFile());
            String source=Files.readString(dir.resolve(name+".java"));
            var handlers=document.getElementsByTagName("EventHandler");
            for(int i=0;i<handlers.getLength();i++)assertTrue(source.contains(((Element)handlers.item(i)).getAttribute("handler")),name+" lost an event binding");
        }
        String workflow=Files.readString(Path.of("src/main/java/com/mycompany/warehouse/system/view/WorkflowPanel.form"));
        for(String card:new String[]{"fieldGroup2","fieldGroup13","fieldGroup12","inboundDetailsPanel","outboundDetailsPanel"})
            assertTrue(workflow.contains("cardName=\""+card+"\""),"Missing editable card: "+card);
    }

    private static void verify(Element xml,Component component,Object form)throws Exception {
        Element layout=direct(xml,"Layout");
        if(layout!=null && component instanceof JPanel panel) {
            String type=layout.getAttribute("class");
            Map<String,Class<?>> layouts=Map.of("DesignBorderLayout",BorderLayout.class,"DesignGridBagLayout",GridBagLayout.class,
                "DesignGridLayout",GridLayout.class,"DesignFlowLayout",FlowLayout.class,"DesignCardLayout",CardLayout.class);
            for(var entry:layouts.entrySet())if(type.endsWith(entry.getKey()))assertInstanceOf(entry.getValue(),panel.getLayout());
        }
        Element children=direct(xml,"SubComponents");if(children==null)return;
        for(Node node=children.getFirstChild();node!=null;node=node.getNextSibling())if(node instanceof Element child) {
            Component bean=(Component)field(form,child.getAttribute("name"));
            if(component instanceof JScrollPane scroll)assertSame(bean,scroll.getViewport().getView());
            else assertSame(component,bean.getParent(),form.getClass().getSimpleName()+" reparented "+child.getAttribute("name"));
            verify(child,bean,form);
        }
    }
    private static Element direct(Element element,String tag) {
        for(Node node=element.getFirstChild();node!=null;node=node.getNextSibling())if(node instanceof Element child && child.getTagName().equals(tag))return child;
        return null;
    }
    private static Object field(Object object,String name)throws Exception {
        var field=object.getClass().getDeclaredField(name);field.setAccessible(true);return field.get(object);
    }
}
