package model;

/**
 * 物流状态枚举。
 *
 * 枚举的声明顺序即轨迹节点必须遵循的推进顺序：
 *   已揽收 → 运输中 → 派送中 → 已签收
 *
 * 数据库表 track_node.status 字段中存储的是中文名称（getLabel() 的返回值），
 * 业务层用 ordinal()（声明序号）判断状态先后，用 next() 获取下一个合法状态。
 */
public enum LogisticsStatus {

    /** 已揽收：第一个节点只能是它 */
    PICKED_UP("已揽收"),

    /** 运输中：第二个节点 */
    IN_TRANSIT("运输中"),

    /** 派送中：第三个节点 */
    DELIVERING("派送中"),

    /** 已签收：第四个节点，签收后不允许再添加 */
    SIGNED("已签收");

    /** 中文状态名，与数据库存储值、界面显示值一致 */
    private final String label;

    LogisticsStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    /** 推进顺序中的下一个状态；已签收时返回 null */
    public LogisticsStatus next() {
        int i = ordinal() + 1;
        return i < values().length ? values()[i] : null;
    }

    /** 根据中文状态名转换为枚举；名称不合法时返回 null */
    public static LogisticsStatus fromLabel(String label) {
        if (label != null) {
            String s = label.trim();
            for (LogisticsStatus st : values()) {
                if (st.label.equals(s)) {
                    return st;
                }
            }
        }
        return null;
    }

    /** 全部中文状态名（按推进顺序），用于界面下拉框 */
    public static String[] allLabels() {
        LogisticsStatus[] all = values();
        String[] labels = new String[all.length];
        for (int i = 0; i < all.length; i++) {
            labels[i] = all[i].label;
        }
        return labels;
    }
}
