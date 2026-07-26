import axios from 'axios'
import { ElMessage, ElNotification } from 'element-plus'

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
export function clearGuestData() {
  localStorage.removeItem(GUEST_EXTRACTED_KEY)
  localStorage.removeItem(GUEST_UPLOADED_KEY)
}
export function isLoggedIn() { return !!getToken() }

// 登录弹窗触发器
let onLoginRequired = null
export function setLoginRequiredHandler(fn) { onLoginRequired = fn }

// 提取后端返回的用户可读错误消息
function extractMsg(error) {
  const data = error?.response?.data
  if (typeof data === 'string') return data
  return data?.message || error?.message || '未知错误'
}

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
      const msg = extractMsg(error)

      if (r.status === 401) {
        clearToken()
        ElMessage.error({ message: msg || '登录已过期，请重新登录', showClose: true })
        if (onLoginRequired) onLoginRequired()
      } else if (r.status === 402) {
        ElMessage.warning({ message: msg || '提取次数已用完', showClose: true })
        if (onLoginRequired) onLoginRequired()
      } else if (r.status === 403) {
        ElMessage.warning({ message: msg || '没有权限执行此操作', showClose: true })
      } else if (r.status === 409) {
        ElMessage.warning({ message: msg, showClose: true })
      } else if (r.status === 429) {
        ElMessage.warning({ message: msg || '请求过于频繁，请稍后重试', showClose: true })
      } else if (r.status >= 400 && r.status < 500) {
        ElMessage.error({ message: msg, showClose: true })
      } else if (r.status >= 500) {
        ElMessage.error({ message: '服务器异常 (' + r.status + ')，请稍后重试', showClose: true })
      }
    } else if (error.code === 'ECONNABORTED') {
      ElMessage.warning('请求超时，请检查网络')
    } else {
      ElMessage.error('网络连接失败，请检查服务是否启动')
    }
    return Promise.reject(error)
  }
)

export default service
