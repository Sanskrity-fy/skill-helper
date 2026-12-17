# skill-helper 前端（front-end）

对应仓库内现有后端的 Vue 3 前端：把后端已实现的接口全部"点亮"，让接口层面的问题在页面上直接暴露出来，而不是等联调时靠猜。

技术栈：Vue 3（组合式 API）+ Vite 6 + Vue Router 4 + Pinia 2 + ECharts 5（仅数据看板按需加载），
模板/样式全部手写（无 TypeScript、无 UI 组件库）。

---

## 一、怎么跑起来

后端启动顺序：Nacos → MySQL / Redis →（可选）RabbitMQ → `skill-user`(8081) → `skill-service`(8082) → `skill-order`(8083) → `skill-rag`(8084) → `skill-pay`(8085) → `skill-gateway`(8080)。

```bash
cd front-end
npm install          # 依赖：vue / vue-router / pinia / echarts；dev：vite / @vitejs/plugin-vue
npm run dev          # http://127.0.0.1:5273
npm run build        # 产物在 dist/
```

浏览器只访问 `/api/**`，由 Vite dev server 代理到网关并去掉前缀：

```
/api/user/login  →  http://127.0.0.1:8080/user/login
```

改网关地址：`VITE_GATEWAY=http://192.168.1.10:8080 npm run dev`，或改 `src/api/request.js` 的 `BASE_URL`。

> 网关现在配了 CORS（`allowedOriginPatterns` 放行本机任意端口），所以浏览器直连 8080 也不会被拦；
> 但项目仍然统一走 `/api` 代理 —— 前端代码里不出现后端地址，换网关只改一处。

## 二、身份模型：只有角色，没有 userType

`t_user.user_type` 已删除（DDL：`sql/drop_user_type.sql`），身份只由 `t_user_role` 表达：

- 注册页不再让用户选身份：`POST /user/register` 忽略 `roleId`，后端统一落成 customer，
  卖家身份由管理端在「用户管理 → 分配角色」里开通；
- `GET /user/roles/options`（网关白名单，未登录可调，只返回 customer / provider）
  现在只作为管理端新增用户时的角色下拉降级数据；
- 后端同一事务写 `t_user` + `t_user_role`；
- 管理端新增用户不受白名单限制，可指定任意已存在角色；
- 历史账号用 `sql/bind_legacy_roles.sql` 补绑（可重复执行）。

## 三、技能状态机（谁能改状态）

| 当前状态 | 卖家能做 | 管理端（`skill:audit`）能做 |
| --- | --- | --- |
| 0 待审核 | 只能改内容，**不能**改状态 | 通过 → 1 上架 / 驳回 → 3 审核驳回 |
| 1 上架 | 下架 → 2 | 驳回 → 3 审核驳回 / 强制下架 → 2 |
| 2 下架 | 重新提交审核 → 0 | 通过 → 1 上架 |
| 3 审核驳回 | 改完内容后重新提交 → 0（会清空驳回理由） | 通过 → 1 上架 |

> 驳回（3）与下架（2）要区分：下架是卖家自己收起来，随时可重提；驳回是内容不合规，
> 必须改完才能重提，列表和详情都会带 `rejectReason`。

审核：`PUT /service/skill/audit` + `GET /service/skill/audit/page`（跨用户，默认筛 `status=0`），
审核过程可在 `GET /service/skill/audit/trail/{skillId}` 查流水。

## 四、交易链路：下单 → 支付宝沙箱 → MQ → 确认完成

### 4.1 订单状态：**两层**模型（一单可多卖家）

一张订单可以包含多个卖家的技能，而履约是各卖家异步独立推进的，
所以状态被拆成两层，**都存枚举名（VARCHAR）而不是数字码**：

**父单 `t_order.order_status`（管钱）—— `OrderStatusEnum`**

| 值 | 含义 | 谁会改 |
| --- | --- | --- |
| `WAIT_PAY` | 待支付 | 下单时写入 |
| `PAYING` | 支付中 | 发起支付宝支付时（skill-pay 调 order 内部接口） |
| `PAID` | 已支付 | 支付成功（MQ 消费 / 同步兜底） |
| `PAY_FAIL` | 支付失败 | 支付失败（MQ 消费 / 同步兜底），允许重新发起 |
| `CLOSED` | 已关闭 | 未支付即取消（保留给 `order:cancel`，接口待开放） |
| `FINISHED` | 交易完成 | **派生值**：所有子单都完成时才写 |

**子单 `t_order_item.fulfill_status`（管交付）—— `FulfillStatusEnum`**

| 值 | 含义 | 谁会改 |
| --- | --- | --- |
| `WAIT_ACCEPT` | 待接单 | 下单时写入 |
| `ACCEPTED` / `DELIVERED` | 已接单 / 已交付 | 卖家操作（`order:accept`/`order:deliver` 权限码已有，接口待开放） |
| `FINISHED` | 已完成 | 买家确认完成 |
| `REFUNDED` | 已退款 | 退款（`t_refund_record` 未落库，预留） |

子单聚合根 = `(seller_user_id, sub_order_no)`，`sub_order_no` 形如 `{orderNo}-S1`，
同一卖家的多条明细共享一个子单号。

> 落库改成枚举名之后，SQL 里可以直接 `WHERE order_status = 'PAID'`，排查数据不用查码表。

所有状态更新都是**带前置状态的条件 UPDATE**：影响 0 行即视为「状态已变/重复消息」，因此支付宝通知重复投递天然幂等。

### 4.2 接口一览

| 场景 | 接口 | 说明 |
| --- | --- | --- |
| 技能市场 | `GET /service/skill/market/page` | 仅 `status=1`；支持 `categoryId`、`keyword`、`sort=priceAsc\|priceDesc`、分页；每行带类目名 + 卖家手机号 + 卖家默认地址 |
| 下单 | `POST /order/create` | body `{ items:[{skillId,num}], addressId, remark? }`；价格/卖家由服务端查技能快照得出；**允许跨卖家**，服务端按卖家自动拆子单 |
| 我的订单（买家） | `GET /order/page`、`GET /order/{orderNo}` | `status` 传枚举名（如 `PAID`）；详情带 `subOrders[]`、地址快照与状态流水 |
| 我卖出的（卖家） | `GET /order/seller/page` | `fulfillStatus` 传枚举名；按子单聚合；买家地址已模糊化 |
| 确认完成（整单） | `PUT /order/{orderNo}/finish` | 仅 `PAID` 可用，一次结清全部子单 |
| 确认完成（单个子单） | `PUT /order/sub/{subOrderNo}/finish` | 多卖家时按卖家逐个结单，父单等全部完成才变 `FINISHED` |
| 发起支付 | `POST /pay/alipay/create` | 返回支付宝 `formHtml` + `payUrl`（金额只认订单） |
| 支付就绪探测 | `GET /pay/alipay/ready` | 判断沙箱密钥是否配齐，前端据此决定是否提示「支付未配置」 |
| 模拟支付（本机演示） | `POST /pay/mock/pay` | body `{orderNo}`，跳过支付宝直接走同一条回执链路，省去沙箱登录 |
| 主动查支付结果 | `POST /pay/alipay/query` | 收不到异步通知时的补偿，本地开发主要靠它 |
| 支付宝异步通知 | `POST /pay/alipay/notify` | 网关白名单，靠验签 + app_id 校验，不走 JWT |

### 4.2.1 地址快照与距离

地址**不只存 `addressId`，而是整份快照**（`t_order_address`，下单后只增不改）：

- `addr_type=1` 买家收货地址（一单一条）：由前端提交的 `addressId` 换取，
  服务端按 `(当前登录用户, addressId)` 向 skill-user 取权威数据 —— 客户端提交地址文本一律不认。
- `addr_type=2` 卖家服务地址（一单一卖家一条）：取卖家**默认地址**；卖家没填地址则不写这一行，订单照下。
- 双方都存 `lng/lat`（高德 GCJ-02）：坐标在**保存地址时**解析一次（前端地图选点），
  下单时快照过来，`distance_m` 记录「该卖家到买家的直线距离」并落库作为当时快照。
- 距离算不出来（缺坐标 / 高德不可用）时字段为 `null`，页面显示「距离暂不可用」，**不阻塞下单**。
- 卖家查看买家地址会被**模糊化**：详细地址隐去、姓名手机号打码、坐标保留 2 位小数（约 1km），
  足以判断远近但不暴露精确住址；买家看自己的订单永远是完整地址。

高德配置在 `skill-order` 的 `application.yml` 的 `amap` 节点，**默认关闭**：
不配 key 时 `DistanceService` 自动降级成本地 Haversine 直线距离，不发任何外部请求。


### 4.3 支付为什么有两条回执路径

支付宝的异步通知（notify）是**服务器到服务器**的调用，`notify_url` 必须公网可达。本地 `127.0.0.1` 收不到，所以：

- 正常路径：支付宝 → `/pay/alipay/notify` → 改 `t_pay_record` → 发 MQ → `skill-order` 消费改订单状态；
- 补偿路径：支付宝付完把**浏览器**跳回 `return_url`（`http://127.0.0.1:5273/pay-result`），支付结果页调用 `/pay/alipay/query` 主动向支付宝查询，查到成功后走同一条 MQ 链路。

两条路径的处理完全同一份实现，重复执行无副作用。

### 4.4 MQ 拓扑

```
exchange skill.pay.exchange (topic)
  ├ pay.success ─┐
  └ pay.fail ────┴─> queue skill.order.pay.queue ─> skill-order 的 PayResultListener
```

常量在 `skill-common` 的 `PayMqConstants`，生产端（skill-pay）与消费端（skill-order）各自声明拓扑，幂等，谁先启动都行。

**MQ 不可用时自动降级**：`convertAndSend` 失败会改成直接调 `POST /internal/order/pay-result`（同步兜底），避免「支付宝已扣钱、订单永远停在支付中」。本地没装 RabbitMQ 也能完整跑通交易。

### 4.5 支付宝沙箱配置（必做）

密钥在 `skill-common/src/main/resources/application-dev-secret.yml`（该文件已被 `.gitignore` 忽略）：

```yaml
alipay:
  app-id: ""              # 沙箱控制台里的 APPID
  private-key: "..."      # 应用私钥（已预生成）
  app-public-key: "..."   # 应用公钥：粘到控制台「接口加签方式 → 自定义密钥 → 应用公钥」
  alipay-public-key: ""   # 保存后控制台显示的【支付宝公钥】（不是上面那个应用公钥）
```

三步：

1. 打开 https://open.alipay.com/develop/sandbox/app ，复制 APPID 填 `app-id`；
2. 「开发信息 → 接口加签方式」选**自定义密钥**，把 `app-public-key` 整行粘到「应用公钥」并保存；
3. 把保存后显示的**支付宝公钥**填到 `alipay-public-key`，重启 `skill-pay`。

少填任意一项时，支付接口会直接返回「支付宝沙箱未配置」，其它功能不受影响。沙箱买家账号在控制台「沙箱账号」里。

## 五、收货地址（`t_user_address`）

用户自助维护，**只需登录**。所有 SQL 带 `user_id`（取自 token），越权只会"查不到/影响 0 行"。

| 方法 | 路径 |
| --- | --- |
| GET | `/user/address/list`、`/user/address/{id}` |
| POST | `/user/address/add` |
| PUT | `/user/address/update`、`/user/address/{id}/default` |
| DELETE | `/user/address/{id}` |

不变量：同一账号最多一条默认地址；有地址就一定有默认地址（`clearDefault` → `setDefaultById` 同事务）。

**叫法随角色变**（`src/utils/addressEntry.js`，数据只有一份）：

| 角色 | 菜单位置与页面标题 | 表单字段 |
| --- | --- | --- |
| 客户 | 收货地址 | 收件人姓名 |
| 卖家 | 送货地址 | 发货人姓名 |
| 管理员 / 无以上角色 | 地址 | 联系人姓名 |
| 客户 + 卖家 | 两个入口（`/address?mode=receive` / `?mode=send`） | 跟着 mode 变 |

## 六、页面 ↔ 接口对照

| 页面 | 路由 | 主要接口 | 需要的身份 |
| --- | --- | --- | --- |
| 登录 / 找回密码 | `/login` | `POST /user/login`、`GET /user/captcha`、`/user/password/forget/*` | 白名单 |
| 注册（默认客户） | `/register` | `POST /user/verify-code`、`POST /user/register` | 白名单 |
| 工作台 | `/dashboard` | `GET /user/me`、`POST /user/uploadAvatar`；顶部还有公告与天气组件 | 登录 |
| 地址（收货 / 送货） | `/address` | `/user/address/**` | 登录 |
| 技能市场 | `/market` | `GET /service/skill/market/page`、`POST /order/create`、`/pay/alipay/create` | 登录 + 客户或管理员 |
| 技能详情 | `/skill/:id` | `GET /service/skill/market/{id}`、收藏、评价、发起咨询 | 登录 |
| 服务商主页 | `/seller/:sellerUserId` | `GET /service/skill/market/seller/{id}`、`/service/comment/seller/**` | 登录 |
| 我的收藏 | `/favorites` | `/service/favorite/**` | 登录 |
| 我的订单 | `/orders` | `/order/page`、`/order/seller/page`、`/order/{orderNo}`、`/order/**/finish`、`/pay/**` | 登录（买家 / 卖家两个视角） |
| 评价 | `/comments` | `/service/comment/my`、`/service/comment/seller/**`、`/service/comment/reply` | 登录 |
| 站内咨询 | `/consult` | `/service/consult/**`（含 SSE 长连接） | 登录（买家 / 卖家） |
| 消息中心 | `/messages` | `/user/message/**` | 登录 |
| 支付结果 | `/pay-result` | `POST /pay/alipay/query` | 登录（支付宝跳回） |
| 技能管理 | `/skills` | `/service/skill/**`（卖家侧） | `skill:publish` + provider |
| 技能审核 | `/skill-audit` | `/service/skill/audit/**` | `skill:audit` |
| 类目管理 | `/categories` | `/service/category/**` | `skill:category:manage` |
| 评价管理（屏蔽 / 恢复） | `/comment-manage` | `/service/comment/admin/**` | `comment:manage` |
| 角色与权限 | `/roles` | `/role/**`、`/permission/list` | `role:manage` |
| 用户管理 | `/users` | `GET /user/page`、`PUT /user/{id}/roles` | `user:manage` |
| 公告管理 | `/notices` | `/user/notice/admin/**` | `notice:manage` |
| 数据看板 | `/stats` | `/user/stat/overview`、`/user/stat/trend`、`/user/stat/collect` | `stat:view`（重算另需 `stat:manage`） |
| AI 知识库 | `/ai-knowledge` | `/rag/admin/**` | `ai:manage` |
| 接口自检 | `/debug` | 逐个探测 GET 接口 | 登录 |
| 无权限 / 404 | `/forbidden`、`*` | — | — |

> 登录后的所有页面右下角都有 **AI 客服悬浮窗**（`AiChatWidget`），走 `/rag/chat/**`，
> 内容按当前账号角色（customer / provider / admin）切到不同的系统提示词。

## 七、几个刻意的设计取舍

1. **权限只信后端**：roles/permissions 全部来自登录响应，前端从不解析 JWT 自己算权限；菜单隐藏只是体验，拦截在 `@RequiresPermission`。
2. **金额只信后端**：下单/支付接口都不接受金额，服务端查技能快照算价，`t_order_item` 保存下单时的价格快照。
3. **无 axios / 无 UI 库**：`src/api/request.js` 用 fetch 封装 Result 信封解包与 401 广播；`src/styles/main.css` 手写设计变量、表格、表单、模态框、Toast。
4. **403 说清原因**：路由守卫把缺失的权限码带到 `/forbidden?need=xxx`。

## 八、目录结构

```
front-end/
├─ index.html
├─ vite.config.js          # /api 代理到网关；端口 5273（strictPort:false，可顺延）
└─ src/
   ├─ main.js              # 挂载 + 401 统一回登录页
   ├─ api/                 # request.js + user/role/category/skill/address/order/pay
   │                       #   + favorite/comment/consult/message/notice/stat/ai
   ├─ store/auth.js        # 登录态、roles/roleIds/permissions
   ├─ router/index.js      # 路由 + 权限守卫（/stats、/ai-knowledge 懒加载）
   ├─ layouts/MainLayout.vue
   ├─ components/          # AiChatWidget / MapPicker / EChart / StatReport / NoticeList
   │                       # / WeatherWidget / StarRating / CategoryCascader / VerifyCodeField
   │                       # / ToastHost / AppModal / PaginationBar
   ├─ views/               # Login Register Dashboard Address Market SkillDetail SellerHome
   │                       # Favorites Orders Comments CommentManage Consult Messages
   │                       # PayResult Skills SkillAudit Categories Roles Users
   │                       # Notices Stats AiKnowledge Debug Forbidden NotFound
   ├─ utils/               # constants / addressEntry / amap / format / live / orderAssist
   │                       # / toast / statCharts / chartRegistry / echarts / weather
   └─ styles/main.css
```

## 九、还没做的事 / 已知限制

1. **退款**：`t_refund_record` 与订单退款态都还没有；`skill:refund:apply` / `order:refund:audit` 权限码已在库里但无接口。
2. **AI 客服**：已完整实现（`/rag/chat/**` 流式问答 + `/rag/admin/**` 知识库管理），
   但知识库只覆盖 `docs/` 下 8 篇平台规则文档，不查真实订单数据；用户级限流也还没做
   （同一账号可高频提问），详细说明见 [scripts/rag-module-notes.md](../scripts/rag-module-notes.md)。
3. **购物车（Redis）**：本期只做订单重构，购物车独立一期。已定的 key 设计见下：
   `cart:{userId}` → Hash，`field=skillId`，`value={"num","addTime","sellerUserId"}`；
   **只存 skillId + num，不存成交价快照**（价格永远在结算时由服务端重新查，否则卖家改价后按旧价结算就是资损）；
   加车用 Lua 脚本做「存在则累加并钳制到 99，不存在则 HSET」保证原子；上下限与下单保持一致（单品 1~99、最多 100 条）；
   失效技能（下架/逻辑删除）在列表里渲染成「已失效」灰态而不是静默过滤。
4. **卖家接单/交付接口**：`order:accept` / `order:deliver` 权限码已在库里，
   `FulfillStatusEnum` 的 `ACCEPTED` / `DELIVERED` 也留好了，但接口未开放 ——
   目前卖家只能看（`GET /order/seller/page`），推进履约的动作只有买家的「确认完成」。
5. **实时位置**：目前只有「下单时的双方地址点位 + 距离」这层静态信息。
   实时位置（卖家当前在哪）需要客户端持续上报 + 用户授权 + 仅订单进行中可见 + 不长期落库，
   涉及隐私合规，明确留到后续独立迭代。
6. **`t_pay_record.pay_status` 仍是数字码**（0 待支付 / 1 成功 / 2 失败），
   本次只把「订单状态」改成了枚举名；支付流水表要不要一并改，等下次动支付模块时再统一。
7. **token 无刷新机制**：过期后统一回登录页（`reason=expired`）。
8. **没有自动化测试**：靠 `/debug` 页做接口连通性体检，靠 `sql/` 下的事务化校验脚本验证 SQL 行为。

### 9.1 地图选点已就绪，但需要你自己填一个 key

地址页的「🗺️ 在地图上选点」已经实现（`components/MapPicker.vue` + `utils/amap.js`）：
点图放标点、拖标点微调、逆地理自动回填省市区、支持地点搜索与浏览器定位。
**但高德 JS API 需要 key，仓库里没有（也不该有）**，所以默认走优雅降级 ——
按钮照常可点，弹窗里显示配置步骤；不配 key 也能手工填地址保存，只是订单里算不出距离。

三步启用：

1. 到 https://console.amap.com/dev/key/app 建 **Web端(JS API)** 类型的应用，拿 `key` + `安全密钥`；
2. `cd front-end && cp .env.example .env.local`，填 `VITE_AMAP_JS_KEY` / `VITE_AMAP_SECURITY_CODE`；
3. 重启 `npm run dev`。

> ⚠️ **两套 key 别混**：这里要的是 **JS API** key（域名白名单，浏览器用）；
> 后端 `skill-order` 的 `amap.web-key` 是 **Web 服务** key（IP 白名单，算距离用），
> 两者在控制台是两个独立应用，不能互换。前端没配 key 只是算不出距离（显示「暂不可用」），
> 后端没配 key 时用 Haversine 直线距离兜底 —— 两处互不影响。
