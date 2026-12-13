package com.mycompany.warehouse.system.service;

import java.awt.Color;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.sf.jasperreports.engine.*;
import net.sf.jasperreports.engine.data.JRMapCollectionDataSource;
import net.sf.jasperreports.engine.design.*;
import net.sf.jasperreports.engine.type.*;

/** Jasper reports use the exact filtered monitoring snapshot, without a second database query. */
public final class InventoryReportService {
    private InventoryReportService() {}

    public static JasperPrint build(WorkflowService.Report data,String title,String filter) throws JRException {
        JasperDesign design=new JasperDesign();design.setName("GudanginAjaMonitoring");
        design.setPageWidth(842);design.setPageHeight(595);design.setOrientation(OrientationEnum.LANDSCAPE);
        design.setLeftMargin(24);design.setRightMargin(24);design.setTopMargin(22);design.setBottomMargin(22);design.setColumnWidth(794);
        design.setWhenNoDataType(WhenNoDataTypeEnum.ALL_SECTIONS_NO_DETAIL);
        JRDesignBand heading=new JRDesignBand();heading.setHeight(68);
        heading.addElement(label("Gudangin.aja - "+title,0,0,794,24,15,true));
        heading.addElement(label(filter,0,27,794,20,9,false));
        heading.addElement(label("Jumlah data: "+data.rows().size(),0,49,794,17,9,false));design.setTitle(heading);
        JRDesignBand header=new JRDesignBand();header.setHeight(56);
        JRDesignBand detail=new JRDesignBand();detail.setHeight(24);detail.setSplitType(SplitTypeEnum.STRETCH);
        String[] columns=data.columns();int x=0;
        for(int i=0;i<columns.length;i++) {
            int width=i==columns.length-1?794-x:794/columns.length;
            JRDesignField field=new JRDesignField();field.setName("c"+i);field.setValueClass(String.class);design.addField(field);
            JRDesignStaticText cell=label(columns[i],x,0,width,56,8,true);
            cell.setMode(ModeEnum.OPAQUE);cell.setBackcolor(new Color(226,235,247));
            cell.getLineBox().setPadding(4);header.addElement(cell);
            JRDesignTextField value=new JRDesignTextField();value.setX(x);value.setY(0);value.setWidth(width);value.setHeight(24);
            value.setFontName("SansSerif");value.setFontSize(8f);value.setTextAdjust(TextAdjustEnum.STRETCH_HEIGHT);
            value.setBlankWhenNull(true);value.getLineBox().setPadding(4);
            value.setExpression(new JRDesignExpression("$F{c"+i+"}"));detail.addElement(value);x+=width;
        }
        design.setColumnHeader(header);((JRDesignSection)design.getDetailSection()).addBand(detail);
        JRDesignBand footer=new JRDesignBand();footer.setHeight(22);
        String timestamp=ZonedDateTime.now(ZoneId.of("Asia/Jakarta")).format(DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm"));
        footer.addElement(label("Dicetak "+timestamp+" WIB | Gudangin.aja",0,4,650,16,8,false));
        JRDesignTextField page=new JRDesignTextField();page.setX(650);page.setY(4);page.setWidth(144);page.setHeight(16);
        page.setFontName("SansSerif");page.setFontSize(8f);page.setHorizontalTextAlign(HorizontalTextAlignEnum.RIGHT);
        page.setExpression(new JRDesignExpression("\"Halaman \" + $V{PAGE_NUMBER}"));footer.addElement(page);design.setPageFooter(footer);
        List<Map<String,?>> rows=new ArrayList<>();
        for(Object[] row:data.rows()) {
            Map<String,Object> values=new HashMap<>();
            for(int i=0;i<columns.length;i++)values.put("c"+i,row[i]==null?"":row[i].toString());
            rows.add(values);
        }
        JasperReport report=JasperCompileManager.compileReport(design);
        return JasperFillManager.fillReport(report,new HashMap<>(),new JRMapCollectionDataSource(rows));
    }

    private static JRDesignStaticText label(String text,int x,int y,int width,int height,int size,boolean bold) {
        JRDesignStaticText label=new JRDesignStaticText();label.setX(x);label.setY(y);label.setWidth(width);label.setHeight(height);
        label.setText(text);label.setFontName("SansSerif");label.setFontSize((float)size);label.setBold(bold);return label;
    }
}
