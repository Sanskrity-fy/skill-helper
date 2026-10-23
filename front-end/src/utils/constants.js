/** 后端字典值 → 中文文案。与 Java 侧注释保持一致，改后端务必同步这里。 */

/** 账户状态：0 禁用 / 1 正常 */
export const ACCOUNT_STATUS_LABEL = {
  0: '禁用',
  1: '正常'
}

/** 技能状态：0 待审核 / 1 上架 / 2 下架 */
export const SKILL_STATUS_MAP = {
  0: { label: '待审核', tone: 'warn', value: 0 },
  1: { label: '已上架', tone: 'ok', value: 1 },
  2: { label: '已下架', tone: 'muted', value: 2 }
}

export const SKILL_STATUS_OPTIONS = [
  { value: 0, label: '待审核' },
  { value: 1, label: '上架' },
  { value: 2, label: '下架' }
]

/** 类目状态：0 禁用 / 1 启用 */
export const CATEGORY_STATUS_MAP = {
  0: { label: '禁用', tone: 'muted' },
  1: { label: '启用', tone: 'ok' }
}

/**
 * 角色码 → 展示名。
 *
 * 注意：这只是「兜底文案」。注册页的角色卡片是非登录态下查库拿到的
 * （GET /user/roles/options），角色名称以数据库为准；这张表只用于
 * 用户名旁边的角色标签等没有接口返回名称的地方。
 */
export const ROLE_CODE_LABEL = {
  customer: '客户',
  provider: '卖家',
  admin: '管理员',
  user: '普通会员'
}

/** 角色卡片图标（按角色码，查不到就留空） */
export const ROLE_CODE_ICON = {
  customer: '🙋',
  provider: '🛠️',
  admin: '🛡️',
  user: '👤'
}

/** 角色卡片副标题：说明这个角色能做什么 */
export const ROLE_CODE_DESC = {
  customer: '浏览技能、下单支付、申请退款',
  provider: '发布技能、管理上下架、接单交付',
  admin: '审核、退款审核、用户与角色管理',
  user: '普通会员'
}

/** 自助注册只允许这两个角色（与后端 SELF_REGISTER_ROLE_CODES 保持一致） */
export const SELF_REGISTER_ROLE_CODES = ['customer', 'provider']

export const PERMISSION_TYPE_LABEL = {
  1: '菜单',
  2: '按钮'
}

/** 前端能识别的权限码 */
export const PERM = {
  USER_MANAGE: 'user:manage',
  ROLE_MANAGE: 'role:manage',
  CATEGORY_MANAGE: 'skill:category:manage',
  SKILL_PUBLISH: 'skill:publish',
  SKILL_AUDIT: 'skill:audit'
}

export function roleCodeLabel(code) {
  return ROLE_CODE_LABEL[code] ?? code
}

export function skillStatusMeta(status) {
  return SKILL_STATUS_MAP[status] ?? { label: `未知(${status})`, tone: 'muted' }
}

export function categoryStatusMeta(status) {
  return CATEGORY_STATUS_MAP[status] ?? { label: `未知(${status})`, tone: 'muted' }
}

/**
 * 订单状态：严格对齐后端 skill-common 的 OrderStatusEnum。
 *
 * 注意这套码值（1~5）和建表时的列注释（0~4）曾经不一致，
 * 现在以枚举为准，数据库列注释也同步改成了 1..5。
 */
export const ORDER_STATUS_MAP = {
  1: { label: '待支付', tone: 'warn' },
  2: { label: '支付中', tone: 'info' },
  3: { label: '已支付', tone: 'ok' },
  4: { label: '支付失败', tone: 'danger' },
  5: { label: '交易完成', tone: 'ok' }
}

export const ORDER_STATUS_OPTIONS = [1, 2, 3, 4, 5].map((value) => ({
  value,
  label: ORDER_STATUS_MAP[value].label
}))

export function orderStatusMeta(status) {
  return ORDER_STATUS_MAP[status] ?? { label: `未知(${status})`, tone: 'muted' }
}

/** 可以发起支付的订单状态（与后端 PAYABLE_ORDER_STATUSES 一致：待支付/支付中/支付失败） */
export const ORDER_PAYABLE_STATUSES = [1, 2, 4]
