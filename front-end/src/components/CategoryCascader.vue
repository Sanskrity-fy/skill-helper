<template>
  <div ref="rootRef" class="cascader">
    <button
      type="button"
      class="cascader__trigger"
      :class="{ 'cascader__trigger--open': open }"
      :aria-expanded="open ? 'true' : 'false'"
      @click="toggle"
    >
      <span :class="['cascader__text', { 'cascader__text--ph': !selectedPath.length }]">
        {{ selectedPath.length ? selectedPath.join(' / ') : allLabel || placeholder }}
      </span>
      <span class="cascader__caret" :class="{ 'cascader__caret--open': open }">▾</span>
    </button>

    <transition name="cascader-fade">
      <div v-if="open" class="cascader__panel" role="listbox">
        <div v-for="col in columns" :key="col.depth" class="cascader__col">
          <!-- 第 0 列顶部放「全部」，只有传了 allLabel 才出现（发布表单就不需要） -->
          <button
            v-if="col.depth === 0 && allLabel"
            type="button"
            class="cascader__item"
            :class="{ 'cascader__item--active': !selectedId }"
            @mouseenter="hoverItem(-1, null)"
            @click="choose(null)"
          >
            {{ allLabel }}
          </button>

          <button
            v-for="node in col.items"
            :key="node.id"
            type="button"
            class="cascader__item"
            :class="{
              'cascader__item--active': selectedId === node.id,
              'cascader__item--open': openPath[col.depth] === node.id,
              'cascader__item--disabled': node.disabled
            }"
            :title="node.disabled ? '该类目已禁用' : node.name"
            @mouseenter="hoverItem(col.depth, node)"
            @click="choose(node)"
          >
            <span class="cascader__name">{{ node.name }}</span>
            <!-- 有子级才显示箭头：它同时是「悬停可以继续展开」的提示 -->
            <span v-if="hasChildren(node.id)" class="cascader__arrow">›</span>
          </button>
        </div>
      </div>
    </transition>
  </div>
</template>

<script setup>
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { listEnabledCategories } from '../api/category'

/**
 * 层级类目选择器（悬停逐级展开）。
 *
 * 【为什么不用原生 select】
 *   类目是多层的（课业辅导类 → 代码辅导 → JAVA，游戏类 → 三角洲行动 → 跑刀）。
 *   原生 select 只能把它拍平成一列，于是「游戏类」和它的孙子「跑刀」看起来是同级，
 *   用户既看不出层级，也没法先按大类收窄再逐层深入。
 *
 * 【交互约定：悬停展开、点击选中】
 *   悬停只负责往下展开子级（不改选中值），点击才落选。
 *   这样「想选游戏类本身」和「想选游戏类下的跑刀」两种意图都能表达 ——
 *   如果悬停就选中，用户稍稍移动鼠标就会把父类目误选进去。
 *
 * 【选中父类目时后端会带上整棵子树】
 *   筛选接口收到 categoryId 后会在服务端展开成「自身 + 全部后代」再 IN 查询
 *   （见 TSkillCategoryService#listSelfAndDescendantIds），
 *   所以选「游戏类」能看到三角洲行动、跑刀下的技能，而不是只有直接挂在游戏类的那些。
 */

const props = defineProps({
  /** 选中的类目 id；null / '' 表示未选（仅当 allLabel 存在时有意义） */
  modelValue: { type: [Number, String], default: null },
  placeholder: { type: String, default: '请选择类目' },
  /**
   * 「全部」选项的文案。传 null 则不显示「全部」——
   * 发布技能的表单必须选具体类目，就不该出现「全部」。
   */
  allLabel: { type: String, default: '全部类目' }
})

const emit = defineEmits(['update:modelValue'])

const rootRef = ref(null)
const open = ref(false)

/** 类目扁平列表（含 parentId，用来现场建树） */
const flat = ref([])
/** 已展开的链路：openPath[0] 是展开的一级类目 id，openPath[1] 是二级… */
const openPath = ref([])

const byId = computed(() => {
  const map = new Map()
  flat.value.forEach((c) => map.set(c.id, c))
  return map
})

const childrenOf = computed(() => {
  const ids = new Set(flat.value.map((c) => c.id))
  const map = new Map()
  flat.value.forEach((c) => {
    let pid = c.parentId == null ? 0 : c.parentId
    /*
     * 父节点不在列表里时，把这个类目当一级处理。
     *
     * 否则它会变成一棵「挂不到根上的孤儿子树」：树是从根往下渲染的，
     * 父节点不存在的分支永远不会被渲染出来 —— 现象就是「后台明明有这类目，
     * 下拉里却彻底看不到」。现实数据里确实出现过（parent_id 指向已不存在的 id）。
     */
    if (pid !== 0 && !ids.has(pid)) pid = 0
    if (!map.has(pid)) map.set(pid, [])
    map.get(pid).push({
      id: c.id,
      name: c.categoryName,
      // 列表接口只会返回启用中的类目，理论上不会出现 disabled；
      // 保留这个标记是为了以后换成「管理端全量列表」时不用改模板
      disabled: c.status != null && c.status !== 1
    })
  })
  return map
})

function hasChildren(id) {
  const kids = childrenOf.value.get(id)
  return Boolean(kids && kids.length)
}

/** 按展开链路生成各列 */
const columns = computed(() => {
  const cols = []
  let parentId = 0
  // 层数上限兜底：脏数据里万一出现环（A 的父是 B、B 的父是 A），也不会无限渲染
  for (let depth = 0; depth < 8; depth++) {
    const items = childrenOf.value.get(parentId)
    if (!items || !items.length) break
    cols.push({ depth, items })
    const expandedId = openPath.value[depth]
    if (!expandedId) break
    parentId = expandedId
  }
  return cols
})

/** 当前选中项的完整路径，如 ['游戏类','三角洲行动','跑刀'] */
const selectedPath = computed(() => {
  const id = normalizeId(props.modelValue)
  if (id == null) return []
  const path = []
  let cursor = byId.value.get(id)
  const guard = new Set()
  while (cursor && !guard.has(cursor.id)) {
    guard.add(cursor.id)
    path.unshift(cursor.categoryName)
    const pid = cursor.parentId == null ? 0 : cursor.parentId
    cursor = pid === 0 ? null : byId.value.get(pid)
  }
  return path
})

const selectedId = computed(() => normalizeId(props.modelValue))

function normalizeId(v) {
  if (v === '' || v === null || v === undefined) return null
  const n = Number(v)
  return Number.isNaN(n) ? null : n
}

function hoverItem(depth, node) {
  if (depth === -1) {
    openPath.value = []
    return
  }
  if (!node) return
  // 悬停到某一项时，截断它后面的层级；没有子级就干脆清空后续展开
  const next = openPath.value.slice(0, depth)
  if (hasChildren(node.id)) {
    next.push(node.id)
  }
  openPath.value = next
}

function choose(node) {
  const id = node ? node.id : null
  emit('update:modelValue', id)
  open.value = false
  openPath.value = []
}

function toggle() {
  open.value = !open.value
  if (open.value) {
    // 打开时自动展开到当前选中项，用户能立刻看到自己在哪一层
    const chain = []
    let cursor = selectedId.value == null ? null : byId.value.get(selectedId.value)
    const guard = new Set()
    while (cursor && !guard.has(cursor.id)) {
      guard.add(cursor.id)
      const pid = cursor.parentId == null ? 0 : cursor.parentId
      if (pid !== 0) chain.unshift(pid)
      cursor = pid === 0 ? null : byId.value.get(pid)
    }
    openPath.value = chain
  }
}

function onDocClick(e) {
  if (!open.value) return
  if (rootRef.value && !rootRef.value.contains(e.target)) {
    open.value = false
  }
}

function onDocKeydown(e) {
  if (e.key === 'Escape' && open.value) open.value = false
}

async function load() {
  try {
    flat.value = (await listEnabledCategories()) ?? []
  } catch {
    // 类目拉不到时保持空列表：筛选会退化成「全部类目」，不影响其它查询条件
    flat.value = []
  }
}

onMounted(() => {
  load()
  document.addEventListener('click', onDocClick)
  document.addEventListener('keydown', onDocKeydown)
})

onBeforeUnmount(() => {
  document.removeEventListener('click', onDocClick)
  document.removeEventListener('keydown', onDocKeydown)
})

// 外部重置（如「重置」按钮把 modelValue 置空）时同步收起
watch(
  () => props.modelValue,
  () => {
    if (selectedId.value == null) openPath.value = []
  }
)

defineExpose({ reload: load })
</script>

<style scoped>
.cascader {
  position: relative;
  display: inline-block;
}

.cascader__trigger {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  min-width: 180px;
  max-width: 320px;
  padding: 9px 11px;
  border: 1px solid var(--line);
  border-radius: 0;
  background: #fff;
  color: var(--ink);
  font-family: inherit;
  font-size: 14px;
  text-align: left;
  cursor: pointer;
}

.cascader__trigger:hover,
.cascader__trigger--open {
  border-color: var(--line-strong);
}

.cascader__text {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.cascader__text--ph {
  color: var(--ink-mute);
}

.cascader__caret {
  flex: 0 0 auto;
  font-size: 10px;
  color: var(--ink-mute);
  transition: transform 0.12s;
}

.cascader__caret--open {
  transform: rotate(180deg);
}

/* 多列并排：每一列右侧一条分隔线，视觉上就是「层级往右延伸」 */
.cascader__panel {
  position: absolute;
  top: calc(100% + 4px);
  left: 0;
  display: flex;
  align-items: stretch;
  background: #fff;
  border: 1px solid var(--line-strong);
  border-radius: 0;
  box-shadow: none;
  z-index: 80;
}

.cascader__col {
  min-width: 150px;
  max-height: 300px;
  overflow-y: auto;
  padding: 4px 0;
  scrollbar-width: thin;
  scrollbar-color: var(--line-strong) transparent;
}

.cascader__col + .cascader__col {
  border-left: 1px solid var(--line);
}

.cascader__col::-webkit-scrollbar {
  width: 6px;
}

.cascader__col::-webkit-scrollbar-thumb {
  background: var(--line-strong);
}

.cascader__item {
  display: flex;
  align-items: center;
  gap: 10px;
  width: 100%;
  padding: 7px 12px;
  border: 0;
  border-left: 2px solid transparent;
  border-radius: 0;
  background: transparent;
  color: var(--ink-soft);
  font-family: inherit;
  font-size: 13px;
  text-align: left;
  cursor: pointer;
  white-space: nowrap;
}

.cascader__item:hover {
  background: var(--brand-soft);
  color: var(--ink);
}

/* 展开中的层级：左侧竖线 + 略深底色，和导航的选中态同一套语言 */
.cascader__item--open {
  background: var(--brand-soft);
  color: var(--ink);
  border-left-color: var(--line-strong);
}

/* 真正选中的值：左侧黑色竖线 */
.cascader__item--active {
  color: var(--ink);
  font-weight: 600;
  border-left-color: var(--ink);
}

.cascader__item--disabled {
  color: var(--ink-mute);
  cursor: not-allowed;
}

.cascader__name {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
}

.cascader__arrow {
  color: var(--ink-mute);
  font-size: 13px;
}

.cascader-fade-enter-active,
.cascader-fade-leave-active {
  transition: opacity 0.1s ease;
}

.cascader-fade-enter-from,
.cascader-fade-leave-to {
  opacity: 0;
}
</style>
