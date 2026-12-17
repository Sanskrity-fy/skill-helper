# XXL-JOB 调度中心：部署与接入

> 配套代码：`skill-user` 的 `XxlJobConfig` / `StatDailyJob` / `StatDailyServiceImpl`
> 配套 SQL：`sql/stat_daily_v3.sql`（业务表）、`sql/xxl_job_seed_skill_helper.sql`（调度配置）
> 启动脚本：`scripts/start-xxl-job-admin.ps1`
> **版本：3.4.1-SNAPSHOT**（执行器 `xxl-job-core` 与调度中心 `xxl-job-admin` 必须同版本）

---

## 0. 先理清两个角色

| 角色 | 是什么 | 在哪 |
|---|---|---|
| 调度中心 `xxl-job-admin` | 独立部署的 Web 应用，负责 cron 解析、触发、日志、告警 | 单独一个 java 进程，**不是本项目的微服务模块** |
| 执行器 Executor | `skill-user` 里的一个 Spring Bean（`XxlJobConfig`） | 随 `skill-user` 启动，同时监听 9999 端口 |

调用方向是 **调度中心 → 执行器**（HTTP 回调 `http://执行器ip:9999/`）。
所以「执行器能不能被调通」取决于调度中心能否访问执行器的 9999 端口，而不是反过来。

---

## 1. 本项目为什么是 3.4.1-SNAPSHOT 而不是官方的 2.4.2

本机**没有外网**（Maven / GitHub 均不可达），拿不到官方发行包；
而本地唯一可用的源码是 `D:\Computer_Science\xxl-job\xxl-job-master`，其版本为 **3.4.1-SNAPSHOT**。

xxl-job **2.x 与 3.x 的 admin ↔ executor 通信协议不兼容**，混用会表现为：
执行器一直「未上线」、或任务触发后没有执行日志 —— 且两边日志里都没有明确报错，极难排查。
所以两边必须同源同版本：

- `xxl-job-admin` 从这份源码打包；
- `xxl-job-core` 从同一份源码 `install` 进本地仓库；
- 本项目的 `skill-user/pom.xml` 依赖 `xxl-job-core:3.4.1-SNAPSHOT`。

换机器/换版本时，这三处必须一起动。

---

## 2. 构建（本机已做过一次，换机器才需要重来）

> 全部在 `D:\Computer_Science\xxl-job\xxl-job-master` 下执行。
> `JAVA_HOME` 必须是 **JDK 17+**（调度中心是 Spring Boot 4.0.5 / Spring 7）。
> 本机已验证可用：`D:\Computer_Science\JDK`（JDK 21）。

### 2.1 为什么要加那一串怪参数

| 参数 | 解决什么 |
|---|---|
| `-o` | 离线构建，本机无外网 |
| `-Daether.enhancedLocalRepository.trackingFilename=_none_` | 本地仓库里的构件是从仓库 id=`central` 缓存的，而当前 `settings.xml` 的镜像 id 是 `alimaven`。Maven 认为「不是从当前仓库下载的」，离线模式下直接拒绝使用，报 `has not been downloaded from it before`。把 tracking 文件名改掉等于让 Maven 忽略这些标记文件，直接信任本地已有构件 |
| `-P !release` | 根 pom 的 `release` profile 默认激活，会给所有模块挂上 `maven-gpg-plugin` / javadoc / central-publishing。其中 gpg 插件依赖 `bcprov-jdk18on:[1.81,1.82)`，本地没有 → 插件解析失败，构建在编译前就挂了。停用该 profile 即可（这几个插件只在正式发版时才需要） |

### 2.2 三条命令

```powershell
$env:JAVA_HOME = 'D:\Computer_Science\JDK'
Set-Location 'D:\Computer_Science\xxl-job\xxl-job-master'
$mvn = 'D:\Computer_Science\Maven\apache-maven-3.9.9\bin\mvn.cmd'
$common = @('-o','-B','-Daether.enhancedLocalRepository.trackingFilename=_none_','-P','!release','-DskipTests')

# 1) 执行器客户端装进本地仓库（本项目要依赖它）
& $mvn @common install -pl xxl-job-core

# 2) 父 pom 也装进去
#    admin 从本地仓库解析 xxl-job-core 时，会顺着它的 parent 去找 com.xuxueli:xxl-job:pom，
#    这个父 pom 不在仓库里就会报 Could not read artifact descriptor for xxl-job-core。
& $mvn @common -N install

# 3) 打包调度中心
& $mvn @common package -pl xxl-job-admin
```

产物：`xxl-job-admin/target/xxl-job-admin-3.4.1-SNAPSHOT.jar`

---

## 3. 建库

`xxl_job` 是调度中心的私有库，**不要**和 `user_db` / `skill_db` / `order_db` / `pay_db` 混在一起。

```powershell
$env:MYSQL_PWD='你的密码'
mysql -uroot --default-character-set=utf8mb4 -e "source D:/Computer_Science/xxl-job/xxl-job-master/doc/db/tables_xxl_job.sql"
```

脚本会自动 `CREATE DATABASE xxl_job` 并建 8 张表（group / registry / info / log / log_report / logglue / lock / user）。
默认管理员 **admin / 123456**（库里存的是 `Sha256Tool.sha256('123456')`，3.4.1 用的就是 SHA-256，不是 MD5）。

> 本机这个库早就建好了（还有另一个项目 `smart-acquisition-executor` 的历史数据）。

---

## 4. 启动调度中心

### 4.1 已经改好，直接 Run 就行

两个原本必须手工配置的坑，已经**直接改进了 xxl-job-admin 的源码默认值**，
所以无论是 IDEA 里点 Run，还是命令行 `java -jar`，都**不需要再传任何参数**：

| 原来必须配 | 现在 | 改在哪 |
|---|---|---|
| Program arguments `--server.port=8088` | 默认就是 8088 | `xxl-job-admin/src/main/resources/application.properties` 的 `server.port` |
| Environment variable `LOG_HOME=...` | 默认写相对路径 `./logs` | `xxl-job-admin/src/main/resources/logback.xml` 的 `log.path` |
| Module SDK 17+ | 项目 SDK 本来就是 21 | `.idea/misc.xml`（无需改动） |

**为什么这次是改源码、上次是建议用启动参数覆盖**：
`D:\Computer_Science\xxl-job\xxl-job-master` 是**下载的源码包，没有 `.git`**，
不存在「改了下游文件导致拉上游代码冲突」的问题，改默认值最省事，队友/换机器也不会漏配。

两个改动的原因（都写在文件注释里）：

1. **端口 8081 → 8088**：调度中心默认 8081，而 `skill-user` 也占 8081。两者是同机并存的进程，端口必须错开。
2. **`/data/applogs` → `./logs`**：官方 logback 写死 `${LOG_HOME:-/data/applogs}/xxl-job/xxl-job-admin.log`。Windows 下 `/data` 会解析成**当前盘根目录**（如 `D:\data`），普通用户对盘根没有写权限，logback 初始化直接抛
   `IllegalStateException: Logback configuration error detected ... 拒绝访问`，
   **整个应用起不来** —— 这个报错看起来像代码问题，实际只是日志路径。

   改成相对路径后：IDEA 里跑落在项目工作目录下的 `logs/`；命令行跑落在当前目录的 `logs/`；
   仍然可以用 `-DLOG_HOME=绝对路径` 或环境变量 `LOG_HOME` 覆盖。

> 改完这两处后**必须重新打包 jar**（`mvn ... package -pl xxl-job-admin`），
> 否则 `java -jar` 用的还是旧 jar 里的旧配置。IDEA 直接 Run 不受影响（用源码里的 resources）。

### 4.2 启动方式

**方式一：IDEA 里直接 Run `XxlJobAdminApplication`**
「Use classpath of module」选 `xxl-job-admin`，其余全默认。项目 SDK 已是 21，无需调整。

**方式二：脚本**

```powershell
powershell -ExecutionPolicy Bypass -File scripts\start-xxl-job-admin.ps1
```

脚本不加任何启动参数，只额外把 `LOG_HOME` 指到 `logs\xxl-job-admin`，
让调度中心日志和业务服务日志放在一起便于排查。想临时换端口：`-Port 8099`。

**方式三：裸 java**

```powershell
$env:JAVA_HOME = 'D:\Computer_Science\JDK'
java -jar D:\Computer_Science\xxl-job\xxl-job-master\xxl-job-admin\target\xxl-job-admin-3.4.1-SNAPSHOT.jar
```

### 4.3 访问

<http://127.0.0.1:8088/xxl-job-admin/auth/login>　账号 `admin / 123456`（登录后请改密码）。

> 注意登录页路径是 **`/auth/login`**，不是 2.x 时代的 `/toLogin` —— 3.x 把认证相关接口收到了 `/auth` 下。
> 直接访问 `/xxl-job-admin/` 会 302 跳到这里。

调度中心连库配置也在同一份 `application.properties` 里，本机已填好 `root/你的密码`。

---

## 5. 注册执行器与任务

两种方式，效果一样（后台那两个页面操作的就是这两张表）。

### 方式 A：SQL（可进版本库、可复现，推荐）

```powershell
mysql -uroot --default-character-set=utf8mb4 -e "source D:/Java/skill-helper/skill-helper/sql/xxl_job_seed_skill_helper.sql"
```

内容见 `sql/xxl_job_seed_skill_helper.sql`：注册执行器分组 `skill-helper-stat-executor` + 任务 `statDailyCollectHandler`。

### 方式 B：管理后台手工点

1. **执行器管理 → 新增**：AppName = `skill-helper-stat-executor`，名称任意，注册方式 = 自动注册
2. **任务管理 → 新增**：
   - 执行器选上面那个
   - 调度类型 = CRON，Cron = `0 0 1 * * ?`
   - **运行模式 = BEAN**，JobHandler = `statDailyCollectHandler`
   - 任务参数留空
   - 阻塞处理策略 = **丢弃后续调度**（统计是全量 upsert，两轮并行只会互相抢行锁）

AppName 必须与 `skill-user` 的 `xxl.job.executor.appname` 一字不差，
否则执行器注册上去了也会归到别的分组，界面看起来像「没上线」。

### 任务参数支持的写法（`StatDailyJob` 实现）

| 参数 | 含义 |
|---|---|
| 留空 / `yesterday` | 统计昨天（默认） |
| `today` | 统计今天（演示时想立刻看到数字用） |
| `2026-11-14` | 统计指定某天 |
| `2026-11-01~2026-11-14` | 补一段区间（最多 92 天） |

---

## 6. 启动业务服务

执行器挂在 `skill-user` 上，配置已经写好在 `skill-user/src/main/resources/application.yml`：

```yaml
xxl:
  job:
    enabled: true                                     # 关键开关，当前仓库里就是 true
    admin:
      addresses: http://127.0.0.1:8088/xxl-job-admin
    access-token: default_token                        # 必须与调度中心一致
    executor:
      appname: skill-helper-stat-executor
      address:                                         # 留空则由 ip:port 自动拼注册地址
      ip: 127.0.0.1
      port: 9999
      logpath: ./logs/xxl-job/jobhandler
      logretentiondays: 30
```

`enabled: false` 时 `XxlJobConfig` 整个不装配（`@ConditionalOnProperty`），
`@XxlJob` 注解就只是个不起作用的普通注解，服务照常启动 —— 这是本地开发想要的行为。

**统计任务还要能调到另外两个服务，所以三个都要起：**

```powershell
$env:JAVA_HOME = 'D:\Computer_Science\JDK'
# 三个各自开一个窗口/终端
java -jar skill-order\target\skill-order-1.0-SNAPSHOT.jar        # 8083
java -jar skill-service\target\skill-service-1.0-SNAPSHOT.jar    # 8082
java -jar skill-user\target\skill-user-1.0-SNAPSHOT.jar          # 8081 + 执行器 9999
```

启动后回调度中心「执行器管理」，应看到该执行器有一条 OnLine 地址 `http://127.0.0.1:9999/`。

---

## 7. 验证（本机已实测通过）

```sql
-- 执行器是否注册上来
SELECT registry_group, registry_key, registry_value, update_time FROM xxl_job.xxl_job_registry;

-- 调度日志：trigger_code=200 且 handle_code=200 才算真的跑成功
SELECT id, job_id, executor_address, trigger_time, trigger_code, handle_code, handle_msg
FROM xxl_job.xxl_job_log WHERE job_id = 6 ORDER BY id DESC LIMIT 5;

-- 采集结果
SELECT stat_date, source_service, dim_type, dim_id, total_user_count,
       total_order_count, total_gmv, on_sale_skill_count, collect_status, fail_reason
FROM user_db.t_stat_daily WHERE stat_date = CURDATE() - INTERVAL 1 DAY
ORDER BY source_service, dim_type;
```

实测记录：

```
id 146 | trigger_time 00:29:00 | trigger_code 200 | handle_code 200 | 共 1 天，成功 1 天，写入/更新 4 行
id 145 | trigger_time 00:28:00 | trigger_code 200 | handle_code 200 | 共 1 天，成功 1 天，写入/更新 4 行
id 144 | trigger_time 00:27:00 | trigger_code 500 |   ← 执行器还没注册上，属正常
```

**不用等 cron 的第二种触发方式**（答辩兜底、临时补数）：

```bash
curl -X POST "http://localhost:8080/user/stat/collect?begin=2026-11-01&end=2026-11-14" \
     -H "X-User-Id: 2"          # 直连 8081 时用这个头；走网关则用 Authorization: Bearer <token>
```

这条 REST 接口与 XXL-JOB 走的是同一套 `StatDailyService.collectRange()`，结果完全一致。
需要 `stat:manage` 权限；看板接口 `GET /user/stat/overview`、`GET /user/stat/trend` 需要 `stat:view`。

---

## 8. 常见问题

### 执行器一直「未上线」

按顺序查：

1. `skill-user` 的 `xxl.job.enabled` 是否真的为 `true`（**改完 yml 要重新打包**，`java -jar` 跑的是 jar 内的副本，改源码 yml 不重新打不会生效 —— 这个坑本项目踩过）；
2. `xxl.job.executor.appname` 与执行器管理里的 AppName 是否一字不差；
3. `xxl.job.access-token` 与调度中心 `xxl.job.accessToken` 是否一致 —— 不一致时注册请求被静默拒绝，**两边日志都没有明确报错**，这是最难查的一种；
4. 9999 端口是否被占用（`netstat -ano | findstr :9999`）；
5. 调度中心版本与 `xxl-job-core` 版本是否一致（2.x 与 3.x 协议不兼容）。

### 调度中心启动即失败，报 `Logback configuration error detected ... 拒绝访问`

`LOG_HOME` 指向了不可写的盘根目录。用 `scripts/start-xxl-job-admin.ps1` 启动，或自己设置
`$env:LOG_HOME='D:\Java\skill-helper\skill-helper\logs\xxl-job-admin'`。

### 调度中心启动报 `UnsupportedClassVersionError`

用了 JDK 8。调度中心需要 JDK 17+。

### 任务触发成功（trigger_code=200）但执行失败（handle_code=500）

看 `xxl_job_log.handle_msg`。如果是「部分来源失败」，说明 order 或 service 没起 ——
统计是跨服务采集的，三个服务都得在。此时 `t_stat_daily` 里失败来源的当天行**不会写 0**，
而是把 `collect_status` 标成 2 并记 `fail_reason`，看板会显示「数据缺失」而不是假的 0。

### 接口返回 403

`admin` 角色缺 `stat:view` / `stat:manage`。由 `sql/stat_daily_v3.sql` Part 1.2 授予；
权限码有 Redis 缓存（`auth:perms:user:{id}`，10 分钟），改完权限要重新登录或删掉该 key。

### 另一个项目的任务在乱触发

本机 `xxl_job` 库里还留着 `smart-acquisition-executor` 的任务（原 `trigger_status=1`，每分钟触发）。
**部署时已置为 0（停止）**。需要恢复的话：

```sql
UPDATE xxl_job.xxl_job_info SET trigger_status=1 WHERE id=5;
```

---

## 9. 为什么用 XXL-JOB 而不是 @Scheduled

| | `@Scheduled` | XXL-JOB |
|---|---|---|
| 集群多实例 | 每台机器都跑一遍，数据重复写 | 调度中心统一派发，可路由到指定实例 |
| 改 cron | 改代码 + 重新发版 | 后台点一下就改 |
| 手动补数 | 只能写临时接口或手敲 SQL | 支持任务参数，直接传日期区间 |
| 失败处理 | 只能自己 try-catch + 打日志 | 失败重试次数、超时、告警邮件、执行日志全都有 |
| 可观测性 | 翻应用日志 | 调度日志 / 执行日志分层，按天留存 |

统计任务属于「跑错了不容易发现、跑挂了更不容易发现」的类型，
可观测性比「少一个依赖」重要得多。

> 顺带说明：`skill-service` 里那个每 20 秒的 SSE 心跳（`ConsultPusher`）仍然用 `@Scheduled`。
> 它依赖本进程内存里的连接对象，天生不适合分布式调度，换 XXL-JOB 反而错。
> **两者并存是对的，不是没统一。**
