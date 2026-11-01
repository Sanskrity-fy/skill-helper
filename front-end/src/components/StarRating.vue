<template>
  <span class="stars" :class="{ 'stars--readonly': readOnly }" :title="titleText">
    <button
      v-for="n in 5"
      :key="n"
      type="button"
      class="stars__item"
      :class="{
        'stars__item--on': n <= Math.round(Number(modelValue) || 0),
        'stars__item--readonly': readOnly
      }"
      :disabled="readOnly"
      @click="pick(n)"
      @mouseenter="hover = readOnly ? 0 : n"
      @mouseleave="hover = 0"
    >
      ★
    </button>
    <b v-if="showValue" class="stars__value">{{ displayValue }}</b>
  </span>
</template>

<script setup>
import { computed, ref } from 'vue'
import { formatScore } from '../utils/format'

/**
 * 星级评分。
 *
 * 两种用法：
 *   1. 只读展示：`<StarRating :model-value="4.8" show-value />` → 4.8 分
 *   2. 可交互评分：`<StarRating v-model="form.score" />`
 *
 * 刻意不用「半星图片」：
 *   评分的唯一真相是 t_skill_info.rating_avg（DECIMAL(3,2)），
 *   而且要排序、要参与「好评率」计算。半星图只能表达 0.5 的精度，
 *   一旦展示成半星，用户会以为评分就是 4.5 这种整数半值，
 *   和后端返回 4.83 的实际值对不上。
 *   所以星星只表示「四舍五入到第几颗」，精确值用旁边的数字表达。
 */
const props = defineProps({
  modelValue: { type: [Number, String], default: 0 },
  readOnly: { type: Boolean, default: false },
  showValue: { type: Boolean, default: false }
})
const emit = defineEmits(['update:modelValue'])

const hover = ref(0)

const displayValue = computed(() => formatScore(props.modelValue))
const titleText = computed(() => (props.readOnly ? `评分 ${displayValue.value}` : '点击星星打分'))

function pick(n) {
  if (props.readOnly) return
  emit('update:modelValue', n)
}
</script>

<style scoped>
.stars {
  display: inline-flex;
  align-items: center;
  gap: 1px;
  line-height: 1;
}

.stars__item {
  border: none;
  background: transparent;
  padding: 0 1px;
  font-size: 15px;
  line-height: 1;
  color: #d9dee8;
  cursor: pointer;
  transition: color 0.12s, transform 0.12s;
}

.stars__item:hover:not(:disabled) {
  transform: scale(1.12);
}

.stars__item--on {
  color: #f5a623;
}

.stars__item--readonly {
  cursor: default;
}

.stars--readonly .stars__item {
  font-size: 13px;
}

.stars__value {
  margin-left: 6px;
  font-size: 12.5px;
  color: var(--warn);
}
</style>
