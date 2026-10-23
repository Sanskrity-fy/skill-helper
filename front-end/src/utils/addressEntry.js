/**
 * 地址入口的「叫法」按角色区分。
 *
 * 数据只有一份（t_user_address + /user/address/**），差别只在前端展示：
 * - 客户 customer：这些地址是他下单时的**收货**地址；
 * - 卖家 provider：这些地址是他接单后**发货/上门服务**的地址；
 * - 管理员或无以上角色：就叫「地址」。
 *
 * 所以这里产出的是「入口列表」而不是一个字符串：
 * 既是客户又是卖家的人会拿到两个入口（同一页面，mode 不同），
 * 页面文案跟着 mode 走，避免让卖家看到「收货地址」一脸问号。
 */

export const ADDRESS_MODES = {
  receive: {
    mode: 'receive',
    title: '收货地址',
    icon: '📦',
    intro: '下单时默认使用这里的「默认地址」。',
    empty: '还没有收货地址。新增第一条会自动设为默认。'
  },
  send: {
    mode: 'send',
    title: '送货地址',
    icon: '🚚',
    intro: '接单后按这里的「默认地址」发货或上门服务。',
    empty: '还没有送货地址。新增第一条会自动设为默认。'
  },
  generic: {
    mode: 'generic',
    title: '地址',
    icon: '📍',
    intro: '账号下的地址簿，默认地址会在下单/接单时被优先带出。',
    empty: '还没有地址。新增第一条会自动设为默认。'
  }
}

/** 角色 → 入口列表。客户在前、卖家在后；两者都没有时给一个通用的「地址」 */
export function resolveAddressEntries(roles = []) {
  const list = []
  if (roles.includes('customer')) list.push(ADDRESS_MODES.receive)
  if (roles.includes('provider')) list.push(ADDRESS_MODES.send)
  if (!list.length) list.push(ADDRESS_MODES.generic)
  return list
}

/**
 * 解析当前应该展示的 mode。
 * 传进来的 mode 非法或不属于当前角色时，退回第一个可用入口。
 */
export function resolveAddressMode(roles = [], mode) {
  const entries = resolveAddressEntries(roles)
  return entries.find((entry) => entry.mode === mode) || entries[0]
}

/** 顶部标签用的角色视角说明 */
export function addressModeTag(mode) {
  return { receive: '客户视角', send: '卖家视角', generic: '通用' }[mode] || '通用'
}
