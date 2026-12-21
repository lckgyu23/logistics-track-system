package model;

import java.time.LocalDateTime;

/**
 * 运单实体类，与数据库表 waybill 一一对应。
 * 只封装属性和 getter/setter，不包含业务逻辑。
 */
public class Waybill {

    /** 运单ID（主键，由数据库自增生成） */
    private long waybillId;

    /** 运单号（唯一，格式：字母开头，总长10位，仅字母或数字） */
    private String waybillNo;

    /** 寄件人 */
    private String sender;

    /** 收件人 */
    private String receiver;

    /** 货物名称 */
    private String goodsName;

    /** 创建时间 */
    private LocalDateTime createTime;

    public Waybill() {
    }

    public Waybill(long waybillId, String waybillNo, String sender, String receiver,
                   String goodsName, LocalDateTime createTime) {
        this.waybillId = waybillId;
        this.waybillNo = waybillNo;
        this.sender = sender;
        this.receiver = receiver;
        this.goodsName = goodsName;
        this.createTime = createTime;
    }

    public long getWaybillId() {
        return waybillId;
    }

    public void setWaybillId(long waybillId) {
        this.waybillId = waybillId;
    }

    public String getWaybillNo() {
        return waybillNo;
    }

    public void setWaybillNo(String waybillNo) {
        this.waybillNo = waybillNo;
    }

    public String getSender() {
        return sender;
    }

    public void setSender(String sender) {
        this.sender = sender;
    }

    public String getReceiver() {
        return receiver;
    }

    public void setReceiver(String receiver) {
        this.receiver = receiver;
    }

    public String getGoodsName() {
        return goodsName;
    }

    public void setGoodsName(String goodsName) {
        this.goodsName = goodsName;
    }

    public LocalDateTime getCreateTime() {
        return createTime;
    }

    public void setCreateTime(LocalDateTime createTime) {
        this.createTime = createTime;
    }

    @Override
    public String toString() {
        return "运单[waybillId=" + waybillId + ", waybillNo=" + waybillNo + "]";
    }
}
