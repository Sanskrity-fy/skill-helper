# RAG 智能问答模块 —— 配置与验收说明

## 1. 用到的框架与选型理由

| 位置 | 选型 | 为什么 |
| --- | --- | --- |
| RAG 框架 | **langchain4j 1.1.0** | 项目是 Java/Spring Cloud 微服务，用 Python LangChain 会多一个进程 + 一次 HTTP 跳转，还要额外维护一套 Python 环境。langchain4j 提供 `Document` / `DocumentSplitter` / `TextSegment` / `EmbeddingModel` / `ChatModel` / `EmbeddingStore` 这些抽象，正好覆盖本项目需要的部分。 |
| 对话大模型 | **DeepSeek `deepseek-chat`** | 价格低、OpenAI 兼容、中文好。`deepseek-reasoner` 会先输出思维链，客服场景不需要，既慢又贵。 |
| 向量模型 | **不是 DeepSeek**（见下） | DeepSeek 官方只有 `/chat/completions`，**没有 `/embeddings` 接口**，所以向量化必须另找一家。 |
| 向量存储 | **MySQL 8.0 + 应用层余弦相似度** | 见第 4 节。 |

### 向量模型怎么选（重点）

本模块把向量模型做成「任意 OpenAI 兼容 `/v1/embeddings`」的可配置项，以下任意一家改 `base-url` + `model` + `dimension` 即可：

| 服务 | base-url | model | 维度 | 说明 |
| --- | --- | --- | --- | --- |
| 阿里云百炼 | `https://dashscope.aliyuncs.com/compatible-mode/v1` | `text-embedding-v4` | 1024 | **当前默认**。开通送 100 万 token / 90 天，整库灌一次约 2 万 token |
| 硅基流动 | `https://api.siliconflow.cn/v1` | `BAAI/bge-m3` | 1024 | 有免费额度，中文检索效果好 |
| 智谱开放平台 | `https://open.bigmodel.cn/api/paas/v4` | `embedding-3` | 1024 | |
| 本地 Ollama | `http://127.0.0.1:11434/v1` | `bge-m3` | 1024 | **完全离线**，答辩机器不给外网时用这个；模型约 1.2GB，`api-key` 随便填非空字符串 |

推荐 `text-embedding-v4`（百炼）或 `BAAI/bge-m3`：都是 1024 维、中文强，换服务时 `dimension` 不用改，
只需重建一次知识库。

> ⚠️ **换服务必须 base-url 和 api-key 一起换。** 各家密钥互不承认：
> 拿百炼的 key 去请求硅基流动的地址，对方只会回 `code 30014 "Token is invalid."`，
> 看起来很像是密钥填错了，实际是「key 和地址不是同一家」。
> 各家的 key 形态也不一样，别拿长度当判据——DeepSeek 是 `sk-`+32 位（35 字符），
> 百炼新版是 `sk-ws-` 开头、含点号、约 116 字符，硅基流动是 `sk-` 加一长串字母数字。
> 出问题先跑 `/internal/rag/test`：它会打印两边 key 的指纹（前 6 + 后 4 + 字符数）
> 和上游返回的原始错误，一眼能看出是「key 不对」还是「地址不对」。

> 换向量模型后**必须重建知识库**。代码已经处理了这件事：切片表里存了 `embedding_model`，
> 重建时「内容哈希相同 **且** 模型名相同」才复用向量，否则自动重算（见第 5 节）。

## 2. 怎么配密钥

密钥不写进 `application.yml`，写进 `skill-common/src/main/resources/application-dev-secret.yml`（该文件已在 `.gitignore` 中，不入库）：

```yaml
ai:
  chat-api-key: sk-xxxxxxxx          # https://platform.deepseek.com/api_keys
  embedding-api-key: sk-ws-xxxx      # 百炼控制台 API-KEY 页创建；新版 key 只在创建弹窗里完整显示一次
```

填完必须重启 skill-rag（这份 yml 在 skill-common 的 classpath 上），然后跑一次自检确认：

```powershell
curl http://127.0.0.1:8084/internal/rag/test
```

任一项为空时服务**照常启动**，只是 `/rag/admin/status` 会明确告诉你缺哪个，
问答接口返回 `1501 智能助手尚未配置可用的大模型`。
这样设计的理由：缺密钥是配置问题，不该导致整个服务起不来、连带管理页面都打不开。

## 3. 怎么把知识库灌进去

三种方式，任选：

1. **启动自动灌**：`skillhelper.ai.rag.auto-ingest=true`（默认），且切片表为空、向量密钥已配 → 启动时自动切分 + 向量化。
2. **管理端**：登录管理员 → 左侧「AI 知识库」→「增量重建」或「强制全量重建」。
3. **脚本/部署**：`POST http://127.0.0.1:8084/internal/rag/ingest?force=false`（`/internal/**` 网关不路由，只允许同机访问）。

知识文档在 `skill-rag/src/main/resources/docs/*.md`（8 份业务文档）。
改完 md 后点一次「增量重建」即可，只有改动过的片段会重新向量化。

## 4. 为什么向量存 MySQL（而不是 Milvus / pgvector）

1. **环境成本**：答辩机器上只需要已经装好的 MySQL 8.0，不多一个「没启动就演示不了」的失败点。
2. **数据量对得上**：8 份文档切完约 50~60 个片段（当前实测 52 条），
   1024 维 float32 ≈ 4KB/条，全量约 200KB，启动时装进内存做暴力点积是毫秒级。
   这个规模上专业向量库的近似最近邻索引优势体现不出来，反而牺牲了「可解释性」。
3. **MySQL 8.0 的客观限制**：没有原生 `VECTOR` 类型和向量索引（MySQL 9 才有），
   所以向量以 `LONGBLOB` 存 float32 小端字节串，相似度在应用层算。
4. **可替换性**：`MySqlEmbeddingStore` 实现的是 langchain4j 的 `EmbeddingStore` 接口，
   将来数据量涨到十万级，换 Milvus 只替换这一个类，上层 `RagRetrieveService` 一行不用改。

关键是检索链路**完全不查数据库**：切片 + 向量在启动后一次性装进内存缓存，
任何写入 / 重建后精确失效重载，不做 TTL 猜测（避免「新旧混用」窗口）。

## 5. 数据表一览（`rag_db`）

| 表 | 作用 |
| --- | --- |
| `t_ai_role_prompt` | 三套角色系统提示词（customer / provider / admin）+ 各自的模型参数覆盖 |
| `t_ai_sensitive_word` | 违规词库，`action=1` 拦截 / `action=2` 仅记录 |
| `t_rag_doc_info` | 知识文档元信息 + `role_scope`（哪些角色能检索到）+ 向量化状态 |
| `t_rag_doc_chunk` | **切片与向量**：`content` / `embedding`(LONGBLOB) / `dim` / `norm` / `content_hash` / `embedding_model` |
| `t_ai_chat_session` | 会话（`user_role` 是创建时的角色快照） |
| `t_ai_chat_msg` | 消息 + `ref_docs`（本轮依据了哪些片段）+ token 用量 + 耗时 |

建库脚本：`sql/rag_v1.sql`（幂等，可重复执行；幂等部分同时授予 admin `ai:manage` 权限）。

## 6. 已实测验证的链路

> 下表是当时的实测记录；`docs/08-管理员运营管理手册.md` 后来有过增补，
> 切片总数以管理端「AI 知识库 → 知识文档」页显示的数字为准，下面的 52 条是当时的快照。

| 验证点 | 结果 |
| --- | --- |
| 8 份文档切分向量化 | 52 条切片，`dim=1024`，`LENGTH(embedding)=4096` 字节 |
| 上下文重叠 150 字符 | SQL 比对 `RIGHT(chunk0,150) = LEFT(chunk1,150)` → **完全一致** |
| 增量重建 | 52/52 复用，0 次向量调用 |
| 换向量模型后重建 | 52/52 全部重算（模型名纳入复用判据） |
| **真实模型端到端** | 百炼 `text-embedding-v4` 检索 + DeepSeek 回答：问「支付失败了还能重新付款吗」→ 命中 4 段支付相关文档（相似度 0.69 / 0.68 / 0.68 / 0.67），回答给出了正确的状态前置条件、操作步骤与 4 类失败原因 |
| 检索命中（假模型阶段） | 字符哈希向量下同样能正确排序，用于验证「切分/存储/检索」代码本身 |
| 角色隔离 | 客户问运营问题 → 只命中 `scope=ALL` 文档；管理员 → 额外命中 `08-管理员运营管理手册` |
| 三套提示词分流 | 管理员账号 `greeting` 返回「运营助手」欢迎语与运营类推荐问题 |
| 违规词拦截（action=1） | 问「代考」→ 直接拒答，**不调用大模型**（token=0），命中词落库 |
| 违规词仅记录（action=2） | 问「加微信私下交易」→ 正常回答，命中词写进消息并注入提示词的「合规提醒」 |
| 多轮上下文 | 同一 `sessionId` 第二轮带上了上一轮 4 条历史消息 |
| 鉴权 | 无身份 → `1006`；有身份无权限 → `403`（fail-closed）；有 `ai:manage` → 200 |
| SSE 建流前失败 | 知识库为空时返回可解析的 `error` 事件 + `code:1503`，不再是 HTTP 500 空响应体 |
| 批量超限自愈 | 把假模型上限设为 3 条/批，日志出现「按 3+4 拆批重试」→「按 2+2」，最终 52 条一条不少 |

> 现在库里是**真实的百炼向量**（`embedding_model=text-embedding-v4`，52 条，全部 `parse_status=1`），
> 直接就能用，不需要重新灌。
>
> 另外保留了一个本地假模型服务 `scripts/mock-openai.mjs`，用于**在没有任何密钥时**验证链路：
> 它把文本按字符哈希成 1024 维向量（字面重合度高就相似），足以暴露「切分/存储/检索/拼提示词」
> 写错的问题，也能模拟厂商的批次上限。复现方式：
> ```powershell
> node scripts\mock-openai.mjs 18080          # 加 EMBED_MAX_BATCH=3 可模拟批次限制
> java -jar skill-rag\target\skill-rag-1.0-SNAPSHOT.jar --server.port=8094 ^
>   --spring.cloud.nacos.discovery.enabled=false ^
>   --skillhelper.user-service-url=http://127.0.0.1:18080 ^
>   --skillhelper.ai.chat.base-url=http://127.0.0.1:18080/v1 --skillhelper.ai.chat.api-key=mock ^
>   --skillhelper.ai.embedding.base-url=http://127.0.0.1:18080/v1 --skillhelper.ai.embedding.api-key=mock
> ```
> 用完记得清空 `rag_db` 里的假向量，否则切到真模型后会因为维度相同而被「复用」。

## 7. 前端

- **右下角悬浮机器人**：`components/AiChatWidget.vue`，挂在 `MainLayout` 里，因此只在登录后的页面出现。
  点击弹开面板，支持流式输出、参考来源、推荐问题、多轮对话、视角切换、停止生成。
- **AI 知识库管理页**：`views/AiKnowledgeView.vue`，`/ai-knowledge`，需要 `ai:manage` 权限。
  三个页签：知识文档（含切片详情）/ 角色提示词（可在线改）/ 违规词库（增删改）。
- 页面用懒加载拆包，客户和卖家不会下载只有管理员能看的代码。

> ⚠️ 新增了权限码 `ai:manage`，**管理员账号必须重新登录一次**才会在左侧看到「AI 知识库」菜单
> —— 权限码是登录时随登录响应下发的。

## 8. 注意事项

- `/rag/**` **不在**网关注册白名单里，必须登录才能用。
- `/rag/chat/stream` 是全项目唯一返回非 `Result` 信封的接口（SSE 流），前端对应地用 `fetch` + 流式读取。
- Q&A 的流式线程跑在独立线程池（`aiChatExecutor`，4 线程 + 64 队列），
  不会占用 Tomcat 工作线程；队列满时直接返回「当前咨询人数较多」，不让用户干等到超时。
- 用户级限流尚未做（同一用户可高频提问）。如果要做，建议在 `AiChatController#stream` 里
  用 Redis 做「每分钟 N 次」的计数，而不是在 Service 里加，避免影响管理端调用。
