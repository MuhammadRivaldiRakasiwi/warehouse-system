import com.mycompany.warehouse.system.view.WorkflowPanel;
import com.mycompany.warehouse.system.view.MonitoringPanel;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import javax.imageio.ImageIO;
import javax.swing.*;

/** Offscreen Swing smoke test. Does not open windows or connect to the database. */
class RenderForms {
    private static void layout(Component component) {
        if(component instanceof Container container) {
            container.doLayout();
            for(Component child:container.getComponents())layout(child);
        }
    }
    public static void main(String[] args) throws Exception {
        System.setProperty("java.awt.headless","true");
        SwingUtilities.invokeAndWait(() -> {
            try {
                String[] names={"workflow","keluar","transfer","monitoring"};
                JPanel[] panels={new WorkflowPanel(),new WorkflowPanel(null,"KELUAR"),new WorkflowPanel(null,"TRANSFER"),new MonitoringPanel()};
                for(int i=0;i<panels.length;i++) {
                    JPanel panel=panels[i];panel.setSize(1160,800);layout(panel);
                    BufferedImage image=new BufferedImage(1160,800,BufferedImage.TYPE_INT_RGB);
                    Graphics2D graphics=image.createGraphics();panel.printAll(graphics);graphics.dispose();
                    Path path=Path.of("target","preview-"+names[i]+".png");Files.createDirectories(path.getParent());
                    ImageIO.write(image,"png",path.toFile());System.out.println("Rendered "+path);
                }
            }catch(Exception ex){throw new RuntimeException(ex);}
        });
    }
}
