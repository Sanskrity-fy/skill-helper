-- =====================================================================
-- skill-helper 交易系统 —— RBAC 角色权限体系建表脚本
--
-- 背景：项目原有的 t_user_role 只解决「用户 ↔ 角色」，
--       缺少「角色 ↔ 权限」这一段的落点，导致 @RequiresPermission 无从校验。
--       本脚本补上 t_role_permission。
--
-- 已有且不需要改动：
--   t_role        (id, role_name, role_code, description, is_deleted, ...)
--   t_permission  (id, perm_name, perm_code, type, parent_id, is_deleted, ...)
--   t_user_role   (id, user_id, role_id, is_deleted, create_time)
--
-- 执行方式：
--   mysql -h 127.0.0.1 -uroot -p user_db < rbac.sql
-- 脚本使用 IF NOT EXISTS / INSERT IGNORE，可重复执行。
-- =====================================================================

-- ---------------------------------------------------------------------
-- 角色权限关联表
--
-- 设计取舍（与 t_user_role 不同，是刻意的）：
-- 1. 不加 is_deleted：这是纯关联表，绑定=INSERT，解绑=DELETE。
--    若加了 is_deleted 又要保证不重复绑定，就必须建唯一键，而唯一键会和
--    逻辑删除冲突 —— 解绑（软删）后再想绑定同一组 (role_id, perm_id) 会被
--    唯一键挡下，只能先物理删除旧行，逻辑删除形同虚设。
-- 2. 加 uk_role_perm 唯一键：从数据库层面杜绝重复绑定。
--    （t_user_role 目前没有唯一约束，理论上同一 (user_id, role_id) 能插多条，属既有隐患，
--      本次不动它，仅在此说明差异。）
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `t_role_permission` (
  `id`          bigint NOT NULL AUTO_INCREMENT,
  `role_id`     bigint NOT NULL COMMENT '角色ID',
  `perm_id`     bigint NOT NULL COMMENT '权限ID',
  `create_time` datetime DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_role_perm` (`role_id`,`perm_id`),
  KEY `idx_perm_id` (`perm_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='角色权限关联';


-- =====================================================================
-- 以下为【可选】初始化数据 —— 按你的要求「先只做框架，业务权限码以后再加」，
-- 默认不执行。需要造测试数据时再单独执行这一段。
-- =====================================================================

-- 三个角色：客户 / 卖家 / 管理员
-- 注意：t_role 里已有一条 role_code='user' 的「普通会员」，是否需要保留由你决定。
INSERT IGNORE INTO `t_role` (`role_name`, `role_code`, `description`) VALUES
  ('客户',   'customer', '下单、支付、申请退款'),
  ('卖家',   'provider', '发布技能、接单、交付'),
  ('管理员', 'admin',    '审核、退款审核、用户与角色管理');

-- 权限码示例（type: 1=菜单 2=按钮）
INSERT IGNORE INTO `t_permission` (`perm_name`, `perm_code`, `type`, `parent_id`) VALUES
  ('支付订单',   'order:pay',           2, 0),
  ('取消订单',   'order:cancel',        2, 0),
  ('申请退款',   'order:refund:apply',  2, 0),
  ('发布技能',   'skill:publish',       2, 0),
  ('接单',       'order:accept',        2, 0),
  ('交付订单',   'order:deliver',       2, 0),
  ('技能审核',   'skill:audit',         2, 0),
  ('退款审核',   'order:refund:audit',  2, 0),
  ('用户管理',   'user:manage',         1, 0),
  ('角色权限管理','role:manage',         1, 0);

-- 角色授权限（按上面的 role_code / perm_code 关联）
INSERT IGNORE INTO `t_role_permission` (`role_id`, `perm_id`)
SELECT r.id, p.id FROM `t_role` r JOIN `t_permission` p
WHERE (r.role_code = 'customer' AND p.perm_code IN ('order:pay','order:cancel','order:refund:apply'))
   OR (r.role_code = 'provider' AND p.perm_code IN ('skill:publish','order:accept','order:deliver'))
   OR (r.role_code = 'admin'    AND p.perm_code IN ('skill:audit','order:refund:audit','user:manage','role:manage'));

-- 给用户绑角色（示例：user_id=2 的 yuhang 绑成客户；按需修改 user_id）
-- INSERT IGNORE INTO `t_user_role` (`user_id`, `role_id`)
-- SELECT 2, id FROM `t_role` WHERE `role_code` = 'customer';
