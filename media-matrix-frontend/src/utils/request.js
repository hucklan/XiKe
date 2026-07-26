import axios from 'axios'
import { ElMessage } from 'element-plus'

const TOKEN_KEY = 'media_matrix_token'
const GUEST_EXTRACTED_KEY = 'media_matrix_guest_extracted'
const GUEST_UPLOADED_KEY = 'media_matrix_guest_uploaded'

const service = axios.create({ baseURL: '/api', timeout: 180000 })

// ---- Token ----
export function getToken() { return localStorage.getItem(TOKEN_KEY) }
export function setToken(t) { localStorage.setItem(TOKEN_KEY, t) }
export function clearToken() { localStorage.removeItem(TOKEN_KEY) }

// ---- 游客 ----
export function isGuestExtracted() { return !!localStorage.getItem(GUEST_EXTRACTED_KEY) }
export function markGuestExtracted() { localStorage.setItem(GUEST_EXTRACTED_KEY, '1') }
export function isGuestUploaded() { return !!localStorage.getItem(GUEST_UPLOADED_KEY) }
export function markGuestUploaded() { localStorage.setItem(GUEST_UPLOADED_KEY, '1') }
export function clearGuestData() { localStorage.removeItem(GUEST_EXTRACTED_KEY); localStorage.removeItem(GUEST_UPLOADED_KEY) }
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
    // 跳过 blob 响应和 Result 包装的成功响应
    if (response.config.responseType === 'blob') return response.data
    const body = response.data
    // 业务错误码（后端 Result.error 返回 HTTP 200 + {code:4xx/5xx, message}）
    if (body && typeof body.code === 'number' && body.code !== 200) {
      const msg = body.message || '请求失败'
      if (body.code === 401) { clearToken(); if (onLoginRequired) onLoginRequired() }
      if (body.code === 402) { if (onLoginRequired) onLoginRequired() }
      ElMessage.error({ message: msg, showClose: true })
      return Promise.reject(new Error(msg))
    }
    return body
  },
  error => {
    const r = error.response
    if (r) {
      const ct = r.headers?.['content-type'] || ''
      let msg = ''
      if (ct.includes('application/json')) {
        msg = r.data?.message || r.data || ''
      } else if (r.data instanceof Blob) {
        msg = '服务器错误 (' + r.status + ')，请检查后端日志'
      } else {
        msg = String(r.data || '')
      }

      if (r.status === 401) { clearToken(); msg = msg || '登录过期，请重新登录'; if (onLoginRequired) onLoginRequired() }
      if (r.status === 402) { msg = msg || '提取次数已用完'; if (onLoginRequired) onLoginRequired() }
      if (r.status === 429) { msg = msg || '请求过于频繁，请稍后重试' }

      ElMessage.error({ message: msg || `服务器错误 (${r.status})`, showClose: true })
    } else if (error.code === 'ECONNABORTED') {
      ElMessage.warning('请求超时，请检查网络')
    } else {
      ElMessage.error('网络连接失败，请检查服务是否启动')
    }
    return Promise.reject(error)
  }
)

export default service
