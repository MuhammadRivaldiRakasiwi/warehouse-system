package com.mycompany.warehouse.system.service;

import java.util.ArrayList;
import java.util.List;
import net.sf.jasperreports.engine.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class InventoryReportServiceTest {
    @Test void inventoryAndHistorySnapshotsCompileFillAndRenderIncludingMultiplePages() throws Exception {
        List<Object[]> rows=new ArrayList<>();
        for(int i=0;i<80;i++)rows.add(new Object[]{"REF-"+i,"2025-01-01","UPS 1000 VA","RAK-A",i,0,"Menunggu Verifikasi Admin"});
        JasperPrint report=InventoryReportService.build(new WorkflowService.Report(new String[]{"Referensi","Tanggal","Barang","Rak","Jumlah","Saldo","Status"},rows),"Riwayat stok","2024-01-01 s.d. 2026-11-29");
        assertTrue(report.getPages().size()>1);assertEquals(842,report.getPageWidth());
        var image=JasperPrintManager.printPageToImage(report,0,1f);assertNotNull(image);
        java.nio.file.Path preview=java.nio.file.Path.of("target/report-swimlane-preview.png");
        java.awt.image.BufferedImage page=new java.awt.image.BufferedImage(842,595,java.awt.image.BufferedImage.TYPE_INT_RGB);
        var graphics=page.createGraphics();graphics.drawImage(image,0,0,null);graphics.dispose();
        javax.imageio.ImageIO.write(page,"png",preview.toFile());
        assertTrue(text(report).contains("REF-79"));assertTrue(text(report).contains("Gudangin.aja"));
    }
    @Test void emptyFilteredReportStillShowsTitleAndColumnHeaders() throws Exception {
        JasperPrint report=InventoryReportService.build(new WorkflowService.Report(new String[]{"Barang","Rak","Saldo"},List.of()),"Stok per rak","Kondisi terkini");
        assertFalse(report.getPages().isEmpty());assertTrue(text(report).contains("Jumlah data: 0"));assertTrue(text(report).contains("Saldo"));
    }
    private static String text(JasperPrint print) {
        StringBuilder text=new StringBuilder();
        for(JRPrintPage page:print.getPages())for(JRPrintElement element:page.getElements())if(element instanceof JRPrintText t)text.append(t.getFullText()).append('\n');
        return text.toString();
    }
}
