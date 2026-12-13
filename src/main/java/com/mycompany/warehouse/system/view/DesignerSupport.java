package com.mycompany.warehouse.system.view;

import javax.swing.*;

/** Behavior for editable forms. Does not create, move, restyle, or resize components. */
final class DesignerSupport {
    private DesignerSupport() {}
    static void preserveColumnSettings(JTable table) {
        record Column(int width,int minimum,int maximum,boolean resizable) {}
        java.util.Map<String,Column> columns=new java.util.LinkedHashMap<>();
        for(int i=0;i<table.getColumnModel().getColumnCount();i++) {
            var column=table.getColumnModel().getColumn(i);
            columns.put(String.valueOf(column.getHeaderValue()),new Column(column.getPreferredWidth(),column.getMinWidth(),column.getMaxWidth(),column.getResizable()));
        }
        table.addPropertyChangeListener("model",e->{
            for(int i=0;i<table.getColumnModel().getColumnCount();i++) {
                var column=table.getColumnModel().getColumn(i);Column saved=columns.get(String.valueOf(column.getHeaderValue()));
                if(saved!=null){column.setMinWidth(saved.minimum());column.setMaxWidth(saved.maximum());column.setPreferredWidth(saved.width());column.setResizable(saved.resizable());}
            }
        });
    }
    static void bindMaster(JTable table,JLabel title,JButton delete,JButton edit) {
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        Runnable update=()->{
            boolean selected=table.getSelectedRow()>=0;
            title.setText(selected?"Ubah data terpilih":"Tambah data baru");
            delete.setEnabled(selected);if(edit!=null)edit.setEnabled(selected);
        };
        table.getSelectionModel().addListSelectionListener(e->update.run());update.run();
    }
}
