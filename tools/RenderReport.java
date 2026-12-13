import com.mycompany.warehouse.system.service.InventoryReportService;
import com.mycompany.warehouse.system.service.WorkflowService.Report;
import java.util.*;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import net.sf.jasperreports.engine.JasperPrintManager;

/** Verifies runtime report compilation from the packaged application, without database access. */
class RenderReport {
    public static void main(String[] args) throws Exception {
        System.setProperty("java.awt.headless","true");
        String[] columns={"Referensi","Jenis","PO","Tanggal","Barang","Jumlah","Staf","Status","Selesai"};
        List<Object[]> rows=new ArrayList<>();
        rows.add(new Object[]{"BK-2026-EXAMPLE","KELUAR","PO-2026-001","2026-11-29","UPS 1000 VA",2,"Staf contoh","MENUNGGU_VERIFIKASI_ADMIN",""});
        var report=InventoryReportService.build(new Report(columns,rows),"Status barang keluar","Data contoh untuk pemeriksaan tampilan");
        var image=JasperPrintManager.printPageToImage(report,0,1f);
        BufferedImage page=new BufferedImage(842,595,BufferedImage.TYPE_INT_RGB);
        var graphics=page.createGraphics();graphics.drawImage(image,0,0,null);graphics.dispose();
        ImageIO.write(page,"png",new java.io.File("target/preview-status-report.png"));
        System.out.println("Packaged Jasper report compiled and rendered successfully.");
    }
}
