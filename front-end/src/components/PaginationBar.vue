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
      <button class="btn btn--sm" :disabled="pageNum <= 1" @click="go(pageNum - 1)">上一页</button>
      <button class="btn btn--sm" :disabled="pageNum >= totalPages" @click="go(pageNum + 1)">
        下一页
      </button>
    </div>
  </div>
</template>

<script setup>
import { computed } from 'vue'

const props = defineProps({
  pageNum: { type: Number, default: 1 },
  pageSize: { type: Number, default: 10 },
  total: { type: Number, default: 0 },
  sizeOptions: { type: Array, default: () => [10, 20, 50] }
})
const emit = defineEmits(['change'])

const totalPages = computed(() => {
  const pages = Math.ceil((props.total || 0) / (props.pageSize || 10))
  return pages < 1 ? 1 : pages
})

function go(page) {
  const target = Math.min(Math.max(1, page), totalPages.value)
  if (target !== props.pageNum) emit('change', target)
}

function onSizeChange(event) {
  emit('change', 1, Number(event.target.value))
}
</script>
