package ui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

import javax.swing.BorderFactory;
import javax.swing.DefaultComboBoxModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTabbedPane;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SwingWorker;
import javax.swing.table.DefaultTableModel;

import db.DBUtil;
import model.LogisticsStatus;
import model.TrackNode;
import model.Waybill;
import service.TrackService;
import service.WaybillService;

/**
 * 系统主窗口：一个 JFrame + 一个 JTabbedPane，包含两个页签：
 *
 *   页签一【运单管理】：运单的新增、修改、删除、查询列表、刷新；
 *                      点击表格行自动把该运单信息填入表单，便于修改。
 *   页签二【轨迹查询与记录】：按运单号查询完整轨迹（时间倒序，最新在最上面）；
 *                      添加轨迹节点（状态顺序、时间递增等规则由 Service 层校验）。
 *
 * 设计要点：
 * 1. 所有数据库操作都通过 SwingWorker 放到后台线程执行，避免卡住界面（EDT）；
 * 2. 布局全部使用布局管理器（BorderLayout/GridBagLayout/FlowLayout/GridLayout），
 *    不使用绝对定位，窗口大小变化时组件自动适应；
 * 3. 操作结果统一用 JOptionPane 弹窗提示，失败时显示 Service 层给出的中文原因。
 */
public class MainFrame extends JFrame {

    /** 轨迹时间的输入/显示格式 */
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final WaybillService waybillService = new WaybillService();
    private final TrackService trackService = new TrackService();

    // ==================== 页签一：运单管理 ====================
    private JTextField txtWaybillNo;
    private JTextField txtSender;
    private JTextField txtReceiver;
    private JTextField txtGoods;
    private JButton btnAdd;
    private JButton btnUpdate;
    private JButton btnDelete;
    private JButton btnRefresh;
    private JTable waybillTable;
    private DefaultTableModel waybillModel;
    /** 表格当前选中行的运单ID；-1 表示未选中 */
    private long selectedWaybillId = -1;

    // ==================== 页签二：轨迹查询与记录 ====================
    private JTextField txtQueryNo;
    private JTextField txtTrackTime;
    private JTextField txtTrackLocation;
    private JComboBox<String> cboStatus;
    private JButton btnQuery;
    private JButton btnAddTrack;
    private JLabel lblTrackHint;
    private JTable trackTable;
    private DefaultTableModel trackModel;
    /** 最近一次查询得到的轨迹列表（时间倒序），在后台线程写入、done() 中读取 */
    private List<TrackNode> lastTrackResult = new ArrayList<>();

    /** 是否已有数据库任务在执行（防止重复点击提交） */
    private boolean busy = false;

    /** 演示模式：待运单列表加载完成后自动查询的运单号（由 -Ddemo.query 指定） */
    private String pendingDemoQuery = null;

    public MainFrame() {
        super("物流轨迹查询系统（模拟）——Java 程序设计课程设计");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(1020, 680);
        setMinimumSize(new Dimension(880, 600));
        setLocationRelativeTo(null); // 窗口居中显示

        JTabbedPane tabbedPane = new JTabbedPane();
        tabbedPane.addTab("运单管理", createWaybillPanel());
        tabbedPane.addTab("轨迹查询与记录", createTrackPanel());
        setContentPane(tabbedPane);

        // 演示/截图辅助参数（正常使用时不受任何影响）：
        //   -Dstart.tab=2            启动后直接打开"轨迹查询与记录"页签
        //   -Ddemo.query=A123456789  启动后自动查询指定运单的轨迹（同时打开页签二）
        String startTab = System.getProperty("start.tab", "1");
        String demoQuery = System.getProperty("demo.query", "").trim();
        if ("2".equals(startTab) || !demoQuery.isEmpty()) {
            tabbedPane.setSelectedIndex(1);
        }
        if (!demoQuery.isEmpty()) {
            pendingDemoQuery = demoQuery;
        }

        // 程序启动时自动加载运单列表（演示模式下加载完成后自动查询轨迹）
        refreshWaybillTable();
    }

    // ==================================================================
    // 页签一：运单管理
    // ==================================================================

    /** 构建"运单管理"页签：上=表单+按钮，中=运单表格 */
    private JPanel createWaybillPanel() {
        JPanel panel = new JPanel(new BorderLayout(8, 8));
        panel.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        // ---- 运单信息表单（GridBagLayout，两行四列） ----
        JPanel formPanel = new JPanel(new GridBagLayout());
        formPanel.setBorder(BorderFactory.createTitledBorder("运单信息"));
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(4, 6, 4, 6);
        gbc.anchor = GridBagConstraints.WEST;

        txtWaybillNo = new JTextField(12);
        txtSender = new JTextField(10);
        txtReceiver = new JTextField(10);
        txtGoods = new JTextField(16);
        addFormRow(formPanel, gbc, 0, "运单号：", txtWaybillNo, "寄件人：", txtSender);
        addFormRow(formPanel, gbc, 1, "收件人：", txtReceiver, "货物名称：", txtGoods);

        JLabel lblTip = new JLabel("运单号格式：字母开头、总长 10 位、其余只能是字母或数字，例如 A123456789");
        lblTip.setForeground(Color.GRAY);
        gbc.gridx = 0;
        gbc.gridy = 2;
        gbc.gridwidth = 4;
        formPanel.add(lblTip, gbc);
        gbc.gridwidth = 1;

        // ---- 操作按钮 ----
        JPanel buttonPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        btnAdd = new JButton("新增运单");
        btnUpdate = new JButton("修改选中运单");
        btnDelete = new JButton("删除选中运单");
        btnRefresh = new JButton("刷新列表");
        buttonPanel.add(btnAdd);
        buttonPanel.add(btnUpdate);
        buttonPanel.add(btnDelete);
        buttonPanel.add(btnRefresh);

        JPanel north = new JPanel(new BorderLayout());
        north.add(formPanel, BorderLayout.CENTER);
        north.add(buttonPanel, BorderLayout.SOUTH);
        panel.add(north, BorderLayout.NORTH);

        // ---- 运单表格（只读，单选） ----
        waybillModel = new DefaultTableModel(
                new Object[]{"运单ID", "运单号", "寄件人", "收件人", "货物名称", "创建时间"}, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false; // 表格只读，修改数据一律通过上方表单完成
            }
        };
        waybillTable = new JTable(waybillModel);
        waybillTable.setRowHeight(26);
        waybillTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        setColumnWidth(waybillTable, 0, 70);
        setColumnWidth(waybillTable, 1, 120);
        setColumnWidth(waybillTable, 5, 160);
        // 点击表格行：把选中运单的信息填入表单，并记住其运单ID
        waybillTable.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                fillFormFromSelectedRow();
            }
        });
        panel.add(new JScrollPane(waybillTable), BorderLayout.CENTER);

        // ---- 按钮事件 ----
        btnAdd.addActionListener(e -> addWaybill());
        btnUpdate.addActionListener(e -> updateWaybill());
        btnDelete.addActionListener(e -> deleteWaybill());
        btnRefresh.addActionListener(e -> refreshWaybillTable());

        return panel;
    }

    /** 往表单面板添加一行：标签1 + 输入框1 + 标签2 + 输入框2 */
    private void addFormRow(JPanel p, GridBagConstraints gbc, int row,
                            String label1, JTextField field1, String label2, JTextField field2) {
        gbc.gridy = row;
        gbc.gridx = 0;
        p.add(new JLabel(label1), gbc);
        gbc.gridx = 1;
        p.add(field1, gbc);
        gbc.gridx = 2;
        p.add(new JLabel(label2), gbc);
        gbc.gridx = 3;
        p.add(field2, gbc);
    }

    /** 设置表格指定列的首选宽度 */
    private void setColumnWidth(JTable table, int col, int width) {
        table.getColumnModel().getColumn(col).setPreferredWidth(width);
    }

    /** 把表格选中行的运单信息填入表单 */
    private void fillFormFromSelectedRow() {
        int row = waybillTable.getSelectedRow();
        if (row < 0) {
            selectedWaybillId = -1;
            return;
        }
        selectedWaybillId = ((Number) waybillModel.getValueAt(row, 0)).longValue();
        txtWaybillNo.setText(String.valueOf(waybillModel.getValueAt(row, 1)));
        txtSender.setText(String.valueOf(waybillModel.getValueAt(row, 2)));
        txtReceiver.setText(String.valueOf(waybillModel.getValueAt(row, 3)));
        txtGoods.setText(String.valueOf(waybillModel.getValueAt(row, 4)));
    }

    /** 收集表单内容为 Waybill 实体（校验交给 Service 层） */
    private Waybill collectWaybillForm() {
        Waybill w = new Waybill();
        w.setWaybillNo(txtWaybillNo.getText());
        w.setSender(txtSender.getText());
        w.setReceiver(txtReceiver.getText());
        w.setGoodsName(txtGoods.getText());
        return w;
    }

    /** 清空运单表单与选中状态 */
    private void clearWaybillForm() {
        txtWaybillNo.setText("");
        txtSender.setText("");
        txtReceiver.setText("");
        txtGoods.setText("");
        selectedWaybillId = -1;
        waybillTable.clearSelection();
    }

    /** 新增运单 */
    private void addWaybill() {
        final Waybill w = collectWaybillForm();
        runDbTask("新增运单", "运单新增成功！",
                () -> waybillService.add(w),
                () -> {
                    clearWaybillForm();
                    refreshWaybillTable();
                });
    }

    /** 修改选中运单 */
    private void updateWaybill() {
        if (selectedWaybillId <= 0) {
            JOptionPane.showMessageDialog(this, "请先在表格中选中要修改的运单",
                    "提示", JOptionPane.WARNING_MESSAGE);
            return;
        }
        final Waybill w = collectWaybillForm();
        w.setWaybillId(selectedWaybillId);
        runDbTask("修改运单", "运单修改成功！",
                () -> waybillService.update(w),
                this::refreshWaybillTable);
    }

    /** 删除选中运单（二次确认；其全部轨迹将被级联删除） */
    private void deleteWaybill() {
        if (selectedWaybillId <= 0) {
            JOptionPane.showMessageDialog(this, "请先在表格中选中要删除的运单",
                    "提示", JOptionPane.WARNING_MESSAGE);
            return;
        }
        final long id = selectedWaybillId;
        final String no = txtWaybillNo.getText().trim();
        int choice = JOptionPane.showConfirmDialog(this,
                "确定删除运单【" + no + "】吗？\n\n该运单的全部轨迹记录将被级联删除，此操作不可恢复！",
                "删除二次确认", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        if (choice != JOptionPane.YES_OPTION) {
            return;
        }
        runDbTask("删除运单", "运单删除成功，其轨迹记录已级联删除！",
                () -> waybillService.delete(id),
                () -> {
                    clearWaybillForm();
                    refreshWaybillTable();
                });
    }

    /** 刷新运单表格（后台查询，结果回到 EDT 填充表格） */
    private void refreshWaybillTable() {
        if (busy) {
            return;
        }
        busy = true;
        setButtonsEnabled(false);
        new SwingWorker<List<Waybill>, Void>() {
            private Exception error;

            @Override
            protected List<Waybill> doInBackground() {
                try {
                    return waybillService.listAll();
                } catch (Exception e) {
                    error = e;
                    return null;
                }
            }

            @Override
            protected void done() {
                busy = false;
                setButtonsEnabled(true);
                if (error != null) {
                    DBUtil.logError("加载运单列表失败", error);
                    showDbError("加载运单列表失败", error);
                    return;
                }
                List<Waybill> list = null;
                try {
                    list = get();
                } catch (Exception ignore) {
                    // doInBackground 已捕获所有异常，这里不会发生
                }
                waybillModel.setRowCount(0);
                if (list != null) {
                    for (Waybill w : list) {
                        waybillModel.addRow(new Object[]{
                                w.getWaybillId(),
                                w.getWaybillNo(),
                                w.getSender(),
                                w.getReceiver(),
                                w.getGoodsName(),
                                w.getCreateTime() == null ? "" : w.getCreateTime().format(TIME_FMT)
                        });
                    }
                }
                selectedWaybillId = -1;

                // 演示模式：运单列表加载完成后，自动查询指定运单号的轨迹
                if (pendingDemoQuery != null && !pendingDemoQuery.isEmpty()) {
                    String q = pendingDemoQuery;
                    pendingDemoQuery = null;
                    txtQueryNo.setText(q);
                    queryTracks();
                }
            }
        }.execute();
    }

    // ==================================================================
    // 页签二：轨迹查询与记录
    // ==================================================================

    /** 构建"轨迹查询与记录"页签：上=查询区+添加区，中=轨迹表格 */
    private JPanel createTrackPanel() {
        JPanel panel = new JPanel(new BorderLayout(8, 8));
        panel.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        JPanel topPanel = new JPanel(new GridLayout(2, 1, 0, 6));

        // ---- 第一行：按运单号查询 ----
        JPanel queryPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));
        queryPanel.setBorder(BorderFactory.createTitledBorder("轨迹查询"));
        queryPanel.add(new JLabel("运单号："));
        txtQueryNo = new JTextField(14);
        queryPanel.add(txtQueryNo);
        btnQuery = new JButton("查询轨迹");
        queryPanel.add(btnQuery);
        lblTrackHint = new JLabel("请输入运单号后点击【查询轨迹】");
        lblTrackHint.setForeground(new Color(0x006699));
        queryPanel.add(lblTrackHint);

        // ---- 第二行：添加轨迹节点 ----
        JPanel addPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));
        addPanel.setBorder(BorderFactory.createTitledBorder("添加轨迹节点"));
        addPanel.add(new JLabel("轨迹时间："));
        txtTrackTime = new JTextField(20);
        txtTrackTime.setToolTipText("格式：yyyy-MM-dd HH:mm:ss，必须严格晚于上一条轨迹的时间");
        addPanel.add(txtTrackTime);
        addPanel.add(new JLabel("轨迹地点："));
        txtTrackLocation = new JTextField(13);
        addPanel.add(txtTrackLocation);
        addPanel.add(new JLabel("物流状态："));
        cboStatus = new JComboBox<>(new DefaultComboBoxModel<>(LogisticsStatus.allLabels()));
        addPanel.add(cboStatus);
        btnAddTrack = new JButton("添加轨迹");
        addPanel.add(btnAddTrack);

        topPanel.add(queryPanel);
        topPanel.add(addPanel);
        panel.add(topPanel, BorderLayout.NORTH);

        // ---- 轨迹表格（时间倒序，最新节点在最上面；只读） ----
        trackModel = new DefaultTableModel(new Object[]{"轨迹时间", "轨迹地点", "物流状态"}, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        trackTable = new JTable(trackModel);
        trackTable.setRowHeight(26);
        trackTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        setColumnWidth(trackTable, 0, 170);
        setColumnWidth(trackTable, 1, 420);
        setColumnWidth(trackTable, 2, 100);
        panel.add(new JScrollPane(trackTable), BorderLayout.CENTER);

        // ---- 事件 ----
        btnQuery.addActionListener(e -> queryTracks());
        btnAddTrack.addActionListener(e -> addTrackNode());
        txtQueryNo.addActionListener(e -> queryTracks()); // 输入框中按回车可直接查询

        return panel;
    }

    /** 按运单号查询完整轨迹（时间倒序） */
    private void queryTracks() {
        final String no = txtQueryNo.getText().trim();
        if (no.isEmpty()) {
            JOptionPane.showMessageDialog(this, "请先输入运单号", "提示", JOptionPane.WARNING_MESSAGE);
            return;
        }
        runDbTask("查询轨迹", null,
                () -> lastTrackResult = trackService.queryByWaybillNo(no),
                () -> showTrackResult(no));
    }

    /** 把查询结果显示到表格，并更新提示信息 */
    private void showTrackResult(String no) {
        trackModel.setRowCount(0);
        for (TrackNode n : lastTrackResult) {
            trackModel.addRow(new Object[]{
                    n.getTrackTime() == null ? "" : n.getTrackTime().format(TIME_FMT),
                    n.getLocation(),
                    n.getStatus()
            });
        }
        updateTrackHint();
        // 预填当前时间作为新节点时间，便于演示（可手动修改）
        txtTrackTime.setText(LocalDateTime.now().format(TIME_FMT));
        if (lastTrackResult.isEmpty()) {
            // 运单存在但没有轨迹：给出空数据提示
            JOptionPane.showMessageDialog(this,
                    "运单【" + no + "】存在，但还没有任何轨迹记录。\n"
                    + "可在下方【添加轨迹节点】区域添加第一个节点（状态必须为【已揽收】）。",
                    "空数据提示", JOptionPane.INFORMATION_MESSAGE);
        }
    }

    /** 更新"当前进度 / 下一状态"提示，并把下拉框自动选到下一个应填状态 */
    private void updateTrackHint() {
        if (lastTrackResult.isEmpty()) {
            lblTrackHint.setText("暂无轨迹记录，下一个状态必须是：已揽收");
            cboStatus.setSelectedItem(LogisticsStatus.PICKED_UP.getLabel());
            return;
        }
        // 列表按时间倒序，第 0 行即最新节点
        TrackNode latest = lastTrackResult.get(0);
        LogisticsStatus cur = LogisticsStatus.fromLabel(latest.getStatus());
        if (cur == null) {
            lblTrackHint.setText("轨迹数据状态异常：" + latest.getStatus());
            return;
        }
        if (cur == LogisticsStatus.SIGNED) {
            lblTrackHint.setText("该运单已签收，不能再添加节点（签收时间："
                    + latest.getTrackTime().format(TIME_FMT) + "）");
        } else {
            lblTrackHint.setText("当前进度：" + cur.getLabel() + "，下一状态必须是："
                    + cur.next().getLabel() + "（时间须晚于 " + latest.getTrackTime().format(TIME_FMT) + "）");
            cboStatus.setSelectedItem(cur.next().getLabel());
        }
    }

    /** 添加轨迹节点（状态顺序/时间递增等业务规则全部由 Service 层在事务中校验） */
    private void addTrackNode() {
        final String no = txtQueryNo.getText().trim();
        if (no.isEmpty()) {
            JOptionPane.showMessageDialog(this, "请先输入并查询运单号，再添加轨迹",
                    "提示", JOptionPane.WARNING_MESSAGE);
            return;
        }
        // 轨迹时间解析（界面先做格式预检，业务规则仍由 Service 层完整校验）
        final LocalDateTime trackTime;
        try {
            trackTime = LocalDateTime.parse(txtTrackTime.getText().trim(), TIME_FMT);
        } catch (DateTimeParseException ex) {
            JOptionPane.showMessageDialog(this,
                    "轨迹时间格式不正确，请按 yyyy-MM-dd HH:mm:ss 格式输入，\n例如：2026-01-05 09:30:00",
                    "时间格式错误", JOptionPane.WARNING_MESSAGE);
            return;
        }
        final String location = txtTrackLocation.getText();
        final String status = (String) cboStatus.getSelectedItem();

        runDbTask("添加轨迹节点", "轨迹节点添加成功！状态：【" + status + "】",
                () -> trackService.addTrackNode(no, trackTime, location, status),
                () -> {
                    txtTrackLocation.setText("");
                    // 添加成功后重新查询，保持表格与提示最新（倒序显示）
                    runDbTask("查询轨迹", null,
                            () -> lastTrackResult = trackService.queryByWaybillNo(no),
                            () -> showTrackResult(no));
                });
    }

    // ==================================================================
    // 公共辅助
    // ==================================================================

    /** 后台数据库任务接口：在 SwingWorker 的 doInBackground 中执行 */
    private interface DbWork {
        void run() throws Exception;
    }

    /**
     * 在后台线程执行一次数据库操作，避免阻塞界面线程：
     * 成功 → 弹出成功提示（successMessage 为 null 时不弹）并执行 afterOk；
     * 失败 → 记录日志并弹出失败原因（Service 层的中文提示会原样显示）。
     */
    private void runDbTask(final String taskName, final String successMessage,
                           final DbWork work, final Runnable afterOk) {
        if (busy) {
            JOptionPane.showMessageDialog(this, "上一个操作正在进行中，请稍候",
                    "提示", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        busy = true;
        setButtonsEnabled(false);
        new SwingWorker<Void, Void>() {
            private Exception error;

            @Override
            protected Void doInBackground() {
                try {
                    work.run();
                } catch (Exception e) {
                    error = e;
                }
                return null;
            }

            @Override
            protected void done() {
                busy = false;
                setButtonsEnabled(true);
                if (error == null) {
                    if (successMessage != null) {
                        JOptionPane.showMessageDialog(MainFrame.this, successMessage,
                                "操作成功", JOptionPane.INFORMATION_MESSAGE);
                    }
                    if (afterOk != null) {
                        afterOk.run();
                    }
                } else {
                    DBUtil.logError(taskName + "失败", error);
                    showDbError(taskName + "失败", error);
                }
            }
        }.execute();
    }

    /** 统一错误弹窗：显示异常中的中文原因；数据库连接类错误附加排查提示 */
    private void showDbError(String title, Exception e) {
        String msg = e.getMessage() == null ? e.toString() : e.getMessage();
        if (e instanceof java.sql.SQLException) {
            msg = msg + "\n\n请检查：\n1. MySQL 服务是否已启动（端口与 db.properties 一致）\n"
                    + "2. 数据库 logistics_system 是否已用 sql/init.sql 初始化\n"
                    + "3. config/db.properties 中的用户名、密码是否正确";
        }
        JOptionPane.showMessageDialog(this, msg, title, JOptionPane.ERROR_MESSAGE);
    }

    /** 任务执行期间禁用全部按钮，防止重复提交 */
    private void setButtonsEnabled(boolean enabled) {
        btnAdd.setEnabled(enabled);
        btnUpdate.setEnabled(enabled);
        btnDelete.setEnabled(enabled);
        btnRefresh.setEnabled(enabled);
        btnQuery.setEnabled(enabled);
        btnAddTrack.setEnabled(enabled);
    }
}
