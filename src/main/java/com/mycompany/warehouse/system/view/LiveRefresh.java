package com.mycompany.warehouse.system.view;

import com.mycompany.warehouse.system.service.WorkflowService;
import com.mycompany.warehouse.system.util.UiWorker;
import java.awt.Dialog;
import java.awt.Frame;
import java.awt.Window;
import java.awt.event.HierarchyEvent;
import java.util.List;
import java.util.Objects;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.swing.*;

/** Checks only the visible page. All state and callbacks except JDBC run on the EDT. */
final class LiveRefresh {
    private static final Logger LOG = Logger.getLogger(LiveRefresh.class.getName());
    private static final int EVENT_MS = 500;
    private static final int MASTER_MS = 1000;
    private static final int RECHECK_MS = 3000;

    private LiveRefresh() {}

    static void master(JComponent owner, Runnable refresh) {
        schedule(owner, MASTER_MS, refresh);
    }

    static void transactions(JComponent owner, Runnable refresh) {
        transactions(owner, WorkflowService.INSTANCE, refresh);
    }

    static void transactions(JComponent owner, WorkflowService service, Runnable refresh) {
        EventCheck check = new EventCheck(owner, refresh, service::lastEventId);
        schedule(owner, EVENT_MS, check::tick);
    }

    private static void schedule(JComponent owner, int delay, Runnable refresh) {
        Timer timer = new Timer(delay, event -> {
            if (active(owner)) refresh.run();
        });
        owner.addHierarchyListener(event -> {
            if ((event.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) == 0) return;
            if (owner.isShowing()) timer.restart();
            else timer.stop();
        });
        if (owner.isShowing()) timer.start();
    }

    static boolean active(JComponent owner) {
        if (!owner.isShowing()) return false;
        Window window = SwingUtilities.getWindowAncestor(owner);
        if (window instanceof Frame frame && (frame.getExtendedState() & Frame.ICONIFIED) != 0) return false;
        if (window != null) {
            for (Window child : window.getOwnedWindows()) {
                if (child instanceof Dialog dialog && dialog.isModal() && dialog.isShowing()) return false;
            }
        }
        return true;
    }

    static final class EventCheck {
        private final JComponent owner;
        private final Runnable refresh;
        private final UiWorker.Task<Long> read;
        private long previous = -1;
        private long nextRefresh;
        private long retry;
        private boolean pending;

        EventCheck(JComponent owner, Runnable refresh, UiWorker.Task<Long> read) {
            this.owner = owner;
            this.refresh = refresh;
            this.read = read;
        }

        void tick() {
            if (pending || (retry != 0 && System.nanoTime() - retry < 0)) return;
            pending = true;
            UiWorker.run(read, id -> {
                pending = false;
                retry = 0;
                if (!active(owner)) return;
                // Periodic reconciliation also covers direct edits and out-of-order IDs.
                if (previous != id || System.nanoTime() - nextRefresh >= 0) {
                    previous = id;
                    nextRefresh = System.nanoTime() + RECHECK_MS * 1_000_000L;
                    refresh.run();
                }
            }, error -> {
                pending = false;
                retry = System.nanoTime() + RECHECK_MS * 1_000_000L;
                previous = -1;
                LOG.log(Level.FINE, "Gagal mengecek aktivitas terbaru", error);
                if (active(owner)) refresh.run();
            });
        }
    }

    /** User actions supersede earlier requests. Background polls never supersede a user action. */
    static final class Query {
        private int sequence;
        private boolean loading;

        <T> void run(JComponent owner, boolean automatic, UiWorker.Task<T> read,
                     UiWorker.Callback<T> show, UiWorker.Callback<Exception> error) {
            if (automatic && (loading || !active(owner))) return;
            int token = ++sequence;
            loading = true;
            UiWorker.run(read, result -> {
                if (token != sequence) return;
                loading = false;
                if (!automatic || active(owner)) show.accept(result);
            }, ex -> {
                if (token != sequence) return;
                loading = false;
                if (!automatic && error != null) error.accept(ex);
                else LOG.log(Level.FINE, "Gagal memperbarui data", ex);
            });
        }
    }

    /** Compare in model order, including IDs held outside the visible master table. */
    static void updateRows(JTable table, List<Integer> ids, List<Object[]> rows, Runnable replace) {
        updateRows(table, ids, rows, 1, replace);
    }

    static void updateRows(JTable table, List<Integer> ids, List<Object[]> rows, int keyColumns, Runnable replace) {
        var model = table.getModel();
        int offset = ids == null ? 0 : 1;
        boolean same = model.getRowCount() == rows.size() && (ids == null || ids.size() == rows.size());
        for (int i = 0; same && i < rows.size(); i++) {
            Object[] row = rows.get(i);
            same = row.length == model.getColumnCount() + offset && (ids == null || Objects.equals(ids.get(i), row[0]));
            for (int j = 0; same && j < model.getColumnCount(); j++)
                same = Objects.equals(model.getValueAt(i,j), row[j + offset]);
        }
        if (same) return;
        int selected = table.getSelectedRow();
        int index = selected < 0 ? -1 : table.convertRowIndexToModel(selected);
        Object[] key = new Object[keyColumns];
        if (index >= 0) {
            for (int i = 0; i < keyColumns; i++)
                key[i] = ids == null ? model.getValueAt(index,i) : ids.get(index);
        }
        var keys = table.getRowSorter() == null ? null : table.getRowSorter().getSortKeys();
        var viewport = table.getParent() instanceof JViewport v ? v : null;
        var position = viewport == null ? null : viewport.getViewPosition();
        replace.run();
        if (keys != null && table.getRowSorter() != null) table.getRowSorter().setSortKeys(keys);
        if (index >= 0) {
            for (int i = 0; i < rows.size(); i++) {
                if (!java.util.Arrays.equals(key,0,key.length,rows.get(i),0,key.length)) continue;
                int view = table.convertRowIndexToView(i);
                if (view >= 0) table.setRowSelectionInterval(view,view);
                break;
            }
        }
        if (viewport != null) viewport.setViewPosition(position);
    }
}
