package dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;

import db.DBUtil;
import model.TrackNode;

/**
 * 物流轨迹数据访问层（DAO）：只负责 track_node 表的查询与写入。
 *
 * 要点：
 * 1. 全部使用 PreparedStatement 占位符传参，杜绝 SQL 注入；
 * 2. 带 Connection 参数的方法用于参与外部事务（由 TrackService 统一管理
 *    提交/回滚，配合 SELECT ... FOR UPDATE 行锁完成"校验 + 写入"的一致性）；
 * 3. 查询轨迹一律按 track_time 倒序（最新节点在最前面）。
 */
public class TrackDao {

    /** 查询列统一写法，避免 SELECT * */
    private static final String SELECT_COLUMNS =
        "SELECT node_id, waybill_id, track_time, location, status FROM track_node ";

    /** 查询某运单的全部轨迹节点，按轨迹时间倒序（最新在最上面） */
    public List<TrackNode> findByWaybillIdTimeDesc(long waybillId) throws SQLException {
        Connection conn = null;
        try {
            conn = DBUtil.getConnection();
            return findByWaybillIdTimeDesc(conn, waybillId);
        } finally {
            DBUtil.close(conn);
        }
    }

    /** 同上（事务版）：使用外部连接，由调用方管理事务 */
    public List<TrackNode> findByWaybillIdTimeDesc(Connection conn, long waybillId) throws SQLException {
        String sql = SELECT_COLUMNS + " WHERE waybill_id = ? ORDER BY track_time DESC, node_id DESC";
        PreparedStatement ps = null;
        ResultSet rs = null;
        try {
            ps = conn.prepareStatement(sql);
            ps.setLong(1, waybillId);
            rs = ps.executeQuery();
            List<TrackNode> list = new ArrayList<>();
            while (rs.next()) {
                list.add(toTrackNode(rs));
            }
            return list;
        } finally {
            DBUtil.close(ps, rs);
        }
    }

    /**
     * 查询某运单最新（时间最大）的轨迹节点；没有任何轨迹时返回 null。
     * 事务版：供 TrackService 在行锁保护下读取当前物流进度。
     */
    public TrackNode findLatest(Connection conn, long waybillId) throws SQLException {
        String sql = SELECT_COLUMNS + " WHERE waybill_id = ? ORDER BY track_time DESC, node_id DESC LIMIT 1";
        PreparedStatement ps = null;
        ResultSet rs = null;
        try {
            ps = conn.prepareStatement(sql);
            ps.setLong(1, waybillId);
            rs = ps.executeQuery();
            return rs.next() ? toTrackNode(rs) : null;
        } finally {
            DBUtil.close(ps, rs);
        }
    }

    /**
     * 新增轨迹节点（事务版）：与行锁、状态校验在同一事务中完成，
     * 保证"检查通过"与"实际写入"之间不会被并发操作插入其他节点。
     */
    public int insert(Connection conn, TrackNode node) throws SQLException {
        String sql = "INSERT INTO track_node (waybill_id, track_time, location, status) VALUES (?, ?, ?, ?)";
        PreparedStatement ps = null;
        try {
            ps = conn.prepareStatement(sql);
            ps.setLong(1, node.getWaybillId());
            ps.setTimestamp(2, Timestamp.valueOf(node.getTrackTime()));
            ps.setString(3, node.getLocation());
            ps.setString(4, node.getStatus());
            return ps.executeUpdate();
        } finally {
            DBUtil.close(ps);
        }
    }

    /** 把结果集当前行转换为 TrackNode 实体 */
    private TrackNode toTrackNode(ResultSet rs) throws SQLException {
        TrackNode n = new TrackNode();
        n.setNodeId(rs.getLong("node_id"));
        n.setWaybillId(rs.getLong("waybill_id"));
        Timestamp ts = rs.getTimestamp("track_time");
        n.setTrackTime(ts == null ? null : ts.toLocalDateTime());
        n.setLocation(rs.getString("location"));
        n.setStatus(rs.getString("status"));
        return n;
    }
}
