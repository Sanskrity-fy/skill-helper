-- =====================================================================
-- 技能类目管理权限码
--
-- 用途：skill-service 的 /service/category/** 接口标注了
--       @RequiresPermission("skill:category:manage")，需要 user_db 里有这个权限码，
--       并授权给管理员角色，否则权限真正生效后运营端会 403。
--
-- 执行方式：
--   mysql -h 127.0.0.1 -uroot -p user_db < skill_category_permission.sql
-- 脚本使用 INSERT IGNORE / 条件插入，可重复执行。
-- =====================================================================

-- 1) 权限码字典：type 1=菜单 2=按钮（与现有 rbac.sql 保持一致）
INSERT IGNORE INTO `t_permission` (`perm_name`, `perm_code`, `type`, `parent_id`)
VALUES ('技能类目管理', 'skill:category:manage', 1, 0);

-- 2) 授予管理员角色（t_role_permission 有 uk_role_perm 唯一键，重复执行不会插重）
INSERT IGNORE INTO `t_role_permission` (`role_id`, `perm_id`)
SELECT r.id, p.id
FROM `t_role` r
JOIN `t_permission` p ON p.perm_code = 'skill:category:manage'
WHERE r.role_code = 'admin'
  AND r.is_deleted = 0;
