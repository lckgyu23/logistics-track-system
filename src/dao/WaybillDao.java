package dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;

import db.DBUtil;
import model.Waybill;

/**
 * 运单数据访问层（DAO）：只负责 waybill 表的增删改查，不包含业务规则。
 *
 * 要点：
 * 1. 全部使用 PreparedStatement 占位符传参，杜绝 SQL 注入；
 * 2. 每个方法在 finally 中通过 DBUtil.close 关闭数据库资源；
 * 3. 带 Connection 参数的方法用于参与外部事务（由调用方管理提交/回滚）。
 */
public class WaybillDao {

    /** 查询列统一写法，避免 SELECT * */
    private static final String SELECT_COLUMNS =
        "SELECT waybill_id, waybill_no, sender, receiver, goods_name, create_time FROM waybill ";

    /**
     * 新增运单。
     * create_time 由数据库默认值 CURRENT_TIMESTAMP 自动生成；
     * 插入成功后把数据库生成的自增主键回填到实体中。
     */
    public int insert(Waybill w) throws SQLException {
        String sql = "INSERT INTO waybill (waybill_no, sender, receiver, goods_name) VALUES (?, ?, ?, ?)";
        Connection conn = null;
        PreparedStatement ps = null;
        ResultSet rs = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, w.getWaybillNo());
            ps.setString(2, w.getSender());
            ps.setString(3, w.getReceiver());
            ps.setString(4, w.getGoodsName());
            int rows = ps.executeUpdate();
            rs = ps.getGeneratedKeys();
            if (rs.next()) {
                w.setWaybillId(rs.getLong(1));
            }
            return rows;
        } finally {
            DBUtil.close(conn, ps, rs);
        }
    }

    /** 按运单ID修改运单基本信息（创建时间不允许修改） */
    public int update(Waybill w) throws SQLException {
        String sql = "UPDATE waybill SET waybill_no = ?, sender = ?, receiver = ?, goods_name = ? "
                   + "WHERE waybill_id = ?";
        Connection conn = null;
        PreparedStatement ps = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sql);
            ps.setString(1, w.getWaybillNo());
            ps.setString(2, w.getSender());
            ps.setString(3, w.getReceiver());
            ps.setString(4, w.getGoodsName());
            ps.setLong(5, w.getWaybillId());
            return ps.executeUpdate();
        } finally {
            DBUtil.close(conn, ps);
        }
    }

    /**
     * 按运单ID删除运单。
     * 该运单的全部轨迹记录由外键 ON DELETE CASCADE 自动级联删除。
     */
    public int deleteById(long waybillId) throws SQLException {
        String sql = "DELETE FROM waybill WHERE waybill_id = ?";
        Connection conn = null;
        PreparedStatement ps = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sql);
            ps.setLong(1, waybillId);
            return ps.executeUpdate();
        } finally {
            DBUtil.close(conn, ps);
        }
    }

    /** 查询全部运单，按运单ID倒序（新添加的排在前面） */
    public List<Waybill> findAll() throws SQLException {
        String sql = SELECT_COLUMNS + " ORDER BY waybill_id DESC";
        Connection conn = null;
        PreparedStatement ps = null;
        ResultSet rs = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sql);
            rs = ps.executeQuery();
            List<Waybill> list = new ArrayList<>();
            while (rs.next()) {
                list.add(toWaybill(rs));
            }
            return list;
        } finally {
            DBUtil.close(conn, ps, rs);
        }
    }

    /** 按运单ID查询单条运单；不存在时返回 null */
    public Waybill findById(long waybillId) throws SQLException {
        String sql = SELECT_COLUMNS + " WHERE waybill_id = ?";
        Connection conn = null;
        PreparedStatement ps = null;
        ResultSet rs = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sql);
            ps.setLong(1, waybillId);
            rs = ps.executeQuery();
            return rs.next() ? toWaybill(rs) : null;
        } finally {
            DBUtil.close(conn, ps, rs);
        }
    }

    /** 按运单号查询单条运单；不存在时返回 null */
    public Waybill findByNo(String waybillNo) throws SQLException {
        String sql = SELECT_COLUMNS + " WHERE waybill_no = ?";
        Connection conn = null;
        PreparedStatement ps = null;
        ResultSet rs = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sql);
            ps.setString(1, waybillNo);
            rs = ps.executeQuery();
            return rs.next() ? toWaybill(rs) : null;
        } finally {
            DBUtil.close(conn, ps, rs);
        }
    }

    /**
     * 在事务中按运单号查询运单并加行锁（SELECT ... FOR UPDATE）。
     *
     * 用于"添加轨迹节点"事务：先锁定对应运单记录，再做状态/时间校验和写入，
     * 防止两个并发请求同时给同一运单添加轨迹造成顺序错乱。
     *
     * 注意：传入的连接必须已关闭自动提交（setAutoCommit(false)），
     *      本方法不关闭该连接，事务由调用方（TrackService）管理。
     */
    public Waybill findByNoForUpdate(Connection conn, String waybillNo) throws SQLException {
        String sql = SELECT_COLUMNS + " WHERE waybill_no = ? FOR UPDATE";
        PreparedStatement ps = null;
        ResultSet rs = null;
        try {
            ps = conn.prepareStatement(sql);
            ps.setString(1, waybillNo);
            rs = ps.executeQuery();
            return rs.next() ? toWaybill(rs) : null;
        } finally {
            DBUtil.close(ps, rs);
        }
    }

    /** 把结果集当前行转换为 Waybill 实体 */
    private Waybill toWaybill(ResultSet rs) throws SQLException {
        Waybill w = new Waybill();
        w.setWaybillId(rs.getLong("waybill_id"));
        w.setWaybillNo(rs.getString("waybill_no"));
        w.setSender(rs.getString("sender"));
        w.setReceiver(rs.getString("receiver"));
        w.setGoodsName(rs.getString("goods_name"));
        Timestamp ts = rs.getTimestamp("create_time");
        w.setCreateTime(ts == null ? null : ts.toLocalDateTime());
        return w;
    }
}
