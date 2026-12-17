# 手机号 / 邮箱验证码 —— 实现说明与论文口径

## 1. 一句话现状

| 通道 | 是否真的发出去 | 说明 |
| --- | --- | --- |
| **邮箱** | ✅ 真发 | 走 SMTP，配好 `skillhelper.mail.*` 即可收到真实邮件 |
| **手机号** | ⚠️ 开发模式 | 不发短信：验证码只写服务端日志，并（在本地开了 `echo-code` 时）直接显示在页面上 |

短信这块**必须如实写进论文**，不能写成「已实现短信验证」。

原因是外部资质而不是代码：国内短信通道要求 **企业实名认证 + 短信签名报备 + 模板审核**，
个人开发者拿不到资质，审核通常 1~2 天且按条计费。
代码层面已经把它做成可插拔的（见第 5 节），拿到资质后只加一个类，上层一行不用改。

## 2. 需要配置什么

### 2.1 邮箱（要真发就填这两行）

`skill-common/src/main/resources/application-dev-secret.yml`（该文件不入库）：

```yaml
mail:
  username: your-account@qq.com
  password: 授权码          # 不是登录密码！
```

怎么拿授权码：

- **QQ 邮箱**：设置 → 账户 → POP3/SMTP 服务 → 开启 → 生成授权码
- **163 邮箱**：设置 → POP3/SMTP/IMAP → 开启 → 新增授权密码

用登录密码去连会直接报 `535 认证失败`，这是首次配置最常见的坑。

SMTP 参数在 `skill-user/src/main/resources/application.yml` 的 `skillhelper.mail` 下，
默认是 QQ 邮箱 `smtp.qq.com:465`（SSL）。换服务商只改 `host` / `port`：

| 服务商 | host | port | ssl / starttls |
| --- | --- | --- | --- |
| QQ 邮箱 | smtp.qq.com | 465 | ssl=true |
| 163 邮箱 | smtp.163.com | 465 | ssl=true |
| Gmail | smtp.gmail.com | 587 | starttls=true（ssl 要关掉） |

> 465 走 SSL、587 走 STARTTLS，两个同时打开会握手失败。代码里按配置二选一。

### 2.2 开发模式回显（演示时按需打开）

`application.yml` 与 `application-dev-secret.yml` 里**默认都是关闭的**（当前只走真实邮箱），
需要答辩演示「拿到码 → 填码」的完整流程时，再手动把本机的 `echo-code` 改成 `true`：

```yaml
skillhelper:
  verify-code:
    echo-code: true     # 把验证码直接回显到页面
    fixed-code:         # 填了固定值则所有验证码都等于它（自动化测试用）
```

部署到任何别人能访问的机器前**必须改回 `false`** —— 否则谁调一次「获取验证码」就能拿到码，
验证码就完全没意义了。

### 2.3 Redis 必须启动

验证码、冷却、每日计数全在 Redis 里。Redis 没起时接口会明确返回
「验证码服务暂时不可用（Redis 连接失败）」而不是放行 —— 这是刻意的 fail-closed。

本机启动方式：

```powershell
D:\Computer_Science\redis\redis3.2\Redis-x64-3.2.100\redis-server.exe
```

## 3. 接口

### 3.1 发送验证码（公开，网关白名单）

```
POST /user/verify-code
{ "scene": "register" | "reset", "channel": "phone" | "email",
  "target": "手机号或邮箱", "username": "找回密码时必填" }
```

返回：

```json
{ "channel": "phone", "targetMasked": "139****0001",
  "cooldownSeconds": 60, "expireSeconds": 300,
  "notice": "【开发模式】验证码未真正发送给用户，已直接回显：867743…",
  "debugCode": "867743" }
```

`debugCode` 只在 `echo-code=true` 时出现，生产环境恒为 `null`。

### 3.2 注册时带上验证码

`POST /user/register` 的请求体新增 `phoneCode` / `emailCode`。

### 3.3 找回密码

```
POST /user/password/forget/verify   { username, contact, verifyCode }  → 返回 resetToken
POST /user/password/forget/reset    { resetToken, newPassword }
```

> 早期版本第一步用的是**图形验证码**，现在换成了发往手机/邮箱的真实验证码。
> 「能收到发往该联系方式的码」才是真正证明身份，图形验证码做不到这一点，所以被替换掉了。
> 登录接口的图形验证码**没有动**，仍然保留。

## 4. 三个安全设计（论文可以展开写）

### 4.1 手机号优先

注册时如果手机号和邮箱都填了，**只校验手机号验证码**。

理由：手机号是更强的身份凭证（SIM 卡在本人手上），邮箱在本系统里只作为找回密码的备用通道。
让用户为一次注册收两条验证码、解两次，收益是零。这个取舍要写清楚，不能宣称「手机和邮箱均已验证」。

### 4.2 限流三道闸

| 闸门 | 默认值 | 挡住什么 |
| --- | --- | --- |
| 同一目标（同场景）冷却 | 60 秒 | 手抖连点、简单脚本 |
| 同一目标每日上限 | 10 条 | 拿某个邮箱当靶子反复轰炸 |
| **同一 IP 每日上限** | 30 条 | **换着目标批量发（主要防线）** |

为什么不加图形验证码：图形验证码防的是「机器批量提交」，而这层已经被 IP 日上限覆盖；
再加一张图意味着用户每点一次「获取验证码」都要先解一张图，演示时体验很差。
真要上生产，正确做法是把图形验证码加回来（`captchaId` / `captchaCode` 两个字段接上即可）。

### 4.3 输错次数上限与一次性消费

- 同一个码输错 5 次立即作废：6 位数字只有 100 万种组合，不限次数等于没设验证码。
- 校验通过即删除：同一个码不能被重放。
- 冷却 key 与验证码 key **分开存**：否则「码被作废」会连带冷却失效，等于允许无限刷新重试次数。

### 4.4 场景隔离

Redis key 是 `verify:code:{场景}:{通道}:{目标}`，注册和找回密码的码互不通用。
不隔离的话，注册时拿到的码就能通过找回密码的校验 —— 一个小号凭证直接升级成
「改任意账号密码」的凭证。

### 4.5 发送失败必须回滚

顺序是「先写 Redis → 再投递 → 投递失败则删除」。
反过来会有竞态：邮件比 Redis 写入先到，用户立刻填码却校验失败，而这种失败极难复现。
更不能出现「接口说发送成功、实际没发出去」—— 用户会一直等一个不存在的码。

## 5. 将来接真实短信怎么做

新增一个实现类，把 `supports()` 返回 `ContactChannel.PHONE` 即可，
`VerifyCodeServiceImpl` 会自动优先用它（而不是兜底的 `DevCodeNotifier`）：

```java
@Component
public class AliyunSmsCodeNotifier implements CodeNotifier {
    @Override public ContactChannel supports() { return ContactChannel.PHONE; }
    @Override public boolean available() { return accessKeyId 和 signName 都配好了; }
    @Override public void send(String target, String code, VerifyScene scene, int ttl) {
        // 调 aliyun Dysmsapi SendSms，模板参数里放 code
    }
}
```

上层（限流、冷却、校验、注册、找回密码）**一行都不用改**。

## 6. 已实测的完整链路

在本地起了真实的 skill-user + Redis，用 curl 逐条验证（测试账号已删除）：

| 场景 | 结果 |
| --- | --- |
| 手机号发码 | 返回 `debugCode=867743`、`targetMasked=139****0001`、冷却 60 秒 |
| 60 秒内重发 | `1013` 验证码发送过于频繁（还需等待 59 秒） |
| 手机号格式错误 | `1016` 手机号格式不正确 |
| 邮箱发码（未配 SMTP，且当时开了 echo-code） | 降级为开发模式回显，`targetMasked=v***1@example.com`；`echo-code=false` 时会明确报「邮件服务未配置」，不会假装发送成功 |
| 用错误验证码注册 | `1012` 验证码错误，还可以再试 4 次 |
| **手机号优先**（手机+邮箱都填，只给手机码） | 注册成功 |
| 找回密码时联系方式与账号不匹配 | `400` 账号与手机号/邮箱不匹配（不发码） |
| 找回密码：发码 → 换 token → 重置 | 三步全通 |
| **用新密码重新登录** | 登录成功（证明重置真的生效） |
| Redis 未启动时 | `5001` 验证码服务暂时不可用（Redis 连接失败）—— fail-closed，不放行 |

## 7. 改动清单

**后端（skill-user）**

- `config/VerifyCodeProperties.java`、`config/MailProperties.java`（新增配置类）
- `enums/VerifyScene.java`、`enums/ContactChannel.java`
- `notify/CodeNotifier.java`（SPI）、`notify/SmtpCodeNotifier.java`（真发邮件）、`notify/DevCodeNotifier.java`（开发模式）
- `service/VerifyCodeService.java` + `impl/VerifyCodeServiceImpl.java`
- `utils/ContactMask.java`（日志与提示里的联系方式脱敏）
- `dto/SendVerifyCodeDto.java`；`RegisterDto` 加 `phoneCode`/`emailCode`；`ResetPasswordVerifyDto` 用 `verifyCode` 替换图形验证码字段
- `TUserController` 新增 `POST /user/verify-code`；`TUserServiceImpl` 增加 `sendVerifyCode` 与注册时的验证码校验
- `pom.xml` 增加 `jakarta.mail-api` / `angus-mail`（版本必须手写，见文件内注释）
- `application.yml` 增加 `skillhelper.verify-code` 与 `skillhelper.mail`

**公共 / 网关**

- `skill-common` 的 `ResultCode` 新增 1012~1016
- `skill-gateway` 白名单加入 `/user/verify-code`

**前端**

- `components/VerifyCodeField.vue`（新增：输入框 + 获取验证码按钮 + 60 秒倒计时 + 开发模式回显）
- `views/RegisterView.vue`（手机号/邮箱两个验证码位，手机优先）
- `views/LoginView.vue`（找回密码用验证码替换图形验证码）
- `api/user.js` 新增 `sendVerifyCode`
