import { reactive } from 'vue'

/** 极简全局提示，避免为了一个 toast 引入整套 UI 库 */
export const toasts = reactive([])

let seq = 0

function push(message, tone = 'info', duration = 3600) {
  const id = ++seq
  toasts.push({ id, message, tone })
  if (duration > 0) {
    setTimeout(() => dismiss(id), duration)
  }
  return id
}

export function dismiss(id) {
  const index = toasts.findIndex((t) => t.id === id)
  if (index > -1) toasts.splice(index, 1)
}

export const toast = {
  success: (msg) => push(msg, 'success'),
  error: (msg) => push(msg, 'error', 5200),
  warn: (msg) => push(msg, 'warn', 4600),
  info: (msg) => push(msg, 'info')
}

/** 统一的异常提示：优先取 ApiError.message（后端 msg 已经足够具体） */
export function toastError(e, fallback = '操作失败') {
  const msg = e?.message || fallback
  toast.error(msg)
}
