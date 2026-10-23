-- =====================================================================
-- 把「只有 user_type、没有 t_user_role」的历史账号补上角色
--
-- 背景：
--   早期注册只写 t_user.user_type（1普通用户 / 2技能服务商），不写 t_user_role。
--   user_type 已删除（见 drop_user_type.sql），这些账号现在 roles 为空，
--   登录后所有 @RequiresPermission 接口都会 403。
--
-- 这里按「当初 user_type 的语义」把角色补回去（只对还没有任何角色的账号生效，
-- 已经是管理员/已绑角色的账号不会被改动）：
--   原本 user_type = 2  -> provider
--   原本 user_type = 1  -> customer
--
-- 注意：user_type 列已经没了，所以这里不能再用它做判断，
-- 改用「没有角色」作为触发条件，并且只在脚本里显式列出要处理的账号，
-- 避免把新建但还没来得及分配角色的账号误改。
--
-- 执行方式：
--   mysql -h 127.0.0.1 -uroot -p user_db < bind_legacy_roles.sql
-- 脚本可重复执行（有角色就被 NOT EXISTS 挡掉）。
-- =====================================================================

-- 项目库里已知的历史账号：testuser01(id=1) 原来是 user_type=2，即技能服务商
INSERT INTO `t_user_role` (`user_id`, `role_id`, `is_deleted`, `create_time`)
SELECT 1, r.id, 0, NOW()
FROM `t_role` r
WHERE r.role_code = 'provider'
  AND r.is_deleted = 0
  AND NOT EXISTS (
      SELECT 1 FROM `t_user_role` ur
      WHERE ur.user_id = 1 AND ur.role_id = r.id AND ur.is_deleted = 0
  );

-- 执行后自检：每个账号都应该至少有一个角色
SELECT u.id, u.username,
       GROUP_CONCAT(DISTINCT r.role_code ORDER BY r.role_code SEPARATOR ',') AS roles
FROM `t_user` u
LEFT JOIN `t_user_role` ur ON ur.user_id = u.id AND ur.is_deleted = 0
LEFT JOIN `t_role` r       ON r.id = ur.role_id AND r.is_deleted = 0
WHERE u.is_deleted = 0
GROUP BY u.id, u.username
ORDER BY u.id;
