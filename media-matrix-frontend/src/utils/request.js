import axios from 'axios'
import { ElMessage } from 'element-plus'

const TOKEN_KEY = 'media_matrix_token'
const GUEST_EXTRACTED_KEY = 'media_matrix_guest_extracted'

const service = axios.create({
  baseURL: '/api',
  timeout: 120000,
})

// ---- Token 管理 ----
export function getToken() { return localStorage.getItem(TOKEN_KEY) }
export function setToken(t) { localStorage.setItem(TOKEN_KEY, t) }
export function clearToken() { localStorage.removeItem(TOKEN_KEY) }

// ---- 游客模式 ----
export function isGuestExtracted() { return !!localStorage.getItem(GUEST_EXTRACTED_KEY) }
export function markGuestExtracted() { localStorage.setItem(GUEST_EXTRACTED_KEY, '1') }
export function isLoggedIn() { return !!getToken() }

// 向外暴露登录弹窗触发器（组件可覆盖）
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
  response => response.data,
  error => {
    const r = error.response
    if (r) {
      if (r.status === 401) {
        clearToken()
        if (onLoginRequired) onLoginRequired()
      } else if (r.status === 402) {
        ElMessage.warning({ message: r.data?.message || '提取次数已用完', showClose: true })
        if (onLoginRequired) onLoginRequired()
      } else if (r.status === 429) {
        ElMessage.warning('请求过于频繁，请 60 秒后重试')
      } else if (r.status >= 500) {
        ElMessage.error('服务器异常，请稍后重试')
      }
    } else {
      ElMessage.error('网络连接失败')
    }
    return Promise.reject(error)
  }
)

export default service
