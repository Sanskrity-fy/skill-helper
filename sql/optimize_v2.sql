-- ============================================================================
-- optimize_v2.sql —— 三大核心模块（需求方交易 / 服务商接单 / 平台运营）的库表落地
--
-- 设计要点（改之前先读一遍，否则不知道为什么这么写）：
--
--  1. 【排序依据落库】市场列表要按价格 / 销量 / 评分排序并分页。
--     如果销量和评分靠 JOIN t_skill_comment 现算 AVG/COUNT，SQL 必须先全量聚合
--     再排序再 LIMIT，索引彻底失效。所以把 sales_count / rating_avg / rating_count
--     / favorite_count 冗余成列，一个复合索引就能吃掉「过滤 + 排序 + 分页」。
--
--  2. 【类目快照进订单明细】类目在 skill_db、订单在 order_db，跨库无法 JOIN；
--     且类目改名/禁用后历史统计会漂移。下单时把 category_id + category_name
--     快照到 t_order_item，「按类目看趋势」就退化成同库单表 SUM。
--
--  3. 【评价粒度是子单不是订单】t_order 已经改成一单多卖家（卖家下沉到
--     t_order_item.seller_user_id）。如果评价唯一键只有 order_id，
--     一个订单里 A、B 两个卖家只有一个人能评价。所以唯一键是
--     (order_id, seller_user_id)，既满足「同一订单仅可评价一次」，
--     又不会让第二个卖家评不了。
--
--  4. 【屏蔽 ≠ 删除】需求要求「删除须填写理由并保留原始记录」。
--     所以评价用 status(0待审/1正常/2已屏蔽) 表达屏蔽，is_deleted 留给真删除。
--     status=2 的评价不进列表、不计入评分，但管理员仍能看到原文。
--
--  5. 【收藏物理删除】收藏没有历史价值，且逻辑删除会和唯一键打架
--     （收藏→取消→再收藏→再取消 时，第二条 is_deleted=1 的记录会与第一条冲突）。
--     所以 t_skill_favorite 没有 is_deleted，取消收藏就是 DELETE。
--
--  6. 【会话唯一键不含 skill_id】买家咨询同一服务商的 3 个技能，
--     如果 uk 带 skill_id 就会分裂成 3 个互不相干的会话。
--     skill_id 记在会话上表示「首次从哪个技能发起」，不参与唯一性。
--
--  7. 【未读数冗余在会话表】侧边栏红点要高频读，不能每次 COUNT(*) 扫消息表。
--     会话表上冗余 buyer_unread / seller_unread，消息表的 (to_user_id, is_read)
--     索引只作为每日对账兜底。
--
-- 执行顺序：Part 1 → 2 → 3 → 4。Part 4 是可选优化，失败不影响主流程。
-- 回滚见文末 Part 5（只回滚结构，不保证数据）。
-- ============================================================================


-- ============================================================================
-- Part 0：执行前备份（在命令行跑，不要放进 sql 文件里执行）
-- ============================================================================
-- mysqldump -uroot -p --single-transaction --routines \
--     user_db  > backup_user_db_v2.sql
-- mysqldump -uroot -p --single-transaction --routines \
--     skill_db > backup_skill_db_v2.sql
-- mysqldump -uroot -p --single-transaction --routines \
--     order_db > backup_order_db_v2.sql
-- mysqldump -uroot -p --single-transaction --routines \
--     pay_db   > backup_pay_db_v2.sql


-- ============================================================================
-- Part 1：skill_db —— 技能域
-- ============================================================================

USE skill_db;

-- ---------------------------------------------------------------------------
-- 1.1 t_skill_info：状态机从 3 态扩到 4 态 + 排序依据冗余列
--
-- 状态含义变化：原 1 表示「上架」，现在 1 表示「审核通过(上架)」，
-- 新增 3 = 审核驳回。驳回必须带理由，卖家才能知道改什么。
-- ---------------------------------------------------------------------------
ALTER TABLE t_skill_info
    MODIFY COLUMN status TINYINT NOT NULL DEFAULT 0
        COMMENT '0待审核 1审核通过(上架) 2已下架 3审核驳回',

    -- 审核痕迹：驳回理由 + 谁审的 + 什么时候审的（需求「审核过程可追溯」）
    ADD COLUMN reject_reason    VARCHAR(500)  NULL COMMENT '驳回理由（status=3 必填）' AFTER status,
    ADD COLUMN audit_time       DATETIME      NULL COMMENT '最近一次审核时间'          AFTER reject_reason,
    ADD COLUMN audit_user_id    BIGINT        NULL COMMENT '审核人（管理员用户id）'    AFTER audit_time,

    -- 需求②：发布时要填「交付内容 / 交付标准 / 交付周期」
    ADD COLUMN deliver_content  VARCHAR(1000) NULL COMMENT '交付内容'                 AFTER cover_img,
    ADD COLUMN deliver_standard VARCHAR(500)  NULL COMMENT '交付标准'                 AFTER deliver_content,
    ADD COLUMN deliver_cycle    INT           NULL COMMENT '交付周期(天)'             AFTER deliver_standard,

    -- 冗余计数：市场排序与卡片展示都靠它们，不能现算
    ADD COLUMN sales_count      INT           NOT NULL DEFAULT 0     COMMENT '成交笔数'   AFTER deliver_cycle,
    ADD COLUMN rating_avg       DECIMAL(3,2)  NOT NULL DEFAULT 0.00  COMMENT '综合评分'   AFTER sales_count,
    ADD COLUMN rating_count     INT           NOT NULL DEFAULT 0     COMMENT '评价条数'   AFTER rating_avg,
    ADD COLUMN favorite_count   INT           NOT NULL DEFAULT 0     COMMENT '收藏数'     AFTER rating_count,
    ADD COLUMN comment_count    INT           NOT NULL DEFAULT 0     COMMENT '展示中评价数' AFTER favorite_count;

-- 索引重排：单列索引全部被复合索引的最左前缀覆盖，留着只是白白增加写放大。
-- 市场查询是「status=1 [+ category_id] ORDER BY <sort>」，所以排序键必须进索引。
ALTER TABLE t_skill_info
    DROP INDEX idx_status,
    DROP INDEX idx_category,
    DROP INDEX idx_user_id,
    ADD INDEX idx_market_cat   (status, category_id, price),      -- 类目筛选 + 价格排序
    ADD INDEX idx_market_time  (status, create_time),             -- 默认排序（最新）
    ADD INDEX idx_market_sales (status, sales_count),             -- 按销量排序
    ADD INDEX idx_market_rate  (status, rating_avg),              -- 按评分排序
    ADD INDEX idx_seller_list  (user_id, status, create_time);    -- 卖家「我的技能」


-- ---------------------------------------------------------------------------
-- 1.2 t_skill_comment：改造为「子单粒度评价 + 可屏蔽 + 可回复」
--
-- 前置条件：本表当前为空（改造前 0 行）。若已有数据，执行前必须先人工去重，
-- 否则 uk_order_seller 建不上（seller_user_id 新增后默认同值会撞键）。
-- ---------------------------------------------------------------------------
ALTER TABLE t_skill_comment
    -- 被评价的服务商：一单多卖家时唯一键必须带上它，否则第二个卖家评不了
    ADD COLUMN seller_user_id  BIGINT        NOT NULL COMMENT '被评价服务商id' AFTER skill_id,
    ADD COLUMN sub_order_no    VARCHAR(64)   NULL     COMMENT '所属子单号'     AFTER seller_user_id,
    ADD COLUMN order_no        VARCHAR(64)   NULL     COMMENT '订单号（冗余，列表直接展示）' AFTER sub_order_no,

    -- 管理端屏蔽：用状态位而不是 is_deleted，满足「保留原始记录」
    ADD COLUMN status          TINYINT       NOT NULL DEFAULT 1
        COMMENT '0待审核 1正常展示 2已屏蔽' AFTER score,
    ADD COLUMN hide_reason     VARCHAR(500)  NULL COMMENT '屏蔽理由（status=2 必填）' AFTER comment_content,
    ADD COLUMN hide_by         BIGINT        NULL COMMENT '屏蔽操作人'                 AFTER hide_reason,
    ADD COLUMN hide_time       DATETIME      NULL COMMENT '屏蔽时间'                   AFTER hide_by,

    -- 服务商回复（需求「服务商回复等消息」）
    ADD COLUMN reply_content   VARCHAR(1000) NULL COMMENT '服务商回复内容' AFTER hide_time,
    ADD COLUMN reply_time      DATETIME      NULL COMMENT '回复时间'       AFTER reply_content,

    ADD COLUMN is_anonymous    TINYINT       NOT NULL DEFAULT 0 COMMENT '0实名 1匿名' AFTER reply_time,
    ADD COLUMN update_time     DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP
        ON UPDATE CURRENT_TIMESTAMP AFTER create_time,

    -- 幂等的关键：靠唯一索引兜住并发，而不是「先 select 再 insert」
    ADD UNIQUE KEY uk_order_seller (order_id, seller_user_id),
    ADD INDEX idx_skill_show  (skill_id, status, create_time),        -- 技能详情页评价列表
    ADD INDEX idx_seller_show (seller_user_id, status, create_time),  -- 服务商主页评价
    ADD INDEX idx_admin_show  (status, create_time);                  -- 管理端评价审核列表


-- ---------------------------------------------------------------------------
-- 1.3 t_skill_favorite：收藏（无 is_deleted，取消收藏 = 物理 DELETE）
-- ---------------------------------------------------------------------------
CREATE TABLE t_skill_favorite (
    id          BIGINT   NOT NULL AUTO_INCREMENT,
    user_id     BIGINT   NOT NULL COMMENT '收藏人',
    skill_id    BIGINT   NOT NULL COMMENT '被收藏技能',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_user_skill (user_id, skill_id),   -- 同一人同一技能只能有一条
    KEY idx_user_time (user_id, create_time DESC),  -- 「我的收藏」按时间倒序
    KEY idx_skill (skill_id)                        -- 反向查某技能被谁收藏
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='技能收藏（取消收藏为物理删除）';


-- ---------------------------------------------------------------------------
-- 1.4 t_seller_stat：服务商统计（评价、订单同库同事务更新，避免跨库写）
--     一次建表同时服务三个需求：服务商综合评分、收益统计、管理端看板
-- ---------------------------------------------------------------------------
CREATE TABLE t_seller_stat (
    seller_user_id BIGINT        NOT NULL,
    rating_avg     DECIMAL(3, 2) NOT NULL DEFAULT 0.00 COMMENT '综合评分',
    rating_count   INT           NOT NULL DEFAULT 0     COMMENT '有效评价条数',
    order_count    INT           NOT NULL DEFAULT 0     COMMENT '累计订单(子单)数',
    finish_count   INT           NOT NULL DEFAULT 0     COMMENT '已完成子单数',
    finish_rate    DECIMAL(5, 2) NOT NULL DEFAULT 0.00  COMMENT '完成率(%)',
    income_total   DECIMAL(14, 2) NOT NULL DEFAULT 0.00 COMMENT '累计收益',
    update_time    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP
        ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (seller_user_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='服务商统计（评分/订单/收益）';


-- ---------------------------------------------------------------------------
-- 1.5 t_skill_audit_log：技能审核流水（提交/通过/驳回/上下架全过程可追溯）
-- ---------------------------------------------------------------------------
CREATE TABLE t_skill_audit_log (
    id            BIGINT      NOT NULL AUTO_INCREMENT,
    skill_id      BIGINT      NOT NULL,
    action        VARCHAR(20) NOT NULL
        COMMENT 'SUBMIT/APPROVE/REJECT/OFFLINE/ONLINE/RESUBMIT',
    before_status TINYINT     NULL,
    after_status  TINYINT     NOT NULL,
    reason        VARCHAR(500) NULL COMMENT '驳回/下架理由',
    operator_id   BIGINT      NULL COMMENT '操作人id（卖家提交时是卖家自己）',
    operator_name VARCHAR(50) NULL,
    create_time   DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_skill_time (skill_id, create_time),
    KEY idx_action_time (action, create_time)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='技能审核流水';


-- ---------------------------------------------------------------------------
-- 1.6 t_consult_session：咨询会话
--     会话列表页只查这张表，永不扫消息表
-- ---------------------------------------------------------------------------
CREATE TABLE t_consult_session (
    id               BIGINT       NOT NULL AUTO_INCREMENT,
    buyer_user_id    BIGINT       NOT NULL COMMENT '需求方',
    seller_user_id   BIGINT       NOT NULL COMMENT '服务商',
    skill_id         BIGINT       NOT NULL DEFAULT 0
        COMMENT '首次咨询来源技能（0=店铺级）；不参与唯一键',
    last_msg_id      BIGINT       NOT NULL DEFAULT 0,
    last_msg_preview VARCHAR(200) NULL COMMENT '最后一条消息摘要',
    last_msg_time    DATETIME     NULL,
    buyer_unread     INT          NOT NULL DEFAULT 0 COMMENT '需求方未读数（冗余）',
    seller_unread    INT          NOT NULL DEFAULT 0 COMMENT '服务商未读数（冗余）',
    status           TINYINT      NOT NULL DEFAULT 1 COMMENT '1进行中 2已关闭',
    create_time      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP
        ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    -- 一对用户只允许一个会话：买家问 3 个技能也是一个对话，否则服务商侧会看到 3 个断片
    UNIQUE KEY uk_session (buyer_user_id, seller_user_id),
    KEY idx_buyer_time (buyer_user_id, last_msg_time),
    KEY idx_seller_time (seller_user_id, last_msg_time)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='咨询会话';


-- ---------------------------------------------------------------------------
-- 1.7 t_consult_message：咨询消息
--     分页用游标(id)而不是 offset：消息列表持续增长，offset 翻页会重复/漏
-- ---------------------------------------------------------------------------
CREATE TABLE t_consult_message (
    id            BIGINT        NOT NULL AUTO_INCREMENT,
    session_id    BIGINT        NOT NULL,
    from_user_id  BIGINT        NOT NULL,
    to_user_id    BIGINT        NOT NULL,
    content_type  TINYINT       NOT NULL DEFAULT 1 COMMENT '1文本 2图片',
    content       VARCHAR(2000) NOT NULL,
    skill_id      BIGINT        NULL COMMENT '本条消息引用的技能（技能卡片上下文）',
    is_read       TINYINT       NOT NULL DEFAULT 0,
    read_time     DATETIME      NULL,
    risk_flag     TINYINT       NOT NULL DEFAULT 0
        COMMENT '1=命中站外联系方式风控（内容已脱敏，仅标记留痕）',
    client_msg_id VARCHAR(64)   NULL COMMENT '前端生成的幂等id，重发不重复落库',
    is_deleted    TINYINT       NOT NULL DEFAULT 0,
    create_time   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_client (session_id, client_msg_id),
    KEY idx_session_cursor (session_id, id),   -- 游标分页，永远不回表排序
    KEY idx_to_unread (to_user_id, is_read)    -- 未读数对账兜底
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='咨询消息';


-- ============================================================================
-- Part 2：order_db —— 订单域
-- ============================================================================

USE order_db;

-- ---------------------------------------------------------------------------
-- 2.1 t_order：清理废弃列 + 按「买家/状态/时间」重建索引
--
-- seller_user_id 在「一单多卖家」改造后已经下沉到 t_order_item，
-- 代码里再无读取（只有注释提到）。留着它 + idx_seller 的唯一效果是误导后来的 SQL。
-- ---------------------------------------------------------------------------
ALTER TABLE t_order
    DROP INDEX idx_seller,        -- 必须先删索引才能删列
    DROP COLUMN seller_user_id;

ALTER TABLE t_order
    DROP INDEX idx_buyer,
    DROP INDEX idx_status,
    ADD INDEX idx_buyer_status_time (buyer_user_id, order_status, create_time), -- 买家订单中心
    ADD INDEX idx_status_time (order_status, create_time),                      -- 管理端状态分布
    ADD INDEX idx_finish_time (finish_time);                                    -- 成交统计

-- ---------------------------------------------------------------------------
-- 2.2 t_order_item：补时间戳 + 类目快照
--
-- update_time 缺失是个真缺口：需求要「监控长期未完成的异常订单」，
-- 判定条件是「还有推进空间 且 很久没动过」。没有 update_time 只能拿 create_time 算，
-- 会把刚下的单误判成超时。
-- ---------------------------------------------------------------------------
ALTER TABLE t_order_item
    ADD COLUMN accept_time   DATETIME     NULL COMMENT '卖家接单时间'   AFTER fulfill_status,
    ADD COLUMN deliver_time  DATETIME     NULL COMMENT '卖家交付时间'   AFTER accept_time,
    ADD COLUMN confirm_time  DATETIME     NULL COMMENT '买家确认收货时间' AFTER deliver_time,
    ADD COLUMN reject_reason VARCHAR(500) NULL COMMENT '卖家无法承接的原因' AFTER confirm_time,
    -- 类目快照：跨库无法 JOIN，且类目改名/禁用后历史统计会漂移
    ADD COLUMN category_id   BIGINT       NULL COMMENT '下单时类目id快照'  AFTER skill_id,
    ADD COLUMN category_name VARCHAR(100) NULL COMMENT '下单时类目名快照'  AFTER category_id,
    ADD COLUMN update_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP
        ON UPDATE CURRENT_TIMESTAMP AFTER create_time;

-- idx_order 与 idx_order_id 完全等价，纯写放大，删掉一个
ALTER TABLE t_order_item
    DROP INDEX idx_order,
    ADD INDEX idx_seller_time  (seller_user_id, create_time),   -- 卖家订单列表按时间排序
    ADD INDEX idx_fulfill_time (fulfill_status, update_time),   -- 长期未接单/未完成扫描
    ADD INDEX idx_skill        (skill_id, fulfill_status);      -- 销量统计

ALTER TABLE t_order_log
    ADD INDEX idx_order_time  (order_id, create_time),
    ADD INDEX idx_create_time (create_time);


-- ============================================================================
-- Part 3：user_db —— 用户域（含站内消息、公告、操作日志、服务商资料）
-- ============================================================================

USE user_db;

-- ---------------------------------------------------------------------------
-- 3.1 t_user：邮箱注册 + 昵称
--
-- uk_phone / uk_email 都允许 NULL 多行（MySQL 唯一索引对 NULL 不生效），
-- 所以「手机号注册」和「邮箱注册」的用户能天然共存，不需要额外处理。
-- ---------------------------------------------------------------------------
ALTER TABLE t_user
    ADD COLUMN email           VARCHAR(100) NULL COMMENT '邮箱（注册/登录备用）' AFTER phone,
    ADD COLUMN nickname        VARCHAR(50)  NULL COMMENT '昵称（评价/咨询展示用）' AFTER real_name,
    ADD COLUMN last_login_time DATETIME     NULL COMMENT '最后登录时间' AFTER nickname,
    ADD UNIQUE KEY uk_email (email);

-- 同一用户同一角色只能绑一次（原表只有非唯一索引，重复绑定会多出权限项的重复计算）
ALTER TABLE t_user_role
    ADD UNIQUE KEY uk_user_role (user_id, role_id);


-- ---------------------------------------------------------------------------
-- 3.2 t_message：站内消息
--
-- 放 user_db 由 skill-user 统一负责落库，原因：
--   - 消息生产者横跨 4 个服务（订单状态、技能审核、咨询、超时提醒），消费者都是用户；
--   - 集中在用户域写，避免 4 个库各存一份、前端聚合查 4 次；
--   - /user/** 网关已配好路由，消息接口无需改网关。
-- ---------------------------------------------------------------------------
CREATE TABLE t_message (
    id          BIGINT        NOT NULL AUTO_INCREMENT,
    user_id     BIGINT        NOT NULL COMMENT '接收人',
    msg_type    VARCHAR(30)   NOT NULL
        COMMENT 'ORDER_STATUS/ORDER_NEW/SKILL_AUDIT/CONSULT/COMMENT/ORDER_TIMEOUT/SYSTEM',
    title       VARCHAR(200)  NOT NULL,
    content     VARCHAR(1000) NULL,
    biz_type    VARCHAR(30)   NULL COMMENT 'ORDER/SKILL/CONSULT/COMMENT/NOTICE',
    biz_id      VARCHAR(64)   NULL COMMENT '跳转用业务主键（订单号 / skillId / 会话id）',
    is_read     TINYINT       NOT NULL DEFAULT 0,
    read_time   DATETIME      NULL,
    is_deleted  TINYINT       NOT NULL DEFAULT 0,
    create_time DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_user_unread (user_id, is_read, create_time),  -- 未读列表 / 未读数
    KEY idx_user_time (user_id, create_time)              -- 全部消息列表
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='站内消息';


-- ---------------------------------------------------------------------------
-- 3.3 t_notice：系统公告（需求「公告的发布、编辑与下线」）
-- ---------------------------------------------------------------------------
CREATE TABLE t_notice (
    id           BIGINT       NOT NULL AUTO_INCREMENT,
    title        VARCHAR(200) NOT NULL,
    content      TEXT         NOT NULL,
    status       TINYINT      NOT NULL DEFAULT 0 COMMENT '0草稿 1已发布 2已下线',
    publish_time DATETIME     NULL,
    offline_time DATETIME     NULL,
    operator_id  BIGINT       NULL,
    is_deleted   TINYINT      NOT NULL DEFAULT 0,
    create_time  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_status_time (status, publish_time)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='系统公告';


-- ---------------------------------------------------------------------------
-- 3.4 t_operation_log：管理端操作日志（需求「并记录操作日志」）
-- ---------------------------------------------------------------------------
CREATE TABLE t_operation_log (
    id            BIGINT        NOT NULL AUTO_INCREMENT,
    operator_id   BIGINT        NOT NULL,
    operator_name VARCHAR(50)   NULL,
    module        VARCHAR(30)   NOT NULL
        COMMENT 'USER/CATEGORY/SKILL/ORDER/COMMENT/NOTICE',
    action        VARCHAR(50)   NOT NULL
        COMMENT 'DISABLE_USER/ENABLE_USER/REJECT_SKILL/HIDE_COMMENT/...',
    target_type   VARCHAR(30)   NULL,
    target_id     VARCHAR(64)   NULL,
    detail        VARCHAR(2000) NULL COMMENT '变更关键字段，建议存 JSON',
    ip            VARCHAR(64)   NULL,
    create_time   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_operator_time (operator_id, create_time),
    KEY idx_module_time (module, create_time)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='后台操作日志';


-- ---------------------------------------------------------------------------
-- 3.5 t_provider_profile / t_provider_case：服务商资料与服务案例
--     联系方式只落库不回显明文，展示层一律脱敏（需求「避免站外交易」）
-- ---------------------------------------------------------------------------
CREATE TABLE t_provider_profile (
    id             BIGINT        NOT NULL AUTO_INCREMENT,
    user_id        BIGINT        NOT NULL,
    provider_name  VARCHAR(100)  NOT NULL COMMENT '个人名/工作室名',
    provider_type  TINYINT       NOT NULL DEFAULT 1 COMMENT '1个人 2工作室',
    intro          VARCHAR(1000) NULL COMMENT '简介',
    good_at        VARCHAR(500)  NULL COMMENT '擅长领域',
    contact_phone  VARCHAR(20)   NULL,
    contact_wechat VARCHAR(50)   NULL,
    audit_status   TINYINT       NOT NULL DEFAULT 0 COMMENT '0待审 1通过 2驳回',
    is_deleted     TINYINT       NOT NULL DEFAULT 0,
    create_time    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_user (user_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='服务商资料';

CREATE TABLE t_provider_case (
    id          BIGINT        NOT NULL AUTO_INCREMENT,
    user_id     BIGINT        NOT NULL,
    title       VARCHAR(200)  NOT NULL,
    cover_img   VARCHAR(255)  NULL,
    description VARCHAR(1000) NULL,
    sort        INT           NOT NULL DEFAULT 0,
    is_deleted  TINYINT       NOT NULL DEFAULT 0,
    create_time DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_user (user_id, sort)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='服务商案例';


-- ---------------------------------------------------------------------------
-- 3.6 t_stat_daily：日维度预聚合（看板趋势图）
--     每天定时任务重算一次；查询趋势时只扫这一张表，不碰业务表
-- ---------------------------------------------------------------------------
CREATE TABLE t_stat_daily (
    id                BIGINT        NOT NULL AUTO_INCREMENT,
    stat_date         DATE          NOT NULL,
    dim_type          VARCHAR(20)   NOT NULL COMMENT 'ALL/CATEGORY/SELLER',
    dim_id            BIGINT        NOT NULL DEFAULT 0,
    new_user_count    INT           NOT NULL DEFAULT 0,
    order_count       INT           NOT NULL DEFAULT 0,
    paid_order_count  INT           NOT NULL DEFAULT 0,
    finish_order_count INT          NOT NULL DEFAULT 0,
    gmv               DECIMAL(14, 2) NOT NULL DEFAULT 0.00 COMMENT '成交金额',
    create_time       DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time       DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_date_dim (stat_date, dim_type, dim_id),
    KEY idx_dim_date (dim_type, dim_id, stat_date)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='日维度统计（定时任务写入）';


-- ============================================================================
-- Part 4（可选）：中文全文检索
--
-- 现在的市场搜索是 skill_title LIKE '%关键词%'，前置通配符让索引完全失效。
-- MySQL 8 内置 ngram 分词可以救回来，但有两个前提：
--   1) ngram 是以 n 元组切分，默认 ngram_token_size=2，单字搜索搜不到；
--      要支持单字必须改 my.ini 的 ngram_token_size=1 并重启 MySQL。
--   2) 它和 status=1 组合时优化器不一定选全文索引，
--      所以业务代码里把「关键词搜索」和「类目/排序」写成两个分支更稳。
--
-- 如果这里执行报错（老版本 / 不支持 ngram），跳过即可，不影响 Part 1~3。
-- ============================================================================
-- ALTER TABLE skill_db.t_skill_info
--     ADD FULLTEXT INDEX ft_skill (skill_title, skill_desc) WITH PARSER ngram;


-- ============================================================================
-- Part 5：结构回滚（仅在需要撤销时执行，不保证数据可恢复）
-- ============================================================================
-- DROP TABLE IF EXISTS skill_db.t_consult_message;
-- DROP TABLE IF EXISTS skill_db.t_consult_session;
-- DROP TABLE IF EXISTS skill_db.t_skill_audit_log;
-- DROP TABLE IF EXISTS skill_db.t_seller_stat;
-- DROP TABLE IF EXISTS skill_db.t_skill_favorite;
-- ALTER TABLE skill_db.t_skill_comment
--     DROP INDEX uk_order_seller, DROP INDEX idx_skill_show,
--     DROP INDEX idx_seller_show, DROP INDEX idx_admin_show,
--     DROP COLUMN seller_user_id, DROP COLUMN sub_order_no, DROP COLUMN order_no,
--     DROP COLUMN status, DROP COLUMN hide_reason, DROP COLUMN hide_by,
--     DROP COLUMN hide_time, DROP COLUMN reply_content, DROP COLUMN reply_time,
--     DROP COLUMN is_anonymous, DROP COLUMN update_time;
-- ALTER TABLE skill_db.t_skill_info
--     DROP COLUMN reject_reason, DROP COLUMN audit_time, DROP COLUMN audit_user_id,
--     DROP COLUMN deliver_content, DROP COLUMN deliver_standard, DROP COLUMN deliver_cycle,
--     DROP COLUMN sales_count, DROP COLUMN rating_avg, DROP COLUMN rating_count,
--     DROP COLUMN favorite_count, DROP COLUMN comment_count
--     MODIFY COLUMN status TINYINT DEFAULT 0 COMMENT '0待审核 1上架 2下架';
-- DROP TABLE IF EXISTS user_db.t_stat_daily;
-- DROP TABLE IF EXISTS user_db.t_provider_case;
-- DROP TABLE IF EXISTS user_db.t_provider_profile;
-- DROP TABLE IF EXISTS user_db.t_operation_log;
-- DROP TABLE IF EXISTS user_db.t_notice;
-- DROP TABLE IF EXISTS user_db.t_message;
