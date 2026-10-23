-- =====================================================================
-- t_pay_record 增加 order_no 列
--
-- 背景：
--   原来的表只有 out_trade_no（我方支付流水号），没有订单号。
--   而 out_trade_no 的格式是「orderNo_时间戳」（一次支付尝试一个），
--   虽然可以截字符串反推订单号，但「按订单查支付记录」不该依赖这个约定。
--
-- 影响：
--   - 查询：付款成功后从前端回到支付结果页、或在订单列表点「查询支付结果」时，
--     直接用 WHERE order_no = ? 取最近一次支付尝试，不必 LIKE 拼接；
--   - 排查：一条订单的全部支付尝试（含失败重试）能一次列出来。
--
-- 执行方式：
--   mysql -h 127.0.0.1 -uroot -p pay_db < add_pay_record_order_no.sql
-- 脚本使用 IF NOT EXISTS 语义（先查 information_schema），可重复执行。
-- =====================================================================

SET @col_exists = (
    SELECT COUNT(*) FROM information_schema.columns
    WHERE table_schema = 'pay_db' AND table_name = 't_pay_record' AND column_name = 'order_no'
);

SET @ddl = IF(@col_exists = 0,
    'ALTER TABLE `t_pay_record` ADD COLUMN `order_no` varchar(64) DEFAULT NULL COMMENT ''我方订单号(t_order.order_no)'' AFTER `id`',
    'SELECT ''order_no 已存在，跳过'' AS info');

PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 索引：订单列表「查询支付结果」会按 order_no 取最新一条
SET @idx_exists = (
    SELECT COUNT(*) FROM information_schema.statistics
    WHERE table_schema = 'pay_db' AND table_name = 't_pay_record' AND index_name = 'idx_order_no'
);
SET @ddl_idx = IF(@idx_exists = 0,
    'ALTER TABLE `t_pay_record` ADD INDEX `idx_order_no` (`order_no`)',
    'SELECT ''idx_order_no 已存在，跳过'' AS info');
PREPARE stmt2 FROM @ddl_idx;
EXECUTE stmt2;
DEALLOCATE PREPARE stmt2;

-- 自检
SHOW COLUMNS FROM `t_pay_record`;
