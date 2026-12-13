package com.mycompany.warehouse.system.service;

import javax.swing.JOptionPane;
import java.awt.Component;

/** Guard legacy master form event handlers as well as menu visibility. */
public final class AccessControl {
    private AccessControl() {}
    public static boolean admin(Component parent) {
        var actor=Session.getUser();
        if(actor!=null && "admin".equalsIgnoreCase(actor.getRole()))return true;
        JOptionPane.showMessageDialog(parent,"Hanya Admin yang dapat mengubah data master.");return false;
    }
}
