package service;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

import dao.TrackDao;
import dao.WaybillDao;
import db.DBUtil;
import model.LogisticsStatus;
import model.TrackNode;
import model.Waybill;

/**
 * 物流轨迹业务逻辑层（Service）。
 *
 * 试卷要求的全部轨迹业务规则都在本层实现（不依赖界面限制）：
 * ① 第一个节点只能是"已揽收"；
 * ② 状态必须按 已揽收 → 运输中 → 派送中 → 已签收 严格推进，
 *    不允许跳跃、不允许重复、不允许倒退；
 * ③ "已签收"之后不允许继续添加节点；
 * ④ 每条轨迹的时间必须严格大于上一条（不允许相同或更早）。
 *
 * 并发一致性：添加轨迹在一个数据库事务中完成——
 * 先用 SELECT ... FOR UPDATE 锁定对应运单行，再查询最新节点、
 * 执行规则校验、写入新节点、提交事务；任何一步失败都整体回滚，
 * 保证"检查"与"写入"之间不会被并发操作破坏顺序。
 */
public class TrackService {

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final WaybillDao waybillDao = new WaybillDao();
    private final TrackDao trackDao = new TrackDao();

    /**
     * 按运单号查询完整物流轨迹（按轨迹时间倒序，最新节点在最上面）。
     *
     * @throws IllegalArgumentException 运单号为空或运单不存在（消息为中文提示）
     */
    public List<TrackNode> queryByWaybillNo(String waybillNo) throws SQLException {
        String no = waybillNo == null ? "" : waybillNo.trim();
        if (no.isEmpty()) {
            throw new IllegalArgumentException("请输入要查询的运单号");
        }
        Waybill wb = waybillDao.findByNo(no);
        if (wb == null) {
            throw new IllegalArgumentException("运单不存在：【" + no + "】，请核对运单号是否正确");
        }
        return trackDao.findByWaybillIdTimeDesc(wb.getWaybillId());
    }

    /**
     * 添加轨迹节点（事务 + 行锁 + 全部业务规则校验）。
     *
     * @param waybillNo   运单号
     * @param trackTime   轨迹时间（必须严格晚于上一条轨迹）
     * @param location    轨迹地点
     * @param statusLabel 物流状态中文名（已揽收/运输中/派送中/已签收）
     * @throws IllegalArgumentException 输入不合法或违反业务规则（消息为中文提示）
     */
    public void addTrackNode(String waybillNo, LocalDateTime trackTime, String location, String statusLabel)
            throws SQLException {
        // ---------- 1. 输入基本校验 ----------
        String no = waybillNo == null ? "" : waybillNo.trim();
        if (no.isEmpty()) {
            throw new IllegalArgumentException("请先输入并查询运单号，再添加轨迹");
        }
        if (trackTime == null) {
            throw new IllegalArgumentException("轨迹时间不能为空");
        }
        String loc = location == null ? "" : location.trim();
        if (loc.isEmpty()) {
            throw new IllegalArgumentException("轨迹地点不能为空");
        }
        if (loc.length() > 100) {
            throw new IllegalArgumentException("轨迹地点不能超过 100 个字符");
        }
        LogisticsStatus status = LogisticsStatus.fromLabel(statusLabel);
        if (status == null) {
            throw new IllegalArgumentException("物流状态不合法，只能是：已揽收、运输中、派送中、已签收");
        }

        // ---------- 2. 事务中完成"锁定 → 校验 → 写入" ----------
        Connection conn = null;
        try {
            conn = DBUtil.getConnection();
            conn.setAutoCommit(false);                        // 开启事务

            // 2.1 锁定运单行，防止并发给同一运单同时写轨迹
            Waybill wb = waybillDao.findByNoForUpdate(conn, no);
            if (wb == null) {
                throw new IllegalArgumentException("运单不存在：【" + no + "】，请核对运单号是否正确");
            }

            // 2.2 查询该运单当前最新的轨迹节点（行锁保护下读取，结果可靠）
            TrackNode latest = trackDao.findLatest(conn, wb.getWaybillId());

            // 2.3 核心业务规则校验（不通过时抛出中文提示，事务回滚）
            checkBusinessRules(latest, trackTime, status);

            // 2.4 写入新节点并提交事务
            TrackNode node = new TrackNode();
            node.setWaybillId(wb.getWaybillId());
            node.setTrackTime(trackTime);
            node.setLocation(loc);
            node.setStatus(status.getLabel());
            trackDao.insert(conn, node);

            conn.commit();
        } catch (SQLException | RuntimeException e) {
            // 任何一步失败都回滚，保证不会产生"检查通过但写入错乱"的数据
            if (conn != null) {
                try {
                    conn.rollback();
                } catch (SQLException ignore) {
                    // 回滚失败只记录日志，原始异常继续向上抛
                    DBUtil.logError("轨迹事务回滚失败", ignore);
                }
            }
            throw e;
        } finally {
            if (conn != null) {
                try {
                    conn.setAutoCommit(true);                 // 恢复默认提交模式
                } catch (SQLException ignore) {
                    DBUtil.logError("恢复自动提交失败", ignore);
                }
            }
            DBUtil.close(conn);
        }
    }

    /**
     * 核心业务规则校验（全部集中在 Service 层，界面无法绕过）：
     * ① 无轨迹时第一个节点只能是"已揽收"；
     * ② 已签收后不允许再添加；
     * ③ 状态不允许倒退；
     * ④ 状态不允许重复；
     * ⑤ 状态不允许跳跃（必须是当前状态的下一个）；
     * ⑥ 时间必须严格大于上一条轨迹的时间。
     *
     * @param latest    该运单当前最新轨迹节点（无轨迹时为 null）
     * @param trackTime 待添加节点的轨迹时间
     * @param status    待添加节点的物流状态
     */
    private void checkBusinessRules(TrackNode latest, LocalDateTime trackTime, LogisticsStatus status) {
        // 情况①：运单还没有任何轨迹 —— 第一个节点必须是"已揽收"
        if (latest == null) {
            if (status != LogisticsStatus.PICKED_UP) {
                throw new IllegalArgumentException(
                    "该运单还没有轨迹记录，第一个节点的状态必须是【已揽收】，不能是【" + status.getLabel() + "】");
            }
            return;
        }

        LogisticsStatus current = LogisticsStatus.fromLabel(latest.getStatus());
        if (current == null) {
            throw new IllegalStateException("数据库中已有轨迹数据的状态异常：【" + latest.getStatus() + "】");
        }

        // 情况②：已签收，整个物流流程结束
        if (current == LogisticsStatus.SIGNED) {
            throw new IllegalArgumentException("该运单已签收，不能再继续添加轨迹节点");
        }

        // 情况③：状态倒退（如已有"派送中"，又要添加"运输中"）
        if (status.ordinal() < current.ordinal()) {
            throw new IllegalArgumentException(
                "物流状态不能倒退：当前进度已到【" + current.getLabel() + "】，不能再添加【" + status.getLabel() + "】");
        }

        // 情况④：重复添加相同阶段
        if (status == current) {
            throw new IllegalArgumentException(
                "不能重复添加相同阶段：该运单已经存在【" + status.getLabel() + "】记录");
        }

        // 情况⑤：跳跃状态（如已有"已揽收"，直接添加"派送中"）
        if (status.ordinal() > current.ordinal() + 1) {
            throw new IllegalArgumentException(
                "不能跳过状态：当前进度为【" + current.getLabel() + "】，下一个状态必须是【"
                + current.next().getLabel() + "】");
        }

        // 情况⑥：时间必须严格递增（等于或早于上一条都不允许）
        if (!trackTime.isAfter(latest.getTrackTime())) {
            throw new IllegalArgumentException(
                "轨迹时间必须晚于上一条轨迹的时间（" + latest.getTrackTime().format(TIME_FMT)
                + "），不允许相同或更早的时间");
        }
    }
}
