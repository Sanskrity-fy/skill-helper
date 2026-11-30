/**
 * 假的「OpenAI 兼容」模型服务，**仅用于本地验证 RAG 链路**，不参与产品功能。
 *
 * 为什么需要它：
 *   skill-rag 的向量化与问答都要调用外部模型接口。开发机/答辩机上不一定有 key，
 *   而「没有 key 就跑不了」意味着链路永远没被真跑过，等于没写完。
 *   这个脚本在本地起一个 :18080 的服务，实现两个接口：
 *     POST /v1/embeddings          文本 → 1024 维向量
 *     POST /v1/chat/completions    消息 → 回答（支持 stream:true 的 SSE）
 *   把 skill-rag 的 base-url 指过来，就能完整验证：
 *     「切分 → 向量化 → 存库 → 检索 → 拼提示词 → 流式回答」整条链路。
 *
 * 向量怎么造（这是关键，不能瞎造）：
 *   用「字符哈希袋 + 归一化」——把文本里每个汉字/字符哈希到 1024 维的某一维上累加，
 *   再除以模长。效果是：**字面重合度高的文本，余弦相似度就高**。
 *   对中文业务文本来说这个近似足够好，能验证「问退款 → 命中退款规则文档」是否成立。
 *   它当然不是真正的语义向量（同义词不会靠近），但它能把「检索代码写错了」暴露出来，
 *   而这正是本次要验证的东西。
 *
 * 回答怎么造：
 *   把收到的 system 提示词里「本轮无知识库资料」/「平台知识库资料」以及资料标题原样回显，
 *   这样一眼就能看出检索到底有没有命中、命中了哪几段。
 *
 * 用法： node scripts/mock-openai.mjs [port]
 */
import http from 'node:http'

const PORT = Number(process.argv[2] || 18080)
const DIM = 1024
/**
 * 可选：模拟「厂商限制单次 input 行数」（如阿里云百炼 text-embedding-v4 最多 10 行）。
 * 设成 3 之类的小值，就能验证 skill-rag 的「400 自动二分拆批」是否真的生效。
 * 用法： EMBED_MAX_BATCH=3 node scripts/mock-openai.mjs 18080
 */
const EMBED_MAX_BATCH = Number(process.env.EMBED_MAX_BATCH || 0)

/** 文本 → 归一化的 1024 维向量（字符哈希袋） */
function embed(text) {
  const v = new Float64Array(DIM)
  const s = String(text || '')
  for (let i = 0; i < s.length; i++) {
    const code = s.charCodeAt(i)
    if (code === 32 || code === 10 || code === 13 || code === 9) continue
    // 用两个不同质数散列到两维，减少碰撞造成的假相似
    const h1 = (code * 2654435761) % DIM
    const h2 = (code * 40503 + 977) % DIM
    v[h1] += 1
    v[h2] += 0.5
  }
  let norm = 0
  for (let i = 0; i < DIM; i++) norm += v[i] * v[i]
  norm = Math.sqrt(norm) || 1
  const out = new Array(DIM)
  for (let i = 0; i < DIM; i++) out[i] = v[i] / norm
  return out
}

function readBody(req) {
  return new Promise((resolve, reject) => {
    const chunks = []
    req.on('data', (c) => chunks.push(c))
    req.on('end', () => {
      try {
        resolve(JSON.parse(Buffer.concat(chunks).toString('utf8') || '{}'))
      } catch (e) {
        reject(e)
      }
    })
    req.on('error', reject)
  })
}

function json(res, code, obj) {
  const body = JSON.stringify(obj)
  res.writeHead(code, {
    'Content-Type': 'application/json; charset=utf-8',
    'Content-Length': Buffer.byteLength(body)
  })
  res.end(body)
}

/** 从收到的消息里摘出「检索命中了什么」，用于回显验证 */
function summarize(messages) {
  const system = messages.filter((m) => m.role === 'system').map((m) => m.content).join('\n')
  const user = messages.filter((m) => m.role === 'user').map((m) => m.content).join(' / ')
  const lines = []

  if (system.includes('本轮无知识库资料')) {
    lines.push('检索结果：无命中（本轮无知识库资料）')
  } else {
    const titles = [...system.matchAll(/【资料 \d+】来源：(.+?)（第 (\d+) 段，相似度 ([\d.]+)）/g)]
    lines.push(`检索结果：命中 ${titles.length} 段`)
    titles.forEach((m) => lines.push(`  · ${m[1]} 第 ${Number(m[2]) + 1} 段（${m[3]}）`))
  }
  const hitWords = /用户本次提问命中了平台敏感词：(.+?)。/.exec(system)
  if (hitWords) lines.push(`敏感词：${hitWords[1]}`)

  const systemLen = system.length
  lines.push('')
  lines.push(`收到的上下文：system ${systemLen} 字，历史消息 ${messages.length - 2} 条`)
  lines.push(`用户提问：${user}`)
  lines.push('')
  lines.push('（这是本地假模型返回的内容，仅用于验证 RAG 链路是否打通。）')
  return lines.join('\n')
}

const server = http.createServer(async (req, res) => {
  const url = (req.url || '').split('?')[0]

  // ------------------------------------------------------------------
  // 顺带扮演一下 skill-user 的 /internal/auth/{userId}，
  // 这样本地不起 Nacos + skill-user 也能验证「角色分流」和「ai:manage 鉴权」。
  // userId=2（yuhang）给管理员角色与 ai:manage 权限，其他人给客户角色。
  // ------------------------------------------------------------------
  if (req.method === 'GET' && url.startsWith('/internal/auth/')) {
    const userId = Number(url.split('/').pop())
    const isAdmin = userId === 2
    console.log(`[internal/auth] userId=${userId} admin=${isAdmin}`)
    return json(res, 200, {
      code: 200,
      msg: '操作成功',
      data: {
        userId,
        roleCodes: isAdmin ? ['admin'] : ['customer'],
        permissionCodes: isAdmin
          ? ['ai:manage', 'stat:view', 'user:manage', 'role:manage']
          : ['order:create']
      }
    })
  }

  if (req.method === 'POST' && url.endsWith('/embeddings')) {
    let body
    try {
      body = await readBody(req)
    } catch {
      return json(res, 400, { error: { message: 'bad json' } })
    }
    const input = Array.isArray(body.input) ? body.input : [body.input]
    if (EMBED_MAX_BATCH > 0 && input.length > EMBED_MAX_BATCH) {
      console.log(`[embeddings] 拒绝：${input.length} 行 > 上限 ${EMBED_MAX_BATCH}`)
      return json(res, 400, {
        error: {
          message: `batch size is invalid, it should be not greater than ${EMBED_MAX_BATCH}`,
          type: 'invalid_request_error'
        }
      })
    }
    const data = input.map((text, index) => ({ object: 'embedding', index, embedding: embed(text) }))
    console.log(`[embeddings] ${input.length} 条，示例长度=${String(input[0] || '').length}`)
    return json(res, 200, {
      object: 'list',
      model: body.model || 'mock-embedding',
      data,
      usage: { prompt_tokens: 0, total_tokens: 0 }
    })
  }

  if (req.method === 'POST' && url.endsWith('/chat/completions')) {
    let body
    try {
      body = await readBody(req)
    } catch {
      return json(res, 400, { error: { message: 'bad json' } })
    }
    const messages = body.messages || []
    const answer = summarize(messages)
    console.log(`[chat] stream=${!!body.stream} messages=${messages.length}`)

    if (!body.stream) {
      return json(res, 200, {
        id: 'mock-' + Date.now(),
        object: 'chat.completion',
        model: body.model || 'mock-chat',
        choices: [{ index: 0, message: { role: 'assistant', content: answer }, finish_reason: 'stop' }],
        usage: { prompt_tokens: 100, completion_tokens: 50, total_tokens: 150 }
      })
    }

    res.writeHead(200, {
      'Content-Type': 'text/event-stream; charset=utf-8',
      'Cache-Control': 'no-cache',
      Connection: 'keep-alive'
    })
    // 按 12 字一段推送，模拟真实流式输出的节奏
    const step = 12
    const send = (delta) =>
      res.write(
        `data: ${JSON.stringify({
          id: 'mock-' + Date.now(),
          object: 'chat.completion.chunk',
          model: body.model || 'mock-chat',
          choices: [{ index: 0, delta: { content: delta }, finish_reason: null }]
        })}\n\n`
      )
    for (let i = 0; i < answer.length; i += step) {
      send(answer.slice(i, i + step))
      await new Promise((r) => setTimeout(r, 15))
    }
    res.write(
      `data: ${JSON.stringify({
        id: 'mock',
        object: 'chat.completion.chunk',
        model: body.model || 'mock-chat',
        choices: [{ index: 0, delta: {}, finish_reason: 'stop' }],
        usage: { prompt_tokens: 100, completion_tokens: 50, total_tokens: 150 }
      })}\n\n`
    )
    res.write('data: [DONE]\n\n')
    res.end()
    return
  }

  json(res, 404, { error: { message: 'not found: ' + url } })
})

server.listen(PORT, '127.0.0.1', () => {
  console.log(`mock OpenAI server on http://127.0.0.1:${PORT}/v1`)
})
