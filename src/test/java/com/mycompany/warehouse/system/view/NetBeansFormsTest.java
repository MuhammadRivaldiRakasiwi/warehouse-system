package com.mycompany.warehouse.system.view;

import java.beans.Introspector;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import javax.swing.SwingUtilities;
import javax.xml.parsers.DocumentBuilderFactory;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Element;
import static org.junit.jupiter.api.Assertions.*;

class NetBeansFormsTest {
    @Test void formDescriptorsMatchCompiledSwingComponentsAndProperties() throws Exception {
        for(Class<?> form:new Class<?>[]{WorkflowPanel.class,MonitoringPanel.class,BarangPanel.class,UserPanel.class,SupplierPanel.class,
                RakPanel.class,DashboardAdmin.class,DashboardManager.class,DashboardStaff.class,LoginPanel.class,FormLogin.class,ContentFrame.class}) {
            Path path=Path.of("src/main/java/com/mycompany/warehouse/system/view",form.getSimpleName()+".form");
            var factory=DocumentBuilderFactory.newInstance();factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl",true);
            var xml=factory.newDocumentBuilder().parse(path.toFile());Set<String> names=new HashSet<>();
            var all=xml.getElementsByTagName("*");
            for(int i=0;i<all.getLength();i++) {
                Element node=(Element)all.item(i);
                if(!node.getTagName().equals("Component") && !node.getTagName().equals("Container"))continue;
                String name=node.getAttribute("name");assertTrue(names.add(name),"Duplicate form component: "+name);
                Class<?> type=Class.forName(node.getAttribute("class"));assertEquals(type,form.getDeclaredField(name).getType());
                Set<String> properties=new HashSet<>();
                for(var property:Introspector.getBeanInfo(type).getPropertyDescriptors())if(property.getWriteMethod()!=null)properties.add(property.getName());
                for(int j=0;j<node.getChildNodes().getLength();j++) {
                    var child=node.getChildNodes().item(j);if(!(child instanceof Element props) || !props.getTagName().equals("Properties"))continue;
                    var declared=props.getElementsByTagName("Property");
                    for(int k=0;k<declared.getLength();k++)assertTrue(properties.contains(((Element)declared.item(k)).getAttribute("name")),name+" has an unknown bean property");
                }
            }
            assertFalse(names.isEmpty());
        }
    }
    @Test void designerConstructorsInitializeWithoutDatabaseOrSession() throws Exception {
        SwingUtilities.invokeAndWait(()->{
            WorkflowPanel tasks=new WorkflowPanel();MonitoringPanel monitoring=new MonitoringPanel();
            tasks.setSize(1160,800);tasks.doLayout();monitoring.setSize(1160,800);monitoring.doLayout();
            assertTrue(tasks.getComponentCount()>0);assertTrue(monitoring.getComponentCount()>0);
        });
    }
}
