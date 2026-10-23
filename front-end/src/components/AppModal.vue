<template>
  <Teleport to="body">
    <div v-if="modelValue" class="modal-mask" @click.self="onMaskClick">
      <div class="modal" :style="{ maxWidth: width }">
        <header class="modal__head">
          <h3>{{ title }}</h3>
          <button class="modal__close" type="button" @click="close">×</button>
        </header>
        <div class="modal__body">
          <slot />
        </div>
        <footer v-if="$slots.footer" class="modal__foot">
          <slot name="footer" />
        </footer>
      </div>
    </div>
  </Teleport>
</template>

<script setup>
const props = defineProps({
  modelValue: { type: Boolean, default: false },
  title: { type: String, default: '' },
  width: { type: String, default: '520px' },
  closeOnMask: { type: Boolean, default: true }
})
const emit = defineEmits(['update:modelValue'])

function close() {
  emit('update:modelValue', false)
}

function onMaskClick() {
  if (props.closeOnMask) close()
}
</script>
