package test;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

import db.DBUtil;
import model.TrackNode;
import model.Waybill;
import service.TrackService;
import service.WaybillService;

/**
 * Service 层控制台测试运行器（真实连接 MySQL 执行，不依赖任何测试框架）。
 *
 * 覆盖任务书要求的全部功能测试项：
 *   01 数据库连接          02 运单新增          03 运单修改
 *   04 运单号格式校验      05 运单号唯一性      06 正常轨迹新增（四状态完整流程）
 *   07 状态跳跃拦截        08 状态重复拦截      09 状态倒退拦截
 *   10 时间重复拦截        11 时间倒退拦截      12 已签收后继续添加拦截
 *   13 轨迹倒序查询        14 运单不存在提示    15 删除运单+级联删除轨迹
 *   16 查询运单列表
 *
 * 运行方式（在项目根目录 D:\物流管理 下，先启动 MySQL、执行过 sql/init.sql）：
 *   java -cp "out;lib/mysql-connector-j-8.0.32.jar" test.ServiceTest
 *
 * 说明：测试使用 T 开头的临时运单号，全部测试结束后自动清理，
 *      不会影响 init.sql 中的五条演示运单。
 */
public class ServiceTest {

    private static final WaybillService waybillService = new WaybillService();
    private static final TrackService trackService = new TrackService();
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private static int passed = 0;
    private static int failed = 0;

    /** 本次测试使用的临时运单号（T + 9 位数字，避免与已有数据冲突） */
    private static String no1;
    private static String no2;
    private static String no3;
    private static long id1 = -1;
    private static long id3 = -1;

    public static void main(String[] args) {
        System.out.println("==========================================================");
        System.out.println("   物流轨迹查询系统（模拟）—— Service 层真实功能测试");
        System.out.println("   测试时间：" + LocalDateTime.now().format(FMT));
        System.out.println("==========================================================");

        prepareTestWaybillNos();

        try {
            test01_数据库连接();
            test02_运单新增();
            test03_运单修改();
            test04_运单号格式();
            test05_运单号唯一性();
            test06_正常轨迹流程();
            test07_状态跳跃();
            test08_状态重复();
            test09_状态倒退();
            test10_时间重复();
            test11_时间倒退();
            test12_签收后添加();
            test13_轨迹倒序查询();
            test14_运单不存在();
            test15_级联删除();
            test16_查询运单列表();
            清理测试数据();
        } catch (Exception e) {
            System.out.println();
            System.out.println("[致命错误] 测试无法继续：" + e.getMessage());
            e.printStackTrace();
            failed++;
        }

        System.out.println("==========================================================");
        System.out.println("   测试汇总：通过 " + passed + " 项，失败 " + failed + " 项");
        System.out.println("==========================================================");
        System.exit(failed == 0 ? 0 : 1);
    }

    /** 生成 3 个不会与现有数据冲突的测试运单号（T + 9位数字，共10位） */
    private static void prepareTestWaybillNos() {
        long base = System.currentTimeMillis() % 1000000000L;
        no1 = String.format("T%09d", base);
        no2 = String.format("T%09d", base + 1);
        no3 = String.format("T%09d", base + 2);
        System.out.println("本次测试运单号：" + no1 + " / " + no2 + " / " + no3);
        System.out.println("----------------------------------------------------------");
    }

    // ==================== 01 数据库连接 ====================
    private static void test01_数据库连接() {
        String name = "01 数据库连接测试";
        try (Connection conn = DBUtil.getConnection()) {
            java.sql.DatabaseMetaData md = conn.getMetaData();
            record(name, true, "成功连接 " + md.getURL()
                    + "（服务器版本：" + md.getDatabaseProductVersion() + "）");
        } catch (Exception e) {
            record(name, e);
            System.out.println("[致命错误] 数据库无法连接，后续测试全部中止。");
            System.out.println("==========================================================");
            System.out.println("   测试汇总：通过 " + passed + " 项，失败 " + (failed + 15) + " 项");
            System.out.println("==========================================================");
            System.exit(1);
        }
    }

    // ==================== 02 运单新增 ====================
    private static void test02_运单新增() {
        String name = "02 运单新增测试";
        try {
            Waybill w = buildWaybill(no1);
            waybillService.add(w);
            id1 = w.getWaybillId();
            record(name, id1 > 0, "新增运单 " + no1 + " 成功，数据库生成运单ID=" + id1);
        } catch (Exception e) {
            record(name, e);
        }
    }

    // ==================== 03 运单修改 ====================
    private static void test03_运单修改() {
        String name = "03 运单修改测试";
        try {
            Waybill w = findByNo(no1);
            if (w == null) {
                record(name, false, "找不到测试运单 " + no1 + "，无法修改");
                return;
            }
            w.setReceiver("测试收件人-已修改");
            w.setGoodsName("测试货物-已修改");
            waybillService.update(w);
            Waybill after = findByNo(no1);
            boolean ok = after != null
                    && "测试收件人-已修改".equals(after.getReceiver())
                    && "测试货物-已修改".equals(after.getGoodsName());
            record(name, ok, ok
                    ? "修改成功：收件人=[" + after.getReceiver() + "]，货物=[" + after.getGoodsName() + "]"
                    : "修改后重新查询的数据与预期不符");
        } catch (Exception e) {
            record(name, e);
        }
    }

    // ==================== 04 运单号格式 ====================
    private static void test04_运单号格式() {
        String name = "04 运单号格式校验测试";
        String[] badNos = {
                "1234567890",      // 数字开头
                "A12345678",       // 只有9位
                "A1234567890",     // 11位超长
                "A1234_6789",      // 含下划线
                "A12345678九",     // 含中文字符
                ""                 // 空运单号
        };
        boolean allRejected = true;
        StringBuilder detail = new StringBuilder();
        for (String bad : badNos) {
            try {
                waybillService.add(buildWaybill(bad));
                allRejected = false;
                detail.append("[").append(bad).append("] 未被拒绝！");
            } catch (IllegalArgumentException e) {
                detail.append("[").append(bad).append("]→已拦截 ");
            } catch (Exception e) {
                allRejected = false;
                detail.append("[").append(bad).append("]→异常类型不对：").append(e.getClass().getSimpleName());
            }
        }
        record(name, allRejected, allRejected
                ? "6 种非法运单号全部被拒绝（数字开头/9位/11位/下划线/中文/空）"
                : detail.toString());
    }

    // ==================== 05 运单号唯一性 ====================
    private static void test05_运单号唯一性() {
        String name = "05 运单号唯一性测试";
        try {
            waybillService.add(buildWaybill(no1)); // no1 在测试02中已存在
            record(name, false, "重复运单号 " + no1 + " 竟然插入成功了！");
        } catch (IllegalArgumentException e) {
            record(name, true, "重复运单号被拒绝：" + firstLine(e.getMessage()));
        } catch (Exception e) {
            record(name, e);
        }
    }

    // ==================== 06 正常轨迹流程 ====================
    private static void test06_正常轨迹流程() {
        String name = "06 正常轨迹新增测试（完整四状态）";
        try {
            LocalDateTime t = LocalDateTime.now().withNano(0).minusHours(4);
            trackService.addTrackNode(no1, t,               "西安雁塔揽收点", "已揽收");
            trackService.addTrackNode(no1, t.plusHours(1),  "西安转运中心",   "运输中");
            trackService.addTrackNode(no1, t.plusHours(2),  "北京分发中心",   "派送中");
            trackService.addTrackNode(no1, t.plusHours(3),  "北京朝阳派送点", "已签收");
            List<TrackNode> list = trackService.queryByWaybillNo(no1);
            boolean ok = list.size() == 4 && "已签收".equals(list.get(0).getStatus());
            record(name, ok, "按 已揽收→运输中→派送中→已签收 顺序成功添加 4 个节点，查询返回 "
                    + list.size() + " 条");
        } catch (Exception e) {
            record(name, e);
        }
    }

    // ==================== 07 状态跳跃 ====================
    private static void test07_状态跳跃() {
        String name = "07 状态跳跃测试（已揽收→派送中）";
        try {
            waybillService.add(buildWaybill(no2));
            LocalDateTime t = LocalDateTime.now().withNano(0).minusHours(2);
            trackService.addTrackNode(no2, t, "上海浦东揽收点", "已揽收");
            try {
                // 尝试跳过"运输中"直接添加"派送中"——必须被拒绝
                trackService.addTrackNode(no2, t.plusHours(1), "广州分发中心", "派送中");
                record(name, false, "跳跃状态竟然添加成功了！");
                return;
            } catch (IllegalArgumentException e) {
                String msg = firstLine(e.getMessage());
                // 拒绝后按正确顺序补上"运输中"，供测试08/09/10/11使用
                trackService.addTrackNode(no2, t.plusHours(1), "上海转运中心", "运输中");
                record(name, msg.contains("跳过"), "跳跃状态被拒绝：" + msg);
            }
        } catch (Exception e) {
            record(name, e);
        }
    }

    // ==================== 08 状态重复 ====================
    private static void test08_状态重复() {
        String name = "08 状态重复测试（重复添加运输中）";
        try {
            LocalDateTime t = LocalDateTime.now().withNano(0);
            trackService.addTrackNode(no2, t, "上海转运中心", "运输中");
            record(name, false, "重复状态竟然添加成功了！");
        } catch (IllegalArgumentException e) {
            record(name, firstLine(e.getMessage()).contains("重复"), "重复状态被拒绝：" + firstLine(e.getMessage()));
        } catch (Exception e) {
            record(name, e);
        }
    }

    // ==================== 09 状态倒退 ====================
    private static void test09_状态倒退() {
        String name = "09 状态倒退测试（运输中→已揽收）";
        try {
            LocalDateTime t = LocalDateTime.now().withNano(0);
            trackService.addTrackNode(no2, t, "上海浦东揽收点", "已揽收");
            record(name, false, "倒退状态竟然添加成功了！");
        } catch (IllegalArgumentException e) {
            record(name, firstLine(e.getMessage()).contains("倒退"), "倒退状态被拒绝：" + firstLine(e.getMessage()));
        } catch (Exception e) {
            record(name, e);
        }
    }

    // ==================== 10 时间重复 ====================
    private static void test10_时间重复() {
        String name = "10 时间重复测试（与上一条时间相同）";
        try {
            // no2 最新节点"运输中"的时间：
            TrackNode latest = trackService.queryByWaybillNo(no2).get(0);
            // 用相同时间添加下一个合法状态"派送中"——时间不递增，必须被拒绝
            trackService.addTrackNode(no2, latest.getTrackTime(), "广州分发中心", "派送中");
            record(name, false, "相同时间竟然添加成功了！");
        } catch (IllegalArgumentException e) {
            record(name, firstLine(e.getMessage()).contains("晚于"), "相同时间被拒绝：" + firstLine(e.getMessage()));
        } catch (Exception e) {
            record(name, e);
        }
    }

    // ==================== 11 时间倒退 ====================
    private static void test11_时间倒退() {
        String name = "11 时间倒退测试（早于上一条时间）";
        try {
            TrackNode latest = trackService.queryByWaybillNo(no2).get(0);
            trackService.addTrackNode(no2, latest.getTrackTime().minusHours(1), "广州分发中心", "派送中");
            record(name, false, "更早时间竟然添加成功了！");
        } catch (IllegalArgumentException e) {
            record(name, firstLine(e.getMessage()).contains("晚于"), "更早时间被拒绝：" + firstLine(e.getMessage()));
        } catch (Exception e) {
            record(name, e);
        }
    }

    // ==================== 12 签收后添加 ====================
    private static void test12_签收后添加() {
        String name = "12 已签收后继续添加测试";
        try {
            LocalDateTime t = LocalDateTime.now().withNano(0);
            trackService.addTrackNode(no1, t, "北京朝阳派送点", "已签收");
            record(name, false, "签收后竟然还能添加节点！");
        } catch (IllegalArgumentException e) {
            record(name, firstLine(e.getMessage()).contains("已签收"), "签收后被拒绝：" + firstLine(e.getMessage()));
        } catch (Exception e) {
            record(name, e);
        }
    }

    // ==================== 13 轨迹倒序查询 ====================
    private static void test13_轨迹倒序查询() {
        String name = "13 轨迹倒序查询测试";
        try {
            List<TrackNode> list = trackService.queryByWaybillNo(no1);
            boolean desc = true;
            for (int i = 1; i < list.size(); i++) {
                if (!list.get(i - 1).getTrackTime().isAfter(list.get(i).getTrackTime())) {
                    desc = false;
                    break;
                }
            }
            boolean ok = desc && list.size() == 4 && "已签收".equals(list.get(0).getStatus());
            StringBuilder sb = new StringBuilder("查询顺序：");
            for (TrackNode n : list) {
                sb.append(n.getStatus()).append("(").append(n.getTrackTime().format(FMT)).append(") → ");
            }
            record(name, ok, ok ? "按时间倒序返回，最新节点在最上面。" + sb : "返回顺序不是时间倒序！" + sb);
        } catch (Exception e) {
            record(name, e);
        }
    }

    // ==================== 14 运单不存在 ====================
    private static void test14_运单不存在() {
        String name = "14 运单不存在提示测试";
        String ghostNo = "Z999999999";
        try {
            trackService.queryByWaybillNo(ghostNo);
            record(name, false, "查询不存在的运单竟然没有报错！");
        } catch (IllegalArgumentException e) {
            record(name, firstLine(e.getMessage()).contains("运单不存在"),
                    "查询不存在运单被正确提示：" + firstLine(e.getMessage()));
        } catch (Exception e) {
            record(name, e);
        }
    }

    // ==================== 15 删除运单 + 级联删除 ====================
    private static void test15_级联删除() {
        String name = "15 运单删除+轨迹级联删除测试";
        try {
            // 准备：新建运单 no3 并添加 2 条轨迹
            Waybill w3 = buildWaybill(no3);
            waybillService.add(w3);
            id3 = w3.getWaybillId();
            LocalDateTime t = LocalDateTime.now().withNano(0).minusHours(2);
            trackService.addTrackNode(no3, t,              "武汉汉口揽收点", "已揽收");
            trackService.addTrackNode(no3, t.plusHours(1), "武汉转运中心",   "运输中");
            int before = countTrackNodes(id3);

            // 执行删除运单
            waybillService.delete(id3);

            // 验证：运单已删、轨迹被外键 ON DELETE CASCADE 级联删除
            int after = countTrackNodes(id3);
            Waybill gone = findByNo(no3);
            boolean ok = gone == null && before == 2 && after == 0;
            record(name, ok, "删除运单 " + no3 + " 前轨迹 " + before + " 条，删除后剩余 " + after
                    + " 条（外键级联删除生效，无孤立轨迹）");
        } catch (Exception e) {
            record(name, e);
        }
    }

    // ==================== 16 查询运单列表 ====================
    private static void test16_查询运单列表() {
        String name = "16 查询运单列表测试";
        try {
            List<Waybill> all = waybillService.listAll();
            boolean hasDemo = false;
            boolean hasTest = false;
            for (Waybill w : all) {
                if ("A123456789".equals(w.getWaybillNo())) {
                    hasDemo = true;
                }
                if (no1.equals(w.getWaybillNo())) {
                    hasTest = true;
                }
            }
            boolean ok = all.size() >= 5 && hasDemo && hasTest;
            record(name, ok, "列表共 " + all.size() + " 条运单，包含演示数据 A123456789 和本次测试数据 " + no1);
        } catch (Exception e) {
            record(name, e);
        }
    }

    // ==================== 清理测试数据 ====================
    private static void 清理测试数据() {
        System.out.println("----------------------------------------------------------");
        try {
            for (String no : new String[]{no1, no2, no3}) {
                Waybill w = findByNo(no);
                if (w != null) {
                    waybillService.delete(w.getWaybillId());
                    System.out.println("已清理测试运单：" + no + "（轨迹级联删除）");
                }
            }
            System.out.println("测试数据清理完成，演示数据（A123456789 等 5 条）保持原样。");
        } catch (Exception e) {
            System.out.println("清理测试数据时出错（不影响测试结论）：" + e.getMessage());
        }
    }

    // ==================== 辅助方法 ====================

    private static Waybill buildWaybill(String no) {
        Waybill w = new Waybill();
        w.setWaybillNo(no);
        w.setSender("测试寄件人");
        w.setReceiver("测试收件人");
        w.setGoodsName("测试货物");
        return w;
    }

    private static Waybill findByNo(String no) throws Exception {
        for (Waybill w : waybillService.listAll()) {
            if (w.getWaybillNo().equals(no)) {
                return w;
            }
        }
        return null;
    }

    /** 直接用 SQL 统计某运单的轨迹条数（用于验证级联删除效果） */
    private static int countTrackNodes(long waybillId) throws Exception {
        try (Connection conn = DBUtil.getConnection();
             PreparedStatement ps = conn.prepareStatement(
                     "SELECT COUNT(*) FROM track_node WHERE waybill_id = ?")) {
            ps.setLong(1, waybillId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : -1;
            }
        }
    }

    /** 记录一条测试结果 */
    private static void record(String name, boolean ok, String detail) {
        if (ok) {
            passed++;
        } else {
            failed++;
        }
        System.out.println((ok ? "[通过] " : "[失败] ") + name + " —— " + detail);
    }

    /** 记录一条因异常失败的测试结果 */
    private static void record(String name, Exception e) {
        String msg = e.getMessage() == null ? e.toString() : firstLine(e.getMessage());
        record(name, false, "发生异常：" + msg);
    }

    /** 只取多行提示信息的第一行，便于控制台输出 */
    private static String firstLine(String s) {
        if (s == null) {
            return "";
        }
        int i = s.indexOf('\n');
        return i < 0 ? s : s.substring(0, i);
    }
}
