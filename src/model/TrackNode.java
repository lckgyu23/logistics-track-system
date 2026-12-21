package model;

import java.time.LocalDateTime;

/**
 * 物流轨迹节点实体类，与数据库表 track_node 一一对应。
 * 只封装属性和 getter/setter，不包含业务逻辑。
 */
public class TrackNode {

    /** 轨迹节点ID（主键，由数据库自增生成） */
    private long nodeId;

    /** 所属运单ID（外键，关联 waybill.waybill_id，级联删除） */
    private long waybillId;

    /** 轨迹时间（同一运单内必须严格递增） */
    private LocalDateTime trackTime;

    /** 轨迹地点 */
    private String location;

    /** 物流状态：已揽收 / 运输中 / 派送中 / 已签收 */
    private String status;

    public TrackNode() {
    }

    public TrackNode(long nodeId, long waybillId, LocalDateTime trackTime, String location, String status) {
        this.nodeId = nodeId;
        this.waybillId = waybillId;
        this.trackTime = trackTime;
        this.location = location;
        this.status = status;
    }

    public long getNodeId() {
        return nodeId;
    }

    public void setNodeId(long nodeId) {
        this.nodeId = nodeId;
    }

    public long getWaybillId() {
        return waybillId;
    }

    public void setWaybillId(long waybillId) {
        this.waybillId = waybillId;
    }

    public LocalDateTime getTrackTime() {
        return trackTime;
    }

    public void setTrackTime(LocalDateTime trackTime) {
        this.trackTime = trackTime;
    }

    public String getLocation() {
        return location;
    }

    public void setLocation(String location) {
        this.location = location;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    @Override
    public String toString() {
        return "轨迹节点[nodeId=" + nodeId + ", waybillId=" + waybillId + ", status=" + status + "]";
    }
}
