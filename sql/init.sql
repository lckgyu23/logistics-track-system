-- =====================================================================
-- 物流轨迹查询系统（模拟）—— 数据库初始化脚本
-- 适用环境：MySQL 8.x（开发实测环境：MySQL 8.4.10，便携版，端口 3307）
-- 执行方式：mysql -h 127.0.0.1 -P 3307 -u root -p --default-character-set=utf8mb4 < init.sql
--
-- 安全说明：本脚本只创建/重置 logistics_system 一个数据库及其中的
--           waybill、track_node 两张业务表，不会触碰服务器上的其他
--           任何数据库。重复执行会清空并重建这两张表（含测试数据）。
-- =====================================================================

-- 1. 创建数据库（utf8mb4 字符集，支持中文与生僻字）
CREATE DATABASE IF NOT EXISTS logistics_system
  DEFAULT CHARACTER SET utf8mb4
  DEFAULT COLLATE utf8mb4_general_ci;

USE logistics_system;

-- 2. 重建业务表（先删子表 track_node，再删父表 waybill，避免外键依赖报错）
DROP TABLE IF EXISTS track_node;
DROP TABLE IF EXISTS waybill;

-- 3. 运单表
CREATE TABLE waybill (
  waybill_id  BIGINT       NOT NULL AUTO_INCREMENT COMMENT '运单ID（主键，自增）',
  waybill_no  VARCHAR(10)  NOT NULL                COMMENT '运单号：字母开头，总长10位，仅字母或数字，如 A123456789',
  sender      VARCHAR(50)  NOT NULL                COMMENT '寄件人',
  receiver    VARCHAR(50)  NOT NULL                COMMENT '收件人',
  goods_name  VARCHAR(100) NOT NULL                COMMENT '货物名称',
  create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间（插入时由数据库自动生成）',
  PRIMARY KEY (waybill_id),
  UNIQUE KEY uk_waybill_no (waybill_no)            -- 运单号数据库级唯一约束
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='运单表';

-- 4. 物流轨迹节点表
CREATE TABLE track_node (
  node_id    BIGINT       NOT NULL AUTO_INCREMENT COMMENT '轨迹节点ID（主键，自增）',
  waybill_id BIGINT       NOT NULL                COMMENT '所属运单ID（外键）',
  track_time DATETIME     NOT NULL                COMMENT '轨迹时间（必须严格大于同一运单上一条轨迹的时间）',
  location   VARCHAR(100) NOT NULL                COMMENT '轨迹地点',
  status     VARCHAR(20)  NOT NULL                COMMENT '物流状态：已揽收/运输中/派送中/已签收',
  PRIMARY KEY (node_id),
  KEY idx_track_waybill_id (waybill_id),           -- 按运单查轨迹的常用索引
  KEY idx_track_time (track_time),                 -- 按时间排序/比较的索引
  CONSTRAINT fk_track_waybill FOREIGN KEY (waybill_id)
    REFERENCES waybill (waybill_id)
    ON DELETE CASCADE                              -- 删除运单时级联删除其全部轨迹
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='物流轨迹节点表';

-- =====================================================================
-- 5. 测试数据：五条运单
-- =====================================================================
INSERT INTO waybill (waybill_id, waybill_no, sender, receiver, goods_name, create_time) VALUES
  (1, 'A123456789', '张三', '李四',   '笔记本电脑', '2025-06-01 09:00:00'),
  (2, 'B987654321', '王五', '赵六',   '图书资料',   '2025-06-02 10:30:00'),
  (3, 'C111111111', '陈七', '周八',   '生鲜水果',   '2025-06-03 08:15:00'),
  (4, 'D222222222', '吴九', '郑十',   '服装鞋帽',   '2025-06-04 14:00:00'),
  (5, 'E333333333', '孙一', '钱二',   '智能手机',   '2025-06-05 16:45:00');

-- =====================================================================
-- 6. 测试数据：轨迹节点
--    全部满足：状态顺序 已揽收→运输中→派送中→已签收，不跳跃、不倒退、
--    不重复；同一运单轨迹时间严格递增。
-- =====================================================================

-- 运单1（A123456789）：完整四节点，已签收
INSERT INTO track_node (waybill_id, track_time, location, status) VALUES
  (1, '2025-06-01 09:30:00', '西安雁塔揽收点',   '已揽收'),
  (1, '2025-06-01 20:10:00', '西安转运中心',     '运输中'),
  (1, '2025-06-02 07:45:00', '北京分发中心',     '派送中'),
  (1, '2025-06-02 11:20:00', '北京朝阳派送点',   '已签收');

-- 运单2（B987654321）：三节点，派送中（尚未签收）
INSERT INTO track_node (waybill_id, track_time, location, status) VALUES
  (2, '2025-06-02 11:00:00', '上海浦东揽收点',   '已揽收'),
  (2, '2025-06-02 22:30:00', '上海转运中心',     '运输中'),
  (2, '2025-06-03 09:05:00', '广州分发中心',     '派送中');

-- 运单3（C111111111）：两节点，运输中
INSERT INTO track_node (waybill_id, track_time, location, status) VALUES
  (3, '2025-06-03 08:40:00', '成都武侯揽收点',   '已揽收'),
  (3, '2025-06-03 19:55:00', '成都转运中心',     '运输中');

-- 运单4（D222222222）：一节点，刚揽收
INSERT INTO track_node (waybill_id, track_time, location, status) VALUES
  (4, '2025-06-04 14:25:00', '武汉汉口揽收点',   '已揽收');

-- 运单5（E333333333）：暂无轨迹节点（用于测试"查询无轨迹"的空数据提示）

-- =====================================================================
-- 7. 初始化结果核对（执行脚本后可直接看到输出）
-- =====================================================================
SELECT '运单数据' AS 内容, COUNT(*) AS 条数 FROM waybill
UNION ALL
SELECT '轨迹数据', COUNT(*) FROM track_node;

-- 演示查询：按运单号查完整轨迹，按时间倒序（最新在最上面）
SELECT w.waybill_no AS 运单号, t.track_time AS 轨迹时间,
       t.location AS 轨迹地点, t.status AS 物流状态
FROM waybill w
JOIN track_node t ON t.waybill_id = w.waybill_id
WHERE w.waybill_no = 'A123456789'
ORDER BY t.track_time DESC;
