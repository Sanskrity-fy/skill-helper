<template>
  <div class="pager">
    <span class="pager__info">
      共 <b>{{ total }}</b> 条 · 第 {{ pageNum }} / {{ totalPages }} 页
    </span>
    <div class="pager__actions">
      <label class="pager__size">
        每页
        <select :value="pageSize" @change="onSizeChange">
          <option v-for="size in sizeOptions" :key="size" :value="size">{{ size }}</option>
        </select>
      </label>
      <button class="btn btn--sm" :disabled="pageNum <= 1" @click="go(1)">首页</button>
      <button class="btn btn--sm" :disabled="pageNum <= 1" @click="go(pageNum - 1)">上一页</button>
      <button class="btn btn--sm" :disabled="pageNum >= totalPages" @click="go(pageNum + 1)">
        下一页
      </button>
      <button class="btn btn--sm" :disabled="pageNum >= totalPages" @click="go(totalPages)">
        末页
      </button>
      <label class="pager__jump">
        跳至
        <input
          v-model="jumpText"
          type="text"
          inputmode="numeric"
          autocomplete="off"
          :disabled="totalPages <= 1"
          @keydown.enter.prevent="jump"
          @blur="resetJumpText"
        />
        页
      </label>
      <button class="btn btn--sm" :disabled="totalPages <= 1" @click="jump">跳转</button>
    </div>
  </div>
</template>

<script setup>
import { computed, ref, watch } from 'vue'

const props = defineProps({
  pageNum: { type: Number, default: 1 },
  pageSize: { type: Number, default: 10 },
  total: { type: Number, default: 0 },
  sizeOptions: { type: Array, default: () => [10, 20, 50] }
})
const emit = defineEmits(['change'])

/** 总页数：由总条数和每页条数算出，随两者变化实时更新 */
const totalPages = computed(() => {
  const pages = Math.ceil((props.total || 0) / (props.pageSize || 10))
  return pages < 1 ? 1 : pages
})

/** 跳页输入框：跟着当前页同步，用户输入时只做展示，回车/点跳转才生效 */
const jumpText = ref(String(props.pageNum))
watch(
  () => props.pageNum,
  (v) => {
    jumpText.value = String(v)
  }
)

function go(page) {
  const target = Math.min(Math.max(1, page), totalPages.value)
  if (target !== props.pageNum) emit('change', target)
}

function onSizeChange(event) {
  emit('change', 1, Number(event.target.value))
}

/** 只接受正整数；越界按 1 ~ 总页数截断，非数字则退回当前页 */
function jump() {
  const parsed = Number.parseInt(String(jumpText.value).trim(), 10)
  if (Number.isNaN(parsed)) {
    resetJumpText()
    return
  }
  const target = Math.min(Math.max(1, parsed), totalPages.value)
  jumpText.value = String(target)
  go(target)
}

function resetJumpText() {
  jumpText.value = String(props.pageNum)
}
</script>
