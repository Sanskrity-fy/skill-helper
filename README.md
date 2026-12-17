# skill-helper · 校园技能交易平台

一个基于 Spring Cloud 微服务架构的「校园技能交易平台」：学生可以发布自己的技能（设计、编程、剪辑、辅导……）并接单成交，买家可以浏览市场、下单支付、确认完成并评价，管理员负责技能审核、类目维护、用户与权限管理、公告发布、运营数据看板，以及平台内置的 RAG 智能客服。

- 后端：7 个 Maven 模块（1 个公共库 + 1 个网关 + 5 个业务服务），端口按服务隔离，网关是唯一入口
- 前端：Vue 3 + Vite 单页应用，覆盖全部已实现接口，含 AI 客服悬浮窗、ECharts 数据看板
- 文档：接口级说明见 [front-end/README.md](front-end/README.md)，Postman 集合在 `postman/`，运维脚本与专题笔记在 `scripts/`

---

## 一、功能概览

### 买家（customer）

| 能力 | 说明 |
| --- | --- |
| 注册 / 登录 | 账号密码 + 图形验证码；手机号 / 邮箱验证码登录；忘记密码两步重置 |
| 技能市场 | 分页浏览、类目筛选、关键词搜索、价格 / 销量 / 评分排序 |
| 技能详情 | 封面、交付内容与周期、成交笔数、评分、服务商主页（TA 的全部在售技能） |
| 下单 | 支持多个技能、允许跨卖家，服务端按卖家自动拆子单，金额只由服务端计算 |
| 支付 | 支付宝沙箱网页支付，或本地演示用的模拟支付通道 |
| 订单 | 我的订单、订单详情、确认完成（整单 / 单个子单） |
| 咨询 | 与卖家一对一咨询，实时推送（SSE）+ 增量拉取兜底 |
| 评价 | 订单完成后评价打分与留言，可查看技能 / 服务商评分统计 |
| 收藏 | 收藏 / 取消收藏、收藏列表 |
| 消息与公告 | 站内消息（未读数、已读、删除）、平台公告 |

### 服务商（provider）

| 能力 | 说明 |
| --- | --- |
| 技能管理 | 发布（进入待审核）、修改、下架、重新提交、逻辑删除与恢复、封面上传（OSS） |
| 审核轨迹 | 查看自己技能的状态流转记录 |
| 卖家视角订单 | 「我卖出的」按子单聚合，买家地址与联系方式脱敏 |
| 评价管理 | 查看收到的评价与评分统计，对评价做一次回复 |

### 管理员（admin）

| 能力 | 权限码 |
| --- | --- |
| 技能审核（通过 / 驳回）+ 审核轨迹 | `skill:audit` |
| 技能类目管理 | `skill:category:manage` |
| 角色与权限管理（给角色授权、给用户分配角色） | `role:manage` / `user:manage` |
| 公告发布 / 下线 / 删除 | `notice:manage` |
| 运营数据看板（趋势、手动重算） | `stat:view` / `stat:manage` |
| AI 知识库管理（重建切片、角色提示词、违规词、模型连通性测试） | `ai:manage` |
| 评价管理（分页查看、隐藏违规评价） | `comment:manage` |

角色与权限是标准 RBAC：`t_user_role` / `t_role` / `t_role_permission` / `t_permission`，接口上用 `@RequiresPermission("xxx")` 声明，权限码随登录响应下发，前端只做菜单显隐，真正的拦截在后端。

### 平台特色能力

- **一单多卖家**：父单管钱（`order_status`）、子单管交付（`fulfill_status`），都存枚举名，所有状态流转都是「带前置状态的条件 UPDATE」，重复消息天然幂等
- **地址快照 + 距离**：下单时把买卖双方地址整份快照进 `t_order_address`，并记录高德算出的距离；没配 key 时自动降级成本地 Haversine 直线距离
- **咨询实时推送**：SSE 单向推送 + `Pull` 增量拉取兜底，连接断了功能不缺；token 走 query 参数（EventSource 无法自定义请求头），仅对这条路径放开
- **RAG 智能客服**：知识库文档切分 → 向量化入库 → 余弦检索 → 按角色注入提示词 → SSE 流式回答，带违规词拦截与会话历史；向量存 MySQL，不依赖额外向量库
- **日统计**：XXL-JOB 定时采集 + 手动重算，`t_stat_daily` 落库后由前端 ECharts 出图

---

## 二、技术栈

| 层次 | 选型 |
| --- | --- |
| 语言 / 构建 | Java 21、Maven 多模块、Lombok |
| 基础框架 | Spring Boot 3.2.5、Spring Cloud 2023.0.3、Spring Cloud Alibaba 2023.0.1.0 |
| 注册与网关 | Nacos 注册中心、Spring Cloud Gateway（WebFlux） |
| 服务调用 | OpenFeign + LoadBalancer |
| 持久层 | MyBatis-Plus 3.5.17、MySQL 8、XML 手写复杂 SQL |
| 缓存 | Redis（权限缓存、图形验证码、短信/邮箱验证码、距离缓存） |
| 消息 | RabbitMQ（支付结果异步回执，失败降级为同步调用） |
| 调度 | XXL-JOB（日统计采集） |
| 认证 | JWT（jjwt 0.12.5），网关统一校验，透传 `X-User-Id` |
| 支付 | 支付宝沙箱 SDK 4.34.0（另有模拟支付通道便于演示） |
| AI | DeepSeek（对话）+ OpenAI 兼容 embedding 接口；LangChain4j 1.1.0 |
| 文件 | 阿里云 OSS（头像 / 技能封面） |
| 前端 | Vue 3.5、Vite 6、Vue Router 4、Pinia 2、ECharts 5（无 UI 组件库，样式手写） |

---

## 三、系统架构

```
                       ┌──────────────────────────────┐
   浏览器 (Vue3/Vite)  │ http://127.0.0.1:5273        │
   /api/** 由 dev      └──────────────┬───────────────┘
   server 代理打网关                   │ /api/** → 去掉前缀
                                      ▼
                        ┌───────────────────────────┐
                        │  skill-gateway  :8080     │  路由 + JWT 认证 + CORS
                        └───┬───────┬───────┬───┬───┘
             /user /role    │       │       │   │  /rag/**
             /permission    │       │       │   └──────────────┐
                            ▼       ▼       ▼                  ▼
                ┌───────────┐ ┌──────────┐ ┌──────────┐ ┌──────────┐
                │skill-user │ │skill-    │ │skill-    │ │skill-rag │
                │  :8081    │ │service   │ │order     │ │ :8084    │
                │           │ │ :8082    │ │ :8083    │ │          │
                └─────┬─────┘ └────┬─────┘ └────┬─────┘ └────┬─────┘
                      │            │            │  ▲         │
                      │            │            │  │ MQ      │
                      │            │            │  │         │
                      │            │      ┌─────▼──┴───┐     │
                      │            │      │skill-pay   │     │
                      │            │      │  :8085     │     │
                      │            │      └─────┬──────┘     │
                      │            │            │ 支付宝沙箱 │
                      ▼            ▼            ▼            ▼
                   user_db      skill_db     order_db      rag_db
                      │            │            │  pay_db     │
                      └────────────┴────────────┴─────────────┘
                              MySQL 8  /  Redis  /  RabbitMQ
                            Nacos :8848   XXL-JOB :8088（可选）
```

所有业务服务只监听 `127.0.0.1`，外部流量必须经过网关；网关自身也建议只绑定回环地址，对外由内网穿透（frp）或反向代理暴露。

### 模块职责与端口

| 模块 | 端口 | 数据库 | 职责 |
| --- | --- | --- | --- |
| `skill-common` | — | — | 公共库：`Result` 信封、全局异常、JWT 与鉴权拦截器、`@RequiresPermission`、OSS 自动装配、MQ 常量与消息体、状态枚举、脱敏工具 |
| `skill-gateway` | 8080 | — | 统一入口：JWT 校验、`X-User-Id` 透传、CORS、`lb://` 路由分发、SSE 长连接 |
| `skill-user` | 8081 | `user_db` | 注册登录、验证码、密码、个人资料与头像、收货地址、RBAC、站内消息、公告、日统计（含 XXL-JOB 执行器） |
| `skill-service` | 8082 | `skill_db` | 技能发布审核、类目、市场、详情、收藏、评价、咨询会话与 SSE 推送 |
| `skill-order` | 8083 | `order_db` | 下单拆子单、订单查询与完成、地址快照与距离、支付结果消费 |
| `skill-rag` | 8084 | `rag_db` | 知识库切片与向量化、检索问答（SSE 流式）、角色提示词、违规词、管理端 |
| `skill-pay` | 8085 | `pay_db` | 支付宝沙箱下单 / 异步通知 / 主动查询、模拟支付、支付结果投递 |
| `front-end` | 5273 | — | Vue 3 单页应用，`/api/**` 代理到网关 |

### 服务间调用与降级

- `skill-service` → `skill-user`：权限码校验、用户资料、联系方式、站内消息
- `skill-order` → `skill-service` / `skill-user`：技能快照与价格、买卖双方地址
- `skill-pay` → `skill-order`：读取订单金额与归属、标记支付中
- `skill-rag` → `skill-user`：按角色码选择系统提示词
- 所有 `skillhelper.*-service-url` 留空即走 Nacos 服务发现；本地只想起两三个服务时，填直连地址即可绕过 Nacos
- MQ 不可用时，支付结果自动降级为直接调用 `POST /internal/order/pay-result`，不会出现「钱付了、订单停在支付中」

---

## 四、快速开始

### 1. 环境要求

| 依赖 | 版本 / 说明 |
| --- | --- |
| JDK | 21（编译与运行都是 21） |
| Maven | 3.9+ |
| MySQL | 8.x |
| Redis | 6+（本地默认无密码） |
| Node.js | 18+（前端；仅用 Vite 6） |
| Nacos | 2.x，`localhost:8848`（不想起可走直连地址模式） |
| RabbitMQ | 3.x，可选（没有会自动降级） |
| XXL-JOB | 可选，仅日统计需要（见 `scripts/xxl-job-deploy.md`） |

### 2. 拉取代码并配置敏感信息

```powershell
git clone https://github.com/Sanskrity-fy/skill-helper.git
cd skill-helper
```

所有密钥集中在 `skill-common/src/main/resources/application-dev-secret.yml`（已在 `.gitignore` 中忽略，不入库），各服务通过 `spring.config.import: optional:application-dev-secret.yml` 引入——文件在 `skill-common.jar` 的 classpath 上，所以一份配置对所有服务生效。

```powershell
Copy-Item skill-common\src\main\resources\application-dev-secret.yml.example `
          skill-common\src\main\resources\application-dev-secret.yml
```

按模板注释填写：`db.*`、`redis.password`、`nacos.*`、`jwt.secret`（HS256 至少 32 字节）、`rabbitmq.*`、`aliyun.oss.*`、`mail.*`（SMTP **授权码**，不是登录密码）、`ai.chat-api-key` / `ai.embedding-api-key`、`alipay.*`。

> 除 `db` / `jwt` 外，其余配置缺失时服务仍能启动：OSS 上传、邮件验证码、支付、AI 问答会各自返回明确的「未配置」提示，其余功能不受影响。

### 3. 初始化数据库

五个库：`user_db`、`skill_db`、`order_db`、`pay_db`、`rag_db`。

`sql/backup_before_v2/` 下是四个库的基线建库建表脚本，`sql/rag_v1.sql` 会自建 `rag_db`；随后按脚本头部注释依次执行增量脚本：

| 脚本 | 作用 |
| --- | --- |
| `optimize_v2.sql` | 索引与字段优化（skill_db / order_db / user_db） |
| `refactor_order_multiseller.sql` | 一单多卖家改造：子单、地址快照、状态改枚举名 |
| `add_pay_record_order_no.sql` | 支付流水补订单号关联 |
| `drop_user_type.sql` + `bind_legacy_roles.sql` | 删除 `user_type`，身份统一由 `t_user_role` 表达 |
| `rbac.sql` / `seed_v2_permissions.sql` / `skill_category_permission.sql` | 角色、权限码与授权数据 |
| `notice_v1.sql` | 公告表 + `notice:manage` |
| `rag_v1.sql` | AI 知识库表 + `ai:manage` |
| `stat_daily_v3.sql` | 日统计表 + `stat:view` / `stat:manage` |
| `business_demo_seed.sql` | 演示数据（100 用户 / 约 60 技能 / 近 90 天约 260 单，并重算统计表） |

`sql/backup_before_*/` 与 `backup_*.sql` 是改造前的备份，导入前建议先看清头部说明；`scripts/xxl_job_seed_skill_helper.sql` 对应 XXL-JOB 调度中心的表与任务初始化。

### 4. 启动后端

启动顺序：Nacos / MySQL / Redis →（可选）RabbitMQ → `skill-user` → `skill-service` → `skill-order` → `skill-pay` → `skill-rag` → `skill-gateway`。

```powershell
mvn -q -DskipTests clean package          # 根目录一次构建全部模块
java -jar skill-user\target\skill-user-1.0-SNAPSHOT.jar
java -jar skill-service\target\skill-service-1.0-SNAPSHOT.jar
java -jar skill-order\target\skill-order-1.0-SNAPSHOT.jar
java -jar skill-pay\target\skill-pay-1.0-SNAPSHOT.jar
java -jar skill-rag\target\skill-rag-1.0-SNAPSHOT.jar
java -jar skill-gateway\target\skill-gateway-1.0-SNAPSHOT.jar
```

也可以直接在 IDE 里运行各模块的 `SkillXxxApplication`。

### 5. 启动前端

```powershell
cd front-end
npm install
npm run dev        # http://127.0.0.1:5273
```

浏览器只请求 `/api/**`，由 Vite 代理到网关并去掉 `/api` 前缀；换网关地址用 `VITE_GATEWAY=http://192.168.1.10:8080 npm run dev`。

---

## 五、关键配置说明

### 网关（`skill-gateway/src/main/resources/application.yml`）

| 配置 | 说明 |
| --- | --- |
| `routes` | `/user`、`/role`、`/permission`、`/service`、`/order`、`/pay`、`/rag` 七个前缀，全部 `lb://` 原样转发（不剥前缀，服务内路径必须带同一前缀） |
| `auth.whitelist` | 免登录白名单，Ant 风格，逗号分隔 |
| `auth.query-token-paths` | 允许 `?token=` 传 token 的路径，只放行了 SSE 长连接 |
| `globalcors` | 用 `allowedOriginPatterns` 放行本机任意端口（Vite 端口顺延不会 403）；穿透域名要逐个精确列在 `allowedOrigins` |
| `response-timeout` | **刻意不配置**，避免把 SSE 长连接判成读超时 |

### 演示与降级开关

| 开关 | 位置 | 用途 |
| --- | --- | --- |
| `skillhelper.verify-code.echo-code` | `application-dev-secret.yml` | 验证码直接回显到页面，**只在本机演示时打开**；配 `fixed-code` 可固定验证码便于自动化测试 |
| `alipay.*` | `application-dev-secret.yml` | 沙箱 APPID / 应用私钥 / **支付宝公钥**（不是应用公钥），缺任一项只影响支付 |
| `SKILL_NOTIFY_URL` / `SKILL_RETURN_URL` | 环境变量 | 异步通知必须公网可达；本地不配也能跑，靠「主动查询」兜底；穿透启动脚本见 `scripts/start-skill-pay-tunnel.cmd` |
| `amap.enabled` / `amap.web-key` | `skill-order` | 高德 **Web 服务** key 算距离；关闭时用 Haversine 直线距离兜底。前端地图选点要另配 **JS API** key，两套不能混用 |
| `skillhelper.ai.*` | `skill-rag` | 对话用 DeepSeek，向量化用任意 OpenAI 兼容服务（默认阿里云百炼 `text-embedding-v4`，1024 维）。换模型必须重建知识库 |
| `skillhelper.rag.auto-ingest` | `skill-rag` | 启动时若切片表为空则自动灌库（`docs/` 下 8 篇平台规则文档） |
| `xxl.job.enabled` | `skill-user` | 日统计执行器，默认按需开启；未部署调度中心时改 `false` 以免日志刷注册失败 |

### 无 Nacos 的本地联调

```powershell
java -jar skill-gateway\target\skill-gateway-1.0-SNAPSHOT.jar `
     --spring.config.additional-location=file:./scripts/gateway-local.yml
```

`scripts/gateway-local.yml` 把 `lb://` 换成直连地址、端口切到 18080，可与真实网关并存；配合各服务 `skillhelper.*-service-url` 填直连地址即可。

---

## 六、接口速览

统一响应信封 `Result<T>`：`{ code, msg, data }`，`code=1000` 表示成功；401 由网关直接返回同结构。除 SSE 流式接口外，所有接口都返回信封。

| 前缀 | 模块 | 主要接口 |
| --- | --- | --- |
| `/user` | skill-user | `captcha`、`register`、`verify-code`、`login`、`login/code`、`me`、`me/password`、`password/forget/*`、`uploadAvatar`、`page`、`{id}/roles`、`address/*`、`message/*`、`notice/*`、`stat/overview|trend|collect` |
| `/role`、`/permission` | skill-user | 角色增删改查与恢复、`{roleId}/permissions` 授权、权限字典 |
| `/service/skill` | skill-service | 技能 CRUD + 恢复、`uploadCover`、`audit`、`audit/page`、`audit/trail/{skillId}` |
| `/service/skill/market` | skill-service | 市场分页、技能详情、服务商主页 |
| `/service/category` | skill-service | 类目树列表、分页、增删改与恢复 |
| `/service/comment` | skill-service | 提交评价、按技能 / 服务商查评价与统计、`/my`、卖家回复、管理端分页与隐藏 |
| `/service/favorite` | skill-service | 收藏 / 取消、状态查询、批量状态、收藏分页 |
| `/service/consult` | skill-service | `open`、`send`、`session/page`、`pull`、`history`、`read/{sessionId}`、`unread/total`、`sse`（事件流） |
| `/order` | skill-order | `create`、`page`、`seller/page`、`{orderNo}`、`{orderNo}/finish`、`sub/{subOrderNo}/finish` |
| `/pay/alipay` | skill-pay | `ready`、`create`、`notify`（白名单）、`query` |
| `/pay/mock` | skill-pay | `pay`：模拟支付通道，复用同一套落库与状态流转，便于演示完整闭环 |
| `/rag/chat` | skill-rag | `greeting`、`stream`（SSE）、`sessions`、`sessions/{id}/messages`、删除会话 |
| `/rag/admin` | skill-rag | `status`、`test`、`docs`、`docs/{docId}/chunks`、`ingest`、`prompts`、`words`（均需 `ai:manage`） |

`/internal/**` 为服务间内部接口（查用户联系方式、技能快照、订单支付结果、日统计采集等），只应被同机服务调用。

导入 `postman/skill-helper-local.postman_environment.json` 与两个 collection 可直接联调技能类目与技能发布接口；SSE 链路自带探针脚本 `scripts/sse-probe.ps1`、`scripts/sse-e2e.ps1`。

---

## 七、目录结构

```
skill-helper/
├─ pom.xml                    # 父工程：版本统一、子模块托管、spring-boot repackage
├─ skill-common/              # 公共库（被所有服务依赖）
│  └─ src/main/resources/
│     ├─ application-dev-secret.yml.example     # 敏感配置模板
│     └─ META-INF/spring/...AutoConfiguration.imports
├─ skill-gateway/             # 网关：路由 / JWT 认证 / CORS
├─ skill-user/                # 账号、RBAC、地址、消息、公告、统计
├─ skill-service/             # 技能、类目、收藏、评价、咨询
├─ skill-order/               # 订单、子单、地址快照、支付结果消费
├─ skill-pay/                 # 支付宝沙箱 + 模拟支付
├─ skill-rag/                 # RAG 智能客服
│  └─ src/main/resources/{docs,prompts}/        # 知识库文档与角色提示词
├─ front-end/                 # Vue 3 + Vite 单页应用（详见其 README）
├─ sql/                       # 建库建表、增量改造、演示数据、备份
├─ scripts/                   # 网关直连配置、XXL-JOB 部署、穿透与 SSE 脚本、专题笔记
├─ postman/                   # Postman 环境与接口集合
```

每个业务模块内部统一分层：`controller` / `service(+impl)` / `mapper` / `entity` / `dto` / `vo`，复杂 SQL 放在 `resources` 下的同名 XML 里。

---

## 八、设计取舍与踩坑记录

代码里保留了较多「为什么这么做」的注释，几个值得先知道的点：

1. **网关只认证、不鉴权**：网关是 WebFlux，拿不到 Servlet 拦截器，用「URL → 权限」映射表容易漏配；细粒度鉴权放在业务服务，注解紧挨接口。
2. **金额只信后端**：下单与支付都不接受前端金额，服务端查技能快照算价并落 `t_order_item` 价格快照。
3. **订单状态用枚举名而非数字码**：`WHERE order_status = 'PAID'` 可直接排查数据；`t_pay_record.pay_status` 仍是数字码，属历史遗留。
4. **幂等靠条件更新**：状态流转 SQL 带前置状态，影响 0 行即视为重复消息，支付宝重复通知不会重复履约。
5. **SSE 而非 WebSocket**：网关零改动、浏览器自带重连、需求只要单向；token 只能走 query，因此严格限定路径。
6. **消息可靠性不依赖长连接**：落库 + `/pull` 增量拉取是唯一真相，SSE 只是加速。
7. **网关不要配 `response-timeout: -1`**：Reactor Netty 会把它当已过期，导致所有请求 5xx；保持不配置即可。
8. **聊天模型与向量模型必须分开配置**：DeepSeek 没有 embeddings 接口，两把 key 属于两家服务，key 与 base-url 必须成对更换。

---

## 九、已知限制

- **退款**：`t_refund_record`、`REFUNDED` 状态与 `order:refund:apply` / `order:refund:audit` 权限码已预留，未开放接口。
- **卖家接单 / 交付**：`order:accept` / `order:deliver` 权限码与 `ACCEPTED` / `DELIVERED` 状态已预留，目前履约推进只靠买家「确认完成」。
- **购物车**：本期未实现，key 设计与「只存 skillId + num、结算时重新查价」的约定已在 [front-end/README.md](front-end/README.md) 记录。
- **实时位置**：只有下单时的双方静态地址点位与距离。
- **token 无刷新**：过期统一回登录页。
- **自动化测试**：以 `/debug` 页做接口连通性体检，以 `sql/` 下的幂等脚本验证 SQL 行为。

## 十、相关文档

| 文档 | 内容 |
| --- | --- |
| [front-end/README.md](front-end/README.md) | 前端跑法、身份模型、订单两层状态、交易链路、页面 ↔ 接口对照、地图 key 配置 |
| `scripts/rag-module-notes.md` | RAG 模块设计：切分、检索、提示词、向量存储选型与踩坑 |
| `scripts/verify-code-notes.md` | 验证码策略、防刷、邮件通道降级 |
| `scripts/xxl-job-deploy.md` | XXL-JOB 调度中心部署与执行器接入 |
| `postman/` | 本地环境变量与接口集合 |
| `skill-helper-系统功能总结.pdf`、`技能交易系统 V1.0-操作手册.docx` | 功能总结与操作手册 |
