<template>
  <Teleport to="body">
    <div class="toast-host">
      <TransitionGroup name="toast">
        <div
          v-for="item in toasts"
          :key="item.id"
          class="toast"
          :class="`toast--${item.tone}`"
          @click="dismiss(item.id)"
        >
          <span class="toast__icon">{{ iconOf(item.tone) }}</span>
          <span class="toast__text">{{ item.message }}</span>
        </div>
      </TransitionGroup>
    </div>
  </Teleport>
</template>

<script setup>
import { toasts, dismiss } from '../utils/toast'

function iconOf(tone) {
  return { success: '✓', error: '!', warn: '⚠', info: 'i' }[tone] || 'i'
}
</script>
