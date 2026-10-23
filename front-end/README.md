# skill-helper 前端（front-end）

对应仓库内现有后端的 Vue 3 前端：把后端已实现的接口全部"点亮"，让接口层面的问题在页面上直接暴露出来，而不是等联调时靠猜。

技术栈：Vue 3（组合式 API）+ Vite + Vue Router + Pinia，模板/样式全部手写（无 TypeScript、无 UI 组件库）。

---

## 一、怎么跑起来

后端启动顺序：Nacos → MySQL / Redis →（可选）RabbitMQ → `skill-user`(8081) → `skill-service`(8082) → `skill-order`(8083) → `skill-pay`(8085) → `skill-gateway`(8080)。

```bash
cd front-end
npm install          # 依赖：vue / vue-router / pinia；dev：vite / @vitejs/plugin-vue
npm run dev          # http://127.0.0.1:5273
npm run build        # 产物在 dist/
```

浏览器只访问 `/api/**`，由 Vite dev server 代理到网关（网关未配 CORS，直连会被浏览器拦）：

```
/api/user/login  →  http://127.0.0.1:8080/user/login
```

改网关地址：`VITE_GATEWAY=http://192.168.1.10:8080 npm run dev`，或改 `src/api/request.js` 的 `BASE_URL`。

## 二、身份模型：只有角色，没有 userType

`t_user.user_type` 已删除（DDL：`sql/drop_user_type.sql`），身份只由 `t_user_role` 表达：

- 注册页角色卡片来自 `GET /user/roles/options`（网关白名单，未登录可调，只返回 customer / provider）；
- 选中后随 `roleId` 提交 `POST /user/register`，后端同一事务写 `t_user` + `t_user_role`；
- 服务端按同一份白名单再校验一次，改参数也注册不出管理员；
- 管理端新增用户不受白名单限制；
- 历史账号用 `sql/bind_legacy_roles.sql` 补绑（可重复执行）。

## 三、技能状态机（谁能改状态）

| 当前状态 | 卖家能做 | 管理端（`skill:audit`）能做 |
| --- | --- | --- |
| 0 待审核 | 只能改内容，**不能**改状态 | 通过 → 1 上架 / 驳回 → 2 下架 |
| 1 上架 | 下架 → 2 | 驳回 → 2 |
| 2 下架 | 重新提交审核 → 0 | 通过 → 1 上架 |

审核：`PUT /service/skill/audit` + `GET /service/skill/audit/page`（跨用户，默认筛 `status=0`）。

## 四、交易链路：下单 → 支付宝沙箱 → MQ → 确认完成

### 4.1 订单状态（严格对齐 `common` 的 `OrderStatusEnum`）

| 码 | 含义 | 谁会改 |
| --- | --- | --- |
| 1 | 待支付 | 下单时写入 |
| 2 | 支付中 | 发起支付宝支付时（skill-pay 调 order 内部接口） |
| 3 | 已支付 | 支付成功（MQ 消费 / 同步兜底） |
| 4 | 支付失败 | 支付失败或被关闭（MQ 消费 / 同步兜底） |
| 5 | 交易完成 | 买家点「确认完成」 |

> 建表时的列注释曾写成 0~4，已按枚举改成 1~5（`sql/` 里没有单独脚本，是直接 `ALTER TABLE ... MODIFY COLUMN` 更新的注释）。

所有状态更新都是**带前置状态的条件 UPDATE**：影响 0 行即视为「状态已变/重复消息」，因此支付宝通知重复投递天然幂等。

### 4.2 接口一览

| 场景 | 接口 | 说明 |
| --- | --- | --- |
| 技能市场 | `GET /service/skill/market/page` | 仅 `status=1`；支持 `categoryId`、`keyword`、`sort=priceAsc\|priceDesc`、分页；每行带类目名 + 卖家手机号 + 卖家默认地址 |
| 下单 | `POST /order/create` | body `{ items:[{skillId,num}], remark? }`，价格/卖家由服务端查技能快照得出 |
| 我的订单 | `GET /order/page`、`GET /order/{orderNo}` | 买家看自己的；订单详情带明细与状态流水 |
| 确认完成 | `PUT /order/{orderNo}/finish` | 仅「已支付」可用，确认后变「交易完成」 |
| 发起支付 | `POST /pay/alipay/create` | 返回支付宝 `formHtml` + `payUrl`（金额只认订单） |
| 主动查支付结果 | `POST /pay/alipay/query` | 收不到异步通知时的补偿，本地开发主要靠它 |
| 支付宝异步通知 | `POST /pay/alipay/notify` | 网关白名单，靠验签 + app_id 校验，不走 JWT |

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
| 登录 | `/login` | `POST /user/login` | 白名单 |
| 注册（先选角色） | `/register` | `GET /user/roles/options`、`POST /user/register` | 白名单 |
| 工作台 | `/dashboard` | `GET /user/me`、`POST /user/uploadAvatar` | 登录 |
| 收货/送货地址 | `/address` | `/user/address/**` | 登录 |
| 技能市场 | `/market` | `GET /service/skill/market/page` | 登录 + 客户或管理员 |
| 我的订单 | `/orders` | `/order/**` | 登录（买家视角） |
| 支付结果 | `/pay-result` | `POST /pay/alipay/query` | 登录（支付宝跳回） |
| 技能管理 | `/skills` | `/service/skill/**` | `skill:publish` + provider |
| 技能审核 | `/skill-audit` | `/service/skill/audit/**` | `skill:audit` |
| 类目管理 | `/categories` | `/service/category/**` | `skill:category:manage` |
| 角色与权限 | `/roles` | `/role/**`、`/permission/list` | `role:manage` |
| 用户管理 | `/users` | `GET /user/page`、`PUT /user/{id}/roles` | `user:manage` |
| 接口自检 | `/debug` | 逐个探测 GET 接口 | 登录 |

## 七、几个刻意的设计取舍

1. **权限只信后端**：roles/permissions 全部来自登录响应，前端从不解析 JWT 自己算权限；菜单隐藏只是体验，拦截在 `@RequiresPermission`。
2. **金额只信后端**：下单/支付接口都不接受金额，服务端查技能快照算价，`t_order_item` 保存下单时的价格快照。
3. **无 axios / 无 UI 库**：`src/api/request.js` 用 fetch 封装 Result 信封解包与 401 广播；`src/styles/main.css` 手写设计变量、表格、表单、模态框、Toast。
4. **403 说清原因**：路由守卫把缺失的权限码带到 `/forbidden?need=xxx`。

## 八、目录结构

```
front-end/
├─ index.html
├─ vite.config.js          # /api 代理到网关；端口 5273
└─ src/
   ├─ main.js              # 挂载 + 401 统一回登录页
   ├─ api/                 # request.js + user/role/category/skill/address/order/pay
   ├─ store/auth.js        # 登录态、roles/roleIds/permissions
   ├─ router/index.js      # 路由 + 权限守卫
   ├─ layouts/MainLayout.vue
   ├─ components/          # ToastHost / AppModal / PaginationBar
   ├─ views/               # Login Register Dashboard Address Market Orders PayResult Skills SkillAudit Categories Roles Users Debug Forbidden NotFound
   ├─ utils/               # constants.js / addressEntry.js / format.js / toast.js
   └─ styles/main.css
```

## 九、还没做的事

1. **退款**：`t_refund_record` 与订单退款态都还没有；`skill:refund:apply` / `order:refund:audit` 权限码已在库里但无接口。
2. **AI 客服**：`skill-rag` 只有实体类，没有 Controller，`/rag/**` 路由虽然配了但没有接口可调。
3. **下单时的收货地址快照**：`t_order` 没有 `address_id`，也没有收件人姓名/电话/地址快照。做履约时要补（`address_id` 供"再来一单"预填，快照防止用户改地址影响历史订单）。
4. **token 无刷新机制**：过期后统一回登录页（`reason=expired`）。
5. **没有自动化测试**：靠 `/debug` 页做接口连通性体检，靠 `sql/` 下的事务化校验脚本验证 SQL 行为。
