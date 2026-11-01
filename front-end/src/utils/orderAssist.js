import { listAddresses } from '../api/address'

/**
 * 下单相关的小工具（技能详情页、服务商主页共用）。
 *
 * 为什么单独抽出来：这两个页面都要「选一份收货地址再下单」，
 * 逻辑完全一样，各写一份必然出现「一个页面默认选第一条、另一个忘了选」的差异。
 */

/** 省 市 区 详细地址；全空返回空串 */
export function addressText(a) {
  if (!a) return ''
  return [a.province, a.city, a.district, a.detailAddress].filter(Boolean).join(' ')
}

/**
 * 拉我的地址并给出建议选中的 id。
 *
 * 后端保证「默认地址排第一」，所以直接默认选第一条即可，
 * 不要在前端再按 isDefault 排序一遍（两处排序规则早晚会不一致）。
 *
 * @returns {{ list: any[], suggestedId: any }}
 */
export async function loadMyAddresses() {
  const list = (await listAddresses()) ?? []
  return { list, suggestedId: list.length ? list[0].id : '' }
}

/**
 * 份数校验（与后端 OrderServiceImpl.mergeItems 的约束一致）。
 * 前端先挡一层只是为了让用户即时看到提示，真正的校验永远在服务端。
 */
export function validateNum(value) {
  const num = Number(value)
  if (!Number.isInteger(num) || num < 1 || num > 99) {
    return { ok: false, msg: '购买份数必须是 1~99 的整数' }
  }
  return { ok: true, num }
}
