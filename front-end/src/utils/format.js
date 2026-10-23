/** 后端 LocalDateTime 序列化成 "2026-10-12T11:19:00"，这里统一成 "2026-10-12 11:19" */
export function formatDateTime(value) {
  if (!value) return '-'
  const text = String(value).replace('T', ' ')
  return text.length >= 16 ? text.slice(0, 16) : text
}

export function formatPrice(value) {
  if (value === null || value === undefined || value === '') return '-'
  const num = Number(value)
  if (Number.isNaN(num)) return String(value)
  return `¥${num.toFixed(2)}`
}

/** 首字母头像占位（后端 avatar 为空时用） */
export function avatarLetter(username) {
  if (!username) return '?'
  return username.trim().slice(0, 1).toUpperCase()
}

export function maskedPhone(phone) {
  if (!phone || phone.length < 7) return phone || '-'
  return phone.slice(0, 3) + '****' + phone.slice(-4)
}
