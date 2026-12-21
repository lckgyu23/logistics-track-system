package service;

import java.sql.SQLException;
import java.sql.SQLIntegrityConstraintViolationException;
import java.util.List;

import dao.WaybillDao;
import model.Waybill;

/**
 * 运单业务逻辑层（Service）。
 *
 * 负责：运单号格式校验、运单号唯一性检查、运单的新增/修改/删除。
 * 所有业务规则集中在本层实现，界面层（Swing）只负责收集输入和展示结果，
 * 数据访问层（DAO）只负责执行 SQL——即"三层架构"中业务逻辑层的职责。
 *
 * 业务规则违反时抛出 IllegalArgumentException（消息为中文提示），
 * 数据库异常抛出 SQLException，由界面层统一捕获并弹窗显示。
 */
public class WaybillService {

    /**
     * 运单号格式正则：字母开头，总长度 10 位，其余字符只能是字母或数字。
     * 示例：A123456789
     */
    public static final String WAYBILL_NO_REGEX = "^[A-Za-z][A-Za-z0-9]{9}$";

    private final WaybillDao waybillDao = new WaybillDao();

    /** 查询全部运单（供界面表格展示，按运单ID倒序） */
    public List<Waybill> listAll() throws SQLException {
        return waybillDao.findAll();
    }

    /** 新增运单：先做格式、非空、唯一性校验，再写入数据库 */
    public void add(Waybill w) throws SQLException {
        validate(w, -1L);
        try {
            waybillDao.insert(w);
        } catch (SQLIntegrityConstraintViolationException e) {
            // 兜底保护：预检查通过后若恰好有并发插入，由数据库 UNIQUE 约束拦截
            throw new IllegalArgumentException("运单号已存在：" + w.getWaybillNo(), e);
        }
    }

    /** 修改运单：运单号可以改，但不能与其他运单冲突（排除自身） */
    public void update(Waybill w) throws SQLException {
        if (w.getWaybillId() <= 0) {
            throw new IllegalArgumentException("请先在列表中选中要修改的运单");
        }
        Waybill exist = waybillDao.findById(w.getWaybillId());
        if (exist == null) {
            throw new IllegalArgumentException("运单不存在或已被删除，请刷新列表后重试");
        }
        validate(w, w.getWaybillId());
        try {
            waybillDao.update(w);
        } catch (SQLIntegrityConstraintViolationException e) {
            throw new IllegalArgumentException("运单号已存在：" + w.getWaybillNo(), e);
        }
    }

    /**
     * 删除运单。
     * 该运单的全部轨迹记录由数据库外键 ON DELETE CASCADE 自动级联删除，
     * 不会留下孤立的轨迹数据。
     */
    public void delete(long waybillId) throws SQLException {
        if (waybillId <= 0) {
            throw new IllegalArgumentException("请先在列表中选中要删除的运单");
        }
        int rows = waybillDao.deleteById(waybillId);
        if (rows == 0) {
            throw new IllegalArgumentException("运单不存在或已被删除，请刷新列表后重试");
        }
    }

    /**
     * 统一校验运单数据（格式 → 非空 → 长度 → 唯一性），并回填 trim 后的规范数据。
     *
     * @param w               待校验的运单
     * @param excludeWaybillId 唯一性检查时要排除的运单ID：新增传 -1，修改传自身ID
     */
    private void validate(Waybill w, long excludeWaybillId) throws SQLException {
        if (w == null) {
            throw new IllegalArgumentException("运单数据不能为空");
        }

        // 1. 运单号格式校验
        String no = trimToEmpty(w.getWaybillNo());
        if (no.isEmpty()) {
            throw new IllegalArgumentException("运单号不能为空");
        }
        if (!no.matches(WAYBILL_NO_REGEX)) {
            throw new IllegalArgumentException(
                "运单号格式错误：【" + no + "】\n"
                + "要求：字母开头、总长度 10 位、其余字符只能是字母或数字。\n"
                + "正确示例：A123456789");
        }

        // 2. 必填项与长度校验（与数据库字段长度一致）
        String sender = trimToEmpty(w.getSender());
        String receiver = trimToEmpty(w.getReceiver());
        String goods = trimToEmpty(w.getGoodsName());
        if (sender.isEmpty()) {
            throw new IllegalArgumentException("寄件人不能为空");
        }
        if (receiver.isEmpty()) {
            throw new IllegalArgumentException("收件人不能为空");
        }
        if (goods.isEmpty()) {
            throw new IllegalArgumentException("货物名称不能为空");
        }
        if (sender.length() > 50) {
            throw new IllegalArgumentException("寄件人不能超过 50 个字符");
        }
        if (receiver.length() > 50) {
            throw new IllegalArgumentException("收件人不能超过 50 个字符");
        }
        if (goods.length() > 100) {
            throw new IllegalArgumentException("货物名称不能超过 100 个字符");
        }

        // 3. 运单号唯一性校验（Service 预检查 + 数据库 UNIQUE 约束双保险）
        Waybill exist = waybillDao.findByNo(no);
        if (exist != null && exist.getWaybillId() != excludeWaybillId) {
            throw new IllegalArgumentException("运单号已存在：【" + no + "】，请更换一个运单号");
        }

        // 校验通过后，把去除首尾空格的规范数据回填到实体
        w.setWaybillNo(no);
        w.setSender(sender);
        w.setReceiver(receiver);
        w.setGoodsName(goods);
    }

    /** null 安全地去掉字符串首尾空格 */
    private String trimToEmpty(String s) {
        return s == null ? "" : s.trim();
    }
}
