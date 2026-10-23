import { http } from './request'

/**
 * 支付宝沙箱支付（skill-pay）。
 *
 * 金额只认订单，create 只传 orderNo。
 */

/** 发起支付：返回 { orderNo, outTradeNo, payAmount, formHtml, payUrl } */
export const createPay = (orderNo) => http.post('/pay/alipay/create', { orderNo })

/**
 * 主动查询支付结果：{ orderNo } 或 { outTradeNo }
 *
 * 本地开发时支付宝的异步通知到不了（notify_url 需要公网），
 * 所以从支付宝跳回来之后要靠这个接口去问支付宝「到底付了没」。
 */
export const queryPay = (payload) => http.post('/pay/alipay/query', payload)

/**
 * 打开支付宝收银台。
 *
 * 优先用后端返回的 POST 表单（formHtml）：新开窗口写入并自动提交，
 * 这样当前 SPA 不会被打断；弹窗被拦截时退化成当前页提交（会跳转，靠 return_url 回来）。
 * 再不行才用 payUrl 直接跳。
 *
 * @returns {boolean} 是否成功发起跳转
 */
export function openAlipayCashier(payVo) {
  if (!payVo) return false

  if (payVo.formHtml) {
    const win = window.open('', '_blank')
    if (win && win.document) {
      win.document.open()
      win.document.write(payVo.formHtml)
      win.document.close()
      return true
    }
    // 弹窗被拦截：把表单塞到当前页并提交
    const holder = document.createElement('div')
    holder.innerHTML = payVo.formHtml
    document.body.appendChild(holder)
    const form = holder.querySelector('form')
    if (form) {
      form.submit()
      return true
    }
    holder.remove()
  }

  if (payVo.payUrl) {
    window.location.href = payVo.payUrl
    return true
  }
  return false
}
