/* =====================================================================================
 * 系统公告 建表/改表脚本（user_db）
 * -------------------------------------------------------------------------------------
 * 背景：optimize_v2.sql 里已经建过 t_notice，但它只有「标题 / 正文 / 状态 / 发布时间」，
 * 缺三样东西，不足以支撑「登录后弹窗 + 历史查看」这套需求：
 *
 *   1) notice_type  —— 公告类型。前端要用它区分「系统 / 活动 / 维护」的标签色，
 *                      没有它所有公告长得一样，用户分不出哪条是紧急维护通知。
 *   2) target_role  —— 这条公告发给谁。需求明确说「卖家和买家登录后弹窗」，
 *                      而平台还有管理员；把可见范围落库，将来发「仅服务商可见」的
 *                      运营通知就不用改表。
 *   3) is_popup     —— 是否登录后主动弹窗。有些公告只是归档备查（比如规则更新），
 *                      每次登录都糊到用户脸上会让人反感，所以要能分开控制。
 *
 * 另外新增一张「已读表」t_notice_read：
 *   没有它就只能「要么每次都弹、要么永远不弹」。
 *   每次都弹 → 用户每次登录都被同一条公告打断；永远不弹 → 新公告只能靠用户自己点开。
 *   记已读之后语义是「新公告弹一次，弹过不再打扰」，这才是正常产品行为。
 *
 * 幂等性：MySQL 8.0 不支持 ADD COLUMN IF NOT EXISTS，
 * 所以这里用 information_schema 判断 + 动态 SQL 的方式，脚本可以重复执行。
 * ===================================================================================== */

USE `user_db`;

-- -------------------------------------------------------------------------------------
-- 1. t_notice 补字段
-- -------------------------------------------------------------------------------------

-- 1.1 notice_type：1 系统公告 / 2 活动通知 / 3 维护通知
SET @ddl := (SELECT IF(
        (SELECT COUNT(*) FROM information_schema.COLUMNS
         WHERE TABLE_SCHEMA = 'user_db' AND TABLE_NAME = 't_notice' AND COLUMN_NAME = 'notice_type') = 0,
        'ALTER TABLE `t_notice` ADD COLUMN `notice_type` TINYINT NOT NULL DEFAULT 1 COMMENT ''1系统公告 2活动通知 3维护通知'' AFTER `content`',
        'SELECT 1'));
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 1.2 target_role：ALL 或 customer,provider,admin 的逗号组合
SET @ddl := (SELECT IF(
        (SELECT COUNT(*) FROM information_schema.COLUMNS
         WHERE TABLE_SCHEMA = 'user_db' AND TABLE_NAME = 't_notice' AND COLUMN_NAME = 'target_role') = 0,
        'ALTER TABLE `t_notice` ADD COLUMN `target_role` VARCHAR(64) NOT NULL DEFAULT ''ALL'' COMMENT ''可见角色：ALL 或 customer,provider 组合'' AFTER `notice_type`',
        'SELECT 1'));
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 1.3 is_popup：登录后是否主动弹窗
SET @ddl := (SELECT IF(
        (SELECT COUNT(*) FROM information_schema.COLUMNS
         WHERE TABLE_SCHEMA = 'user_db' AND TABLE_NAME = 't_notice' AND COLUMN_NAME = 'is_popup') = 0,
        'ALTER TABLE `t_notice` ADD COLUMN `is_popup` TINYINT NOT NULL DEFAULT 1 COMMENT ''是否登录后弹窗：1 是 / 0 否'' AFTER `target_role`',
        'SELECT 1'));
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 1.4 弹窗查询的索引：按「已发布 + 可弹窗 + 发布时间倒序」取未读公告
SET @ddl := (SELECT IF(
        (SELECT COUNT(*) FROM information_schema.STATISTICS
         WHERE TABLE_SCHEMA = 'user_db' AND TABLE_NAME = 't_notice' AND INDEX_NAME = 'idx_popup') = 0,
        'CREATE INDEX `idx_popup` ON `t_notice` (`status`, `is_popup`, `publish_time`)',
        'SELECT 1'));
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;


-- -------------------------------------------------------------------------------------
-- 2. t_notice_read：已读记录
-- -------------------------------------------------------------------------------------
-- 用 (notice_id, user_id) 做唯一键：
--   前端可能在弹窗里一次标记多条，也可能重复提交（用户连点关闭按钮），
--   靠 INSERT IGNORE + 唯一键天然去重，不需要应用层先查后插（那样会有并发竞态）。
-- 不建 is_deleted：这是纯关联表，读过就是读过，没有「取消已读」的业务含义。
CREATE TABLE IF NOT EXISTS `t_notice_read` (
    `id`          BIGINT   NOT NULL AUTO_INCREMENT COMMENT '主键',
    `notice_id`   BIGINT   NOT NULL COMMENT '公告 id（t_notice.id）',
    `user_id`     BIGINT   NOT NULL COMMENT '读者用户 id',
    `read_time`   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '首次阅读时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_notice_user` (`notice_id`, `user_id`),
    KEY `idx_user` (`user_id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='公告已读记录';


-- -------------------------------------------------------------------------------------
-- 3. 权限码 notice:manage
-- -------------------------------------------------------------------------------------
-- 发布公告是面向全平台用户的广播行为：发错一条（比如把内部通知发出去）影响面极大，
-- 所以必须单独一个权限码，不能复用 skill:audit / user:manage 这类。
-- 注意：权限码是登录时随登录响应下发的，授予后管理员必须重新登录才会看到菜单。
INSERT IGNORE INTO `t_permission` (`perm_name`, `perm_code`, `type`, `parent_id`, `is_deleted`, `create_time`, `update_time`)
VALUES ('公告管理', 'notice:manage', 1, 0, 0, NOW(), NOW());

INSERT INTO `t_role_permission` (`role_id`, `perm_id`, `create_time`)
SELECT r.id, p.id, NOW()
FROM `t_role` r, `t_permission` p
WHERE r.role_code = 'admin'
  AND p.perm_code = 'notice:manage'
  AND NOT EXISTS (SELECT 1
                  FROM `t_role_permission` rp
                  WHERE rp.role_id = r.id AND rp.perm_id = p.id);


-- -------------------------------------------------------------------------------------
-- 4. 一条示例公告（已发布）
-- -------------------------------------------------------------------------------------
-- 只在这张表还是空的时候插入：否则重复执行脚本会插出一堆重复公告。
INSERT INTO `t_notice` (`title`, `content`, `notice_type`, `target_role`, `is_popup`,
                        `status`, `publish_time`, `operator_id`, `is_deleted`)
SELECT '欢迎使用技能接单交易平台',
       '本平台是一个 B2C 模式的个人技能接单交易系统：买家可以浏览并购买服务商发布的技能，服务商可以发布技能、接单交付。\n\n'
           '几点说明：\n'
           '1. 下单后请在「我的订单」里完成支付，支付成功服务商才能看到你的订单；\n'
           '2. 服务完成后由买家点击「确认完成」，交易才算结束；\n'
           '3. 遇到问题可以在「站内咨询」联系服务商，或通过右下角智能助手查询平台规则。\n\n'
           '祝你使用愉快。',
       1, 'ALL', 1, 1, NOW(), NULL, 0
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `t_notice` WHERE `is_deleted` = 0);


-- -------------------------------------------------------------------------------------
-- 5. 自查
-- -------------------------------------------------------------------------------------
SELECT `title`, `notice_type`, `target_role`, `is_popup`, `status`, `publish_time`
FROM `t_notice`
WHERE `is_deleted` = 0;

SELECT r.role_code, p.perm_code
FROM `t_role` r
         JOIN `t_role_permission` rp ON rp.role_id = r.id
         JOIN `t_permission` p ON p.id = rp.perm_id
WHERE p.perm_code = 'notice:manage';
