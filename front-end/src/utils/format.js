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

/**
 * 评分：4.8 → "4.8"，5 → "5.0"，null/undefined → "-"
 *
 * 后端 rating_avg 是 DECIMAL(3,2)，序列化后可能是 5.00 / 0.00 也可能是数字，
 * 统一成一位小数展示：市场卡片和详情页要看起来是同一个数。
 * 0 分单独显示成「暂无评分」由调用方处理，这里只负责格式化。
 */
export function formatScore(value) {
  if (value === null || value === undefined || value === '') return '-'
  const num = Number(value)
  if (Number.isNaN(num)) return '-'
  return num.toFixed(1)
}

/**
 * 相对时间：今天显示时分，昨天显示「昨天 HH:mm」，更早显示日期。
 * 会话列表和消息列表用，比完整时间戳更好读。
 */
export function formatRelative(value) {
  if (!value) return '-'
  const text = String(value).replace('T', ' ')
  const date = new Date(text.replace(/-/g, '/'))
  if (Number.isNaN(date.getTime())) return formatDateTime(value)

  const now = new Date()
  const sameDay =
    date.getFullYear() === now.getFullYear() &&
    date.getMonth() === now.getMonth() &&
    date.getDate() === now.getDate()
  const hhmm = text.slice(11, 16)
  if (sameDay) return hhmm

  const yesterday = new Date(now)
  yesterday.setDate(now.getDate() - 1)
  const isYesterday =
    date.getFullYear() === yesterday.getFullYear() &&
    date.getMonth() === yesterday.getMonth() &&
    date.getDate() === yesterday.getDate()
  if (isYesterday) return `昨天 ${hhmm}`

  return text.slice(0, 10) === String(now.getFullYear())
    ? text.slice(5, 16)
    : text.slice(0, 16)
}

