-- =====================================================================
-- 订单模块重构：一单多卖家（父单管钱 / 子单管履约）+ 买卖双方地址快照 + 距离
-- 并把订单状态从「数字码」改成「枚举名字符串」（如 PAY_FAIL）
--
-- 背景与目标：
--   1. t_order.seller_user_id 下沉到 t_order_item.seller_user_id：
--      seller 变成明细级属性，于是「一个订单只能买同一个卖家的技能」这条限制自然消失。
--      但 buyer_user_id 刻意【不下沉】——买家对整个订单唯一且恒定，下沉只会
--      N 倍冗余，并让「同一订单下 item 的 buyer 不一致」这种脏数据变得可能；
--      卖家侧查询也不需要它，因为 t_order_item 早就有 order_no 了。
--   2. 一个订单只有一个 order_status，无法表达「A 卖家已交付、B 卖家未接单」。
--      因此把状态机拆成两层：
--        t_order.order_status        → 只表示【钱】的状态
--        t_order_item.fulfill_status → 表示【履约】的状态
--      子单聚合根 = (seller_user_id, sub_order_no)：同一卖家的多条明细共享一个子单号。
--      t_order.order_status = FINISHED 是派生值：所有子单都完成才写。
--   3. 状态一律存枚举名（VARCHAR），不再存 1~5：
--      可读、可直接 WHERE order_status = 'PAID'、加值不会与历史码值冲突。
--   4. 地址必须快照 + 必须带经纬度（原因见 t_order_address 表注释）。
--
-- 执行方式（本脚本不依赖连接的「默认库」做表操作，但存储过程需要选一个库名承载）：
--   mysql -h 127.0.0.1 -uroot -p --database=order_db < refactor_order_multiseller.sql
--   （或登录后： USE order_db; SOURCE refactor_order_multiseller.sql;）
--
-- 幂等性（已实测：连续执行 3 次结果一致、数据不变）：
--   - 加列 / 加索引 / 建表 / 数据回填：可重复执行
--   - 状态列「数字码 -> 枚举名」：合并成一个原子过程 sh_convert_status，
--     入口先判断旧列是否仍是数字类型，不是就整段跳过（这是上一版踩过的坑：
--     过渡列被重新加回来后，回填会对 varchar 做 CASE <col> WHEN 1 而报
--     "Truncated incorrect DOUBLE value: 'WAIT_PAY'"）
--   - 唯一的不可逆操作「删 t_order.seller_user_id」放在第 7 步，默认注释掉
--
-- 【重要】本脚本必须与新版代码一起上线：
--   order_status / fulfill_status / before_status / after_status 的 Java 类型已改成 String。
--   只升代码不跑脚本 → Unknown column；只跑脚本不升代码 → tinyint 被当字符串读，状态判断全错。
-- =====================================================================

SET NAMES utf8mb4;

-- ---------------------------------------------------------------------
-- 0) 幂等辅助过程
--    p_schema 全部显式传入，不依赖 DATABASE()，因此可以跨 user_db / order_db 操作
-- ---------------------------------------------------------------------
DROP PROCEDURE IF EXISTS sh_add_column;
DROP PROCEDURE IF EXISTS sh_add_index;
DROP PROCEDURE IF EXISTS sh_drop_column;
DROP PROCEDURE IF EXISTS sh_convert_status;

DELIMITER //

-- 列不存在才加
CREATE PROCEDURE sh_add_column(IN p_schema VARCHAR(64), IN p_table VARCHAR(64),
                               IN p_column VARCHAR(64), IN p_def VARCHAR(500))
BEGIN
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns
                   WHERE table_schema = p_schema AND table_name = p_table AND column_name = p_column) THEN
        SET @s = CONCAT('ALTER TABLE `', p_schema, '`.`', p_table, '` ADD COLUMN `', p_column, '` ', p_def);
        PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;
    END IF;
END //

-- 索引不存在才加
CREATE PROCEDURE sh_add_index(IN p_schema VARCHAR(64), IN p_table VARCHAR(64),
                              IN p_index VARCHAR(64), IN p_cols VARCHAR(200))
BEGIN
    IF NOT EXISTS (SELECT 1 FROM information_schema.statistics
                   WHERE table_schema = p_schema AND table_name = p_table AND index_name = p_index) THEN
        SET @s = CONCAT('ALTER TABLE `', p_schema, '`.`', p_table, '` ADD INDEX `', p_index, '` (', p_cols, ')');
        PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;
    END IF;
END //

-- 列存在才删（第 7 步用）
CREATE PROCEDURE sh_drop_column(IN p_schema VARCHAR(64), IN p_table VARCHAR(64), IN p_column VARCHAR(64))
BEGIN
    IF EXISTS (SELECT 1 FROM information_schema.columns
               WHERE table_schema = p_schema AND table_name = p_table AND column_name = p_column) THEN
        SET @s = CONCAT('ALTER TABLE `', p_schema, '`.`', p_table, '` DROP COLUMN `', p_column, '`');
        PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;
    END IF;
END //

-- 把「数字码状态列」原子地替换成「枚举名字符串列」：加过渡列 -> 回填 -> 删旧列 -> 改名。
--
-- 【为什么必须是一个原子过程，而不是三个各自幂等的步骤】
--   如果「加过渡列」单独做成"不存在就加"，那么复跑时它会把上一轮已经 RENAME 掉的
--   过渡列重新加回来（此时旧列已经是 varchar），紧接着的回填就会执行
--   CASE `order_status` WHEN 1 ... ，MySQL 把 'WAIT_PAY' 隐式转 DOUBLE，
--   报 "Truncated incorrect DOUBLE value: 'WAIT_PAY'" 并中断脚本。
--   所以入口守卫必须是「旧列还是数字类型」——这个条件只会成立一次。
--
-- p_after：过渡列插在谁后面（传旧列名即可，旧列被删后过渡列正好补到它的位置）。
-- p_else ：源值为 NULL / 未知时填什么。t_order 给 'WAIT_PAY'；
--          t_order_log 的 before_status 本来就允许为空，给 NULL。
CREATE PROCEDURE sh_convert_status(IN p_schema VARCHAR(64), IN p_table VARCHAR(64),
                                   IN p_col VARCHAR(64), IN p_after VARCHAR(64), IN p_else VARCHAR(20))
BEGIN
    DECLARE v_old_numeric INT DEFAULT 0;

    SELECT COUNT(*) INTO v_old_numeric FROM information_schema.columns
     WHERE table_schema = p_schema AND table_name = p_table AND column_name = p_col
       AND data_type IN ('tinyint', 'smallint', 'mediumint', 'int', 'bigint');

    IF v_old_numeric > 0 THEN
        -- 1) 加过渡列（此刻旧列还是数字，说明确实没迁移过）
        IF NOT EXISTS (SELECT 1 FROM information_schema.columns
                       WHERE table_schema = p_schema AND table_name = p_table
                         AND column_name = CONCAT(p_col, '_code')) THEN
            SET @s = CONCAT('ALTER TABLE `', p_schema, '`.`', p_table,
                            '` ADD COLUMN `', p_col, '_code` varchar(20) NULL COMMENT ''枚举名(迁移用过渡列)''',
                            ' AFTER `', p_after, '`');
            PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;
        END IF;

        -- 2) 数字码 -> 枚举名回填（旧码值 1~5；建表注释曾错写成 0~4，以枚举为准）
        SET @s = CONCAT('UPDATE `', p_schema, '`.`', p_table, '` SET `', p_col, '_code` = CASE `', p_col, '` ',
                        'WHEN 1 THEN ''WAIT_PAY'' ',
                        'WHEN 2 THEN ''PAYING'' ',
                        'WHEN 3 THEN ''PAID'' ',
                        'WHEN 4 THEN ''PAY_FAIL'' ',
                        'WHEN 5 THEN ''FINISHED'' ',
                        'ELSE ', IF(p_else IS NULL, 'NULL', CONCAT('''', p_else, '''')), ' END ',
                        'WHERE `', p_col, '_code` IS NULL');
        PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

        -- 3) 删旧列
        SET @s = CONCAT('ALTER TABLE `', p_schema, '`.`', p_table, '` DROP COLUMN `', p_col, '`');
        PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

        -- 4) 过渡列改名为正式列名
        SET @s = CONCAT('ALTER TABLE `', p_schema, '`.`', p_table,
                        '` RENAME COLUMN `', p_col, '_code` TO `', p_col, '`');
        PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;
    END IF;
END //

DELIMITER ;


-- =====================================================================
-- 1) user_db.t_user_address：补经纬度（距离计算的唯一数据来源）
--
-- geo_status：0 待解析 / 1 已解析 / 2 解析失败
--   坐标来源是「前端高德地图选点」，后端完全不需要调地理编码 API。
--   没传坐标的老地址 geo_status = 0，此时距离算不出来 —— 订单里距离为 NULL，
--   前端显示「距离暂不可用」，绝不让下单失败。
-- =====================================================================
CALL sh_add_column('user_db', 't_user_address', 'lng',
                   'DECIMAL(10,7) NULL COMMENT ''高德 GCJ-02 经度'' AFTER `detail_address`');
CALL sh_add_column('user_db', 't_user_address', 'lat',
                   'DECIMAL(10,7) NULL COMMENT ''高德 GCJ-02 纬度'' AFTER `lng`');
CALL sh_add_column('user_db', 't_user_address', 'geo_status',
                   'TINYINT NOT NULL DEFAULT 0 COMMENT ''坐标解析状态(0待解析1已解析2失败)'' AFTER `lat`');

-- 老数据：没有坐标就算未解析，不臆造坐标
UPDATE user_db.t_user_address SET geo_status = 0 WHERE lng IS NULL OR lat IS NULL;


-- =====================================================================
-- 2) order_db.t_order_address：订单地址快照（买卖双方对称）
--
-- 为什么不塞进 t_order：
--   - 双方结构完全一样，塞进主表要加 12+ 列（14 列 -> 26 列）；
--   - 多卖家时每个卖家一条（addr_type=2），主表根本放不下；
--   - 独立表让「下单后只增不改」这个不可变快照语义更明确，争议时直接当证据。
--
-- addr_type：1 买家收货地址（一单一条）  2 卖家服务地址（一单一卖家一条）
-- distance_m：仅 addr_type=2 有值，该卖家地址到买家地址的直线距离（米），下单时快照。
-- =====================================================================
CREATE TABLE IF NOT EXISTS `order_db`.`t_order_address` (
  `id`             bigint        NOT NULL AUTO_INCREMENT,
  `order_id`       bigint        NOT NULL COMMENT '订单id(t_order.id)',
  `order_no`       varchar(64)   NOT NULL COMMENT '订单号',
  `addr_type`      tinyint       NOT NULL COMMENT '1买家收货地址 2卖家服务地址',
  `seller_user_id` bigint                 DEFAULT NULL COMMENT '仅 addr_type=2：该地址属于哪个卖家',
  `sub_order_no`   varchar(64)            DEFAULT NULL COMMENT '仅 addr_type=2：对应子订单号',
  `contact_name`   varchar(30)   NOT NULL COMMENT '联系人姓名(买家为收件人，卖家为发货/服务人)',
  `contact_phone`  varchar(20)   NOT NULL COMMENT '联系电话',
  `province`       varchar(20)   NOT NULL COMMENT '省',
  `city`           varchar(20)   NOT NULL COMMENT '市',
  `district`       varchar(20)   NOT NULL COMMENT '区/县',
  `detail_address` varchar(255)  NOT NULL COMMENT '详细地址',
  `lng`            decimal(10,7)          DEFAULT NULL COMMENT '快照经度(GCJ-02)',
  `lat`            decimal(10,7)          DEFAULT NULL COMMENT '快照纬度(GCJ-02)',
  `distance_m`     int                    DEFAULT NULL COMMENT '与买家地址的距离(米)；仅 addr_type=2',
  `create_time`    datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_order`  (`order_id`, `addr_type`),
  KEY `idx_seller` (`seller_user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='订单地址快照(下单后不可变)';


-- =====================================================================
-- 3) order_db.t_order_item：卖家下沉 + 子单号 + 小计 + 履约状态
-- =====================================================================
CALL sh_add_column('order_db', 't_order_item', 'seller_user_id',
                   'bigint NULL COMMENT ''服务商id(明细级，一单可多卖家)'' AFTER `order_no`');
CALL sh_add_column('order_db', 't_order_item', 'sub_order_no',
                   'varchar(64) NULL COMMENT ''子订单号：同一卖家的明细共享一个'' AFTER `seller_user_id`');
CALL sh_add_column('order_db', 't_order_item', 'subtotal',
                   'decimal(10,2) NULL COMMENT ''小计 = skill_price * num，落库避免每次重算'' AFTER `num`');
CALL sh_add_column('order_db', 't_order_item', 'discount_amount',
                   'decimal(10,2) NOT NULL DEFAULT 0.00 COMMENT ''该明细的优惠金额(预留给优惠券)'' AFTER `subtotal`');
-- fulfill_status 先加成【可空无默认】：这样回填能靠 "IS NULL" 精确命中"还没迁移过的行"，
-- 从而使整个脚本可重复执行（否则复跑会把已推进到 ACCEPTED/DELIVERED 的状态洗回待接单）。
CALL sh_add_column('order_db', 't_order_item', 'fulfill_status',
                   'varchar(20) NULL COMMENT ''履约状态: WAIT_ACCEPT/ACCEPTED/DELIVERED/FINISHED/REFUNDED'' AFTER `discount_amount`');

CALL sh_add_index('order_db', 't_order_item', 'idx_order',     '`order_id`');
CALL sh_add_index('order_db', 't_order_item', 'idx_seller',    '`seller_user_id`, `fulfill_status`');
CALL sh_add_index('order_db', 't_order_item', 'idx_sub_order', '`sub_order_no`');


-- =====================================================================
-- 4) order_db.t_order：删 seller 语义、加聚合字段、状态改字符串
-- =====================================================================
CALL sh_add_column('order_db', 't_order', 'seller_count',
                   'int NOT NULL DEFAULT 1 COMMENT ''本单涉及的服务商数量'' AFTER `buyer_user_id`');
CALL sh_add_column('order_db', 't_order', 'seller_distance_m',
                   'int NULL COMMENT ''最近的卖家地址到买家地址的距离(米)，下单时快照'' AFTER `pay_amount`');

-- 数字码 tinyint -> 枚举名 varchar（原子过程，重复执行自动跳过）
CALL sh_convert_status('order_db', 't_order', 'order_status', 'order_status', 'WAIT_PAY');
CALL sh_add_index('order_db', 't_order', 'idx_status', '`order_status`');

-- 【必须】把遗留的 seller_user_id 放宽为可空。
--
-- 第 7 步为了"能回滚到旧版本"刻意保留了这一列，但它在建表时是 NOT NULL 且无默认值。
-- 新版代码的 insert 已经不写这一列，于是会直接撞
--   Field 'seller_user_id' doesn't have a default value
-- 而这条错误会被全局异常处理器兜底成 5001「操作失败」，从接口返回值完全看不出原因
-- （实测踩过：下单接口只回 5001，堆栈只在控制台里）。
--
-- 放宽成 NULL 之后：旧代码（显式写 seller_user_id）照样能跑，新代码不写也不报错。
-- 等第 7 步真正 DROP 掉这一列，这个约束问题自然消失。
ALTER TABLE `order_db`.`t_order`
    MODIFY COLUMN `seller_user_id` bigint NULL
    COMMENT '已废弃：卖家下沉到 t_order_item.seller_user_id，保留仅为回滚兼容';


-- =====================================================================
-- 5) order_db.t_order_log：流水的前后状态同样改成枚举名
--    流水表是「半年后还得看得懂」的证据表，存数字码没人知道 4 是谁。
-- =====================================================================
CALL sh_convert_status('order_db', 't_order_log', 'before_status', 'before_status', NULL);
CALL sh_convert_status('order_db', 't_order_log', 'after_status',  'after_status',  NULL);


-- =====================================================================
-- 6) 老数据回填（历史订单也要能正常打开）
--    子单号约定：「{orderNo}-S{n}」，n 从 1 开始。历史订单都是单卖家，统一 S1。
--    每一步都带 IS NULL / 重算条件，因此可重复执行。
-- =====================================================================

-- 6.1 明细补 seller（从旧 t_order.seller_user_id 回填，必须在第 7 步删列之前跑）
UPDATE order_db.t_order_item i
    JOIN order_db.t_order o ON o.id = i.order_id
SET i.seller_user_id = o.seller_user_id
WHERE i.seller_user_id IS NULL
  AND o.seller_user_id IS NOT NULL;

-- 6.2 历史订单全是一单一卖家 -> 子单号统一 S1
UPDATE order_db.t_order_item
SET sub_order_no = CONCAT(order_no, '-S1')
WHERE sub_order_no IS NULL AND order_no IS NOT NULL;

-- 6.3 小计回填
UPDATE order_db.t_order_item
SET subtotal = ROUND(skill_price * num, 2)
WHERE subtotal IS NULL AND skill_price IS NOT NULL AND num IS NOT NULL;

-- 6.4 履约状态回填：已完成的订单 -> FINISHED；其余按「待接单」处理。
--     只在 fulfill_status IS NULL（= 刚加列、还没迁移过的行）时生效，
--     所以复跑不会把已经推进到 ACCEPTED/DELIVERED 的状态洗回去。
UPDATE order_db.t_order_item i
    JOIN order_db.t_order o ON o.id = i.order_id
SET i.fulfill_status = CASE
        WHEN o.order_status = 'FINISHED' THEN 'FINISHED'
        WHEN o.order_status IN ('WAIT_PAY', 'PAYING', 'PAID', 'PAY_FAIL', 'CLOSED') THEN 'WAIT_ACCEPT'
        ELSE 'WAIT_ACCEPT'
    END
WHERE i.fulfill_status IS NULL;

-- 6.4.1 回填完成后再把列收紧成 NOT NULL DEFAULT（MODIFY 本身可重复执行）
ALTER TABLE order_db.t_order_item
    MODIFY COLUMN `fulfill_status` varchar(20) NOT NULL DEFAULT 'WAIT_ACCEPT'
    COMMENT '履约状态: WAIT_ACCEPT/ACCEPTED/DELIVERED/FINISHED/REFUNDED';

-- 6.5 seller_count：直接重算（天然幂等）
UPDATE order_db.t_order o
SET o.seller_count = (SELECT COUNT(DISTINCT i.seller_user_id) FROM order_db.t_order_item i
                      WHERE i.order_id = o.id AND i.seller_user_id IS NOT NULL);

-- 6.6 买家地址快照：【刻意不回填】
--     历史订单没有记录 address_id，只能用「买家当前默认地址」近似，
--     用今天的默认地址冒充历史收货地址是错误的证据。
--     历史订单在详情页按「未提供地址」显示。


-- =====================================================================
-- 7) 删旧列（应用切到新版并稳定运行后再执行；默认注释）
--
-- 为什么单独一步：seller_user_id 有 5 处代码读取
--   OrderServiceImpl#createOrder（推导+同卖家校验）、#getMyOrderDetail（isSeller 判定）、
--   #getPayInfo（回填 OrderPayInfoVo）、TOrderMapper.xml 的 orderColumns/insert、TOrder 实体。
-- 一步 DROP 会让「回滚旧版本」变得不可能，所以先留着，等新版跑稳再删。
-- =====================================================================
-- CALL sh_drop_column('order_db', 't_order', 'seller_user_id');


-- =====================================================================
-- 8) 自检
-- =====================================================================
SELECT 't_order' AS tbl,
       GROUP_CONCAT(CONCAT(COLUMN_NAME, ':', COLUMN_TYPE) ORDER BY ORDINAL_POSITION SEPARATOR ' | ') AS cols
  FROM information_schema.COLUMNS WHERE TABLE_SCHEMA='order_db' AND TABLE_NAME='t_order'
UNION ALL
SELECT 't_order_item',
       GROUP_CONCAT(CONCAT(COLUMN_NAME, ':', COLUMN_TYPE) ORDER BY ORDINAL_POSITION SEPARATOR ' | ')
  FROM information_schema.COLUMNS WHERE TABLE_SCHEMA='order_db' AND TABLE_NAME='t_order_item'
UNION ALL
SELECT 't_order_address',
       GROUP_CONCAT(CONCAT(COLUMN_NAME, ':', COLUMN_TYPE) ORDER BY ORDINAL_POSITION SEPARATOR ' | ')
  FROM information_schema.COLUMNS WHERE TABLE_SCHEMA='order_db' AND TABLE_NAME='t_order_address'
UNION ALL
SELECT 't_user_address',
       GROUP_CONCAT(CONCAT(COLUMN_NAME, ':', COLUMN_TYPE) ORDER BY ORDINAL_POSITION SEPARATOR ' | ')
  FROM information_schema.COLUMNS WHERE TABLE_SCHEMA='user_db' AND TABLE_NAME='t_user_address';

-- 对账：订单总额必须等于它的明细小计之和（返回空集才算通过）
SELECT o.order_no, o.total_amount, SUM(i.subtotal) AS item_sum
FROM order_db.t_order o
JOIN order_db.t_order_item i ON i.order_id = o.id AND i.is_deleted = 0
GROUP BY o.order_no, o.total_amount
HAVING ABS(o.total_amount - SUM(i.subtotal)) > 0.001;

DROP PROCEDURE IF EXISTS sh_add_column;
DROP PROCEDURE IF EXISTS sh_add_index;
DROP PROCEDURE IF EXISTS sh_drop_column;
DROP PROCEDURE IF EXISTS sh_convert_status;
