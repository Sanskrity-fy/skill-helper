-- ============================================================================
-- stat_daily_v3.sql —— 方案 B：t_stat_daily 留在 user_db 当「汇总层」
--
-- 【为什么选方案 B，而不是把统计表拆到各自的库】
--   看板要回答的是「全平台今天怎么样」，需要的指标横跨三个库：
--     用户数 / 服务商数 -> user_db.t_user + t_user_role
--     订单数 / 成交额   -> order_db.t_order + t_order_item
--     技能数 / 上架数   -> skill_db.t_skill_info
--   微服务约定禁止跨库 JOIN，所以只有两条路：
--     方案 A：每个库各自建统计表，看板查 3 次再由前端/网关拼；
--     方案 B：统计表集中放一个库，由定时任务通过 Feign 去各服务取聚合值再写入。
--   选 B 的理由：
--     1) 看板只要「读一张表」就能出全部大数字，前端不用聚合三次，也不会出现
--        「用户数取到了、订单数超时了」这种半残页面；
--     2) 统计口径收敛在一个服务（skill-user）里，改口径只改一处；
--     3) 失败可见：collect_status / fail_reason 直接落库，运营能看出哪一天的哪个库没采到。
--   代价：定时任务依赖 order-service / skill-service 可用。这个代价可以接受 ——
--   统计任务本来就是「晚几分钟出数也行」的离线任务，失败下个周期会补。
--
-- 【为什么改 source_service + 通用指标列，而不是继续堆命名列】
--   同一张表要同时承载三个域，如果每域都加一套自己的列名，表会变成 20+ 列且大半是 NULL。
--   现在用 (source_service, dim_type, dim_id) 做唯一键定位一个统计格子，
--   指标列按域命名但允许为 0 —— 一行只填自己域的那几列，其余默认 0，语义清晰且可查。
--
-- 【为什么旧的 t_stat_daily 直接 DROP 重建】
--   旧表自 optimize_v2 建好之后从未被任何代码写入过（0 行），
--   没有数据可迁移，也没有外部依赖。分区/索引/唯一键都要改，ALTER 比 CREATE 更难读。
--   执行前仍然建议确认一次：SELECT COUNT(*) FROM user_db.t_stat_daily;  期望 0
--
-- 执行顺序：Part 1 -> 2 -> 3 -> 4。Part 5 是调度中心库，单独执行。
-- 回滚见 Part 6。
-- ============================================================================


-- ============================================================================
-- Part 0：执行前备份（在命令行跑，不要放进 sql 文件里执行）
-- ============================================================================
-- mysqldump -uroot -p --single-transaction user_db  > backup_user_db_v3.sql
-- mysqldump -uroot -p --single-transaction order_db > backup_order_db_v3.sql
-- mysqldump -uroot -p --single-transaction skill_db > backup_skill_db_v3.sql


-- ============================================================================
-- Part 1：user_db —— 汇总层统计表
-- ============================================================================
USE user_db;

DROP TABLE IF EXISTS t_stat_daily;

CREATE TABLE t_stat_daily
(
    id              BIGINT        NOT NULL AUTO_INCREMENT,
    stat_date       DATE          NOT NULL COMMENT '统计日期（按天粒度）',
    source_service  VARCHAR(20)   NOT NULL COMMENT '数据来源：USER / ORDER / SKILL',
    dim_type        VARCHAR(20)   NOT NULL DEFAULT 'ALL' COMMENT '统计维度：ALL 全站 / CATEGORY 按类目',
    dim_id          BIGINT        NOT NULL DEFAULT 0 COMMENT '维度id（ALL 时为 0，CATEGORY 时为 category_id）',

    -- ---------------- 用户域：source_service = 'USER' ----------------
    new_user_count       INT           NOT NULL DEFAULT 0 COMMENT '当日新增注册用户数',
    new_provider_count   INT           NOT NULL DEFAULT 0 COMMENT '当日新增服务商数（当日绑定 provider 角色的用户）',
    total_user_count     INT           NOT NULL DEFAULT 0 COMMENT '截至当日累计用户数',
    total_provider_count INT           NOT NULL DEFAULT 0 COMMENT '截至当日累计服务商数',

    -- ---------------- 订单域：source_service = 'ORDER' ----------------
    order_count        INT           NOT NULL DEFAULT 0 COMMENT '当日新建订单数（ALL=父单数；CATEGORY=子单数）',
    paid_order_count   INT           NOT NULL DEFAULT 0 COMMENT '当日支付成功订单数',
    finish_order_count INT           NOT NULL DEFAULT 0 COMMENT '当日确认完成的子单数',
    gmv                DECIMAL(14, 2) NOT NULL DEFAULT 0.00 COMMENT '当日成交金额（已完成子单 subtotal 之和）',
    total_order_count  INT           NOT NULL DEFAULT 0 COMMENT '累计口径：ALL=累计父单数；CATEGORY=该类目累计完成子单数',
    total_gmv          DECIMAL(14, 2) NOT NULL DEFAULT 0.00 COMMENT '累计成交金额（同上口径）',

    -- ---------------- 技能域：source_service = 'SKILL' ----------------
    new_skill_count     INT NOT NULL DEFAULT 0 COMMENT '当日新增技能数（含待审核）',
    on_sale_skill_count INT NOT NULL DEFAULT 0 COMMENT '截至当日已上架技能数（status=1 且类目可用）',
    total_skill_count   INT NOT NULL DEFAULT 0 COMMENT '截至当日累计技能数（未删除）',

    -- ---------------- 采集状态：失败要看得见 ----------------
    collect_status TINYINT      NOT NULL DEFAULT 1 COMMENT '1采集成功 2部分来源失败',
    fail_reason    VARCHAR(500) NULL COMMENT '采集失败原因（哪个服务、什么错）',

    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,

    PRIMARY KEY (id),
    -- 一个统计格子的唯一定位：某天 + 某来源 + 某维度。
    -- 定时任务靠这个唯一键做幂等 upsert，重跑同一天只会覆盖不会翻倍。
    UNIQUE KEY uk_date_source_dim (stat_date, source_service, dim_type, dim_id),
    -- 趋势图：WHERE source_service=? AND dim_type=? AND stat_date BETWEEN ? AND ?
    KEY idx_source_dim_date (source_service, dim_type, dim_id, stat_date),
    KEY idx_date (stat_date)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='日维度统计汇总层（由 XXL-JOB 定时任务跨服务采集写入）';


-- ---------------------------------------------------------------------------
-- 1.2 统计相关权限码
--
-- stat:view   看板查询（运营看板只读）
-- stat:manage 手动重算统计（补数 / 修数），比只读更危险，单独一个码
--
-- 用 NOT EXISTS 手工去重：t_role_permission 上没有 (role_id, perm_id) 唯一键，
-- 直接用 INSERT ... ON DUPLICATE KEY 不会有任何去重效果。
-- ---------------------------------------------------------------------------
INSERT IGNORE INTO t_permission (perm_name, perm_code, type, parent_id, is_deleted, create_time, update_time)
VALUES ('数据看板', 'stat:view', 1, 0, 0, NOW(), NOW()),
       ('统计重算', 'stat:manage', 2, 0, 0, NOW(), NOW());

INSERT INTO t_role_permission (role_id, perm_id, create_time)
SELECT r.id, p.id, NOW()
FROM t_role r, t_permission p
WHERE r.role_code = 'admin'
  AND p.perm_code IN ('stat:view', 'stat:manage')
  AND NOT EXISTS (SELECT 1
                  FROM t_role_permission rp
                  WHERE rp.role_id = r.id AND rp.perm_id = p.id);


-- ============================================================================
-- Part 2：order_db —— 补齐「按时间区间聚合」需要的索引
--
-- 统计 SQL 一律写成 create_time >= ? AND create_time < ?，
-- 绝不写 DATE(create_time) = ? —— 列上套函数会让索引直接失效，这是最典型的全表扫描来源。
-- 下面的索引就是为这几个区间条件准备的。
-- ============================================================================
USE order_db;

ALTER TABLE t_order
    ADD INDEX idx_create_time (create_time),
    ADD INDEX idx_pay_time (pay_time);

ALTER TABLE t_order_item
    ADD INDEX idx_item_create_time (create_time),
    -- 当日完成子单数 / 当日 GMV：fulfill_status 定值 + confirm_time 区间
    ADD INDEX idx_confirm_time (fulfill_status, confirm_time),
    -- 按类目看趋势：类目定值 + 完成态 + 时间区间，三列一次走完
    ADD INDEX idx_category_confirm (category_id, fulfill_status, confirm_time);


-- ============================================================================
-- Part 3：skill_db —— 技能数趋势 / 上架数快照
-- ============================================================================
USE skill_db;

-- t_skill_info 已有 idx_market_time (status, create_time)，
-- 但「今日新增技能数」不按 status 过滤，「上架数」又只按 status 过滤不按时间，
-- 所以补一根纯 create_time 索引给前者用；后者 idx_market_time 最左前缀即可命中。
ALTER TABLE t_skill_info
    ADD INDEX idx_create_time (create_time);


-- ============================================================================
-- Part 4：校验（执行完跑一遍，三条都应返回 >0）
-- ============================================================================
SELECT 'USER' AS src, COUNT(*) AS rows_now FROM user_db.t_stat_daily WHERE source_service = 'USER'
UNION ALL
SELECT 'ORDER', COUNT(*) FROM user_db.t_stat_daily WHERE source_service = 'ORDER'
UNION ALL
SELECT 'SKILL', COUNT(*) FROM user_db.t_stat_daily WHERE source_service = 'SKILL';

SELECT r.role_code, p.perm_code
FROM user_db.t_role r
         JOIN user_db.t_role_permission rp ON rp.role_id = r.id
         JOIN user_db.t_permission p ON p.id = rp.perm_id
WHERE p.perm_code IN ('stat:view', 'stat:manage');


-- ============================================================================
-- Part 5：XXL-JOB 调度中心的库（单独在第 6 节部署时执行）
--
-- 本文件【不】包含 xxl_job 的建表语句。原因：
--   xxl_job 库是调度中心（xxl-job-admin）的私有库，表结构与 xxl-job 版本强绑定，
--   抄一份手写 DDL 到项目里，升级调度中心时会出现「代码用 2.4.2、库结构是 2.4.0」的错配。
--   正确做法：直接用官方发行包里的 tables_xxl_job.sql。
--   获取方式见 scripts/xxl-job-deploy.md。
-- ============================================================================


-- ============================================================================
-- Part 6：回滚（只回滚结构）
-- ============================================================================
-- USE user_db;
--   DROP TABLE IF EXISTS t_stat_daily;
--   DELETE FROM t_role_permission WHERE perm_id IN
--       (SELECT id FROM t_permission WHERE perm_code IN ('stat:view','stat:manage'));
--   DELETE FROM t_permission WHERE perm_code IN ('stat:view','stat:manage');
-- USE order_db;
--   ALTER TABLE t_order DROP INDEX idx_create_time, DROP INDEX idx_pay_time;
--   ALTER TABLE t_order_item
--       DROP INDEX idx_item_create_time,
--       DROP INDEX idx_confirm_time,
--       DROP INDEX idx_category_confirm;
-- USE skill_db;
--   ALTER TABLE t_skill_info DROP INDEX idx_create_time;
