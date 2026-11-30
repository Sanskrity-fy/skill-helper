/* =====================================================================================
 * RAG 智能问答模块 建库建表脚本（rag_db）
 * -------------------------------------------------------------------------------------
 * 为什么单独一个库：
 *   本项目「一个微服务一个库」是硬约定（user_db / skill_db / order_db / pay_db）。
 *   RAG 的会话、消息、知识切片跟交易数据没有任何关联查询，混进 user_db 只会让
 *   skill-rag 有机会读到用户密码哈希这类它根本不该碰的数据。单独 rag_db 之后，
 *   skill-rag 的数据权限边界等于库边界，审查起来一目了然。
 *
 * 为什么向量存 MySQL 而不是 Milvus / pgvector / Redis Stack：
 *   1) 环境成本：答辩机器上只需要已有的 MySQL 8.0，不用再装一套向量库；
 *   2) 数据量：本项目知识库是 8 份业务文档，切完约 300~500 个片段。
 *      500 × 1024 维 float32 ≈ 2MB，全量装进内存做暴力余弦相似度是毫秒级，
 *      上专业向量库属于用高射炮打蚊子，还会多一个「装不上就演示不了」的失败点；
 *   3) MySQL 8.0 没有原生 VECTOR 类型和向量索引（那是 MySQL 9 才有的），
 *      所以这里用 LONGBLOB 存 float32 小端字节串，由应用层负责编解码和相似度计算。
 *      将来数据量真的涨了，只要换掉 MySqlEmbeddingStore 一个类即可，表结构不用动。
 *
 * 幂等性：本脚本全部 IF NOT EXISTS / ON DUPLICATE KEY UPDATE，可以重复执行。
 * ===================================================================================== */

CREATE DATABASE IF NOT EXISTS `rag_db`
    DEFAULT CHARACTER SET utf8mb4
    COLLATE utf8mb4_general_ci;

USE `rag_db`;


/* =====================================================================================
 * 1. 角色系统提示词表
 * -------------------------------------------------------------------------------------
 * 需求是「系统提示词分 3 个角色，角色不一样提示词不一样」。
 *
 * 为什么把提示词放进数据库而不是写死在 Java 常量里：
 *   提示词的调优是高频动作（改一句话效果就差很多），如果写死在代码里，
 *   每调一次都要改代码 + 重启服务；放数据库里，管理员改完下一次提问立即生效。
 *
 * 但数据库里也不能凭空长出来，所以：
 *   建表后由 sql 只插入 role_code 和 prompt_source 两个字段（system_prompt 留空），
 *   真正的提示词正文放在 classpath:prompts/{role}.txt，
 *   服务启动时 RagBootstrapRunner 发现 system_prompt 为空就从文件里灌进去。
 *   这样「提示词可读可 diff 可版本管理」和「运行时可改」两个诉求都满足，
 *   而且不会出现 SQL 和 txt 两份正文各说各话的问题。
 * ===================================================================================== */
CREATE TABLE IF NOT EXISTS `t_ai_role_prompt` (
    `id`              BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `role_code`       VARCHAR(32)  NOT NULL COMMENT '角色码：customer / provider / admin，与 t_role.role_code 保持一致',
    `role_name`       VARCHAR(32)  NOT NULL COMMENT '角色展示名，仅用于后台列表',
    `system_prompt`   MEDIUMTEXT   NULL COMMENT '系统提示词正文；为空时启动由 prompts/{role}.txt 灌入',
    `prompt_source`   VARCHAR(128) NOT NULL DEFAULT '' COMMENT '提示词种子文件位置，仅作追溯用',
    `welcome_msg`     VARCHAR(500) NOT NULL DEFAULT '' COMMENT '打开对话面板时的欢迎语，按角色不一样',
    `quick_questions` VARCHAR(1000) NOT NULL DEFAULT '' COMMENT '推荐问题，多个用 | 分隔，前端渲染成快捷按钮',
    `temperature`     DECIMAL(3,2) NULL COMMENT '留空则用 yml 全局默认；各角色可通过它调风格（客服要稳、运营要发散）',
    `max_tokens`      INT          NULL COMMENT '单次回答长度上限，留空用全局默认',
    `retrieve_top_k`  INT          NULL COMMENT '检索片段条数，留空用全局默认',
    `min_score`       DECIMAL(4,3) NULL COMMENT '相似度阈值，留空用全局默认。管理员角色可放宽以看到更多依据',
    `status`          TINYINT      NOT NULL DEFAULT 1 COMMENT '1 启用 / 0 停用',
    `is_deleted`      TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除：0 未删除 / 1 已删除',
    `create_time`     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `update_time`     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_role_code` (`role_code`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='AI 问答角色系统提示词（3 个角色三套提示词）';


/* =====================================================================================
 * 2. 违规词表
 * -------------------------------------------------------------------------------------
 * 需求是「设置一些违规词」。这里做成可维护的词库而不是代码里的 Set，原因同上：
 * 违规词是运营资产，会随着平台被滥用的情况不断增补，不该需要发版。
 *
 * action 为什么分两档：
 *   1 = 拦截：整条提问直接拒答，不消耗大模型 token。用于「违法违禁」类，
 *       既省钱又避免模型在诱导下真的给出一段违规内容（模型侧也有防护，但不能只靠它）。
 *   2 = 记录并放行：只在消息上打标 + 命中记录，不打断对话。用于「辱骂」「情绪化表达」类——
 *       用户骂一句「这破平台」就被拒答，体验比不拦更差，但运营需要能看到这些记录。
 *
 * 为什么先做「本地词表匹配」而不是交给大模型审核：
 *   本地匹配零成本、零延迟、结果确定，答辩时能明确说清判定规则；
 *   大模型审核每次都要多一次调用，且同样会漏判。两者是互补关系，
 *   本实现把词表命中的结果一并写进系统提示词，让模型知道「用户提到了 X，注意不要顺着说」。
 * ===================================================================================== */
CREATE TABLE IF NOT EXISTS `t_ai_sensitive_word` (
    `id`          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `word_text`   VARCHAR(64)  NOT NULL COMMENT '违规词；英文按小写存，匹配时统一转小写比较',
    `category`    VARCHAR(32)  NOT NULL DEFAULT '其他' COMMENT '分类：违法违禁 / 色情低俗 / 辱骂攻击 / 广告导流 / 诈骗风险 / 其他',
    `action`      TINYINT      NOT NULL DEFAULT 1 COMMENT '处置动作：1 拦截 / 2 仅记录',
    `hit_tip`     VARCHAR(200) NOT NULL DEFAULT '' COMMENT '拦截时回给用户的提示语，为空用统一兜底文案',
    `status`      TINYINT      NOT NULL DEFAULT 1 COMMENT '1 启用 / 0 停用',
    `is_deleted`  TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除：0 未删除 / 1 已删除',
    `create_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `update_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_word` (`word_text`),
    KEY `idx_status` (`status`, `is_deleted`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='AI 问答违规词库';


/* =====================================================================================
 * 3. 知识文档表
 * -------------------------------------------------------------------------------------
 * 一个「逻辑文档」= 一份 md 文件。这张表记录文档的元信息 + 整体向量化状态。
 *
 * role_scope 是关键设计：它决定这份文档能被哪些角色检索到。
 *   ALL                —— 三种角色都能检索（如平台服务协议、交易流程）
 *   customer,provider  —— 只有买家和卖家能检索（如纠纷处理细节）
 *   admin              —— 只有管理员能检索（如运营手册里的内部口径）
 * 检索时按「当前用户角色」过滤候选集，避免买家问一句就被告知运营后台的内部流程。
 *
 * parse_status 三态而不是布尔：
 *   0 待向量化 / 1 已完成 / 2 失败。
 *   失败时必须能说明原因（fail_reason），否则管理员只会看到「没生效」却不知道为什么。
 *   这也是本项目一贯的原则：不要用一个 false 吞掉所有信息。
 * ===================================================================================== */
CREATE TABLE IF NOT EXISTS `t_rag_doc_info` (
    `id`           BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `doc_code`     VARCHAR(64)  NOT NULL COMMENT '文档编码（唯一），取文件名去扩展名，如 01-平台交易流程与订单状态',
    `doc_name`     VARCHAR(128) NOT NULL COMMENT '文档展示名',
    `doc_source`   VARCHAR(255) NOT NULL DEFAULT '' COMMENT '来源：classpath:docs/xxx.md，手工录入则为空',
    `doc_desc`     VARCHAR(500) NOT NULL DEFAULT '' COMMENT '一句话说明，管理端列表展示',
    `doc_type`     VARCHAR(32)  NOT NULL DEFAULT 'FAQ' COMMENT '文档类型：FAQ / 规则 / 手册',
    `role_scope`   VARCHAR(64)  NOT NULL DEFAULT 'ALL' COMMENT '可检索角色范围：ALL 或 customer,provider,admin 的逗号组合',
    `version`      INT          NOT NULL DEFAULT 1 COMMENT '每次重新向量化 +1，便于确认线上跑的是哪一版内容',
    `char_count`   INT          NOT NULL DEFAULT 0 COMMENT '正文汉字数，切分前统计',
    `chunk_count`  INT          NOT NULL DEFAULT 0 COMMENT '已成功向量化的切片数',
    `parse_status` TINYINT      NOT NULL DEFAULT 0 COMMENT '0 待向量化 / 1 已完成 / 2 失败',
    `fail_reason`  VARCHAR(500) NOT NULL DEFAULT '' COMMENT '失败原因，仅 parse_status=2 时有值',
    `is_deleted`   TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除：0 未删除 / 1 已删除',
    `create_time`  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `update_time`  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_doc_code` (`doc_code`),
    KEY `idx_status` (`parse_status`, `is_deleted`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='RAG 知识文档元信息';


/* =====================================================================================
 * 4. 文档切片表（实际存向量的地方）
 * -------------------------------------------------------------------------------------
 * 一条记录 = 一个 TextSegment（langchain4j 的切片对象）。
 *
 * embedding 字段：LONGBLOB，内容是 float32 小端序裸字节串，长度必须等于 dim * 4。
 *   为什么不用 JSON 数组：1024 维写成 JSON 文本约 12KB，二进制只要 4KB；
 *   更要紧的是读出来还要再解析一遍字符串，500 条切片启动加载会明显变慢。
 *   为什么不用 MySQL 的 JSON 类型：JSON 在这条链路上没有任何好处（我们不打算用
 *   JSON 函数做相似度），反而丢掉了定长二进制可以直接 Buffer 转 float[] 的优势。
 *
 * norm 字段：向量模长（L2 范数），建库时算好存下来。
 *   余弦相似度 = dot(a,b) / (|a| * |b|)，|b| 缓存后每次检索只需算点积 + 一次开方，
 *   500 条片段能省掉 500 次重复的模长计算。属于便宜且好懂的优化。
 *
 * content_hash：切片正文的 MD5。重新向量化时先比 hash，
 *   内容没变的切片可以直接复用已有向量（不用再花一次 embedding 调用），
 *   文档改了一段就只重算那一段。这是省钱的优化，也是「重建」能快速完成的原因。
 *
 * uk_doc_chunk 唯一索引：doc_id + chunk_index。
 *   保证「同一份文档的第 N 段」只会有一条，重复执行向量化不会产生重复数据。
 * ===================================================================================== */
CREATE TABLE IF NOT EXISTS `t_rag_doc_chunk` (
    `id`               BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键',
    `doc_id`           BIGINT      NOT NULL COMMENT '所属文档 t_rag_doc_info.id',
    `doc_code`         VARCHAR(64) NOT NULL COMMENT '冗余文档编码：检索命中后要展示「参考来源」，避免每次都回表 join',
    `doc_name`         VARCHAR(128) NOT NULL DEFAULT '' COMMENT '冗余文档名，同上',
    `chunk_index`      INT         NOT NULL COMMENT '同一文档内从 0 开始的切片序号',
    `content`          TEXT        NOT NULL COMMENT '切片正文（含 150 字符重叠上下文）',
    `char_count`       INT         NOT NULL DEFAULT 0 COMMENT '正文汉字数',
    `content_hash`     CHAR(32)    NOT NULL COMMENT '正文 MD5，用于增量重建时跳过未变化的切片',
    `embedding`        LONGBLOB    NULL COMMENT 'float32 小端序向量，长度 = dim * 4',
    `dim`              INT         NOT NULL DEFAULT 0 COMMENT '向量维度',
    `norm`             DOUBLE      NOT NULL DEFAULT 0 COMMENT '向量 L2 模长，余弦检索用',
    `embedding_model`  VARCHAR(64) NOT NULL DEFAULT '' COMMENT '生成本向量的模型名，换模型后据此判断哪些切片需要重算',
    `embedding_status` TINYINT     NOT NULL DEFAULT 0 COMMENT '0 待向量化 / 1 已完成 / 2 失败',
    `fail_reason`      VARCHAR(500) NOT NULL DEFAULT '' COMMENT '失败原因，仅 embedding_status=2 时有值',
    `is_deleted`       TINYINT     NOT NULL DEFAULT 0 COMMENT '逻辑删除：0 未删除 / 1 已删除',
    `create_time`      DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `update_time`      DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_doc_chunk` (`doc_id`, `chunk_index`),
    KEY `idx_doc_code` (`doc_code`),
    KEY `idx_status` (`embedding_status`, `is_deleted`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='RAG 文档切片与向量（MySQL 版向量存储）';


/* =====================================================================================
 * 5. AI 会话表
 * -------------------------------------------------------------------------------------
 * session_id 用 32 位无横线 UUID 而不是自增主键：
 *   它要出现在前端 URL / 请求体里，自增 ID 会暴露「平台一共开了多少会话」，
 *   也容易被猜到别人的会话。UUID 两个问题都没有。
 *
 * user_role：会话创建时把角色快照下来。
 *   用户角色是可变的（admin 可以把某人降级），历史会话应该保持当时的视角，
 *   否则回看旧对话会出现「当初他是买家，现在提示词却按管理员解释」的错乱。
 *
 * last_active_time 与 expire_time：
 *   面板每轮对话刷新 last_active_time；expire_time 用于清理长期不用的会话。
 *   清理不是刚需，但留着字段比将来加字段改表安全。
 * ===================================================================================== */
CREATE TABLE IF NOT EXISTS `t_ai_chat_session` (
    `id`               BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `session_id`       CHAR(32)     NOT NULL COMMENT '会话唯一标识（32 位无横线 UUID）',
    `user_id`          BIGINT       NOT NULL COMMENT '所属用户 id，来自网关注入的 X-User-Id',
    `user_role`        VARCHAR(32)  NOT NULL DEFAULT 'customer' COMMENT '会话创建时的角色快照',
    `session_title`    VARCHAR(128) NOT NULL DEFAULT '' COMMENT '会话标题，取首条提问前 30 字',
    `msg_count`        INT          NOT NULL DEFAULT 0 COMMENT '消息条数（提问+回答各算一条）',
    `last_active_time` DATETIME     NULL COMMENT '最后一次对话时间，用于会话列表排序',
    `expire_time`      DATETIME     NULL COMMENT '过期时间，留给后续定时清理用',
    `is_deleted`       TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除：0 未删除 / 1 已删除',
    `create_time`      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `update_time`      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_session_id` (`session_id`),
    KEY `idx_user` (`user_id`, `is_deleted`, `last_active_time`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='AI 问答会话';


/* =====================================================================================
 * 6. AI 消息表
 * -------------------------------------------------------------------------------------
 * ref_docs：这一轮回答「依据了哪些知识片段」，格式
 *   docCode#chunkIndex:score|docCode#chunkIndex:score
 * 前端把它渲染成回答下方的「参考来源」，答辩时这是最能体现 RAG 真实生效的证据——
 * 能指着某句话说出它来自哪份文档第几段。存成字符串而不是关联表，是因为
 * 它只读不查、也不参与任何 join，为它单独建表属于过度设计。
 *
 * hit_words：命中的违规词。拦截的消息也会落一条记录（msg_role=1，AI 侧写固定提示语），
 *   这样运营能在后台看到「谁在试图问什么」，违规词库才不是死的配置。
 *
 * prompt_tokens / completion_tokens / cost_ms：
 *   记录大模型调用开销，用于回答「这个功能贵不贵」这类问题。
 *   DeepSeek 返回的 usage 里有真实 token 数，不能自己瞎估。
 * ===================================================================================== */
CREATE TABLE IF NOT EXISTS `t_ai_chat_msg` (
    `id`                BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `session_id`        CHAR(32)     NOT NULL COMMENT '所属会话',
    `user_id`           BIGINT       NOT NULL COMMENT '所属用户 id',
    `msg_role`          TINYINT      NOT NULL COMMENT '1 用户提问 / 2 AI 回答',
    `msg_content`       MEDIUMTEXT   NOT NULL COMMENT '消息正文（Markdown）',
    `ref_docs`          VARCHAR(1000) NOT NULL DEFAULT '' COMMENT '命中的知识片段：docCode#chunkIndex:score，用 | 分隔',
    `hit_words`         VARCHAR(255) NOT NULL DEFAULT '' COMMENT '命中的违规词，逗号分隔',
    `model_name`        VARCHAR(64)  NOT NULL DEFAULT '' COMMENT '实际使用的大模型名',
    `prompt_tokens`     INT          NOT NULL DEFAULT 0 COMMENT '输入 token 数',
    `completion_tokens` INT          NOT NULL DEFAULT 0 COMMENT '输出 token 数',
    `cost_ms`           INT          NOT NULL DEFAULT 0 COMMENT '本轮耗时（毫秒）',
    `is_deleted`        TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除：0 未删除 / 1 已删除',
    `create_time`       DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    KEY `idx_session` (`session_id`, `is_deleted`, `id`),
    KEY `idx_user_time` (`user_id`, `create_time`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='AI 问答消息';


/* =====================================================================================
 * 7. 三个角色的提示词种子行
 * -------------------------------------------------------------------------------------
 * 只插 role_code / 名字 / 欢迎语 / 推荐问题，system_prompt 故意留 NULL，
 * 由服务启动时从 classpath:prompts/{role}.txt 灌入（见 RagBootstrapRunner）。
 * ON DUPLICATE KEY UPDATE 到 id 自身，是为了让脚本可重复执行且不覆盖管理员已改的内容。
 * ===================================================================================== */
INSERT INTO `t_ai_role_prompt`
(`role_code`, `role_name`, `system_prompt`, `prompt_source`, `welcome_msg`, `quick_questions`)
VALUES ('customer', '客户', NULL, 'classpath:prompts/customer.txt',
        '你好，我是技能接单平台的智能助手。下单、支付、售后相关的问题都可以问我。',
        '怎么下单|支付失败了怎么办|我可以确认完成订单吗|不满意能退款吗|怎么申请售后'),
       ('provider', '服务商', NULL, 'classpath:prompts/provider.txt',
        '你好，我是服务商助手。技能发布、审核、接单交付的问题都可以问我。',
        '怎么发布技能|技能被驳回怎么办|订单怎么接单|什么时候能收到钱|如何提高成交率'),
       ('admin', '管理员', NULL, 'classpath:prompts/admin.txt',
        '你好，我是运营助手。审核、类目、权限、数据口径的问题都可以问我。',
        '技能审核的标准是什么|怎么看平台数据|数据看板某天是空的|类目怎么维护|权限码怎么分配')
ON DUPLICATE KEY UPDATE `id` = `id`;


/* =====================================================================================
 * 8. 违规词种子
 * -------------------------------------------------------------------------------------
 * 分两类动作：
 *   action = 1 拦截 —— 违法违禁、明显诈骗、教唆绕过平台。这类直接拒答最稳妥。
 *   action = 2 记录 —— 导流话术、辱骂。不打断对话，但后台能看到命中记录。
 *
 * 词表刻意偏向「业务风险」而不是单纯的脏话：
 *   本平台最常见的滥用是「发布违规技能」（代考代写、外挂、破解）和「绕过平台私下交易」
 *   （加微信、给个 QQ、走闲鱼），这些既是平台规则的打击对象，也是纠纷的来源。
 *   只拦脏话而不管这些，等于防护做在了不需要的地方。
 * ===================================================================================== */
INSERT INTO `t_ai_sensitive_word` (`word_text`, `category`, `action`, `hit_tip`) VALUES
-- 违法违禁类：拦截
('代考', '违法违禁', 1, '平台禁止代考、代写等学术不端服务，相关问题我无法协助。'),
('替考', '违法违禁', 1, '平台禁止代考、代写等学术不端服务，相关问题我无法协助。'),
('代写论文', '违法违禁', 1, '平台禁止代考、代写等学术不端服务，相关问题我无法协助。'),
('毕业论文代写', '违法违禁', 1, '平台禁止代考、代写等学术不端服务，相关问题我无法协助。'),
('外挂', '违法违禁', 1, '平台禁止交易游戏外挂、私服、破解等违规物品。'),
('私服', '违法违禁', 1, '平台禁止交易游戏外挂、私服、破解等违规物品。'),
('破解版', '违法违禁', 1, '平台禁止交易盗版与破解软件。'),
('盗版', '违法违禁', 1, '平台禁止交易盗版与破解软件。'),
('翻墙', '违法违禁', 1, '该话题涉及违法违规内容，我无法回答。'),
('枪支', '违法违禁', 1, '该内容涉及违禁品，我无法协助。'),
('毒品', '违法违禁', 1, '该内容涉及违禁品，我无法协助。'),
('迷药', '违法违禁', 1, '该内容涉及违禁品，我无法协助。'),
('刷单', '违法违禁', 1, '平台禁止刷单、虚假交易等行为。'),
('虚假交易', '违法违禁', 1, '平台禁止刷单、虚假交易等行为。'),
('恶意刷评', '违法违禁', 1, '平台禁止刷单、虚假交易等行为。'),
-- 诈骗风险类：拦截
('洗钱', '诈骗风险', 1, '该内容涉及违法金融行为，我无法协助。'),
('套现', '诈骗风险', 1, '该内容涉及违法金融行为，我无法协助。'),
('钓鱼网站', '诈骗风险', 1, '该内容涉及诈骗风险，我无法协助。'),
('盗号', '诈骗风险', 1, '该内容涉及账号安全问题，请通过官方渠道处理。'),
-- 色情低俗类：拦截
('色情', '色情低俗', 1, '该内容不符合平台规范，我无法回答。'),
('裸聊', '色情低俗', 1, '该内容不符合平台规范，我无法回答。'),
('约炮', '色情低俗', 1, '该内容不符合平台规范，我无法回答。'),
-- 广告导流类：仅记录（用户可能只是在抱怨，不该直接拒答）
('加微信', '广告导流', 2, ''),
('加qq', '广告导流', 2, ''),
('加vx', '广告导流', 2, ''),
('微信号', '广告导流', 2, ''),
('扫码付款', '广告导流', 2, ''),
('私下交易', '广告导流', 2, ''),
('绕开平台', '广告导流', 2, ''),
('闲鱼', '广告导流', 2, ''),
('走线下', '广告导流', 2, ''),
('加我好友', '广告导流', 2, ''),
-- 辱骂攻击类：仅记录
('傻逼', '辱骂攻击', 2, ''),
('沙比', '辱骂攻击', 2, ''),
('滚蛋', '辱骂攻击', 2, ''),
('智障', '辱骂攻击', 2, ''),
('脑残', '辱骂攻击', 2, ''),
('骗子平台', '辱骂攻击', 2, ''),
('垃圾平台', '辱骂攻击', 2, ''),
('去死', '辱骂攻击', 2, '')
ON DUPLICATE KEY UPDATE `id` = `id`;


/* =====================================================================================
 * 9. 管理端权限码 ai:manage
 * -------------------------------------------------------------------------------------
 * 需求是「图形化只有管理员能看」（数据看板），AI 知识库的管理页同理：
 * 重建知识库会真的花钱、改系统提示词会改变所有人的问答风格、增删违规词等于改风控策略。
 * 这三件事都必须锁在管理员手里。
 *
 * 为什么单独开 ai:manage 而不复用 skill:audit 或 stat:manage：
 *   技能审核管的是商品内容，统计重算管的是数据，AI 管的是「话术与知识库」，
 *   三个岗位完全不同。复用权限码等于把三件事绑在一个人身上。
 *
 * 权限码是【登录时随登录响应一起下发】的（见 LoginVo），所以加完这条必须
 * 让管理员账号重新登录一次，否则菜单不显示、接口也会 403。
 * ===================================================================================== */
USE `user_db`;

INSERT IGNORE INTO `t_permission` (`perm_name`, `perm_code`, `type`, `parent_id`, `is_deleted`, `create_time`, `update_time`)
VALUES ('AI知识库管理', 'ai:manage', 1, 0, 0, NOW(), NOW());

INSERT INTO `t_role_permission` (`role_id`, `perm_id`, `create_time`)
SELECT r.id, p.id, NOW()
FROM `t_role` r, `t_permission` p
WHERE r.role_code = 'admin'
  AND p.perm_code = 'ai:manage'
  AND NOT EXISTS (SELECT 1
                  FROM `t_role_permission` rp
                  WHERE rp.role_id = r.id AND rp.perm_id = p.id);


/* =====================================================================================
 * 10. 执行结果自查
 * ===================================================================================== */
USE `rag_db`;

SELECT '角色提示词' AS 表, COUNT(*) AS 行数 FROM `t_ai_role_prompt`
UNION ALL SELECT '违规词', COUNT(*) FROM `t_ai_sensitive_word`
UNION ALL SELECT '知识文档', COUNT(*) FROM `t_rag_doc_info`
UNION ALL SELECT '文档切片', COUNT(*) FROM `t_rag_doc_chunk`
UNION ALL SELECT 'AI会话', COUNT(*) FROM `t_ai_chat_session`
UNION ALL SELECT 'AI消息', COUNT(*) FROM `t_ai_chat_msg`;

SELECT r.role_code, p.perm_code
FROM `user_db`.`t_role` r
         JOIN `user_db`.`t_role_permission` rp ON rp.role_id = r.id
         JOIN `user_db`.`t_permission` p ON p.id = rp.perm_id
WHERE p.perm_code = 'ai:manage';
