-- ============================================================================
-- xxl_job_seed_skill_helper.sql —— 在调度中心库里注册本项目的「执行器 + 统计任务」
--
-- 前提：xxl_job 库已用官方 doc/db/tables_xxl_job.sql 建好（8 张表）。
-- 本文件只插两条业务数据，全部幂等（NOT EXISTS 判重），重复执行安全。
--
-- 【为什么不手写建表】
--   xxl_job 是调度中心的私有库，表结构与 xxl-job 版本强绑定。
--   手抄 DDL 到项目里，升级调度中心时必然出现「代码 3.4.1、库结构 2.4.0」的错配。
--
-- 【为什么用 SQL 注册而不是在管理后台点一遍】
--   后台点一遍无法进版本库、无法在新机器上复现；
--   而且答辩演示要能说清「这套配置是怎么来的」。
--   管理后台里的「执行器管理 / 任务管理」页面对应的就是下面这两张表，
--   SQL 写入后刷新页面即可看到，和手工点出来的效果完全一致。
-- ============================================================================

USE xxl_job;

-- ---------------------------------------------------------------------------
-- 1. 执行器分组
--    app_name 必须与 skill-user 的 xxl.job.executor.appname 完全一致，
--    否则执行器注册上来了也会落到别的分组里，界面上看起来像「没上线」。
--    address_type = 0 表示自动注册（执行器每 30 秒上报一次，地址自动回填）。
-- ---------------------------------------------------------------------------
INSERT INTO xxl_job_group (app_name, title, address_type, address_list, update_time)
SELECT 'skill-helper-stat-executor', '技能交易统计执行器', 0, NULL, NOW()
WHERE NOT EXISTS (SELECT 1 FROM xxl_job_group WHERE app_name = 'skill-helper-stat-executor');


-- ---------------------------------------------------------------------------
-- 2. 日统计采集任务
--
--   schedule_type  = CRON           Cron 表达式
--   schedule_conf  = 0 0 1 * * ?    每天凌晨 1 点跑一次（统计的是「昨天」）
--   misfire_strategy = DO_NOTHING   错过就跳过，不要补跑历史（补数用任务参数或 REST 接口）
--   executor_handler = statDailyCollectHandler  必须与 @XxlJob("...") 里的名字一字不差
--   executor_param   = 空           空 = 统计昨天；详见 StatDailyJob 类注释的三种写法
--   executor_block_strategy = DISCARD_LATER  上一轮没跑完就丢弃本轮，避免重复 upsert 抢锁
--   glue_type        = BEAN         任务逻辑在代码里，跟着版本走（GLUE 模式无法追溯线上是哪版）
--   trigger_status   = 1            直接启用；先设 0 等执行器上线后再启动也可以
--
--   trigger_last_time / trigger_next_time 留 0：
--   调度中心每一轮都会重算 next_time（条件是 next_time <= now + 5s），
--   填 0 能让它立刻被纳入调度，不用等手工在界面上点一次「启动」。
-- ---------------------------------------------------------------------------
INSERT INTO xxl_job_info
    (job_group, job_desc, add_time, update_time, author, alarm_email,
     schedule_type, schedule_conf, misfire_strategy, executor_route_strategy, executor_handler,
     executor_param, executor_block_strategy, executor_timeout, executor_fail_retry_count,
     glue_type, glue_source, glue_remark, glue_updatetime, child_jobid,
     trigger_status, trigger_last_time, trigger_next_time)
SELECT g.id, '日维度统计采集', NOW(), NOW(), 'FY', '',
       'CRON', '0 0 1 * * ?', 'DO_NOTHING', 'FIRST', 'statDailyCollectHandler',
       '', 'DISCARD_LATER', 0, 0,
       'BEAN', NULL, NULL, NOW(), NULL,
       1, 0, 0
FROM xxl_job_group g
WHERE g.app_name = 'skill-helper-stat-executor'
  AND NOT EXISTS (SELECT 1 FROM xxl_job_info WHERE executor_handler = 'statDailyCollectHandler');


-- ---------------------------------------------------------------------------
-- 3. 校验
-- ---------------------------------------------------------------------------
SELECT g.id AS group_id, g.app_name, g.address_list,
       i.id AS job_id, i.job_desc, i.schedule_conf, i.executor_handler, i.trigger_status
FROM xxl_job_group g
         LEFT JOIN xxl_job_info i ON i.job_group = g.id
WHERE g.app_name = 'skill-helper-stat-executor';
