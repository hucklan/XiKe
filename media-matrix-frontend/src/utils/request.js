import axios from 'axios'
import { ElMessage } from 'element-plus'

const TOKEN_KEY = 'media_matrix_token'
const GUEST_EXTRACTED_KEY = 'media_matrix_guest_extracted'
const GUEST_UPLOADED_KEY = 'media_matrix_guest_uploaded'
const GUEST_COOKIE_DAYS = 1 // cookie 有效期（天），需用户主动清除才能重置

const service = axios.create({ baseURL: '/api', timeout: 180000 })

// ---- Token ----
export function getToken() { return localStorage.getItem(TOKEN_KEY) }
export function setToken(t) { localStorage.setItem(TOKEN_KEY, t) }
export function clearToken() { localStorage.removeItem(TOKEN_KEY) }

// ---- 游客 ----
// Cookie 辅助（双保险：localStorage + cookie，清除任一个都不影响限制）
function setGuestCookie(key) {
  const d = new Date()
  d.setTime(d.getTime() + GUEST_COOKIE_DAYS * 24 * 60 * 60 * 1000)
  document.cookie = `${key}=1;expires=${d.toUTCString()};path=/;SameSite=Lax`
}
function removeGuestCookie(key) {
  document.cookie = `${key}=;expires=Thu, 01 Jan 1970 00:00:00 GMT;path=/`
}
function hasGuestCookie(key) {
  return document.cookie.split(';').some(c => c.trim().startsWith(key + '='))
}

export function isGuestExtracted() {
  return !!localStorage.getItem(GUEST_EXTRACTED_KEY) || hasGuestCookie(GUEST_EXTRACTED_KEY)
}
export function markGuestExtracted() {
  localStorage.setItem(GUEST_EXTRACTED_KEY, '1')
  setGuestCookie(GUEST_EXTRACTED_KEY)
}
export function isGuestUploaded() {
  return !!localStorage.getItem(GUEST_UPLOADED_KEY) || hasGuestCookie(GUEST_UPLOADED_KEY)
}
export function markGuestUploaded() {
  localStorage.setItem(GUEST_UPLOADED_KEY, '1')
  setGuestCookie(GUEST_UPLOADED_KEY)
}
export function clearGuestData() {
  localStorage.removeItem(GUEST_EXTRACTED_KEY); localStorage.removeItem(GUEST_UPLOADED_KEY)
  removeGuestCookie(GUEST_EXTRACTED_KEY); removeGuestCookie(GUEST_UPLOADED_KEY)
}
export function isLoggedIn() { return !!getToken() }

let onLoginRequired = null
export function setLoginRequiredHandler(fn) { onLoginRequired = fn }

// ---- 请求拦截器 ----
service.interceptors.request.use(config => {
  const token = getToken()
  if (token) config.headers.Authorization = `Bearer ${token}`
  return config
})

// ---- 响应拦截器 ----
service.interceptors.response.use(
  response => {
    // blob 响应直接透传二进制数据
    if (response.config.responseType === 'blob') return response.data

    const body = response.data
    // 后端 Result.error() 返回 HTTP 200 + { code: 4xx/5xx, message }
    if (body && typeof body.code === 'number' && body.code !== 200) {
      const msg = body.message || '请求失败'
      // 业务错误码**不等于** HTTP 状态码：
      //   code=401 → 登录时密码错误等，不登出，不弹登录框
      //   code=402 → 提取次数用完（HTTP 402 也是），提示购买套餐，不弹登录框（用户已登录）
      if (body.code === 402) {
        ElMessage.warning({ message: msg || '提取次数已用完，请购买套餐', showClose: true })
      } else {
        ElMessage.error({ message: msg, showClose: true })
      }
      return Promise.reject(new Error(msg))
    }
    return body
  },
  error => {
    const r = error.response
    if (r) {
      // ★ HTTP 层面的状态码才登出/弹登录框
      const httpStatus = r.status
      let msg = ''

      // 尝试从 JSON 响应体提取消息
      try {
        if (r.data instanceof Blob) {
          msg = `服务器错误 (${httpStatus})`
        } else if (typeof r.data === 'object') {
          msg = r.data?.message || ''
        } else {
          msg = String(r.data || '')
        }
      } catch (e) { msg = '' }

      if (httpStatus === 401) {
        // HTTP 401 才是真正 token 过期
        clearToken()
        msg = msg || '登录已过期，请重新登录'
        ElMessage.warning({ message: msg, showClose: true })
        if (onLoginRequired) onLoginRequired()
      } else if (httpStatus === 402) {
        // HTTP 402 提取次数用完（用户已登录，不弹登录框）
        msg = msg || '提取次数已用完，请购买套餐'
        ElMessage.warning({ message: msg, showClose: true })
      } else if (httpStatus === 429) {
        ElMessage.warning({ message: msg || '请求过于频繁，请稍后重试', showClose: true })
      } else if (httpStatus >= 500) {
        ElMessage.error({ message: msg || `服务器异常 (${httpStatus})`, showClose: true })
      } else {
        ElMessage.error({ message: msg || `请求失败 (${httpStatus})`, showClose: true })
      }
    } else if (error.code === 'ECONNABORTED') {
      ElMessage.warning('请求超时，请检查网络')
    } else {
      ElMessage.error('网络连接失败')
    }
    return Promise.reject(error)
  }
)

export default service
