package com.mycompany.warehouse.system.view;

import java.net.*;
import java.nio.file.*;
import java.util.ArrayList;
import javax.xml.parsers.DocumentBuilderFactory;
import org.junit.jupiter.api.*;
import org.w3c.dom.*;
import static org.junit.jupiter.api.Assertions.*;

/** Reads descriptor values with installed NetBeans editors, without controlling the IDE. */
class NetBeansEditorCompatibilityTest {
    @Test void installedNetBeansEditorCanReadFormBorders() throws Exception {
        Path installation=Path.of(System.getProperty("warehouse.netbeansHome","C:/Program Files/Apache NetBeans"));
        Assumptions.assumeTrue(Files.isDirectory(installation),"Optional validation against an installed NetBeans.");
        var urls=new ArrayList<URL>();
        for(String cluster:new String[]{"platform","ide","java"}) {
            Path modules=installation.resolve(cluster);
            if(Files.isDirectory(modules))try(var files=Files.walk(modules)) {
                for(Path jar:files.filter(p->p.toString().endsWith(".jar")).toList())urls.add(jar.toUri().toURL());
            }
        }
        ClassLoader original=Thread.currentThread().getContextClassLoader();
        var lafLogger=java.util.logging.Logger.getLogger("org.netbeans.modules.form.FormLAF");
        var originalLevel=lafLogger.getLevel();lafLogger.setLevel(java.util.logging.Level.OFF);
        try(URLClassLoader loader=new URLClassLoader(urls.toArray(URL[]::new),ClassLoader.getPlatformClassLoader())) {
            Thread.currentThread().setContextClassLoader(loader);
            Class<?> borderType=loader.loadClass("org.netbeans.modules.form.editors2.BorderEditor");
            int checked=0;
            try(var files=Files.list(Path.of("src/main/java/com/mycompany/warehouse/system/view"))) {
                for(Path path:files.filter(p->p.toString().endsWith(".form")).toList()) {
                    var factory=DocumentBuilderFactory.newInstance();factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl",true);
                    var doc=factory.newDocumentBuilder().parse(path.toFile());
                    var properties=doc.getElementsByTagName("Property");
                    for(int i=0;i<properties.getLength();i++) {
                        Element property=(Element)properties.item(i);
                        String editor=property.getAttribute("editor");
                        Class<?> type=editor.equals(borderType.getName())?borderType:null;
                        if(type==null)continue;
                        Element value=null;
                        for(Node node=property.getFirstChild();node!=null;node=node.getNextSibling())if(node instanceof Element element){value=element;break;}
                        assertNotNull(value);
                        Object instance=type.getDeclaredConstructor().newInstance();
                        if(type==borderType) {
                            var context=borderType.getDeclaredField("propertyContext");context.setAccessible(true);
                            context.set(instance,loader.loadClass("org.netbeans.modules.form.FormPropertyContext$EmptyImpl").getMethod("getInstance").invoke(null));
                        }
                        try{type.getMethod("readFromXML",Node.class).invoke(instance,value);}
                        catch(java.lang.reflect.InvocationTargetException ex){throw new AssertionError(path.getFileName()+": NetBeans cannot read "+property.getAttribute("name"),ex.getCause());}
                        checked++;
                    }
                }
            }
            assertTrue(checked>30,"Expected to validate actual form values.");
        } finally {Thread.currentThread().setContextClassLoader(original);lafLogger.setLevel(originalLevel);}
    }
}
