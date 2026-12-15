package com.mycompany.warehouse.system.view;

import com.mycompany.warehouse.system.model.User;
import com.mycompany.warehouse.system.service.Session;
import com.mycompany.warehouse.system.service.WorkflowService;
import com.mycompany.warehouse.system.service.WorkflowService.*;
import com.mycompany.warehouse.system.util.TableUtil;
import com.mycompany.warehouse.system.util.UiWorker;
import com.mycompany.warehouse.system.util.Debouncer;
import java.awt.CardLayout;
import java.awt.Component;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import javax.swing.*;

/** Editable NetBeans JPanel Form; business rules live in WorkflowService. */
public class WorkflowPanel extends JPanel {
    private final WorkflowService service;
    private final User actor;
    private final String kind;
    private List<Task> tasks = List.of();
    private Task selected;
    private Path evidenceFile;
    private boolean busy, loadingSelection;
    private final LiveRefresh.Query taskQuery = new LiveRefresh.Query();
    private String loadedSearch = "";
    private String loadedStatus = "";
    private int fifoRequest;
    private boolean fifoReady;
    private int sourceRequest;
    private boolean loadingSources, changingLocations;
    private List<Choice> allLocations=List.of();
    private List<Object[]> rackBalances=List.of();
    private final Debouncer fifoDebouncer = new Debouncer(250, this::loadFifoPreview);
    private final EditorPopup popup;

    /** No database access in the no-argument constructor used by GUI Builder. */
    public WorkflowPanel() { this(null, WorkflowService.MASUK); }
    public WorkflowPanel(User actor, String kind) {
        this(actor,kind,WorkflowService.INSTANCE);
    }
    WorkflowPanel(User actor,String kind,WorkflowService service) {
        this(actor,kind,service,false);
    }
    WorkflowPanel(User actor,String kind,WorkflowService service,boolean pendingOnly) {
        this.service=service;
        this.actor = actor;
        this.kind = kind;
        initComponents();
        popup = new EditorPopup(this, taskPopup, backButton);
        editorPanel.setVisible(false);

        for(JComboBox<String> box:List.of(itemInput,staffInput,supplierInput,locationInput,destinationLocationInput))box.setPrototypeDisplayValue("000 | Nama barang / staf / rak");
        listTitle.setText("Daftar Penugasan - " + (isTransfer() ? "Transfer Antar Rak" : isInbound() ? "Barang Masuk" : "Barang Keluar"));
        if(!isInbound()) {
            fieldLabel10.setText("Nomor seri penugasan (otomatis)");
            fieldLabel3.setText(isTransfer()?"Rak asal transfer":"Rak ditentukan otomatis sesuai FIFO");
        }
        qtyInput.setModel(new SpinnerNumberModel(1,1,1000000,1));
        itemInput.addActionListener(e -> {if(isTransfer())requestTransferSources();else requestFifoPreview();});
        locationInput.addActionListener(e -> {if(isTransfer()&&!changingLocations)requestFifoPreview();});
        qtyInput.addChangeListener(e -> requestFifoPreview());
        dateInput.setDateFormatString("yyyy-MM-dd");
        dateInput.setDate(java.sql.Date.valueOf(LocalDate.now(ZoneId.of("Asia/Jakarta"))));
        dateInput.getDateEditor().setEnabled(false);
        conditionInput.setModel(new DefaultComboBoxModel<>(new String[]{"Baik","Cacat","Rusak"}));
        statusInput.setModel(new DefaultComboBoxModel<>(new String[]{"Semua status",WorkflowService.ASSIGNED,WorkflowService.PENDING,
            WorkflowService.REJECTED,WorkflowService.APPROVED,WorkflowService.OUT,WorkflowService.TRANSFERRED,WorkflowService.CANCELLED}));
        if (pendingOnly) statusInput.setSelectedItem(WorkflowService.PENDING);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setAutoCreateRowSorter(true);
        table.getSelectionModel().addListSelectionListener(e -> { if(!e.getValueIsAdjusting() && !loadingSelection) selectTask(); });
        refreshButton.addActionListener(e -> refresh());
        searchInput.addActionListener(e -> refresh());
        statusInput.addActionListener(e -> refresh());
        newButton.addActionListener(e -> {
            clear();
            openEditor();
        });
        backButton.addActionListener(e -> closeEditor());
        browseButton.addActionListener(e -> chooseEvidence());
        createButton.addActionListener(e -> createTask());
        submitButton.addActionListener(e -> submitReceipt());
        approveButton.addActionListener(e -> review(true));
        rejectButton.addActionListener(e -> review(false));
        completeButton.addActionListener(e -> complete());
        cancelButton.addActionListener(e -> cancel());
        proofButton.addActionListener(e -> showEvidence());
        detailsArea.setLineWrap(true);detailsArea.setWrapStyleWord(true);
        configurePresentation();
        updateControls();
        if (actor != null) {
            refresh();
            LiveRefresh.transactions(this, service, this::refreshTaskList);
        }
    }

    private boolean isInbound() { return WorkflowService.MASUK.equals(kind); }
    private boolean isTransfer() { return WorkflowService.TRANSFER.equals(kind); }
    private boolean isOutbound() { return WorkflowService.KELUAR.equals(kind); }
    private boolean admin() { return actor!=null && "admin".equalsIgnoreCase(actor.getRole()); }
    private boolean staff() { return actor!=null && "staff".equalsIgnoreCase(actor.getRole()); }
    private boolean sessionValid() { return actor!=null && Session.getUser()!=null && Session.getUser().getId()==actor.getId(); }

    void showPending() {
        if (!admin() || editorPanel.isVisible()) return;
        // Supersede a list refresh if the user returns via the dashboard during loading.
        busy = true;
        searchInput.setText("");
        statusInput.setSelectedItem(WorkflowService.PENDING);
        busy = false;
        refresh();
    }

    public final void refresh() { refresh(null); }
    private void refresh(Long focusTask) {
        if(actor==null || busy) return;
        if(focusTask==null) closeEditor();
        String status=statusInput.getSelectedIndex()>0 ? (String)statusInput.getSelectedItem() : "";
        String search=searchInput.getText().trim();
        busy=true;++fifoRequest;++sourceRequest;fifoReady=false;loadingSources=false;fifoDebouncer.cancel();
        if(isOutbound())clearLocationDisplay("Memuat alokasi barang...");
        updateControls();
        listStatus.setText("Memuat penugasan dan data master...");
        infoLabel.setText(listStatus.getText());
        record Data(Lookups lookups,List<Task> tasks,Report balances) {}
        LocalDate today=LocalDate.now(ZoneId.of("Asia/Jakarta"));
        taskQuery.run(this, false, () -> new Data(service.lookups(actor),service.tasks(actor,kind,status,search),
                service.report(actor,"Stok per rak",today,today,"")), data -> {
            loadedSearch = search;
            loadedStatus = status;
            loadingSelection=true;
            try {
                fill(itemInput,data.lookups.items());fill(staffInput,data.lookups.staff());
                fill(supplierInput,data.lookups.suppliers());allLocations=data.lookups.locations();
                if(isInbound())fill(locationInput,allLocations);else clearLocationDisplay(null);
                supplierInput.insertItemAt("0 | Tidak relevan / internal",0);supplierInput.setSelectedIndex(0);
                if(isTransfer())fill(destinationLocationInput,allLocations);else destinationLocationInput.removeAllItems();
                rackBalances=data.balances.rows();
                replaceTasks(data.tasks);
                selected=null;evidenceFile=null;evidenceInput.setText("");detailsArea.setText("");
            } finally {loadingSelection=false;busy=false;}
            infoLabel.setText("Periksa rincian penugasan sebelum melanjutkan.");
            clear();
            if(focusTask!=null)for(int i=0;i<tasks.size();i++)if(tasks.get(i).id()==focusTask) {
                int viewRow=table.convertRowIndexToView(i);table.setRowSelectionInterval(viewRow,viewRow);break;
            }
            if(focusTask!=null) {
                if(selected!=null)openSelectedTask();
                else closeEditor();
            }
        },ex -> {busy=false;closeEditor();listStatus.setText("Gagal memuat. Periksa koneksi lalu klik Muat ulang.");updateControls();error(ex);});
    }
    private void replaceTasks(List<Task> updated) {
        tasks = updated;
        var model = (javax.swing.table.DefaultTableModel)table.getModel();
        // Publish one complete snapshot so the sorter never sees a temporary empty list.
        var rows = model.getDataVector();
        rows.clear();
        for (Task task : tasks) {
            rows.add(new java.util.Vector<>(java.util.Arrays.asList(Boolean.FALSE,task.reference(),
                    task.date(),task.itemName(),task.plannedQty(),task.actualQty(),task.staffName(),task.status())));
        }
        model.fireTableDataChanged();
        listStatus.setText(tasks.size()+" tugas. Cari referensi, barang, staf, atau tahun/tanggal (contoh 2025).");
    }

    private void refreshTaskList() {
        if (busy || editorPanel.isVisible()) return;
        String status = loadedStatus, search = loadedSearch;
        taskQuery.run(table, true, () -> service.tasks(actor, kind, status, search), updated -> {
            if (busy || editorPanel.isVisible() || tasks.equals(updated)) return;
            Task previous = selected;
            var position = tableScroll.getViewport().getViewPosition();
            loadingSelection = true;
            try {
                table.clearSelection();
                replaceTasks(updated);
                if (previous != null) {
                    for (int i = 0; i < tasks.size(); i++) {
                        if (tasks.get(i).id() != previous.id()) continue;
                        int view = table.convertRowIndexToView(i);
                        if (view >= 0) table.setRowSelectionInterval(view,view);
                        break;
                    }
                }
            } finally {
                loadingSelection = false;
            }
            if (previous != null) selectTask();
            tableScroll.getViewport().setViewPosition(position);
        }, null);
    }

    private static void fill(JComboBox<String> box,List<Choice> choices) {
        box.removeAllItems();for(Choice choice:choices)box.addItem(choice.toString());
    }
    private static int choiceId(JComboBox<String> box) {
        Object value=box.getSelectedItem();
        if(value==null)throw new IllegalArgumentException("Lengkapi pilihan barang, staf, pemasok, dan rak yang diperlukan.");
        return Integer.parseInt(value.toString().split(" \\| ",2)[0]);
    }
    private static void choose(JComboBox<String> box,int id) {
        for(int i=0;i<box.getItemCount();i++)if(box.getItemAt(i).startsWith(id+" | ")) {box.setSelectedIndex(i);return;}
        // Historical inactive master data must remain visible in task details.
        if(id>0){box.addItem(id+" | (data historis / tidak aktif)");box.setSelectedIndex(box.getItemCount()-1);}
        else box.setSelectedIndex(-1);
    }
    private void selectTask() {
        int row=table.getSelectedRow();
        if(busy)return;
        if(row<0) {
            selected=null;
            updateControls();
            return;
        }
        selected=tasks.get(table.convertRowIndexToModel(row));Task t=selected;
        proofPreview.setIcon(null);proofPreview.setText("Klik Lihat foto bukti untuk memeriksa laporan.");
        ++fifoRequest;++sourceRequest;loadingSources=false;fifoDebouncer.cancel();
        choose(itemInput,t.item());choose(staffInput,t.staff());choose(supplierInput,t.supplier());
        if(isOutbound())clearLocationDisplay("Memuat rak penugasan...");
        else {changingLocations=true;try{fill(locationInput,allLocations);choose(locationInput,t.location());}finally{changingLocations=false;}}
        if(isTransfer())choose(destinationLocationInput,t.destinationLocation());else destinationLocationInput.removeAllItems();
        poInput.setText(t.poReference());
        qtyInput.setValue(t.actualQty()==null ? t.plannedQty() : t.actualQty());dateInput.setDate(java.sql.Date.valueOf(t.date()));
        priceInput.setText(t.price().toPlainString());conditionInput.setSelectedItem(t.condition());
        destinationInput.setText(t.destination());recipientInput.setText(t.recipient());
        serialInput.setText(t.serials());notesInput.setText(staff() ? t.reportNotes() : t.notes());
        evidenceFile=null;evidenceInput.setText("");updateControls();
        detailsArea.setText("Memuat detail FIFO dan riwayat...");
        record Detail(String text,List<FifoAllocation> picks) {}
        UiWorker.run(() -> new Detail(service.details(actor,t.id()),isInbound()?List.of():service.outboundAllocation(actor,t.id())), detail -> {
            if(selected==null || selected.id()!=t.id())return;
            detailsArea.setText(isInbound()?detail.text():formatFifo(detail.picks())+"\n"+detail.text());
            if(!isInbound())showAllocation(detail.picks());
        },this::error);
    }
    private void clear() {
        loadingSelection=true;table.clearSelection();loadingSelection=false;
        selected=null;evidenceFile=null;evidenceInput.setText("");serialInput.setText("");notesInput.setText("");
        destinationInput.setText("");recipientInput.setText("");priceInput.setText("0.00");qtyInput.setValue(1);
        poInput.setText("");
        proofPreview.setIcon(null);proofPreview.setText("Foto bukti tampil setelah laporan staf dipilih.");
        dateInput.setDate(java.sql.Date.valueOf(LocalDate.now(ZoneId.of("Asia/Jakarta"))));
        detailsArea.setText("Pilih tugas di tabel untuk membaca instruksi Admin, alokasi rak/batch/seri FIFO, catatan pemeriksaan, dan riwayat aktivitas.");
        updateControls();
        if(isTransfer())requestTransferSources();else requestFifoPreview();
    }

    private void clearLocationDisplay(String hint) {
        changingLocations=true;
        try {locationInput.removeAllItems();locationInput.setToolTipText(hint);}
        finally {changingLocations=false;}
    }

    private void showAllocation(List<FifoAllocation> picks) {
        if(isOutbound()) {
            java.util.Map<String,Integer> racks=new java.util.LinkedHashMap<>();
            for(FifoAllocation pick:picks)racks.merge(pick.rack(),pick.qty(),Math::addExact);
            String display=racks.entrySet().stream().map(r -> r.getKey()+" (Ambil: "+r.getValue()+")")
                    .collect(java.util.stream.Collectors.joining("; "));
            clearLocationDisplay(display);
            if(!display.isEmpty())locationInput.addItem(display);
        }
        serialInput.setText(formatSerials(picks));
    }

    private void requestTransferSources() {
        int token=++sourceRequest;++fifoRequest;fifoReady=false;fifoDebouncer.cancel();
        if(!isTransfer() || !admin() || selected!=null || busy)return;
        loadingSources=true;clearLocationDisplay("Memuat rak yang memiliki stok barang terpilih...");
        serialInput.setText("");detailsArea.setText("");updateControls();
        try {
            int item=choiceId(itemInput);
            infoLabel.setText("Memuat rak asal yang memiliki stok bebas barang terpilih...");
            UiWorker.run(() -> service.sourceLocations(actor,item),racks -> {
                if(token!=sourceRequest || selected!=null || busy)return;
                changingLocations=true;
                try {for(SourceLocation rack:racks)locationInput.addItem(rack.toString());}
                finally {changingLocations=false;}
                loadingSources=false;
                if(racks.isEmpty()) {
                    String message="Tidak ada stok bebas barang terpilih pada rak asal.";
                    infoLabel.setText(message);detailsArea.setText(message);updateControls();
                } else requestFifoPreview();
            },ex -> {
                if(token!=sourceRequest || selected!=null || busy)return;
                loadingSources=false;clearLocationDisplay(ex.getMessage());infoLabel.setText(ex.getMessage());updateControls();
            });
        }catch(Exception ex){loadingSources=false;infoLabel.setText(ex.getMessage());updateControls();}
    }

    private void requestFifoPreview() {
        ++fifoRequest;fifoReady=false;
        if(isInbound() || !admin() || selected!=null || busy)return;
        if(isOutbound())clearLocationDisplay("Menunggu hasil alokasi FIFO barang terpilih...");
        serialInput.setText("");detailsArea.setText("");updateControls();
        if(isTransfer() && (loadingSources || locationInput.getSelectedItem()==null))return;
        fifoDebouncer.trigger();
    }

    private void loadFifoPreview() {
        if(isInbound() || !admin() || selected!=null || busy)return;
        int token=fifoRequest;
        try {
            int item=choiceId(itemInput),quantity=((Number)qtyInput.getValue()).intValue(),from=isTransfer()?choiceId(locationInput):0;
            infoLabel.setText("Memilih nomor seri dari penerimaan paling lama yang masih tersedia...");
            UiWorker.run(() -> isTransfer()?service.previewTransfer(actor,item,from,quantity):service.previewOutbound(actor,item,quantity), picks -> {
                if(token!=fifoRequest || selected!=null || busy)return;
                fifoReady=true;showAllocation(picks);
                detailsArea.setText(formatFifo(picks)+"\nPratinjau belum mengalokasikan stok. Nomor seri final ditampilkan setelah penugasan disimpan.");
                infoLabel.setText(isTransfer()?"Lengkapi staf dan rak tujuan. Saldo berpindah setelah persetujuan Admin.":"Seri FIFO dipilih otomatis. Lengkapi PO, staf, tujuan, dan penerima; saldo dikurangi saat tugas disimpan.");
                updateControls();
            },ex -> {
                if(token!=fifoRequest || selected!=null || busy)return;
                fifoReady=false;if(isOutbound())clearLocationDisplay(ex.getMessage());
                serialInput.setText("");detailsArea.setText(ex.getMessage());infoLabel.setText(ex.getMessage());updateControls();
            });
        }catch(Exception ex){fifoReady=false;if(isOutbound())clearLocationDisplay(ex.getMessage());infoLabel.setText(ex.getMessage());updateControls();}
    }

    private static String formatSerials(List<FifoAllocation> picks) {
        StringBuilder text=new StringBuilder();
        for(FifoAllocation pick:picks) {
            text.append("Rak: ").append(pick.rack()).append(" | Ambil: ").append(pick.qty()).append(" | ")
                    .append(pick.opening()?"saldo awal":pick.receivedDate()).append('\n');
            if(!pick.serials().isEmpty())text.append("Seri: ").append(String.join(", ",pick.serials())).append('\n');
        }
        return text.toString();
    }

    private static String formatFifo(List<FifoAllocation> picks) {
        StringBuilder text=new StringBuilder("ALOKASI FIFO OTOMATIS (urutan penerimaan paling lama)\n");
        for(FifoAllocation pick:picks)text.append("Masuk: ").append(pick.opening()?"saldo awal, tanggal unit tidak diketahui":pick.receivedDate())
                .append(" | Rak: ").append(pick.rack()).append(" | Jumlah: ").append(pick.qty()).append(" | Seri: ")
                .append(pick.serials().isEmpty()?"-":String.join(", ",pick.serials())).append('\n');
        return text.toString();
    }
    private void updateControls() {
        boolean ready=!busy && actor!=null;
        backButton.setEnabled(!busy);
        statusInput.setEnabled(!busy);
        searchInput.setEnabled(!busy);
        boolean create=ready && admin() && selected==null;
        boolean canReport=ready && staffCanReport();
        boolean report=canReport && isInbound();
        boolean out=canReport && !isInbound();
        boolean review=ready && admin() && selected!=null && WorkflowService.PENDING.equals(selected.status());
        for(Component c:new Component[]{itemInput,staffInput,supplierInput,destinationInput,recipientInput})c.setEnabled(create);
        supplierInput.setEnabled(isInbound() && (create||report));destinationInput.setEnabled(create && isOutbound());recipientInput.setEnabled(create && isOutbound());
        destinationLocationInput.setEnabled(create && isTransfer());poInput.setEnabled(isOutbound() && (create||review));
        for(Component c:new Component[]{qtyInput,locationInput,dateInput,priceInput,conditionInput})c.setEnabled(isInbound() && (create||report));
        if(!isInbound())qtyInput.setEnabled(create);
        if(isTransfer())locationInput.setEnabled(create);
        serialInput.setEnabled(true);serialInput.setEditable(report);notesInput.setEnabled(true);notesInput.setEditable(create||report||out);
        browseButton.setEnabled(canReport && !isTransfer());createButton.setEnabled(create && (isInbound()||fifoReady));
        submitButton.setVisible(staff() && isInbound());submitButton.setEnabled(report);
        completeButton.setVisible(staff() && !isInbound());completeButton.setEnabled(out);
        approveButton.setVisible(admin());rejectButton.setVisible(admin());
        approveButton.setEnabled(review);rejectButton.setEnabled(review);
        cancelButton.setVisible(admin());cancelButton.setEnabled(ready && selected!=null && (List.of(WorkflowService.ASSIGNED,WorkflowService.PENDING).contains(selected.status()) || (isInbound()&&WorkflowService.REJECTED.equals(selected.status()))));
        proofButton.setEnabled(ready && selected!=null);newButton.setEnabled(ready);refreshButton.setEnabled(ready);table.setEnabled(ready);
        updatePresentation();
    }

    private boolean staffCanReport() {
        return staff() && selected!=null && (WorkflowService.ASSIGNED.equals(selected.status())
                || isInbound() && WorkflowService.REJECTED.equals(selected.status()));
    }

    private void configurePresentation() {
        WarehouseTheme.install(this, true);
        ((java.awt.CardLayout)extraFieldsPanel.getLayout()).show(extraFieldsPanel,isInbound()?"fieldGroup2":isTransfer()?"fieldGroup13":"fieldGroup12");
        ((java.awt.CardLayout)detailsFieldsPanel.getLayout()).show(detailsFieldsPanel,isInbound()?"inboundDetailsPanel":"outboundDetailsPanel");
        statusInput.setRenderer(new DefaultListCellRenderer() {
            @Override public Component getListCellRendererComponent(JList<?> list,Object value,int index,boolean selected,boolean focus) {
                super.getListCellRendererComponent(list,value,index,selected,focus);
                setText(index==0 || "Semua status".equals(value)?"Semua status":WarehouseTheme.statusText(String.valueOf(value)));
                return this;
            }
        });
        openTaskButton.addActionListener(e -> openSelectedTask());
        var checkRenderer=table.getDefaultRenderer(Boolean.class);
        table.setDefaultRenderer(Boolean.class, (t,value,selected,focus,row,column) ->
                checkRenderer.getTableCellRendererComponent(t,selected,selected,focus,row,column));
        ((javax.swing.table.TableRowSorter<?>)table.getRowSorter()).setSortable(0,false);
        table.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override public void mouseClicked(java.awt.event.MouseEvent e) {
                if(e.getClickCount()==2 && SwingUtilities.isLeftMouseButton(e))openSelectedTask();
            }
        });
        table.getInputMap(JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT)
                .put(KeyStroke.getKeyStroke(java.awt.event.KeyEvent.VK_ENTER,0),"openTask");
        table.getActionMap().put("openTask",new AbstractAction() {
            @Override public void actionPerformed(java.awt.event.ActionEvent e) {openSelectedTask();}
        });
        itemInput.addActionListener(e -> updateRackBalances());
    }

    private void openEditor() {
        editorPanel.setVisible(true);
        contextTabs.setSelectedComponent(instructionsPanel);
        formScroll.getVerticalScrollBar().setValue(0);
        updatePresentation();
        popup.open(titleLabel.getText());
    }

    private void closeEditor() {
        popup.close();
        editorPanel.setVisible(false);
    }

    private Component dialogOwner() {
        return taskPopup.isShowing() ? taskPopup : this;
    }

    private void openSelectedTask() {
        if(selected==null || busy)return;
        if(WorkflowService.PENDING.equals(selected.status()) || WorkflowService.APPROVED.equals(selected.status())
                || WorkflowService.OUT.equals(selected.status()))loadProofPreview();
        openEditor();
    }

    private void loadProofPreview() {
        long id=selected.id();proofPreview.setText("Memuat foto bukti...");
        UiWorker.run(() -> {
            Evidence proof=service.evidence(actor,id);
            java.awt.image.BufferedImage image=javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(proof.data()));
            if(image==null)throw new IllegalArgumentException("Foto bukti tidak dapat dibaca.");
            double scale=Math.min(1,Math.min(280.0/image.getWidth(),110.0/image.getHeight()));
            return new ImageIcon(image.getScaledInstance(Math.max(1,(int)(image.getWidth()*scale)),
                    Math.max(1,(int)(image.getHeight()*scale)),java.awt.Image.SCALE_SMOOTH));
        },icon -> {if(selected!=null && selected.id()==id){proofPreview.setText("");proofPreview.setIcon(icon);}},
        ex -> {if(selected!=null && selected.id()==id){proofPreview.setIcon(null);proofPreview.setText("Foto bukti belum tersedia.");}});
    }

    private void updateRackBalances() {
        Object value=itemInput.getSelectedItem();
        String label=value==null?"":value.toString().replaceFirst("^\\d+ \\| ","");
        String name=selected!=null?selected.itemName():label.contains(" - ")?label.substring(label.indexOf(" - ")+3):label;
        List<Object[]> rows=rackBalances.stream().filter(r -> r[0].toString().equals(name))
                .map(r -> new Object[]{r[1],r[2],r[4]}).toList();
        rackTable.setModel(TableUtil.readOnlyModel(new String[]{"Rak","Saldo","Bebas"},rows));
        rackTable.setToolTipText(rows.isEmpty()?"Belum ada saldo rak untuk barang ini.":"Saldo tercatat dan jumlah bebas dialokasikan untuk barang terpilih.");
    }

    private void updatePresentation() {
        boolean design=actor==null,creating=selected==null && (admin()||design);
        boolean checking=selected!=null && admin();
        String module=isTransfer()?"Transfer Antar Rak":isInbound()?"Barang Masuk":"Barang Keluar";
        titleLabel.setText(creating?"Form Penugasan Gudang Baru":checking?"Verifikasi Laporan & Bukti":"Pelaksanaan "+module);
        helpLabel.setText(creating?"Pilih barang, staf pelaksana, dan rincian penugasan "+module.toLowerCase()+".":
                checking?"Periksa jumlah, rak, nomor seri, dan foto sebelum memberikan keputusan.":
                "Ikuti instruksi Admin, lengkapi laporan, lalu ajukan untuk verifikasi.");
        referenceLabel.setText(selected==null?(creating?module+"  /  Penugasan baru":"Pilih tugas di Daftar Penugasan"):
                selected.reference()+"  /  "+WarehouseTheme.statusText(selected.status()));
        newButton.setVisible(admin()||design);
        openTaskButton.setEnabled(!busy && selected!=null);
        createButton.setVisible(creating);
        submitButton.setVisible(staff() && selected!=null && isInbound());
        completeButton.setVisible(staff() && selected!=null && !isInbound());
        approveButton.setVisible(checking);rejectButton.setVisible(checking);cancelButton.setVisible(checking);
        completeButton.setText(isTransfer()?"Laporkan Penyelesaian Transfer":"Ajukan Penyelesaian Barang Keluar");
        boolean hasReport=selected!=null && !WorkflowService.ASSIGNED.equals(selected.status())
                && !WorkflowService.REJECTED.equals(selected.status());
        if(!hasReport && contextTabs.getSelectedComponent()==proofPanel) {
            contextTabs.setSelectedComponent(instructionsPanel);
        }
        contextTabs.setEnabledAt(contextTabs.indexOfComponent(proofPanel),hasReport);
        String rules=checking?"<b>Keputusan verifikasi</b><br><br><font color='#00996d'>Disetujui:</font><br>"+
                (isInbound()?"Saldo rak bertambah sesuai laporan.":isTransfer()?"Saldo rak asal dan tujuan diperbarui.":"Status disahkan menjadi Sudah Keluar.")+
                "<br><font color='#e11d48'>Ditolak:</font><br>"+(isOutbound()?"Saldo dan nomor seri dikembalikan.":"Saldo tetap; alasan tersimpan di riwayat."):
                "<b>"+(isInbound()?"Penerimaan & Nomor Seri":isTransfer()?"Pemindahan Antar Rak":"Alokasi FIFO Terkunci")+"</b><br><br>"+
                (isInbound()?"Nomor seri UPS wajib unik, satu per unit.<br>Foto bukti diperlukan pada laporan staf.<br>Stok bertambah setelah disetujui Admin.":
                isTransfer()?"Rak asal harus berbeda dari rak tujuan.<br>Gunakan stok bebas barang terpilih.<br>Saldo berpindah setelah persetujuan Admin.":
                "Referensi PO wajib diisi.<br>Rak dan nomor seri dipilih otomatis.<br>Saldo dialokasikan saat tugas disimpan.");
        rulesLabel.setText("<html><div style='width:215px;color:#334155'>"+rules+"</div></html>");
        // Runtime changes visibility only; parent, order, and constraints are owned by the .form.
        JLabel[] labels={fieldLabel0,fieldLabel1,fieldLabel2,fieldLabel3,fieldLabel4,fieldLabel5,fieldLabel6,
            fieldLabel7,fieldLabel8,fieldLabel9,fieldLabel10,fieldLabel11,fieldLabel12,fieldLabel13,fieldLabel14};
        JComponent[] fields={itemInput,staffInput,supplierInput,locationInput,qtyInput,dateInput,priceInput,
            conditionInput,destinationInput,recipientInput,serialInputScroll,notesInputScroll,poInput,destinationLocationInput,evidencePanel};
        boolean[] visible={true,true,isInbound(),true,true,true,isInbound(),isInbound(),isOutbound(),isOutbound(),
            !creating||!isInbound(),true,isOutbound(),isTransfer(),staffCanReport()&&!isTransfer()};
        for(int i=0;i<fields.length;i++) {
            labels[i].setVisible(visible[i]);fields[i].setVisible(visible[i]);
        }
        detailsFieldsPanel.setVisible(!isTransfer());
        fieldGroup10.setVisible(visible[10]);fieldGroup14.setVisible(visible[14]);
        formPanel.revalidate();actionPanel.revalidate();
        updateRackBalances();
    }
    private LocalDate date() {
        if(dateInput.getDate()==null)throw new IllegalArgumentException("Tanggal wajib diisi.");
        return new java.sql.Date(dateInput.getDate().getTime()).toLocalDate();
    }
    private int qty() throws java.text.ParseException {qtyInput.commitEdit();return ((Number)qtyInput.getValue()).intValue();}
    private void createTask() {
        try {
            Draft draft=new Draft(kind,choiceId(itemInput),isInbound()?choiceId(supplierInput):0,choiceId(staffInput),qty(),
                    !isOutbound()?choiceId(locationInput):0,date(),new BigDecimal(priceInput.getText().trim()),
                    (String)conditionInput.getSelectedItem(),destinationInput.getText().trim(),recipientInput.getText().trim(),notesInput.getText().trim(),
                    poInput.getText().trim(),isTransfer()?choiceId(destinationLocationInput):0);
            run(() -> service.create(actor,draft),"Penugasan berhasil dibuat. Staf dapat melihatnya pada akun mereka.",id -> {
                busy=true;statusInput.setSelectedIndex(0);searchInput.setText("");busy=false;refresh(id);
            });
        }catch(Exception ex){error(ex);}
    }
    private void submitReceipt() {
        if(selected==null)return;
        try {
            long id=selected.id();Path path=requiredEvidence();
            Receipt report=new Receipt(qty(),choiceId(locationInput),date(),new BigDecimal(priceInput.getText().trim()),
                    (String)conditionInput.getSelectedItem(),serialInput.getText(),notesInput.getText().trim(),choiceId(supplierInput));
            int answer=JOptionPane.showConfirmDialog(dialogOwner(),"Kirim laporan penerimaan dengan jumlah aktual "+report.qty()+"?\nStok bertambah setelah Admin menyetujui.","Periksa laporan",JOptionPane.YES_NO_OPTION);
            if(answer!=JOptionPane.YES_OPTION)return;
            run(() -> {service.submitReceipt(actor,id,report,readEvidence(path));return null;},"Laporan dikirim. Menunggu persetujuan Admin.");
        }catch(Exception ex){error(ex);}
    }
    private void review(boolean approve) {
        if(selected==null)return;
        String reason=JOptionPane.showInputDialog(dialogOwner(),approve ? "Catatan pemeriksaan foto, jumlah, rak, kondisi, dan seri:" : "Alasan penolakan / hal yang harus diperbaiki staf:");
        if(reason==null)return;long id=selected.id();
        String po=poInput.getText().trim();
        String message=approve?(isOutbound()?"Laporan disetujui. Status disahkan menjadi Sudah Keluar; saldo tidak dikurangi ulang.":isTransfer()?"Transfer disetujui. Saldo kedua rak dan riwayat diperbarui.":"Penerimaan disetujui. Saldo rak bertambah.")
                :(isOutbound()?"Laporan ditolak. Saldo rak asal dan ketersediaan nomor seri dikembalikan.":isTransfer()?"Transfer ditolak. Saldo kedua rak tetap dan alokasi dilepas.":"Penerimaan ditolak. Saldo tetap; staf dapat memperbaiki laporan.");
        run(() -> {service.reviewTask(actor,id,approve,reason.trim(),po);return null;},message);
    }
    private void complete() {
        if(selected==null)return;
        try {
            long id=selected.id();Path path=isOutbound()?requiredEvidence():evidenceFile;String notes=notesInput.getText().trim();
            int answer=JOptionPane.showConfirmDialog(dialogOwner(),isTransfer()?"Laporkan pelaksanaan transfer sesuai rak asal dan tujuan yang ditugaskan?\nSaldo berubah setelah Admin menyetujui.":"Pastikan barang telah dikeluarkan sesuai seri FIFO dan PO.\nKirim foto dan laporan untuk verifikasi Admin?","Ajukan penyelesaian",JOptionPane.YES_NO_OPTION);
            if(answer!=JOptionPane.YES_OPTION)return;
            run(() -> {Evidence proof=path==null?null:readEvidence(path);if(isTransfer())service.submitTransfer(actor,id,notes,proof);else service.submitOutbound(actor,id,notes,proof);return null;},"Laporan tersimpan dengan status Menunggu Verifikasi Admin.");
        }catch(Exception ex){error(ex);}
    }
    private void cancel() {
        if(selected==null)return;String reason=JOptionPane.showInputDialog(dialogOwner(),"Alasan pembatalan tugas:");if(reason==null)return;long id=selected.id();
        run(() -> {service.cancel(actor,id,reason.trim());return null;},"Tugas dibatalkan. Alokasi stok dilepas dan riwayat tetap disimpan.");
    }
    private void chooseEvidence() {
        JFileChooser chooser=new JFileChooser();chooser.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter("Foto JPG/PNG (maksimum 8 MB)","jpg","jpeg","png"));
        if(chooser.showOpenDialog(dialogOwner())==JFileChooser.APPROVE_OPTION){evidenceFile=chooser.getSelectedFile().toPath();evidenceInput.setText(evidenceFile.getFileName().toString());}
    }
    private Path requiredEvidence() {if(evidenceFile==null)throw new IllegalArgumentException("Pilih foto bukti terlebih dahulu.");return evidenceFile;}
    private static Evidence readEvidence(Path file) throws Exception {
        if(Files.size(file)>WorkflowService.MAX_EVIDENCE_BYTES)throw new IllegalArgumentException("Foto bukti maksimum 8 MB.");
        return new Evidence(file.getFileName().toString(),Files.readAllBytes(file));
    }
    private void showEvidence() {
        if(selected==null)return;long id=selected.id();busy=true;updateControls();
        UiWorker.run(() -> {Evidence proof=service.evidence(actor,id);return javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(proof.data()));},image -> {
            busy=false;updateControls();
            double scale=Math.min(1,Math.min(1000.0/image.getWidth(),650.0/image.getHeight()));
            JLabel preview=new JLabel(new ImageIcon(image.getScaledInstance((int)(image.getWidth()*scale),(int)(image.getHeight()*scale),java.awt.Image.SCALE_SMOOTH)));
            JOptionPane.showMessageDialog(dialogOwner(),new JScrollPane(preview),"Foto bukti transaksi",JOptionPane.PLAIN_MESSAGE);
        },ex->{busy=false;updateControls();error(ex);});
    }
    private <T> void run(UiWorker.Task<T> work,String message) {
        run(work,message,value -> refresh());
    }
    private <T> void run(UiWorker.Task<T> work,String message,UiWorker.Callback<T> after) {
        if(busy)return;if(!sessionValid()){error(new IllegalArgumentException("Sesi berubah. Buka kembali aplikasi melalui login."));return;}
        busy=true;updateControls();UiWorker.run(work,value->{busy=false;JOptionPane.showMessageDialog(dialogOwner(),message);after.accept(value);},ex->{busy=false;updateControls();error(ex);});
    }
    private void error(Exception ex) {JOptionPane.showMessageDialog(dialogOwner(),ex.getMessage(),"Warehouse System",JOptionPane.ERROR_MESSAGE);}

    // <editor-fold defaultstate="collapsed" desc="Generated Code">//GEN-BEGIN:initComponents
    private void initComponents() {
        this.setFont(new java.awt.Font("Segoe UI", 0, 13));
        this.setBackground(new java.awt.Color(255, 255, 255));
        this.setForeground(new java.awt.Color(15, 23, 42));
        this.setOpaque(true);
        this.setBorder(javax.swing.BorderFactory.createEmptyBorder(22, 24, 20, 24));
        this.setLayout(new java.awt.BorderLayout(8, 8));
        listHeader = new javax.swing.JPanel();
        listHeader.setFont(new java.awt.Font("Segoe UI", 0, 13));
        listHeader.setBackground(new java.awt.Color(255, 255, 255));
        listHeader.setForeground(new java.awt.Color(15, 23, 42));
        listHeader.setOpaque(true);
        listHeader.setBorder(javax.swing.BorderFactory.createEmptyBorder(0, 0, 12, 0));
        listHeader.setLayout(new java.awt.BorderLayout(0, 6));
        listTitle = new javax.swing.JLabel();
        listTitle.setFont(new java.awt.Font("Segoe UI", 1, 23));
        listTitle.setBackground(new java.awt.Color(214, 217, 223));
        listTitle.setForeground(new java.awt.Color(15, 23, 42));
        listTitle.setOpaque(false);
        listTitle.setText("Daftar Penugasan");
        listTitle.setHorizontalAlignment(10);
        listTitle.setVerticalAlignment(0);
        listHeader.add(listTitle, "North");
        listHelp = new javax.swing.JLabel();
        listHelp.setFont(new java.awt.Font("Segoe UI", 0, 13));
        listHelp.setBackground(new java.awt.Color(214, 217, 223));
        listHelp.setForeground(new java.awt.Color(100, 116, 139));
        listHelp.setOpaque(false);
        listHelp.setText("Pilih penugasan untuk membuka formulir pelaksanaan atau pemeriksaan.");
        listHelp.setHorizontalAlignment(10);
        listHelp.setVerticalAlignment(0);
        listHeader.add(listHelp, "Center");
        this.add(listHeader, "North");
        listStatus = new javax.swing.JLabel();
        listStatus.setFont(new java.awt.Font("Segoe UI", 0, 12));
        listStatus.setBackground(new java.awt.Color(214, 217, 223));
        listStatus.setForeground(new java.awt.Color(100, 116, 139));
        listStatus.setOpaque(false);
        listStatus.setBorder(javax.swing.BorderFactory.createEmptyBorder(8, 0, 0, 0));
        listStatus.setText("Pratinjau desain. Login untuk memuat penugasan dan saldo rak.");
        listStatus.setHorizontalAlignment(10);
        listStatus.setVerticalAlignment(0);
        this.add(listStatus, "South");
        taskPopup = new javax.swing.JPanel();
        taskPopup.setFont(new java.awt.Font("Segoe UI", 0, 13));
        taskPopup.setBackground(new java.awt.Color(255, 255, 255));
        taskPopup.setForeground(new java.awt.Color(15, 23, 42));
        taskPopup.setOpaque(true);
        taskPopup.setBorder(javax.swing.BorderFactory.createEmptyBorder(22, 24, 20, 24));
        taskPopup.setLayout(new java.awt.BorderLayout(8, 8));
        taskPopup.setPreferredSize(new java.awt.Dimension(1100, 740));
        taskPopup.setMinimumSize(new java.awt.Dimension(850, 490));
        headerPanel = new javax.swing.JPanel();
        headerPanel.setFont(new java.awt.Font("Segoe UI", 0, 13));
        headerPanel.setBackground(new java.awt.Color(255, 255, 255));
        headerPanel.setForeground(new java.awt.Color(15, 23, 42));
        headerPanel.setOpaque(true);
        headerPanel.setBorder(javax.swing.BorderFactory.createEmptyBorder(0, 0, 12, 0));
        headerPanel.setLayout(new java.awt.BorderLayout(0, 6));
        titleLabel = new javax.swing.JLabel();
        titleLabel.setFont(new java.awt.Font("Segoe UI", 1, 23));
        titleLabel.setBackground(new java.awt.Color(214, 217, 223));
        titleLabel.setForeground(new java.awt.Color(15, 23, 42));
        titleLabel.setOpaque(false);
        titleLabel.setText("Form Penugasan Gudang Baru");
        titleLabel.setHorizontalAlignment(10);
        titleLabel.setVerticalAlignment(0);
        headerPanel.add(titleLabel, "North");
        helpLabel = new javax.swing.JLabel();
        helpLabel.setFont(new java.awt.Font("Segoe UI", 0, 13));
        helpLabel.setBackground(new java.awt.Color(214, 217, 223));
        helpLabel.setForeground(new java.awt.Color(100, 116, 139));
        helpLabel.setOpaque(false);
        helpLabel.setText("Pilih barang, staf pelaksana, dan rincian penugasan barang masuk.");
        helpLabel.setHorizontalAlignment(10);
        helpLabel.setVerticalAlignment(0);
        headerPanel.add(helpLabel, "Center");
        referenceLabel = new javax.swing.JLabel();
        referenceLabel.setFont(new java.awt.Font("Segoe UI", 1, 12));
        referenceLabel.setBackground(new java.awt.Color(214, 217, 223));
        referenceLabel.setForeground(new java.awt.Color(37, 99, 235));
        referenceLabel.setOpaque(false);
        referenceLabel.setText("Barang Masuk  /  Penugasan baru");
        referenceLabel.setHorizontalAlignment(10);
        referenceLabel.setVerticalAlignment(0);
        headerPanel.add(referenceLabel, "South");
        taskPopup.add(headerPanel, "North");
        contentPanel = new javax.swing.JPanel();
        contentPanel.setFont(new java.awt.Font("Segoe UI", 0, 13));
        contentPanel.setBackground(new java.awt.Color(255, 255, 255));
        contentPanel.setForeground(new java.awt.Color(15, 23, 42));
        contentPanel.setOpaque(true);
        contentPanel.setLayout(new java.awt.BorderLayout(8, 8));
        listPanel = new javax.swing.JPanel();
        listPanel.setFont(new java.awt.Font("Segoe UI", 0, 13));
        listPanel.setBackground(new java.awt.Color(255, 255, 255));
        listPanel.setForeground(new java.awt.Color(15, 23, 42));
        listPanel.setOpaque(true);
        listPanel.setBorder(javax.swing.BorderFactory.createEmptyBorder(12, 0, 0, 0));
        listPanel.setLayout(new java.awt.BorderLayout(8, 8));
        filterPanel = new javax.swing.JPanel();
        filterPanel.setFont(new java.awt.Font("Segoe UI", 0, 13));
        filterPanel.setBackground(new java.awt.Color(255, 255, 255));
        filterPanel.setForeground(new java.awt.Color(15, 23, 42));
        filterPanel.setOpaque(true);
        filterPanel.setLayout(new java.awt.FlowLayout(0, 8, 8));
        searchLabel = new javax.swing.JLabel();
        searchLabel.setFont(new java.awt.Font("Segoe UI", 0, 13));
        searchLabel.setBackground(new java.awt.Color(214, 217, 223));
        searchLabel.setForeground(new java.awt.Color(100, 116, 139));
        searchLabel.setOpaque(false);
        searchLabel.setText("Cari / tahun:");
        searchLabel.setHorizontalAlignment(10);
        searchLabel.setVerticalAlignment(0);
        filterPanel.add(searchLabel);
        searchInput = new javax.swing.JTextField();
        searchInput.setFont(new java.awt.Font("Segoe UI", 0, 13));
        searchInput.setBackground(new java.awt.Color(248, 250, 252));
        searchInput.setForeground(new java.awt.Color(15, 23, 42));
        searchInput.setOpaque(false);
        searchInput.setText("");
        searchInput.setEditable(true);
        searchInput.setMargin(new java.awt.Insets(3, 8, 3, 8));
        searchInput.setCaretColor(new java.awt.Color(100, 116, 139));
        searchInput.setDisabledTextColor(new java.awt.Color(100, 116, 139));
        searchInput.setColumns(20);
        searchInput.setHorizontalAlignment(10);
        filterPanel.add(searchInput);
        statusInput = new javax.swing.JComboBox<String>();
        statusInput.setFont(new java.awt.Font("Segoe UI", 0, 13));
        statusInput.setBackground(new java.awt.Color(248, 250, 252));
        statusInput.setForeground(new java.awt.Color(15, 23, 42));
        statusInput.setPreferredSize(new java.awt.Dimension(200, 34));
        statusInput.setOpaque(false);
        statusInput.setModel(new javax.swing.DefaultComboBoxModel<String>(new String[]{"Semua status", "MENUNGGU_PELAKSANAAN", "MENUNGGU_VERIFIKASI_ADMIN", "DITOLAK", "DISETUJUI", "SUDAH_KELUAR", "SELESAI_TRANSFER", "DIBATALKAN"}));
        filterPanel.add(statusInput);
        refreshButton = new javax.swing.JButton();
        refreshButton.setFont(new java.awt.Font("Segoe UI", 1, 12));
        refreshButton.setBackground(new java.awt.Color(30, 41, 59));
        refreshButton.setForeground(new java.awt.Color(255, 255, 255));
        refreshButton.setOpaque(true);
        refreshButton.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(30, 41, 59), 1, false), javax.swing.BorderFactory.createEmptyBorder(10, 14, 10, 14)));
        refreshButton.setText("Muat ulang");
        refreshButton.setFocusPainted(true);
        refreshButton.setBorderPainted(true);
        refreshButton.setHorizontalAlignment(0);
        filterPanel.add(refreshButton);
        newButton = new javax.swing.JButton();
        newButton.setFont(new java.awt.Font("Segoe UI", 1, 12));
        newButton.setBackground(new java.awt.Color(37, 99, 235));
        newButton.setForeground(new java.awt.Color(255, 255, 255));
        newButton.setOpaque(true);
        newButton.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(37, 99, 235), 1, false), javax.swing.BorderFactory.createEmptyBorder(10, 14, 10, 14)));
        newButton.setText("+ Buat penugasan");
        newButton.setFocusPainted(true);
        newButton.setBorderPainted(true);
        newButton.setHorizontalAlignment(0);
        filterPanel.add(newButton);
        listPanel.add(filterPanel, "North");
        tableScroll = new javax.swing.JScrollPane();
        tableScroll.setFont(new java.awt.Font("Segoe UI", 0, 13));
        tableScroll.setBackground(new java.awt.Color(214, 217, 223));
        tableScroll.setForeground(new java.awt.Color(15, 23, 42));
        tableScroll.setOpaque(false);
        tableScroll.setBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(203, 213, 225), 1, false));
        tableScroll.setHorizontalScrollBarPolicy(30);
        tableScroll.setVerticalScrollBarPolicy(20);
        table = new javax.swing.JTable();
        table.setFont(new java.awt.Font("Segoe UI", 0, 13));
        table.setBackground(new java.awt.Color(255, 255, 255));
        table.setForeground(new java.awt.Color(15, 23, 42));
        table.setOpaque(true);
        table.setModel(new javax.swing.table.DefaultTableModel(new Object[][]{}, new String[]{"Pilih", "Referensi", "Tanggal", "Barang", "Rencana", "Aktual", "Staf", "Status"}) {
            @Override public boolean isCellEditable(int row, int column) { return false; }
            @Override public Class<?> getColumnClass(int column) {
                return column == 0 ? Boolean.class : Object.class;
            }
        });
        table.setRowHeight(40);
        table.setAutoResizeMode(2);
        table.setShowVerticalLines(false);
        table.setShowHorizontalLines(false);
        table.setSelectionBackground(new java.awt.Color(219, 234, 254));
        table.setSelectionForeground(new java.awt.Color(15, 23, 42));
        table.setGridColor(new java.awt.Color(226, 232, 240));
        table.setFillsViewportHeight(true);
        table.getColumnModel().getColumn(0).setMinWidth(56);
        table.getColumnModel().getColumn(0).setMaxWidth(56);
        table.getColumnModel().getColumn(0).setPreferredWidth(56);
        table.getColumnModel().getColumn(0).setResizable(false);
        table.getColumnModel().getColumn(1).setMinWidth(15);
        table.getColumnModel().getColumn(1).setPreferredWidth(130);
        table.getColumnModel().getColumn(1).setResizable(true);
        table.getColumnModel().getColumn(2).setMinWidth(15);
        table.getColumnModel().getColumn(2).setPreferredWidth(130);
        table.getColumnModel().getColumn(2).setResizable(true);
        table.getColumnModel().getColumn(3).setMinWidth(15);
        table.getColumnModel().getColumn(3).setPreferredWidth(130);
        table.getColumnModel().getColumn(3).setResizable(true);
        table.getColumnModel().getColumn(4).setMinWidth(15);
        table.getColumnModel().getColumn(4).setPreferredWidth(130);
        table.getColumnModel().getColumn(4).setResizable(true);
        table.getColumnModel().getColumn(5).setMinWidth(15);
        table.getColumnModel().getColumn(5).setPreferredWidth(130);
        table.getColumnModel().getColumn(5).setResizable(true);
        table.getColumnModel().getColumn(6).setMinWidth(15);
        table.getColumnModel().getColumn(6).setPreferredWidth(130);
        table.getColumnModel().getColumn(6).setResizable(true);
        table.getColumnModel().getColumn(7).setMinWidth(15);
        table.getColumnModel().getColumn(7).setPreferredWidth(190);
        table.getColumnModel().getColumn(7).setResizable(true);
        tableScroll.setViewportView(table);
        listPanel.add(tableScroll, "Center");
        listActions = new javax.swing.JPanel();
        listActions.setFont(new java.awt.Font("Segoe UI", 0, 13));
        listActions.setBackground(new java.awt.Color(255, 255, 255));
        listActions.setForeground(new java.awt.Color(15, 23, 42));
        listActions.setOpaque(true);
        listActions.setLayout(new java.awt.FlowLayout(0, 8, 4));
        listHint = new javax.swing.JLabel();
        listHint.setFont(new java.awt.Font("Segoe UI", 0, 13));
        listHint.setBackground(new java.awt.Color(214, 217, 223));
        listHint.setForeground(new java.awt.Color(100, 116, 139));
        listHint.setOpaque(false);
        listHint.setText("Pilih tugas, lalu buka untuk melapor atau memeriksa.");
        listHint.setHorizontalAlignment(10);
        listHint.setVerticalAlignment(0);
        listActions.add(listHint);
        openTaskButton = new javax.swing.JButton();
        openTaskButton.setFont(new java.awt.Font("Segoe UI", 1, 12));
        openTaskButton.setBackground(new java.awt.Color(30, 41, 59));
        openTaskButton.setForeground(new java.awt.Color(255, 255, 255));
        openTaskButton.setOpaque(true);
        openTaskButton.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(30, 41, 59), 1, false), javax.swing.BorderFactory.createEmptyBorder(10, 14, 10, 14)));
        openTaskButton.setText("Buka penugasan terpilih");
        openTaskButton.setFocusPainted(true);
        openTaskButton.setBorderPainted(true);
        openTaskButton.setHorizontalAlignment(0);
        listActions.add(openTaskButton);
        listPanel.add(listActions, "South");
        contentPanel.add(listPanel, "Center");
        editorPanel = new javax.swing.JPanel();
        editorPanel.setFont(new java.awt.Font("Segoe UI", 0, 13));
        editorPanel.setBackground(new java.awt.Color(255, 255, 255));
        editorPanel.setForeground(new java.awt.Color(15, 23, 42));
        editorPanel.setOpaque(true);
        editorPanel.setBorder(javax.swing.BorderFactory.createEmptyBorder(4, 0, 0, 0));
        editorPanel.setLayout(new java.awt.BorderLayout(8, 8));
        editorNavigation = new javax.swing.JPanel();
        editorNavigation.setOpaque(false);
        editorNavigation.setLayout(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 0, 0));
        backButton = new javax.swing.JButton();
        backButton.setFont(new java.awt.Font("Segoe UI", 1, 12));
        backButton.setBackground(new java.awt.Color(30, 41, 59));
        backButton.setForeground(new java.awt.Color(255, 255, 255));
        backButton.setOpaque(true);
        backButton.setBorder(javax.swing.BorderFactory.createEmptyBorder(8, 12, 8, 12));
        backButton.setText("Kembali ke daftar");
        editorNavigation.add(backButton);
        editorPanel.add(editorNavigation, "North");
        formScroll = new javax.swing.JScrollPane();
        formScroll.setFont(new java.awt.Font("Segoe UI", 0, 13));
        formScroll.setBackground(new java.awt.Color(214, 217, 223));
        formScroll.setForeground(new java.awt.Color(15, 23, 42));
        formScroll.setOpaque(false);
        formScroll.setBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(203, 213, 225), 1, false));
        formScroll.setHorizontalScrollBarPolicy(30);
        formScroll.setVerticalScrollBarPolicy(20);
        formPanel = new javax.swing.JPanel();
        formPanel.setFont(new java.awt.Font("Segoe UI", 0, 13));
        formPanel.setBackground(new java.awt.Color(255, 255, 255));
        formPanel.setForeground(new java.awt.Color(15, 23, 42));
        formPanel.setOpaque(true);
        formPanel.setBorder(javax.swing.BorderFactory.createEmptyBorder(8, 8, 12, 8));
        formPanel.setLayout(new java.awt.GridBagLayout());
        fieldGroup0 = new javax.swing.JPanel();
        fieldGroup0.setBackground(new java.awt.Color(255, 255, 255));
        fieldGroup0.setOpaque(true);
        fieldGroup0.setLayout(new java.awt.BorderLayout(0, 6));
        fieldLabel0 = new javax.swing.JLabel();
        fieldLabel0.setFont(new java.awt.Font("Segoe UI", 1, 12));
        fieldLabel0.setBackground(new java.awt.Color(214, 217, 223));
        fieldLabel0.setForeground(new java.awt.Color(51, 65, 85));
        fieldLabel0.setOpaque(false);
        fieldLabel0.setText("Barang");
        fieldLabel0.setHorizontalAlignment(10);
        fieldLabel0.setVerticalAlignment(0);
        fieldGroup0.add(fieldLabel0, "North");
        itemInput = new javax.swing.JComboBox<String>();
        itemInput.setFont(new java.awt.Font("Segoe UI", 0, 13));
        itemInput.setBackground(new java.awt.Color(248, 250, 252));
        itemInput.setForeground(new java.awt.Color(15, 23, 42));
        itemInput.setPreferredSize(new java.awt.Dimension(180, 34));
        itemInput.setOpaque(false);
        itemInput.setModel(new javax.swing.DefaultComboBoxModel<String>(new String[]{}));
        fieldGroup0.add(itemInput, "Center");
        java.awt.GridBagConstraints fieldGroup0Constraints = new java.awt.GridBagConstraints();
        fieldGroup0Constraints.gridx = 0;
        fieldGroup0Constraints.gridy = 0;
        fieldGroup0Constraints.gridwidth = 1;
        fieldGroup0Constraints.gridheight = 1;
        fieldGroup0Constraints.weightx = 1.0;
        fieldGroup0Constraints.weighty = 0;
        fieldGroup0Constraints.fill = 2;
        fieldGroup0Constraints.anchor = 18;
        fieldGroup0Constraints.ipadx = 0;
        fieldGroup0Constraints.ipady = 0;
        fieldGroup0Constraints.insets = new java.awt.Insets(8, 8, 10, 8);
        formPanel.add(fieldGroup0, fieldGroup0Constraints);
        fieldGroup1 = new javax.swing.JPanel();
        fieldGroup1.setBackground(new java.awt.Color(255, 255, 255));
        fieldGroup1.setOpaque(true);
        fieldGroup1.setLayout(new java.awt.BorderLayout(0, 6));
        fieldLabel1 = new javax.swing.JLabel();
        fieldLabel1.setFont(new java.awt.Font("Segoe UI", 1, 12));
        fieldLabel1.setBackground(new java.awt.Color(214, 217, 223));
        fieldLabel1.setForeground(new java.awt.Color(51, 65, 85));
        fieldLabel1.setOpaque(false);
        fieldLabel1.setText("Staf pelaksana");
        fieldLabel1.setHorizontalAlignment(10);
        fieldLabel1.setVerticalAlignment(0);
        fieldGroup1.add(fieldLabel1, "North");
        staffInput = new javax.swing.JComboBox<String>();
        staffInput.setFont(new java.awt.Font("Segoe UI", 0, 13));
        staffInput.setBackground(new java.awt.Color(248, 250, 252));
        staffInput.setForeground(new java.awt.Color(15, 23, 42));
        staffInput.setPreferredSize(new java.awt.Dimension(180, 34));
        staffInput.setOpaque(false);
        staffInput.setModel(new javax.swing.DefaultComboBoxModel<String>(new String[]{}));
        fieldGroup1.add(staffInput, "Center");
        java.awt.GridBagConstraints fieldGroup1Constraints = new java.awt.GridBagConstraints();
        fieldGroup1Constraints.gridx = 1;
        fieldGroup1Constraints.gridy = 0;
        fieldGroup1Constraints.gridwidth = 1;
        fieldGroup1Constraints.gridheight = 1;
        fieldGroup1Constraints.weightx = 1.0;
        fieldGroup1Constraints.weighty = 0;
        fieldGroup1Constraints.fill = 2;
        fieldGroup1Constraints.anchor = 18;
        fieldGroup1Constraints.ipadx = 0;
        fieldGroup1Constraints.ipady = 0;
        fieldGroup1Constraints.insets = new java.awt.Insets(8, 8, 10, 8);
        formPanel.add(fieldGroup1, fieldGroup1Constraints);
        fieldGroup3 = new javax.swing.JPanel();
        fieldGroup3.setBackground(new java.awt.Color(255, 255, 255));
        fieldGroup3.setOpaque(true);
        fieldGroup3.setLayout(new java.awt.BorderLayout(0, 6));
        fieldLabel3 = new javax.swing.JLabel();
        fieldLabel3.setFont(new java.awt.Font("Segoe UI", 1, 12));
        fieldLabel3.setBackground(new java.awt.Color(214, 217, 223));
        fieldLabel3.setForeground(new java.awt.Color(51, 65, 85));
        fieldLabel3.setOpaque(false);
        fieldLabel3.setText("Rak penerimaan (keluar mengikuti FIFO)");
        fieldLabel3.setHorizontalAlignment(10);
        fieldLabel3.setVerticalAlignment(0);
        fieldGroup3.add(fieldLabel3, "North");
        locationInput = new javax.swing.JComboBox<String>();
        locationInput.setFont(new java.awt.Font("Segoe UI", 0, 13));
        locationInput.setBackground(new java.awt.Color(248, 250, 252));
        locationInput.setForeground(new java.awt.Color(15, 23, 42));
        locationInput.setPreferredSize(new java.awt.Dimension(180, 34));
        locationInput.setOpaque(false);
        locationInput.setModel(new javax.swing.DefaultComboBoxModel<String>(new String[]{}));
        fieldGroup3.add(locationInput, "Center");
        java.awt.GridBagConstraints fieldGroup3Constraints = new java.awt.GridBagConstraints();
        fieldGroup3Constraints.gridx = 0;
        fieldGroup3Constraints.gridy = 1;
        fieldGroup3Constraints.gridwidth = 1;
        fieldGroup3Constraints.gridheight = 1;
        fieldGroup3Constraints.weightx = 1.0;
        fieldGroup3Constraints.weighty = 0;
        fieldGroup3Constraints.fill = 2;
        fieldGroup3Constraints.anchor = 18;
        fieldGroup3Constraints.ipadx = 0;
        fieldGroup3Constraints.ipady = 0;
        fieldGroup3Constraints.insets = new java.awt.Insets(8, 8, 10, 8);
        formPanel.add(fieldGroup3, fieldGroup3Constraints);
        extraFieldsPanel = new javax.swing.JPanel();
        extraFieldsPanel.setBackground(new java.awt.Color(255, 255, 255));
        extraFieldsPanel.setOpaque(true);
        extraFieldsPanel.setLayout(new java.awt.CardLayout(0, 0));
        fieldGroup2 = new javax.swing.JPanel();
        fieldGroup2.setBackground(new java.awt.Color(255, 255, 255));
        fieldGroup2.setOpaque(true);
        fieldGroup2.setLayout(new java.awt.BorderLayout(0, 6));
        fieldLabel2 = new javax.swing.JLabel();
        fieldLabel2.setFont(new java.awt.Font("Segoe UI", 1, 12));
        fieldLabel2.setBackground(new java.awt.Color(214, 217, 223));
        fieldLabel2.setForeground(new java.awt.Color(51, 65, 85));
        fieldLabel2.setOpaque(false);
        fieldLabel2.setText("Pemasok (masuk)");
        fieldLabel2.setHorizontalAlignment(10);
        fieldLabel2.setVerticalAlignment(0);
        fieldGroup2.add(fieldLabel2, "North");
        supplierInput = new javax.swing.JComboBox<String>();
        supplierInput.setFont(new java.awt.Font("Segoe UI", 0, 13));
        supplierInput.setBackground(new java.awt.Color(248, 250, 252));
        supplierInput.setForeground(new java.awt.Color(15, 23, 42));
        supplierInput.setPreferredSize(new java.awt.Dimension(180, 34));
        supplierInput.setOpaque(false);
        supplierInput.setModel(new javax.swing.DefaultComboBoxModel<String>(new String[]{}));
        fieldGroup2.add(supplierInput, "Center");
        extraFieldsPanel.add(fieldGroup2, "fieldGroup2");
        fieldGroup13 = new javax.swing.JPanel();
        fieldGroup13.setBackground(new java.awt.Color(255, 255, 255));
        fieldGroup13.setOpaque(true);
        fieldGroup13.setLayout(new java.awt.BorderLayout(0, 6));
        fieldLabel13 = new javax.swing.JLabel();
        fieldLabel13.setFont(new java.awt.Font("Segoe UI", 1, 12));
        fieldLabel13.setBackground(new java.awt.Color(214, 217, 223));
        fieldLabel13.setForeground(new java.awt.Color(51, 65, 85));
        fieldLabel13.setOpaque(false);
        fieldLabel13.setText("Rak tujuan transfer");
        fieldLabel13.setHorizontalAlignment(10);
        fieldLabel13.setVerticalAlignment(0);
        fieldGroup13.add(fieldLabel13, "North");
        destinationLocationInput = new javax.swing.JComboBox<String>();
        destinationLocationInput.setFont(new java.awt.Font("Segoe UI", 0, 13));
        destinationLocationInput.setBackground(new java.awt.Color(248, 250, 252));
        destinationLocationInput.setForeground(new java.awt.Color(15, 23, 42));
        destinationLocationInput.setPreferredSize(new java.awt.Dimension(200, 34));
        destinationLocationInput.setOpaque(false);
        destinationLocationInput.setModel(new javax.swing.DefaultComboBoxModel<String>(new String[]{}));
        fieldGroup13.add(destinationLocationInput, "Center");
        extraFieldsPanel.add(fieldGroup13, "fieldGroup13");
        fieldGroup12 = new javax.swing.JPanel();
        fieldGroup12.setBackground(new java.awt.Color(255, 255, 255));
        fieldGroup12.setOpaque(true);
        fieldGroup12.setLayout(new java.awt.BorderLayout(0, 6));
        fieldLabel12 = new javax.swing.JLabel();
        fieldLabel12.setFont(new java.awt.Font("Segoe UI", 1, 12));
        fieldLabel12.setBackground(new java.awt.Color(214, 217, 223));
        fieldLabel12.setForeground(new java.awt.Color(51, 65, 85));
        fieldLabel12.setOpaque(false);
        fieldLabel12.setText("Referensi PO (wajib untuk barang keluar)");
        fieldLabel12.setHorizontalAlignment(10);
        fieldLabel12.setVerticalAlignment(0);
        fieldGroup12.add(fieldLabel12, "North");
        poInput = new javax.swing.JTextField();
        poInput.setFont(new java.awt.Font("Segoe UI", 0, 13));
        poInput.setBackground(new java.awt.Color(248, 250, 252));
        poInput.setForeground(new java.awt.Color(15, 23, 42));
        poInput.setOpaque(false);
        poInput.setText("");
        poInput.setEditable(true);
        poInput.setMargin(new java.awt.Insets(3, 8, 3, 8));
        poInput.setCaretColor(new java.awt.Color(100, 116, 139));
        poInput.setDisabledTextColor(new java.awt.Color(100, 116, 139));
        poInput.setColumns(0);
        poInput.setHorizontalAlignment(10);
        fieldGroup12.add(poInput, "Center");
        extraFieldsPanel.add(fieldGroup12, "fieldGroup12");
        java.awt.GridBagConstraints extraFieldsPanelConstraints = new java.awt.GridBagConstraints();
        extraFieldsPanelConstraints.gridx = 1;
        extraFieldsPanelConstraints.gridy = 1;
        extraFieldsPanelConstraints.gridwidth = 1;
        extraFieldsPanelConstraints.gridheight = 1;
        extraFieldsPanelConstraints.weightx = 1.0;
        extraFieldsPanelConstraints.weighty = 0;
        extraFieldsPanelConstraints.fill = 2;
        extraFieldsPanelConstraints.anchor = 18;
        extraFieldsPanelConstraints.ipadx = 0;
        extraFieldsPanelConstraints.ipady = 0;
        extraFieldsPanelConstraints.insets = new java.awt.Insets(8, 8, 10, 8);
        formPanel.add(extraFieldsPanel, extraFieldsPanelConstraints);
        fieldGroup4 = new javax.swing.JPanel();
        fieldGroup4.setBackground(new java.awt.Color(255, 255, 255));
        fieldGroup4.setOpaque(true);
        fieldGroup4.setLayout(new java.awt.BorderLayout(0, 6));
        fieldLabel4 = new javax.swing.JLabel();
        fieldLabel4.setFont(new java.awt.Font("Segoe UI", 1, 12));
        fieldLabel4.setBackground(new java.awt.Color(214, 217, 223));
        fieldLabel4.setForeground(new java.awt.Color(51, 65, 85));
        fieldLabel4.setOpaque(false);
        fieldLabel4.setText("Jumlah rencana / aktual");
        fieldLabel4.setHorizontalAlignment(10);
        fieldLabel4.setVerticalAlignment(0);
        fieldGroup4.add(fieldLabel4, "North");
        qtyInput = new javax.swing.JSpinner();
        qtyInput.setFont(new java.awt.Font("Segoe UI", 0, 13));
        qtyInput.setBackground(new java.awt.Color(214, 217, 223));
        qtyInput.setForeground(new java.awt.Color(15, 23, 42));
        qtyInput.setPreferredSize(new java.awt.Dimension(180, 34));
        qtyInput.setOpaque(false);
        qtyInput.setModel(new javax.swing.SpinnerNumberModel(Integer.valueOf(1), Integer.valueOf(1), Integer.valueOf(1000000), Integer.valueOf(1)));
        fieldGroup4.add(qtyInput, "Center");
        java.awt.GridBagConstraints fieldGroup4Constraints = new java.awt.GridBagConstraints();
        fieldGroup4Constraints.gridx = 0;
        fieldGroup4Constraints.gridy = 2;
        fieldGroup4Constraints.gridwidth = 1;
        fieldGroup4Constraints.gridheight = 1;
        fieldGroup4Constraints.weightx = 1.0;
        fieldGroup4Constraints.weighty = 0;
        fieldGroup4Constraints.fill = 2;
        fieldGroup4Constraints.anchor = 18;
        fieldGroup4Constraints.ipadx = 0;
        fieldGroup4Constraints.ipady = 0;
        fieldGroup4Constraints.insets = new java.awt.Insets(8, 8, 10, 8);
        formPanel.add(fieldGroup4, fieldGroup4Constraints);
        fieldGroup5 = new javax.swing.JPanel();
        fieldGroup5.setBackground(new java.awt.Color(255, 255, 255));
        fieldGroup5.setOpaque(true);
        fieldGroup5.setLayout(new java.awt.BorderLayout(0, 6));
        fieldLabel5 = new javax.swing.JLabel();
        fieldLabel5.setFont(new java.awt.Font("Segoe UI", 1, 12));
        fieldLabel5.setBackground(new java.awt.Color(214, 217, 223));
        fieldLabel5.setForeground(new java.awt.Color(51, 65, 85));
        fieldLabel5.setOpaque(false);
        fieldLabel5.setText("Tanggal penerimaan / transaksi");
        fieldLabel5.setHorizontalAlignment(10);
        fieldLabel5.setVerticalAlignment(0);
        fieldGroup5.add(fieldLabel5, "North");
        dateInput = new com.toedter.calendar.JDateChooser();
        dateInput.setFont(new java.awt.Font("Segoe UI", 0, 13));
        dateInput.setBackground(new java.awt.Color(255, 255, 255));
        dateInput.setForeground(new java.awt.Color(15, 23, 42));
        dateInput.setPreferredSize(new java.awt.Dimension(180, 34));
        dateInput.setOpaque(true);
        dateInput.setDateFormatString("yyyy-MM-dd");
        fieldGroup5.add(dateInput, "Center");
        java.awt.GridBagConstraints fieldGroup5Constraints = new java.awt.GridBagConstraints();
        fieldGroup5Constraints.gridx = 1;
        fieldGroup5Constraints.gridy = 2;
        fieldGroup5Constraints.gridwidth = 1;
        fieldGroup5Constraints.gridheight = 1;
        fieldGroup5Constraints.weightx = 1.0;
        fieldGroup5Constraints.weighty = 0;
        fieldGroup5Constraints.fill = 2;
        fieldGroup5Constraints.anchor = 18;
        fieldGroup5Constraints.ipadx = 0;
        fieldGroup5Constraints.ipady = 0;
        fieldGroup5Constraints.insets = new java.awt.Insets(8, 8, 10, 8);
        formPanel.add(fieldGroup5, fieldGroup5Constraints);
        detailsFieldsPanel = new javax.swing.JPanel();
        detailsFieldsPanel.setBackground(new java.awt.Color(255, 255, 255));
        detailsFieldsPanel.setOpaque(true);
        detailsFieldsPanel.setLayout(new java.awt.CardLayout(0, 0));
        inboundDetailsPanel = new javax.swing.JPanel();
        inboundDetailsPanel.setBackground(new java.awt.Color(255, 255, 255));
        inboundDetailsPanel.setOpaque(true);
        inboundDetailsPanel.setLayout(new java.awt.GridLayout(1, 2, 16, 0));
        fieldGroup6 = new javax.swing.JPanel();
        fieldGroup6.setBackground(new java.awt.Color(255, 255, 255));
        fieldGroup6.setOpaque(true);
        fieldGroup6.setLayout(new java.awt.BorderLayout(0, 6));
        fieldLabel6 = new javax.swing.JLabel();
        fieldLabel6.setFont(new java.awt.Font("Segoe UI", 1, 12));
        fieldLabel6.setBackground(new java.awt.Color(214, 217, 223));
        fieldLabel6.setForeground(new java.awt.Color(51, 65, 85));
        fieldLabel6.setOpaque(false);
        fieldLabel6.setText("Harga satuan (masuk)");
        fieldLabel6.setHorizontalAlignment(10);
        fieldLabel6.setVerticalAlignment(0);
        fieldGroup6.add(fieldLabel6, "North");
        priceInput = new javax.swing.JTextField();
        priceInput.setFont(new java.awt.Font("Segoe UI", 0, 13));
        priceInput.setBackground(new java.awt.Color(248, 250, 252));
        priceInput.setForeground(new java.awt.Color(15, 23, 42));
        priceInput.setPreferredSize(new java.awt.Dimension(180, 34));
        priceInput.setOpaque(false);
        priceInput.setText("0.00");
        priceInput.setEditable(true);
        priceInput.setMargin(new java.awt.Insets(3, 8, 3, 8));
        priceInput.setCaretColor(new java.awt.Color(100, 116, 139));
        priceInput.setDisabledTextColor(new java.awt.Color(100, 116, 139));
        priceInput.setColumns(0);
        priceInput.setHorizontalAlignment(10);
        fieldGroup6.add(priceInput, "Center");
        inboundDetailsPanel.add(fieldGroup6);
        fieldGroup7 = new javax.swing.JPanel();
        fieldGroup7.setBackground(new java.awt.Color(255, 255, 255));
        fieldGroup7.setOpaque(true);
        fieldGroup7.setLayout(new java.awt.BorderLayout(0, 6));
        fieldLabel7 = new javax.swing.JLabel();
        fieldLabel7.setFont(new java.awt.Font("Segoe UI", 1, 12));
        fieldLabel7.setBackground(new java.awt.Color(214, 217, 223));
        fieldLabel7.setForeground(new java.awt.Color(51, 65, 85));
        fieldLabel7.setOpaque(false);
        fieldLabel7.setText("Kondisi (masuk)");
        fieldLabel7.setHorizontalAlignment(10);
        fieldLabel7.setVerticalAlignment(0);
        fieldGroup7.add(fieldLabel7, "North");
        conditionInput = new javax.swing.JComboBox<String>();
        conditionInput.setFont(new java.awt.Font("Segoe UI", 0, 13));
        conditionInput.setBackground(new java.awt.Color(248, 250, 252));
        conditionInput.setForeground(new java.awt.Color(15, 23, 42));
        conditionInput.setPreferredSize(new java.awt.Dimension(180, 34));
        conditionInput.setOpaque(false);
        conditionInput.setModel(new javax.swing.DefaultComboBoxModel<String>(new String[]{"Baik", "Cacat", "Rusak"}));
        fieldGroup7.add(conditionInput, "Center");
        inboundDetailsPanel.add(fieldGroup7);
        detailsFieldsPanel.add(inboundDetailsPanel, "inboundDetailsPanel");
        outboundDetailsPanel = new javax.swing.JPanel();
        outboundDetailsPanel.setBackground(new java.awt.Color(255, 255, 255));
        outboundDetailsPanel.setOpaque(true);
        outboundDetailsPanel.setLayout(new java.awt.GridLayout(1, 2, 16, 0));
        fieldGroup8 = new javax.swing.JPanel();
        fieldGroup8.setBackground(new java.awt.Color(255, 255, 255));
        fieldGroup8.setOpaque(true);
        fieldGroup8.setLayout(new java.awt.BorderLayout(0, 6));
        fieldLabel8 = new javax.swing.JLabel();
        fieldLabel8.setFont(new java.awt.Font("Segoe UI", 1, 12));
        fieldLabel8.setBackground(new java.awt.Color(214, 217, 223));
        fieldLabel8.setForeground(new java.awt.Color(51, 65, 85));
        fieldLabel8.setOpaque(false);
        fieldLabel8.setText("Tujuan pengeluaran");
        fieldLabel8.setHorizontalAlignment(10);
        fieldLabel8.setVerticalAlignment(0);
        fieldGroup8.add(fieldLabel8, "North");
        destinationInput = new javax.swing.JTextField();
        destinationInput.setFont(new java.awt.Font("Segoe UI", 0, 13));
        destinationInput.setBackground(new java.awt.Color(248, 250, 252));
        destinationInput.setForeground(new java.awt.Color(15, 23, 42));
        destinationInput.setOpaque(false);
        destinationInput.setText("");
        destinationInput.setEditable(true);
        destinationInput.setMargin(new java.awt.Insets(3, 8, 3, 8));
        destinationInput.setCaretColor(new java.awt.Color(100, 116, 139));
        destinationInput.setDisabledTextColor(new java.awt.Color(100, 116, 139));
        destinationInput.setColumns(0);
        destinationInput.setHorizontalAlignment(10);
        fieldGroup8.add(destinationInput, "Center");
        outboundDetailsPanel.add(fieldGroup8);
        fieldGroup9 = new javax.swing.JPanel();
        fieldGroup9.setBackground(new java.awt.Color(255, 255, 255));
        fieldGroup9.setOpaque(true);
        fieldGroup9.setLayout(new java.awt.BorderLayout(0, 6));
        fieldLabel9 = new javax.swing.JLabel();
        fieldLabel9.setFont(new java.awt.Font("Segoe UI", 1, 12));
        fieldLabel9.setBackground(new java.awt.Color(214, 217, 223));
        fieldLabel9.setForeground(new java.awt.Color(51, 65, 85));
        fieldLabel9.setOpaque(false);
        fieldLabel9.setText("Penerima");
        fieldLabel9.setHorizontalAlignment(10);
        fieldLabel9.setVerticalAlignment(0);
        fieldGroup9.add(fieldLabel9, "North");
        recipientInput = new javax.swing.JTextField();
        recipientInput.setFont(new java.awt.Font("Segoe UI", 0, 13));
        recipientInput.setBackground(new java.awt.Color(248, 250, 252));
        recipientInput.setForeground(new java.awt.Color(15, 23, 42));
        recipientInput.setOpaque(false);
        recipientInput.setText("");
        recipientInput.setEditable(true);
        recipientInput.setMargin(new java.awt.Insets(3, 8, 3, 8));
        recipientInput.setCaretColor(new java.awt.Color(100, 116, 139));
        recipientInput.setDisabledTextColor(new java.awt.Color(100, 116, 139));
        recipientInput.setColumns(0);
        recipientInput.setHorizontalAlignment(10);
        fieldGroup9.add(recipientInput, "Center");
        outboundDetailsPanel.add(fieldGroup9);
        detailsFieldsPanel.add(outboundDetailsPanel, "outboundDetailsPanel");
        java.awt.GridBagConstraints detailsFieldsPanelConstraints = new java.awt.GridBagConstraints();
        detailsFieldsPanelConstraints.gridx = 0;
        detailsFieldsPanelConstraints.gridy = 3;
        detailsFieldsPanelConstraints.gridwidth = 2;
        detailsFieldsPanelConstraints.gridheight = 1;
        detailsFieldsPanelConstraints.weightx = 1.0;
        detailsFieldsPanelConstraints.weighty = 0;
        detailsFieldsPanelConstraints.fill = 2;
        detailsFieldsPanelConstraints.anchor = 18;
        detailsFieldsPanelConstraints.ipadx = 0;
        detailsFieldsPanelConstraints.ipady = 0;
        detailsFieldsPanelConstraints.insets = new java.awt.Insets(8, 8, 10, 8);
        formPanel.add(detailsFieldsPanel, detailsFieldsPanelConstraints);
        fieldGroup10 = new javax.swing.JPanel();
        fieldGroup10.setBackground(new java.awt.Color(255, 255, 255));
        fieldGroup10.setOpaque(true);
        fieldGroup10.setLayout(new java.awt.BorderLayout(0, 6));
        fieldLabel10 = new javax.swing.JLabel();
        fieldLabel10.setFont(new java.awt.Font("Segoe UI", 1, 12));
        fieldLabel10.setBackground(new java.awt.Color(214, 217, 223));
        fieldLabel10.setForeground(new java.awt.Color(51, 65, 85));
        fieldLabel10.setOpaque(false);
        fieldLabel10.setText("Nomor seri manual, satu per baris (UPS wajib)");
        fieldLabel10.setHorizontalAlignment(10);
        fieldLabel10.setVerticalAlignment(0);
        fieldGroup10.add(fieldLabel10, "North");
        serialInputScroll = new javax.swing.JScrollPane();
        serialInputScroll.setFont(new java.awt.Font("Segoe UI", 0, 13));
        serialInputScroll.setBackground(new java.awt.Color(214, 217, 223));
        serialInputScroll.setForeground(new java.awt.Color(15, 23, 42));
        serialInputScroll.setOpaque(false);
        serialInputScroll.setBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(203, 213, 225), 1, false));
        serialInputScroll.setHorizontalScrollBarPolicy(30);
        serialInputScroll.setVerticalScrollBarPolicy(20);
        serialInput = new javax.swing.JTextArea();
        serialInput.setFont(new java.awt.Font("Segoe UI", 1, 13));
        serialInput.setBackground(new java.awt.Color(236, 253, 245));
        serialInput.setForeground(new java.awt.Color(15, 23, 42));
        serialInput.setOpaque(false);
        serialInput.setText("");
        serialInput.setEditable(false);
        serialInput.setMargin(new java.awt.Insets(3, 8, 3, 8));
        serialInput.setCaretColor(new java.awt.Color(100, 116, 139));
        serialInput.setDisabledTextColor(new java.awt.Color(100, 116, 139));
        serialInput.setRows(3);
        serialInput.setColumns(24);
        serialInput.setLineWrap(true);
        serialInput.setWrapStyleWord(true);
        serialInputScroll.setViewportView(serialInput);
        fieldGroup10.add(serialInputScroll, "Center");
        java.awt.GridBagConstraints fieldGroup10Constraints = new java.awt.GridBagConstraints();
        fieldGroup10Constraints.gridx = 0;
        fieldGroup10Constraints.gridy = 4;
        fieldGroup10Constraints.gridwidth = 2;
        fieldGroup10Constraints.gridheight = 1;
        fieldGroup10Constraints.weightx = 1.0;
        fieldGroup10Constraints.weighty = 0;
        fieldGroup10Constraints.fill = 2;
        fieldGroup10Constraints.anchor = 18;
        fieldGroup10Constraints.ipadx = 0;
        fieldGroup10Constraints.ipady = 0;
        fieldGroup10Constraints.insets = new java.awt.Insets(8, 8, 10, 8);
        formPanel.add(fieldGroup10, fieldGroup10Constraints);
        fieldGroup11 = new javax.swing.JPanel();
        fieldGroup11.setBackground(new java.awt.Color(255, 255, 255));
        fieldGroup11.setOpaque(true);
        fieldGroup11.setLayout(new java.awt.BorderLayout(0, 6));
        fieldLabel11 = new javax.swing.JLabel();
        fieldLabel11.setFont(new java.awt.Font("Segoe UI", 1, 12));
        fieldLabel11.setBackground(new java.awt.Color(214, 217, 223));
        fieldLabel11.setForeground(new java.awt.Color(51, 65, 85));
        fieldLabel11.setOpaque(false);
        fieldLabel11.setText("Instruksi Admin / laporan staf");
        fieldLabel11.setHorizontalAlignment(10);
        fieldLabel11.setVerticalAlignment(0);
        fieldGroup11.add(fieldLabel11, "North");
        notesInputScroll = new javax.swing.JScrollPane();
        notesInputScroll.setFont(new java.awt.Font("Segoe UI", 0, 13));
        notesInputScroll.setBackground(new java.awt.Color(214, 217, 223));
        notesInputScroll.setForeground(new java.awt.Color(15, 23, 42));
        notesInputScroll.setOpaque(false);
        notesInputScroll.setBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(203, 213, 225), 1, false));
        notesInputScroll.setHorizontalScrollBarPolicy(30);
        notesInputScroll.setVerticalScrollBarPolicy(20);
        notesInput = new javax.swing.JTextArea();
        notesInput.setFont(new java.awt.Font("Segoe UI", 0, 13));
        notesInput.setBackground(new java.awt.Color(248, 250, 252));
        notesInput.setForeground(new java.awt.Color(15, 23, 42));
        notesInput.setOpaque(false);
        notesInput.setText("");
        notesInput.setEditable(false);
        notesInput.setMargin(new java.awt.Insets(3, 8, 3, 8));
        notesInput.setCaretColor(new java.awt.Color(100, 116, 139));
        notesInput.setDisabledTextColor(new java.awt.Color(100, 116, 139));
        notesInput.setRows(3);
        notesInput.setColumns(24);
        notesInput.setLineWrap(true);
        notesInput.setWrapStyleWord(true);
        notesInputScroll.setViewportView(notesInput);
        fieldGroup11.add(notesInputScroll, "Center");
        java.awt.GridBagConstraints fieldGroup11Constraints = new java.awt.GridBagConstraints();
        fieldGroup11Constraints.gridx = 0;
        fieldGroup11Constraints.gridy = 5;
        fieldGroup11Constraints.gridwidth = 2;
        fieldGroup11Constraints.gridheight = 1;
        fieldGroup11Constraints.weightx = 1.0;
        fieldGroup11Constraints.weighty = 0;
        fieldGroup11Constraints.fill = 2;
        fieldGroup11Constraints.anchor = 18;
        fieldGroup11Constraints.ipadx = 0;
        fieldGroup11Constraints.ipady = 0;
        fieldGroup11Constraints.insets = new java.awt.Insets(8, 8, 10, 8);
        formPanel.add(fieldGroup11, fieldGroup11Constraints);
        fieldGroup14 = new javax.swing.JPanel();
        fieldGroup14.setBackground(new java.awt.Color(255, 255, 255));
        fieldGroup14.setOpaque(true);
        fieldGroup14.setLayout(new java.awt.BorderLayout(0, 6));
        fieldLabel14 = new javax.swing.JLabel();
        fieldLabel14.setFont(new java.awt.Font("Segoe UI", 1, 12));
        fieldLabel14.setBackground(new java.awt.Color(214, 217, 223));
        fieldLabel14.setForeground(new java.awt.Color(51, 65, 85));
        fieldLabel14.setOpaque(false);
        fieldLabel14.setText("Foto bukti penerimaan / pengeluaran");
        fieldLabel14.setHorizontalAlignment(10);
        fieldLabel14.setVerticalAlignment(0);
        fieldGroup14.add(fieldLabel14, "North");
        evidencePanel = new javax.swing.JPanel();
        evidencePanel.setFont(new java.awt.Font("Segoe UI", 0, 13));
        evidencePanel.setBackground(new java.awt.Color(255, 255, 255));
        evidencePanel.setForeground(new java.awt.Color(15, 23, 42));
        evidencePanel.setOpaque(true);
        evidencePanel.setLayout(new java.awt.BorderLayout(8, 8));
        evidenceInput = new javax.swing.JTextField();
        evidenceInput.setFont(new java.awt.Font("Segoe UI", 0, 13));
        evidenceInput.setBackground(new java.awt.Color(248, 250, 252));
        evidenceInput.setForeground(new java.awt.Color(15, 23, 42));
        evidenceInput.setOpaque(false);
        evidenceInput.setText("");
        evidenceInput.setEditable(false);
        evidenceInput.setMargin(new java.awt.Insets(3, 8, 3, 8));
        evidenceInput.setCaretColor(new java.awt.Color(100, 116, 139));
        evidenceInput.setDisabledTextColor(new java.awt.Color(100, 116, 139));
        evidenceInput.setColumns(0);
        evidenceInput.setHorizontalAlignment(10);
        evidencePanel.add(evidenceInput, "Center");
        browseButton = new javax.swing.JButton();
        browseButton.setFont(new java.awt.Font("Segoe UI", 1, 12));
        browseButton.setBackground(new java.awt.Color(30, 41, 59));
        browseButton.setForeground(new java.awt.Color(255, 255, 255));
        browseButton.setOpaque(true);
        browseButton.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(30, 41, 59), 1, false), javax.swing.BorderFactory.createEmptyBorder(10, 14, 10, 14)));
        browseButton.setText("Pilih foto...");
        browseButton.setFocusPainted(true);
        browseButton.setBorderPainted(true);
        browseButton.setHorizontalAlignment(0);
        evidencePanel.add(browseButton, "East");
        fieldGroup14.add(evidencePanel, "Center");
        java.awt.GridBagConstraints fieldGroup14Constraints = new java.awt.GridBagConstraints();
        fieldGroup14Constraints.gridx = 0;
        fieldGroup14Constraints.gridy = 6;
        fieldGroup14Constraints.gridwidth = 2;
        fieldGroup14Constraints.gridheight = 1;
        fieldGroup14Constraints.weightx = 1.0;
        fieldGroup14Constraints.weighty = 0;
        fieldGroup14Constraints.fill = 2;
        fieldGroup14Constraints.anchor = 18;
        fieldGroup14Constraints.ipadx = 0;
        fieldGroup14Constraints.ipady = 0;
        fieldGroup14Constraints.insets = new java.awt.Insets(8, 8, 10, 8);
        formPanel.add(fieldGroup14, fieldGroup14Constraints);
        formSpacer = new javax.swing.JPanel();
        formSpacer.setBackground(new java.awt.Color(255, 255, 255));
        formSpacer.setOpaque(true);
        formSpacer.setLayout(new java.awt.FlowLayout(0, 0, 0));
        java.awt.GridBagConstraints formSpacerConstraints = new java.awt.GridBagConstraints();
        formSpacerConstraints.gridx = 0;
        formSpacerConstraints.gridy = 7;
        formSpacerConstraints.gridwidth = 2;
        formSpacerConstraints.gridheight = 1;
        formSpacerConstraints.weightx = 1.0;
        formSpacerConstraints.weighty = 1.0;
        formSpacerConstraints.fill = 1;
        formSpacerConstraints.anchor = 18;
        formSpacerConstraints.ipadx = 0;
        formSpacerConstraints.ipady = 0;
        formSpacerConstraints.insets = new java.awt.Insets(8, 8, 10, 8);
        formPanel.add(formSpacer, formSpacerConstraints);
        formScroll.setViewportView(formPanel);
        editorPanel.add(formScroll, "Center");
        contextPanel = new javax.swing.JPanel();
        contextPanel.setFont(new java.awt.Font("Segoe UI", 0, 13));
        contextPanel.setBackground(new java.awt.Color(248, 250, 252));
        contextPanel.setForeground(new java.awt.Color(15, 23, 42));
        contextPanel.setPreferredSize(new java.awt.Dimension(340, 420));
        contextPanel.setOpaque(true);
        contextPanel.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(203, 213, 225), 1, false), javax.swing.BorderFactory.createEmptyBorder(14, 14, 14, 14)));
        contextPanel.setLayout(new java.awt.BorderLayout(8, 8));
        contextTabs = new javax.swing.JTabbedPane();
        contextTabs.setFont(new java.awt.Font("Segoe UI", 0, 13));
        contextTabs.setBackground(new java.awt.Color(248, 250, 252));
        contextTabs.setForeground(new java.awt.Color(15, 23, 42));
        contextTabs.setPreferredSize(new java.awt.Dimension(300, 220));
        contextTabs.setOpaque(false);
        instructionsPanel = new javax.swing.JPanel();
        instructionsPanel.setOpaque(false);
        instructionsPanel.setLayout(new java.awt.BorderLayout(0, 8));
        rulesLabel = new javax.swing.JLabel();
        rulesLabel.setFont(new java.awt.Font("Segoe UI", 0, 13));
        rulesLabel.setBackground(new java.awt.Color(214, 217, 223));
        rulesLabel.setForeground(new java.awt.Color(100, 116, 139));
        rulesLabel.setOpaque(false);
        rulesLabel.setBorder(javax.swing.BorderFactory.createEmptyBorder(6, 4, 2, 4));
        rulesLabel.setText("<html><div style='width:215px;color:#334155'><b>Penerimaan & Nomor Seri</b><br><br>Nomor seri UPS wajib unik, satu per unit.<br>Foto bukti diperlukan pada laporan staf.<br>Stok bertambah setelah disetujui Admin.</div></html>");
        rulesLabel.setHorizontalAlignment(10);
        rulesLabel.setVerticalAlignment(1);
        instructionsPanel.add(rulesLabel, "North");
        detailsAreaScroll = new javax.swing.JScrollPane();
        detailsAreaScroll.setFont(new java.awt.Font("Segoe UI", 0, 13));
        detailsAreaScroll.setBackground(new java.awt.Color(214, 217, 223));
        detailsAreaScroll.setForeground(new java.awt.Color(15, 23, 42));
        detailsAreaScroll.setOpaque(false);
        detailsAreaScroll.setBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(203, 213, 225), 1, false));
        detailsAreaScroll.setHorizontalScrollBarPolicy(30);
        detailsAreaScroll.setVerticalScrollBarPolicy(20);
        detailsArea = new javax.swing.JTextArea();
        detailsArea.setFont(new java.awt.Font("Segoe UI", 0, 13));
        detailsArea.setBackground(new java.awt.Color(248, 250, 252));
        detailsArea.setForeground(new java.awt.Color(15, 23, 42));
        detailsArea.setOpaque(false);
        detailsArea.setText("");
        detailsArea.setEditable(false);
        detailsArea.setMargin(new java.awt.Insets(3, 8, 3, 8));
        detailsArea.setCaretColor(new java.awt.Color(100, 116, 139));
        detailsArea.setDisabledTextColor(new java.awt.Color(100, 116, 139));
        detailsArea.setRows(3);
        detailsArea.setColumns(24);
        detailsArea.setLineWrap(true);
        detailsArea.setWrapStyleWord(true);
        detailsAreaScroll.setViewportView(detailsArea);
        instructionsPanel.add(detailsAreaScroll, "Center");
        contextTabs.addTab("Instruksi", instructionsPanel);
        rackScroll = new javax.swing.JScrollPane();
        rackScroll.setFont(new java.awt.Font("Segoe UI", 0, 13));
        rackScroll.setBackground(new java.awt.Color(214, 217, 223));
        rackScroll.setForeground(new java.awt.Color(15, 23, 42));
        rackScroll.setOpaque(false);
        rackScroll.setBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(203, 213, 225), 1, false));
        rackScroll.setHorizontalScrollBarPolicy(30);
        rackScroll.setVerticalScrollBarPolicy(20);
        rackTable = new javax.swing.JTable();
        rackTable.setFont(new java.awt.Font("Segoe UI", 0, 13));
        rackTable.setBackground(new java.awt.Color(255, 255, 255));
        rackTable.setForeground(new java.awt.Color(15, 23, 42));
        rackTable.setOpaque(true);
        rackTable.setToolTipText("Belum ada saldo rak untuk barang ini.");
        rackTable.setModel(new javax.swing.table.DefaultTableModel(new Object[][]{}, new String[]{"Rak", "Saldo", "Bebas"}) {
            @Override public boolean isCellEditable(int row, int column) { return false; }
        });
        rackTable.setRowHeight(32);
        rackTable.setAutoResizeMode(4);
        rackTable.setShowVerticalLines(false);
        rackTable.setShowHorizontalLines(false);
        rackTable.setSelectionBackground(new java.awt.Color(219, 234, 254));
        rackTable.setSelectionForeground(new java.awt.Color(15, 23, 42));
        rackTable.setGridColor(new java.awt.Color(226, 232, 240));
        rackTable.setFillsViewportHeight(true);
        rackTable.getColumnModel().getColumn(0).setMinWidth(15);
        rackTable.getColumnModel().getColumn(0).setPreferredWidth(174);
        rackTable.getColumnModel().getColumn(0).setResizable(true);
        rackTable.getColumnModel().getColumn(1).setMinWidth(15);
        rackTable.getColumnModel().getColumn(1).setPreferredWidth(64);
        rackTable.getColumnModel().getColumn(1).setResizable(true);
        rackTable.getColumnModel().getColumn(2).setMinWidth(15);
        rackTable.getColumnModel().getColumn(2).setPreferredWidth(64);
        rackTable.getColumnModel().getColumn(2).setResizable(true);
        rackScroll.setViewportView(rackTable);
        contextTabs.addTab("Saldo Rak", rackScroll);
        proofPanel = new javax.swing.JPanel();
        proofPanel.setFont(new java.awt.Font("Segoe UI", 0, 13));
        proofPanel.setBackground(new java.awt.Color(255, 255, 255));
        proofPanel.setForeground(new java.awt.Color(15, 23, 42));
        proofPanel.setOpaque(true);
        proofPanel.setLayout(new java.awt.BorderLayout(8, 8));
        proofPreview = new javax.swing.JLabel();
        proofPreview.setFont(new java.awt.Font("Segoe UI", 0, 11));
        proofPreview.setBackground(new java.awt.Color(214, 217, 223));
        proofPreview.setForeground(new java.awt.Color(100, 116, 139));
        proofPreview.setPreferredSize(new java.awt.Dimension(280, 96));
        proofPreview.setOpaque(false);
        proofPreview.setText("Pilih tugas untuk memeriksa foto bukti.");
        proofPreview.setHorizontalAlignment(0);
        proofPreview.setVerticalAlignment(0);
        proofPanel.add(proofPreview, "Center");
        proofButton = new javax.swing.JButton();
        proofButton.setFont(new java.awt.Font("Segoe UI", 1, 12));
        proofButton.setBackground(new java.awt.Color(30, 41, 59));
        proofButton.setForeground(new java.awt.Color(255, 255, 255));
        proofButton.setOpaque(true);
        proofButton.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(30, 41, 59), 1, false), javax.swing.BorderFactory.createEmptyBorder(10, 14, 10, 14)));
        proofButton.setText("Lihat foto bukti");
        proofButton.setFocusPainted(true);
        proofButton.setBorderPainted(true);
        proofButton.setHorizontalAlignment(0);
        proofPanel.add(proofButton, "South");
        contextTabs.addTab("Foto Bukti", proofPanel);
        contextPanel.add(contextTabs, "Center");
        editorPanel.add(contextPanel, "East");
        actionPanel = new javax.swing.JPanel();
        actionPanel.setFont(new java.awt.Font("Segoe UI", 0, 13));
        actionPanel.setBackground(new java.awt.Color(255, 255, 255));
        actionPanel.setForeground(new java.awt.Color(15, 23, 42));
        actionPanel.setOpaque(true);
        actionPanel.setLayout(new java.awt.FlowLayout(0, 8, 4));
        createButton = new javax.swing.JButton();
        createButton.setFont(new java.awt.Font("Segoe UI", 1, 12));
        createButton.setBackground(new java.awt.Color(37, 99, 235));
        createButton.setForeground(new java.awt.Color(255, 255, 255));
        createButton.setOpaque(true);
        createButton.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(37, 99, 235), 1, false), javax.swing.BorderFactory.createEmptyBorder(10, 14, 10, 14)));
        createButton.setText("Validasi & Simpan Penugasan");
        createButton.setFocusPainted(true);
        createButton.setBorderPainted(true);
        createButton.setHorizontalAlignment(0);
        actionPanel.add(createButton);
        submitButton = new javax.swing.JButton();
        submitButton.setFont(new java.awt.Font("Segoe UI", 1, 12));
        submitButton.setBackground(new java.awt.Color(0, 153, 109));
        submitButton.setForeground(new java.awt.Color(255, 255, 255));
        submitButton.setOpaque(true);
        submitButton.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(0, 153, 109), 1, false), javax.swing.BorderFactory.createEmptyBorder(10, 14, 10, 14)));
        submitButton.setText("Validasi SN & Kirim Laporan");
        submitButton.setFocusPainted(true);
        submitButton.setBorderPainted(true);
        submitButton.setHorizontalAlignment(0);
        actionPanel.add(submitButton);
        rejectButton = new javax.swing.JButton();
        rejectButton.setFont(new java.awt.Font("Segoe UI", 1, 12));
        rejectButton.setBackground(new java.awt.Color(225, 29, 72));
        rejectButton.setForeground(new java.awt.Color(255, 255, 255));
        rejectButton.setOpaque(true);
        rejectButton.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(225, 29, 72), 1, false), javax.swing.BorderFactory.createEmptyBorder(10, 14, 10, 14)));
        rejectButton.setText("Tolak laporan");
        rejectButton.setFocusPainted(true);
        rejectButton.setBorderPainted(true);
        rejectButton.setHorizontalAlignment(0);
        actionPanel.add(rejectButton);
        approveButton = new javax.swing.JButton();
        approveButton.setFont(new java.awt.Font("Segoe UI", 1, 12));
        approveButton.setBackground(new java.awt.Color(0, 153, 109));
        approveButton.setForeground(new java.awt.Color(255, 255, 255));
        approveButton.setOpaque(true);
        approveButton.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(0, 153, 109), 1, false), javax.swing.BorderFactory.createEmptyBorder(10, 14, 10, 14)));
        approveButton.setText("Setujui laporan");
        approveButton.setFocusPainted(true);
        approveButton.setBorderPainted(true);
        approveButton.setHorizontalAlignment(0);
        actionPanel.add(approveButton);
        completeButton = new javax.swing.JButton();
        completeButton.setFont(new java.awt.Font("Segoe UI", 1, 12));
        completeButton.setBackground(new java.awt.Color(79, 70, 229));
        completeButton.setForeground(new java.awt.Color(255, 255, 255));
        completeButton.setOpaque(true);
        completeButton.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(79, 70, 229), 1, false), javax.swing.BorderFactory.createEmptyBorder(10, 14, 10, 14)));
        completeButton.setText("Ajukan Penyelesaian Barang Keluar");
        completeButton.setFocusPainted(true);
        completeButton.setBorderPainted(true);
        completeButton.setHorizontalAlignment(0);
        actionPanel.add(completeButton);
        cancelButton = new javax.swing.JButton();
        cancelButton.setFont(new java.awt.Font("Segoe UI", 1, 12));
        cancelButton.setBackground(new java.awt.Color(30, 41, 59));
        cancelButton.setForeground(new java.awt.Color(255, 255, 255));
        cancelButton.setOpaque(true);
        cancelButton.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(30, 41, 59), 1, false), javax.swing.BorderFactory.createEmptyBorder(10, 14, 10, 14)));
        cancelButton.setText("Batalkan tugas");
        cancelButton.setFocusPainted(true);
        cancelButton.setBorderPainted(true);
        cancelButton.setHorizontalAlignment(0);
        actionPanel.add(cancelButton);
        editorPanel.add(actionPanel, "South");
        taskPopup.add(editorPanel, "Center");
        this.add(contentPanel, "Center");
        footerPanel = new javax.swing.JPanel();
        footerPanel.setFont(new java.awt.Font("Segoe UI", 0, 13));
        footerPanel.setBackground(new java.awt.Color(255, 255, 255));
        footerPanel.setForeground(new java.awt.Color(15, 23, 42));
        footerPanel.setOpaque(true);
        footerPanel.setLayout(new java.awt.BorderLayout(8, 8));
        infoLabel = new javax.swing.JLabel();
        infoLabel.setFont(new java.awt.Font("Segoe UI", 0, 12));
        infoLabel.setBackground(new java.awt.Color(214, 217, 223));
        infoLabel.setForeground(new java.awt.Color(100, 116, 139));
        infoLabel.setOpaque(false);
        infoLabel.setBorder(javax.swing.BorderFactory.createEmptyBorder(8, 0, 0, 0));
        infoLabel.setText("Pratinjau desain. Login untuk memuat penugasan dan saldo rak.");
        infoLabel.setHorizontalAlignment(10);
        infoLabel.setVerticalAlignment(0);
        footerPanel.add(infoLabel, "South");
        taskPopup.add(footerPanel, "South");
    }// </editor-fold>//GEN-END:initComponents
    // Variables declaration - do not modify//GEN-BEGIN:variables
    private javax.swing.JPanel headerPanel;
    private javax.swing.JLabel titleLabel;
    private javax.swing.JLabel helpLabel;
    private javax.swing.JLabel referenceLabel;
    private javax.swing.JPanel contentPanel;
    private javax.swing.JPanel taskPopup;
    private javax.swing.JPanel listHeader;
    private javax.swing.JLabel listTitle;
    private javax.swing.JLabel listHelp;
    private javax.swing.JLabel listStatus;
    private javax.swing.JPanel listPanel;
    private javax.swing.JPanel filterPanel;
    private javax.swing.JLabel searchLabel;
    private javax.swing.JTextField searchInput;
    private javax.swing.JComboBox<String> statusInput;
    private javax.swing.JButton refreshButton;
    private javax.swing.JButton newButton;
    private javax.swing.JScrollPane tableScroll;
    private javax.swing.JTable table;
    private javax.swing.JPanel listActions;
    private javax.swing.JLabel listHint;
    private javax.swing.JButton openTaskButton;
    private javax.swing.JPanel editorPanel;
    private javax.swing.JPanel editorNavigation;
    private javax.swing.JButton backButton;
    private javax.swing.JScrollPane formScroll;
    private javax.swing.JPanel formPanel;
    private javax.swing.JPanel fieldGroup0;
    private javax.swing.JLabel fieldLabel0;
    private javax.swing.JComboBox<String> itemInput;
    private javax.swing.JPanel fieldGroup1;
    private javax.swing.JLabel fieldLabel1;
    private javax.swing.JComboBox<String> staffInput;
    private javax.swing.JPanel fieldGroup3;
    private javax.swing.JLabel fieldLabel3;
    private javax.swing.JComboBox<String> locationInput;
    private javax.swing.JPanel extraFieldsPanel;
    private javax.swing.JPanel fieldGroup2;
    private javax.swing.JLabel fieldLabel2;
    private javax.swing.JComboBox<String> supplierInput;
    private javax.swing.JPanel fieldGroup13;
    private javax.swing.JLabel fieldLabel13;
    private javax.swing.JComboBox<String> destinationLocationInput;
    private javax.swing.JPanel fieldGroup12;
    private javax.swing.JLabel fieldLabel12;
    private javax.swing.JTextField poInput;
    private javax.swing.JPanel fieldGroup4;
    private javax.swing.JLabel fieldLabel4;
    private javax.swing.JSpinner qtyInput;
    private javax.swing.JPanel fieldGroup5;
    private javax.swing.JLabel fieldLabel5;
    private com.toedter.calendar.JDateChooser dateInput;
    private javax.swing.JPanel detailsFieldsPanel;
    private javax.swing.JPanel inboundDetailsPanel;
    private javax.swing.JPanel fieldGroup6;
    private javax.swing.JLabel fieldLabel6;
    private javax.swing.JTextField priceInput;
    private javax.swing.JPanel fieldGroup7;
    private javax.swing.JLabel fieldLabel7;
    private javax.swing.JComboBox<String> conditionInput;
    private javax.swing.JPanel outboundDetailsPanel;
    private javax.swing.JPanel fieldGroup8;
    private javax.swing.JLabel fieldLabel8;
    private javax.swing.JTextField destinationInput;
    private javax.swing.JPanel fieldGroup9;
    private javax.swing.JLabel fieldLabel9;
    private javax.swing.JTextField recipientInput;
    private javax.swing.JPanel fieldGroup10;
    private javax.swing.JLabel fieldLabel10;
    private javax.swing.JScrollPane serialInputScroll;
    private javax.swing.JTextArea serialInput;
    private javax.swing.JPanel fieldGroup11;
    private javax.swing.JLabel fieldLabel11;
    private javax.swing.JScrollPane notesInputScroll;
    private javax.swing.JTextArea notesInput;
    private javax.swing.JPanel fieldGroup14;
    private javax.swing.JLabel fieldLabel14;
    private javax.swing.JPanel evidencePanel;
    private javax.swing.JTextField evidenceInput;
    private javax.swing.JButton browseButton;
    private javax.swing.JPanel formSpacer;
    private javax.swing.JPanel contextPanel;
    private javax.swing.JLabel rulesLabel;
    private javax.swing.JTabbedPane contextTabs;
    private javax.swing.JPanel instructionsPanel;
    private javax.swing.JScrollPane detailsAreaScroll;
    private javax.swing.JTextArea detailsArea;
    private javax.swing.JScrollPane rackScroll;
    private javax.swing.JTable rackTable;
    private javax.swing.JPanel proofPanel;
    private javax.swing.JLabel proofPreview;
    private javax.swing.JButton proofButton;
    private javax.swing.JPanel actionPanel;
    private javax.swing.JButton createButton;
    private javax.swing.JButton submitButton;
    private javax.swing.JButton rejectButton;
    private javax.swing.JButton approveButton;
    private javax.swing.JButton completeButton;
    private javax.swing.JButton cancelButton;
    private javax.swing.JPanel footerPanel;
    private javax.swing.JLabel infoLabel;
    // End of variables declaration//GEN-END:variables
}
