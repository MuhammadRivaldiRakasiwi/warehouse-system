package com.mycompany.warehouse.system.view;

import java.awt.*;
import java.awt.event.*;
import javax.swing.*;

/** Hosts a panel designed under Other Components in the NetBeans form. */
final class EditorPopup {
    private final JComponent owner;
    private final JPanel editor;
    private final JButton cancel;
    private JDialog dialog;

    EditorPopup(JComponent owner, JPanel editor, JButton cancel) {
        this.owner = owner;
        this.editor = editor;
        this.cancel = cancel;
        WarehouseTheme.install(editor, true);
    }

    void open(String title) {
        if (!owner.isShowing()) return;
        if (dialog != null) {
            dialog.setTitle(title);
            return;
        }
        Window parent = SwingUtilities.getWindowAncestor(owner);
        dialog = new JDialog(parent, title, Dialog.ModalityType.DOCUMENT_MODAL);
        dialog.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
        dialog.addWindowListener(new WindowAdapter() {
            @Override public void windowClosing(WindowEvent event) { cancel.doClick(); }
        });
        dialog.setContentPane(editor);
        dialog.getRootPane().registerKeyboardAction(e -> cancel.doClick(),
                KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), JComponent.WHEN_IN_FOCUSED_WINDOW);
        dialog.pack();
        GraphicsConfiguration screen = parent.getGraphicsConfiguration();
        Rectangle area = screen.getBounds();
        Insets insets = Toolkit.getDefaultToolkit().getScreenInsets(screen);
        int width = area.width - insets.left - insets.right;
        int height = area.height - insets.top - insets.bottom;
        Dimension minimum = editor.getMinimumSize();
        dialog.setMinimumSize(new Dimension(Math.min(width, minimum.width), Math.min(height, minimum.height)));
        dialog.setSize(Math.min(width, dialog.getWidth()), Math.min(height, dialog.getHeight()));
        dialog.setLocationRelativeTo(parent);
        dialog.setLocation(Math.clamp(dialog.getX(), area.x + insets.left, area.x + insets.left + width - dialog.getWidth()),
                Math.clamp(dialog.getY(), area.y + insets.top, area.y + insets.top + height - dialog.getHeight()));
        dialog.setVisible(true);
    }

    void close() {
        if (dialog == null) return;
        dialog.dispose();
        dialog.setContentPane(new JPanel());
        dialog = null;
    }
}
