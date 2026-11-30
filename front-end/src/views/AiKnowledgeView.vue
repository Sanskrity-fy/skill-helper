<template>
  <div class="ai-page">
    <!-- 体检卡片 -->
    <section class="card">
      <div class="card__head">
        <div>
          <h2 class="card__title">运行状态</h2>
          <p class="card__desc">
            RAG 出问题的症状都是「答得不准」，但原因可能是密钥没配、向量没建、维度不对。
            这张卡片把这些关键量摊开，排查从「猜」变成「看」。
          </p>
        </div>
        <button class="btn btn--ghost btn--sm" type="button" :disabled="loading" @click="loadStatus">
          刷新
        </button>
      </div>

      <div v-if="status" class="kv">
        <div class="kv__item">
          <span class="kv__k">对话模型</span>
          <b class="kv__v">{{ status.chatModel || '—' }}</b>
          <span class="tag" :class="status.chatReady ? 'tag--ok' : 'tag--danger'">
            {{ status.chatReady ? '已就绪' : '未配置' }}
          </span>
        </div>
        <div class="kv__item">
          <span class="kv__k">向量模型</span>
          <b class="kv__v">{{ status.embeddingModel || '—' }}（{{ status.embeddingDimension }} 维）</b>
          <span class="tag" :class="status.embeddingReady ? 'tag--ok' : 'tag--danger'">
            {{ status.embeddingReady ? '已就绪' : '未配置' }}
          </span>
        </div>
        <div class="kv__item">
          <span class="kv__k">知识文档 / 切片</span>
          <b class="kv__v">{{ status.docCount }} 份 / {{ status.chunkCount }} 条</b>
        </div>
        <div class="kv__item">
          <span class="kv__k">切分参数</span>
          <b class="kv__v">每段 {{ status.segmentSize }} 字，重叠 {{ status.overlap }} 字符</b>
        </div>
        <div class="kv__item">
          <span class="kv__k">已装载到内存</span>
          <b class="kv__v">{{ status.cachedCount }} 条</b>
          <span class="kv__mute">{{ status.loadedAt ? fmtTime(status.loadedAt) : '尚未检索过' }}</span>
        </div>
        <div class="kv__item">
          <span class="kv__k">启用中的违规词</span>
          <b class="kv__v">{{ status.sensitiveWordCount }} 条</b>
        </div>
      </div>
      <p v-if="status" class="ai-page__summary">{{ status.summary }}</p>
      <p v-else-if="!loading" class="empty">还没有拿到状态，点「刷新」重试。</p>
    </section>

    <!-- 页签 -->
    <div class="ai-tabs">
      <button
        v-for="tab in TABS"
        :key="tab.key"
        class="ai-tabs__item"
        type="button"
        :class="{ 'ai-tabs__item--active': active === tab.key }"
        @click="active = tab.key"
      >{{ tab.title }}</button>
    </div>

    <!-- ============ 知识文档 ============ -->
    <section v-if="active === 'docs'" class="card">
      <div class="card__head">
        <div>
          <h2 class="card__title">知识文档</h2>
          <p class="card__desc">
            默认「增量重建」只重算改动过的片段（按内容 MD5 判断），所以点一次几乎是瞬间完成；
            强制重建会忽略缓存全量重算，会消耗向量模型的调用额度。
          </p>
        </div>
        <div class="row">
          <button class="btn btn--ghost btn--sm" type="button" :disabled="busy" @click="doIngestAll(false)">
            增量重建
          </button>
          <button class="btn btn--sm" type="button" :disabled="busy" @click="doIngestAll(true)">
            强制全量重建
          </button>
        </div>
      </div>

      <p v-if="ingestLog.length" class="ai-page__log">
        <span v-for="(line, i) in ingestLog" :key="i">{{ line }}</span>
      </p>

      <div class="table-wrap">
        <table class="data">
          <thead>
            <tr>
              <th>文档</th>
              <th>可见角色</th>
              <th>字数</th>
              <th>切片</th>
              <th>状态</th>
              <th>更新时间</th>
              <th>操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="doc in docs" :key="doc.id">
              <td>
                <b>{{ doc.docName }}</b>
                <div class="ai-page__code">{{ doc.docCode }}</div>
              </td>
              <td>
                <span class="tag" :class="doc.roleScope === 'ALL' ? 'tag--muted' : 'tag--warn'">
                  {{ doc.roleScope === 'ALL' ? '全部角色' : doc.roleScope }}
                </span>
              </td>
              <td>{{ doc.charCount }}</td>
              <td>{{ doc.chunkCount }}</td>
              <td>
                <span class="tag" :class="parseTone(doc.parseStatus)">{{ doc.parseStatusLabel }}</span>
                <div v-if="doc.failReason" class="ai-page__fail">{{ doc.failReason }}</div>
              </td>
              <td>{{ fmtTime(doc.updateTime) }}</td>
              <td class="row">
                <button class="btn btn--link btn--sm" type="button" @click="openChunks(doc)">切片</button>
                <button class="btn btn--link btn--sm" type="button" :disabled="busy" @click="doIngestOne(doc)">
                  重建
                </button>
              </td>
            </tr>
            <tr v-if="!docs.length">
              <td colspan="7" class="empty">还没有知识文档。</td>
            </tr>
          </tbody>
        </table>
      </div>
    </section>

    <!-- ============ 角色提示词 ============ -->
    <section v-else-if="active === 'prompts'" class="card">
      <div class="card__head">
        <div>
          <h2 class="card__title">角色系统提示词</h2>
          <p class="card__desc">
            三套提示词分别对应三种角色，保存后下一轮提问立即生效，不需要重启服务。
            留空的参数（温度 / 长度 / 检索条数 / 相似度阈值）使用全局默认值。
          </p>
        </div>
      </div>

      <div class="ai-page__prompts">
        <article v-for="p in prompts" :key="p.roleCode" class="ai-page__prompt">
          <header class="ai-page__prompt-head">
            <b>{{ p.roleName }}</b>
            <span class="tag tag--muted">{{ p.roleCode }}</span>
            <span class="ai-page__mute">{{ p.updateTime ? '更新于 ' + fmtTime(p.updateTime) : '' }}</span>
          </header>

          <div class="field">
            <label class="field__label">系统提示词</label>
            <textarea v-model="p.systemPrompt" class="input ai-page__textarea" rows="12" />
          </div>

          <div class="ai-page__grid">
            <div class="field">
              <label class="field__label">欢迎语</label>
              <input v-model="p.welcomeMsg" class="input" maxlength="200" />
            </div>
            <div class="field">
              <label class="field__label">推荐问题（用 | 分隔）</label>
              <input v-model="p.quickQuestionsText" class="input" />
            </div>
            <div class="field">
              <label class="field__label">温度</label>
              <input v-model="p.temperature" class="input" type="number" step="0.05" min="0" max="2" placeholder="默认" />
            </div>
            <div class="field">
              <label class="field__label">最大回答长度</label>
              <input v-model="p.maxTokens" class="input" type="number" min="1" placeholder="默认" />
            </div>
            <div class="field">
              <label class="field__label">检索条数</label>
              <input v-model="p.retrieveTopK" class="input" type="number" min="1" placeholder="默认" />
            </div>
            <div class="field">
              <label class="field__label">相似度阈值</label>
              <input v-model="p.minScore" class="input" type="number" step="0.01" min="0" max="1" placeholder="默认" />
            </div>
          </div>

          <div class="row row--end">
            <button class="btn btn--sm" type="button" :disabled="savingPrompt === p.roleCode" @click="savePrompt(p)">
              {{ savingPrompt === p.roleCode ? '保存中…' : '保存' }}
            </button>
          </div>
        </article>
      </div>
    </section>

    <!-- ============ 违规词 ============ -->
    <section v-else class="card">
      <div class="card__head">
        <div>
          <h2 class="card__title">违规词库</h2>
          <p class="card__desc">
            动作分两档：<b>拦截</b>会直接拒答整条提问（不消耗模型 token），用于违法违禁类；
            <b>仅记录</b>不打断对话，只把命中写进消息记录供运营查看，用于辱骂与导流类——
            用户抱怨一句就被拒答，体验比不拦更差。
          </p>
        </div>
      </div>

      <div class="ai-page__wordform">
        <div class="field">
          <label class="field__label">违规词</label>
          <input v-model="wordForm.wordText" class="input" maxlength="64" placeholder="如：代考" />
        </div>
        <div class="field">
          <label class="field__label">分类</label>
          <input v-model="wordForm.category" class="input" maxlength="32" placeholder="违法违禁" />
        </div>
        <div class="field">
          <label class="field__label">动作</label>
          <select v-model.number="wordForm.action" class="input">
            <option :value="1">拦截（拒答）</option>
            <option :value="2">仅记录</option>
          </select>
        </div>
        <div class="field">
          <label class="field__label">拦截提示语</label>
          <input v-model="wordForm.hitTip" class="input" maxlength="200" placeholder="留空用统一兜底文案" />
        </div>
        <button class="btn btn--sm" type="button" :disabled="savingWord" @click="submitWord">
          {{ wordForm.id ? '保存修改' : '新增' }}
        </button>
        <button v-if="wordForm.id" class="btn btn--ghost btn--sm" type="button" @click="resetWordForm">
          取消修改
        </button>
      </div>

      <div class="table-wrap">
        <table class="data">
          <thead>
            <tr>
              <th>违规词</th>
              <th>分类</th>
              <th>动作</th>
              <th>提示语</th>
              <th>状态</th>
              <th>操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="w in words" :key="w.id">
              <td><b>{{ w.wordText }}</b></td>
              <td>{{ w.category }}</td>
              <td>
                <span class="tag" :class="w.action === 1 ? 'tag--danger' : 'tag--muted'">
                  {{ w.action === 1 ? '拦截' : '仅记录' }}
                </span>
              </td>
              <td class="ai-page__tip">{{ w.hitTip || '—' }}</td>
              <td>{{ w.status === 1 ? '启用' : '停用' }}</td>
              <td class="row">
                <button class="btn btn--link btn--sm" type="button" @click="editWord(w)">修改</button>
                <button class="btn btn--link-danger btn--sm" type="button" @click="removeWord(w)">删除</button>
              </td>
            </tr>
            <tr v-if="!words.length">
              <td colspan="6" class="empty">还没有违规词。</td>
            </tr>
          </tbody>
        </table>
      </div>
    </section>

    <!-- 切片详情 -->
    <AppModal v-model="chunkVisible" :title="`切片详情 · ${chunkDoc?.docName || ''}`" width="760px">
      <p class="field__hint" style="margin-top: 0">
        共 {{ chunks.length }} 段。每段开头带上一段最后 {{ status?.overlap ?? 150 }} 个字符作为上下文重叠，
        所以第 2 段起会比原始段落长一些。
      </p>
      <div class="ai-page__chunks">
        <article v-for="c in chunks" :key="c.id" class="ai-page__chunk">
          <header class="ai-page__chunk-head">
            <b>第 {{ (c.chunkIndex ?? 0) + 1 }} 段</b>
            <span class="ai-page__mute">{{ c.charCount }} 字 · {{ c.dim }} 维 · 模长 {{ (c.norm ?? 0).toFixed(3) }}</span>
            <span class="tag" :class="c.embeddingStatus === 1 ? 'tag--ok' : 'tag--danger'">
              {{ c.embeddingStatus === 1 ? '已向量化' : '未完成' }}
            </span>
          </header>
          <pre class="ai-page__chunk-text">{{ c.content }}</pre>
          <p v-if="c.failReason" class="ai-page__fail">{{ c.failReason }}</p>
        </article>
        <p v-if="!chunks.length" class="empty">这份文档还没有切片。</p>
      </div>
      <template #footer>
        <button class="btn btn--ghost" type="button" @click="chunkVisible = false">关闭</button>
      </template>
    </AppModal>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import AppModal from '../components/AppModal.vue'
import { toast, toastError } from '../utils/toast'
import {
  deleteWord,
  getAiStatus,
  getChunks,
  getDocs,
  getPrompts,
  getWords,
  reingest,
  reingestOne,
  saveWord,
  updatePrompt
} from '../api/ai'

const TABS = [
  { key: 'docs', title: '知识文档' },
  { key: 'prompts', title: '角色提示词' },
  { key: 'words', title: '违规词库' }
]

const active = ref('docs')
const loading = ref(false)
const busy = ref(false)
const status = ref(null)
const docs = ref([])
const prompts = ref([])
const words = ref([])
const ingestLog = ref([])

const chunkVisible = ref(false)
const chunkDoc = ref(null)
const chunks = ref([])

const savingPrompt = ref('')
const savingWord = ref(false)
const wordForm = ref(emptyWordForm())

function emptyWordForm() {
  return { id: null, wordText: '', category: '违法违禁', action: 1, hitTip: '' }
}

/** 后端 LocalDateTime 序列化成 2026-11-30T12:29:55，这里只留到分钟并换空格 */
function fmtTime(value) {
  if (!value) return '—'
  const text = String(value).replace('T', ' ')
  return text.length > 16 ? text.slice(0, 16) : text
}

function parseTone(statusCode) {
  if (statusCode === 1) return 'tag--ok'
  if (statusCode === 2) return 'tag--danger'
  return 'tag--warn'
}

async function loadStatus() {
  loading.value = true
  try {
    status.value = await getAiStatus()
  } catch (e) {
    toastError(e, '读取运行状态失败')
  } finally {
    loading.value = false
  }
}

async function loadDocs() {
  try {
    docs.value = (await getDocs()) || []
  } catch (e) {
    toastError(e, '读取文档列表失败')
  }
}

async function loadPrompts() {
  try {
    const list = (await getPrompts()) || []
    // 推荐问题在库里是 | 分隔的字符串，编辑时用同样的形式最直观
    prompts.value = list.map((p) => ({
      ...p,
      quickQuestionsText: (p.quickQuestions || []).join('|')
    }))
  } catch (e) {
    toastError(e, '读取提示词失败')
  }
}

async function loadWords() {
  try {
    words.value = (await getWords()) || []
  } catch (e) {
    toastError(e, '读取违规词失败')
  }
}

async function doIngestAll(force) {
  if (force && !window.confirm('强制重建会忽略内容缓存、全量调用向量模型（会消耗额度），确定继续吗？')) {
    return
  }
  busy.value = true
  ingestLog.value = []
  try {
    const results = (await reingest(force)) || []
    ingestLog.value = results.map(
      (r) => `${r.docCode}：${r.message}${r.status === 1 ? '' : '（失败）'}`
    )
    const failed = results.filter((r) => r.status !== 1)
    if (failed.length) toast.warn(`${failed.length} 份文档失败，详情见上方日志`)
    else toast.success(`重建完成，共 ${results.reduce((n, r) => n + (r.totalChunks || 0), 0)} 段`)
    await Promise.all([loadStatus(), loadDocs()])
  } catch (e) {
    toastError(e, '重建失败')
  } finally {
    busy.value = false
  }
}

async function doIngestOne(doc) {
  busy.value = true
  try {
    const r = await reingestOne(doc.docCode)
    ingestLog.value = [`${r.docCode}：${r.message}`]
    if (r.status === 1) toast.success('已重建')
    else toast.warn(r.message || '重建失败')
    await Promise.all([loadStatus(), loadDocs()])
  } catch (e) {
    toastError(e, '重建失败')
  } finally {
    busy.value = false
  }
}

async function openChunks(doc) {
  chunkDoc.value = doc
  chunkVisible.value = true
  chunks.value = []
  try {
    chunks.value = (await getChunks(doc.id)) || []
  } catch (e) {
    toastError(e, '读取切片失败')
  }
}

async function savePrompt(p) {
  if (!p.systemPrompt || !p.systemPrompt.trim()) {
    return toast.warn('系统提示词不能为空')
  }
  savingPrompt.value = p.roleCode
  try {
    // 空字符串要转成 null：后端字段是 BigDecimal/Integer，
    // 传 "" 会绑定失败；null 才表示「用全局默认」
    const num = (v) => (v === '' || v === null || v === undefined ? null : Number(v))
    await updatePrompt({
      roleCode: p.roleCode,
      systemPrompt: p.systemPrompt,
      welcomeMsg: p.welcomeMsg,
      quickQuestions: String(p.quickQuestionsText || '')
        .split('|')
        .map((s) => s.trim())
        .filter(Boolean),
      temperature: num(p.temperature),
      maxTokens: num(p.maxTokens),
      retrieveTopK: num(p.retrieveTopK),
      minScore: num(p.minScore),
      status: p.status ?? 1
    })
    toast.success(`${p.roleName} 的提示词已保存，下一轮提问生效`)
    await loadPrompts()
  } catch (e) {
    toastError(e, '保存失败')
  } finally {
    savingPrompt.value = ''
  }
}

function editWord(w) {
  wordForm.value = {
    id: w.id,
    wordText: w.wordText,
    category: w.category,
    action: w.action,
    hitTip: w.hitTip || ''
  }
}

function resetWordForm() {
  wordForm.value = emptyWordForm()
}

async function submitWord() {
  if (!wordForm.value.wordText || !wordForm.value.wordText.trim()) {
    return toast.warn('请填写违规词')
  }
  savingWord.value = true
  try {
    await saveWord({ ...wordForm.value, status: 1 })
    toast.success('已保存')
    resetWordForm()
    await Promise.all([loadWords(), loadStatus()])
  } catch (e) {
    toastError(e, '保存失败')
  } finally {
    savingWord.value = false
  }
}

async function removeWord(w) {
  if (!window.confirm(`确定删除违规词「${w.wordText}」吗？`)) return
  try {
    await deleteWord(w.id)
    toast.success('已删除')
    await Promise.all([loadWords(), loadStatus()])
  } catch (e) {
    toastError(e, '删除失败')
  }
}

onMounted(async () => {  await loadStatus()
  await Promise.all([loadDocs(), loadPrompts(), loadWords()])
})
</script>

<style scoped>
.ai-page {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.ai-page__summary {
  margin: 10px 0 0;
  padding: 8px 10px;
  border-left: 3px solid var(--accent);
  background: var(--brand-soft);
  font-size: 12.5px;
  color: var(--ink-soft);
}

/* ===== 状态卡片 ===== */
.kv {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(260px, 1fr));
  gap: 1px;
  background: var(--line);
  border: 1px solid var(--line);
  margin-top: 10px;
}

.kv__item {
  display: flex;
  flex-wrap: wrap;
  align-items: baseline;
  gap: 8px;
  padding: 10px 12px;
  background: var(--panel);
}

.kv__k {
  font-size: 12px;
  color: var(--ink-mute);
}

.kv__v {
  font-size: 13px;
}

.kv__mute {
  font-size: 11.5px;
  color: var(--ink-mute);
}

/* ===== 页签 ===== */
.ai-tabs {
  display: flex;
  gap: 0;
  border-bottom: 1px solid var(--line);
}

.ai-tabs__item {
  padding: 8px 14px;
  border: 0;
  border-bottom: 2px solid transparent;
  border-radius: 0;
  background: transparent;
  color: var(--ink-mute);
  font-family: inherit;
  font-size: 13px;
  cursor: pointer;
}

.ai-tabs__item:hover {
  color: var(--ink);
}

.ai-tabs__item--active {
  border-bottom-color: var(--brand);
  color: var(--ink);
  font-weight: 600;
}

/* ===== 通用 ===== */
.ai-page__code {
  font-size: 11px;
  color: var(--ink-mute);
}

.ai-page__fail {
  margin-top: 4px;
  font-size: 11.5px;
  color: var(--danger);
  line-height: 1.5;
}

.ai-page__mute {
  font-size: 11.5px;
  color: var(--ink-mute);
}

.ai-page__log {
  margin: 0 0 10px;
  padding: 8px 10px;
  border-left: 3px solid var(--ok);
  background: var(--ok-soft);
  font-size: 12px;
  line-height: 1.7;
  color: var(--ink-soft);
}

.ai-page__log span {
  display: block;
}

/* ===== 提示词 ===== */
.ai-page__prompts {
  display: flex;
  flex-direction: column;
  gap: 14px;
  margin-top: 10px;
}

.ai-page__prompt {
  border: 1px solid var(--line);
  padding: 12px;
}

.ai-page__prompt-head {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 10px;
  padding-bottom: 8px;
  border-bottom: 1px solid var(--line);
}

.ai-page__textarea {
  font-family: inherit;
  font-size: 12.5px;
  line-height: 1.7;
  resize: vertical;
}

.ai-page__grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(220px, 1fr));
  gap: 10px;
}

/* ===== 违规词 ===== */
.ai-page__wordform {
  display: grid;
  grid-template-columns: 1fr 1fr 150px 1.4fr auto auto;
  gap: 10px;
  align-items: end;
  margin: 10px 0 14px;
  padding: 12px;
  border: 1px solid var(--line);
  background: var(--brand-soft);
}

.ai-page__tip {
  max-width: 260px;
  font-size: 12px;
  color: var(--ink-soft);
}

/* ===== 切片 ===== */
.ai-page__chunks {
  display: flex;
  flex-direction: column;
  gap: 10px;
  max-height: 60vh;
  overflow-y: auto;
}

.ai-page__chunk {
  border: 1px solid var(--line);
  padding: 10px;
}

.ai-page__chunk-head {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 6px;
}

.ai-page__chunk-text {
  margin: 0;
  font-family: inherit;
  font-size: 12.5px;
  line-height: 1.75;
  white-space: pre-wrap;
  word-break: break-word;
  color: var(--ink-soft);
}

@media (max-width: 1100px) {
  .ai-page__wordform {
    grid-template-columns: 1fr 1fr;
  }
}
</style>
