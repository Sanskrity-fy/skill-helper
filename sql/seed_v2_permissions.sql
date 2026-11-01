-- ============================================================================
-- seed_v2_permissions.sql —— optimize_v2 新增的权限码
--
-- 只有一条：comment:manage（评价管理）。
--
-- 为什么需要单独一个权限码，而不是复用已有的 skill:audit：
--   - skill:audit 的语义是「审核技能内容」，对应运营的内容审核岗；
--   - 评价管理是「对待展示的用户生成内容做合规处置」，
--     通常由另一个岗位/流程负责，两者权限边界不同。
--   复用会让「只想给某人审技能」变成「顺手也能删别人评价」，权限过大。
--
-- 执行前提：user_db 里已有 role_code = 'admin' 的角色（本库 id=4）。
-- 用子查询按 role_code 取 id，不写死 4 —— 不同环境的自增 id 不一定一致。
-- ============================================================================

USE user_db;

-- 1. 新增权限项（uk_perm_code 保证幂等：重复执行不会插两条）
INSERT IGNORE INTO t_permission (perm_name, perm_code, type, parent_id, is_deleted, create_time, update_time)
VALUES ('评价管理', 'comment:manage', 1, 0, 0, NOW(), NOW());

-- 2. 授给管理员角色
--    ON DUPLICATE KEY 依赖 optimize_v2.sql Part 3.1 建的 uk_user_role 之外的
--    这张表的唯一性：t_role_permission 没有唯一键，所以用 NOT EXISTS 手工去重。
INSERT INTO t_role_permission (role_id, perm_id, create_time)
SELECT r.id, p.id, NOW()
FROM t_role r, t_permission p
WHERE r.role_code = 'admin'
  AND p.perm_code = 'comment:manage'
  AND NOT EXISTS (SELECT 1
                  FROM t_role_permission rp
                  WHERE rp.role_id = r.id AND rp.perm_id = p.id);

-- 3. 校验
SELECT r.role_code, p.perm_code
FROM t_role r
         JOIN t_role_permission rp ON rp.role_id = r.id
         JOIN t_permission p ON p.id = rp.perm_id
WHERE p.perm_code = 'comment:manage';
