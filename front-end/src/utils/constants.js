/** 后端字典值 → 中文文案。与 Java 侧枚举保持一致，改后端务必同步这里。 */

/** 账户状态：0 禁用 / 1 正常 */
export const ACCOUNT_STATUS_LABEL = {
  0: '禁用',
  1: '正常'
}

/**
 * 技能状态：0 待审核 / 1 审核通过(上架) / 2 已下架 / 3 审核驳回
 *
 * 3 = 审核驳回是 optimize_v2 新增的（对齐后端 SkillStatusEnum）。
 * 驳回态与下架态的区别：
 *   - 已下架(2)：内容没问题，卖家自己收起来了，可以随时重新提交审核；
 *   - 驳回(3)：内容不合规，必须改完才能重提。后端会带 rejectReason，
 *     前端要在列表和详情里明确展示，否则卖家不知道要改什么。
 */
export const SKILL_STATUS_MAP = {
  0: { label: '待审核', tone: 'warn', value: 0 },
  1: { label: '已上架', tone: 'ok', value: 1 },
  2: { label: '已下架', tone: 'muted', value: 2 },
  3: { label: '审核驳回', tone: 'danger', value: 3 }
}

export const SKILL_STATUS_OPTIONS = [
  { value: 0, label: '待审核' },
  { value: 1, label: '上架' },
  { value: 2, label: '下架' },
  { value: 3, label: '驳回' }
]

/**
 * 评价状态：0 待审核 / 1 正常展示 / 2 已屏蔽（对齐后端 CommentStatusEnum）。
 *
 * 屏蔽不是删除：后端只改 status、不碰 is_deleted，原文完整保留。
 * 所以要区分「用户看不到」和「记录消失了」—— 我的评价页会把被屏蔽的评价
 * 连同屏蔽理由一起显示，用户才知道自己的评价为什么不见了。
 */
export const COMMENT_STATUS_MAP = {
  0: { label: '待审核', tone: 'warn' },
  1: { label: '正常', tone: 'ok' },
  2: { label: '已屏蔽', tone: 'danger' }
}

export function commentStatusMeta(status) {
  return COMMENT_STATUS_MAP[status] ?? { label: `未知(${status})`, tone: 'muted' }
}

/**
 * 技能审核流水的动作码（对齐后端 t_skill_audit_log.action）。
 * 文案与后端 TSkillInfoServiceImpl.actionDescOf 保持一致；
 * 后端已经返回 actionDesc，这里只作为缺字段时的兜底。
 */
export const AUDIT_ACTION_LABEL = {
  SUBMIT: '提交审核',
  RESUBMIT: '重新提交审核',
  APPROVE: '审核通过',
  REJECT: '审核驳回',
  OFFLINE: '下架'
}

/** 咨询会话里我自己的角色 */
export const CONSULT_ROLE_LABEL = {
  BUYER: '我是需求方',
  SELLER: '我是服务商'
}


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


/** 角色卡片副标题：说明这个角色能做什么 */
export const ROLE_CODE_DESC = {
  customer: '浏览技能、下单支付、查看订单',
  provider: '发布技能、管理上下架、查看卖出',
  admin: '审核、类目、用户与角色管理',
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
  SKILL_AUDIT: 'skill:audit',
  /**
   * 评价管理（屏蔽/恢复评价）。
   *
   * 刻意不复用 skill:audit：审核技能内容和管理用户评价是两件事，
   * 复用会让「只想给某人审技能」变成「顺手也能处置别人的评价」，权限过大。
   * 这个权限码由 sql/seed_v2_permissions.sql 写入并授予 admin。
   */
  COMMENT_MANAGE: 'comment:manage',
  /**
   * 数据看板（只读）。
   *
   * 由 sql/stat_daily_v3.sql 的 Part 1.2 写入并授予 admin。
   * 注意：权限码是登录时随 LoginVo 一起下发的，已有登录态里没有这个码，
   * 所以加完权限必须**重新登录**一次，否则菜单不显示、接口也会 403。
   */
  STAT_VIEW: 'stat:view',
  /**
   * 手动重算统计。
   *
   * 刻意与 stat:view 分开：重算会触发跨服务采集 + 大批量 upsert，
   * 比「看数」危险得多。只有看板权限的人不应该能刷数据。
   */
  STAT_MANAGE: 'stat:manage',
  /**
   * AI 知识库管理（重建向量、改系统提示词、维护违规词）。
   *
   * 由 sql/rag_v1.sql 第 9 部分写入并授予 admin。
   * 为什么单独一个码而不复用 skill:audit / stat:manage：
   *   技能审核管商品内容，统计重算管数据，AI 管的是「话术与知识库」，三个不同岗位。
   *   复用权限码等于把三件事绑在一个人身上。
   */
  AI_MANAGE: 'ai:manage',
  /**
   * 公告管理（发布 / 编辑 / 下线 / 删除）。
   *
   * 由 sql/notice_v1.sql 第 3 部分写入并授予 admin。
   * 为什么单独一个码：发布公告是面向全平台用户的广播，发错一条影响面极大，
   * 不适合和技能审核、用户管理混在同一个权限里。
   * 同样地：授予后管理员必须重新登录才会看到菜单（权限码是登录时下发的）。
   */
  NOTICE_MANAGE: 'notice:manage'
}

/** 公告类型（对齐后端 TNoticeServiceImpl#typeLabel） */
export const NOTICE_TYPE_MAP = {
  1: { label: '系统公告', tone: 'info' },
  2: { label: '活动通知', tone: 'ok' },
  3: { label: '维护通知', tone: 'warn' }
}

export function noticeTypeMeta(type) {
  return NOTICE_TYPE_MAP[type] ?? { label: '公告', tone: 'muted' }
}

/** 公告状态（对齐后端 TNoticeServiceImpl#statusLabel） */
export const NOTICE_STATUS_MAP = {
  0: { label: '草稿', tone: 'muted' },
  1: { label: '已发布', tone: 'ok' },
  2: { label: '已下线', tone: 'muted' }
}

export function noticeStatusMeta(status) {
  return NOTICE_STATUS_MAP[status] ?? { label: `未知(${status})`, tone: 'muted' }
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

/* ==================================================================
 * 订单状态：后端已经改成「存枚举名」，所以这里也以枚举名为主键。
 *
 * 分两层，别混淆：
 *   ORDER_STATUS_MAP    父单 = 钱的状态（t_order.order_status）
 *   FULFILL_STATUS_MAP  子单 = 交付的状态（t_order_item.fulfill_status）
 *
 * 一单可以有多个卖家，父单只能说「付没付」，交付到哪一步要看子单。
 * ================================================================== */

/** 父单支付状态：对齐 skill-common 的 OrderStatusEnum */
export const ORDER_STATUS_MAP = {
  WAIT_PAY: { label: '待支付', tone: 'warn' },
  PAYING: { label: '支付中', tone: 'info' },
  PAID: { label: '已支付', tone: 'ok' },
  PAY_FAIL: { label: '支付失败', tone: 'danger' },
  CLOSED: { label: '已关闭', tone: 'muted' },
  FINISHED: { label: '交易完成', tone: 'ok' }
}

export const ORDER_STATUS_OPTIONS = Object.keys(ORDER_STATUS_MAP).map((value) => ({
  value,
  label: ORDER_STATUS_MAP[value].label
}))

export function orderStatusMeta(status) {
  return ORDER_STATUS_MAP[status] ?? { label: `未知(${status})`, tone: 'muted' }
}

/** 子单履约状态：对齐 skill-common 的 FulfillStatusEnum */
export const FULFILL_STATUS_MAP = {
  WAIT_ACCEPT: { label: '待接单', tone: 'warn' },
  ACCEPTED: { label: '已接单', tone: 'info' },
  DELIVERED: { label: '已交付', tone: 'info' },
  FINISHED: { label: '已完成', tone: 'ok' },
  REFUNDED: { label: '已退款', tone: 'muted' }
}

export const FULFILL_STATUS_OPTIONS = Object.keys(FULFILL_STATUS_MAP).map((value) => ({
  value,
  label: FULFILL_STATUS_MAP[value].label
}))

export function fulfillStatusMeta(status) {
  return FULFILL_STATUS_MAP[status] ?? { label: `未知(${status})`, tone: 'muted' }
}

/**
 * 可以发起支付的订单状态（与后端 OrderStatusEnum.payableCodes() 一致）。
 * 支付失败后允许重试，所以 PAY_FAIL 也在其中。
 */
export const ORDER_PAYABLE_STATUSES = ['WAIT_PAY', 'PAYING', 'PAY_FAIL']

/**
 * 买家可以「确认完成」的履约状态（与 FulfillStatusEnum.finishableCodes() 一致）。
 * 语义上买家可以在卖家没点「已交付」时就确认完成（线下服务常见）。
 */
export const FULFILL_FINISHABLE_STATUSES = ['WAIT_ACCEPT', 'ACCEPTED', 'DELIVERED']

/** 距离格式化：850 → 850m，3200 → 3.2km，null → 空串 */
export function formatDistance(meters) {
  if (meters === null || meters === undefined || meters === '') return ''
  const n = Number(meters)
  if (!Number.isFinite(n) || n < 0) return ''
  if (n < 1000) return `${Math.round(n)}m`
  return `${(n / 1000).toFixed(1)}km`
}
