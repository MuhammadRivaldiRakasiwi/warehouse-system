package com.mycompany.warehouse.system.view;

import java.awt.*;
import javax.swing.*;
import javax.swing.table.DefaultTableCellRenderer;

/** Shared Swing styling translated from the Gudangin.aja Figma reference. */
final class WarehouseTheme {
    static final Color INK = new Color(15, 23, 42), MUTED = new Color(100, 116, 139);
    static final Color NAV = new Color(15, 23, 42), HEADER = new Color(30, 41, 59);
    static final Color BLUE = new Color(37, 99, 235), GREEN = new Color(0, 153, 109);
    static final Color PURPLE = new Color(79, 70, 229), CYAN = new Color(8, 145, 178);
    static final Color LINE = new Color(203, 213, 225), SURFACE = new Color(248, 250, 252);
    static final Font FONT = new Font("Segoe UI", Font.PLAIN, 13);

    static {
        UIManager.put("ComboBox.disabledForeground", MUTED);
        UIManager.put("TextField.inactiveForeground", MUTED);
        UIManager.put("Button.disabledText", MUTED);
    }

    private WarehouseTheme() {}

    /** Installs painting behavior only. Editable bean properties and layouts stay in .form. */
    static void install(Component component) {
        install(component, false);
    }

    static void install(Component component, boolean neutralDisabledButtons) {
        if(component instanceof JButton button)installButton(button, neutralDisabledButtons);
        if(component instanceof JTable table){DesignerSupport.preserveColumnSettings(table);decorateTable(table);return;}
        if(component instanceof JTabbedPane pane)installTabs(pane);
        if(component instanceof JScrollPane scroll) {
            scroll.getVerticalScrollBar().setUnitIncrement(20);
            if(scroll.getViewport().getView()!=null)scroll.getViewport().setBackground(scroll.getViewport().getView().getBackground());
            if(scroll.getViewport().getView() instanceof JTable table)scroll.setColumnHeaderView(table.getTableHeader());
        }
        if(component instanceof JComboBox<?> || component instanceof JSpinner || component instanceof javax.swing.text.JTextComponent
                || component instanceof JScrollBar || component instanceof com.toedter.calendar.JDateChooser)return;
        if(component instanceof Container parent)for(Component child:parent.getComponents())install(child, neutralDisabledButtons);
    }

    private static void installTabs(JTabbedPane pane) {
        pane.setUI(new javax.swing.plaf.basic.BasicTabbedPaneUI() {
            @Override protected void installDefaults(){super.installDefaults();tabInsets=new Insets(9,16,9,16);contentBorderInsets=new Insets(1,0,0,0);}
            @Override protected void paintTabBackground(Graphics g,int placement,int index,int x,int y,int w,int h,boolean selected){g.setColor(selected?pane.getBackground():SURFACE);g.fillRect(x,y,w,h);}
            @Override protected void paintTabBorder(Graphics g,int placement,int index,int x,int y,int w,int h,boolean selected){if(selected){g.setColor(BLUE);g.fillRect(x,y+h-3,w,3);}}
            @Override protected void paintContentBorder(Graphics g,int placement,int selected){}
        });
    }

    private static void installButton(JButton button, boolean neutralDisabledButtons) {
        button.setUI(new javax.swing.plaf.basic.BasicButtonUI() {
            @Override public void update(Graphics g, JComponent component) {
                if (neutralDisabledButtons && !component.isEnabled() && component.isOpaque()) {
                    g.setColor(new Color(226, 232, 240));
                    g.fillRect(0, 0, component.getWidth(), component.getHeight());
                    paint(g, component);
                } else {
                    super.update(g, component);
                }
            }

            @Override protected void paintText(Graphics g,JComponent component,Rectangle bounds,String text) {
                if(component.isEnabled()){super.paintText(g,component,bounds,text);return;}
                Color background=component.getBackground();
                g.setColor(neutralDisabledButtons || background.getRed()+background.getGreen()+background.getBlue()>600?MUTED:new Color(203,213,225));
                javax.swing.plaf.basic.BasicGraphicsUtils.drawStringUnderlineCharAt(g,text,-1,bounds.x,
                        bounds.y+g.getFontMetrics().getAscent());
            }
        });
        if (neutralDisabledButtons) {
            boolean paintBorder = button.isBorderPainted();
            button.addPropertyChangeListener("enabled",
                    event -> button.setBorderPainted(paintBorder && button.isEnabled()));
            button.setBorderPainted(paintBorder && button.isEnabled());
        }
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
    }

    static void decorateTable(JTable table) {
        table.getTableHeader().setPreferredSize(new Dimension(0,table.getRowHeight()));
        table.getTableHeader().setBackground(SURFACE);
        table.getTableHeader().setDefaultRenderer(new DefaultTableCellRenderer() {
            @Override public Component getTableCellRendererComponent(JTable t,Object value,boolean selected,boolean focus,int row,int column) {
                super.getTableCellRendererComponent(t,value,selected,focus,row,column);
                setFont(t.getFont().deriveFont(Font.BOLD,12));setForeground(t.getForeground());setBackground(SURFACE);
                setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(0,0,1,0,LINE),
                        BorderFactory.createEmptyBorder(8,10,8,10)));return this;
            }
        });
        table.setDefaultRenderer(Object.class, new DefaultTableCellRenderer() {
            @Override public Component getTableCellRendererComponent(JTable t, Object value,
                    boolean selected, boolean focus, int row, int column) {
                super.getTableCellRendererComponent(t, value, selected, focus, row, column);
                setBorder(BorderFactory.createEmptyBorder(6, 10, 6, 10));
                setForeground(selected ? t.getSelectionForeground() : t.getForeground());
                setFont(t.getFont());
                if (!selected) setBackground(row % 2 == 0 ? t.getBackground() : SURFACE);
                if (value instanceof String status && status.matches("MENUNGGU_.*|DISETUJUI|DITOLAK|SUDAH_.*|SELESAI_TRANSFER|DIBATALKAN")) {
                    setText(statusText(status));
                    setFont(FONT.deriveFont(Font.BOLD, 12));
                    if (!selected) {
                        setForeground(status.startsWith("MENUNGGU") ? new Color(180, 83, 9)
                                : status.equals("DITOLAK") || status.equals("DIBATALKAN") ? new Color(190, 18, 60) : GREEN);
                    }
                }
                setToolTipText(value != null && getPreferredSize().width > t.getCellRect(row, column, false).width
                        ? getText() : null);
                return this;
            }
        });
    }

    static String statusText(String status) {
        if (status == null || status.isBlank()) return "";
        String lower = status.replace('_', ' ').toLowerCase(java.util.Locale.ROOT);
        return Character.toUpperCase(lower.charAt(0)) + lower.substring(1).replace("admin", "Admin");
    }
}
