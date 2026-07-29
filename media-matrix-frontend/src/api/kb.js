import request from '../utils/request'

// ---- 文档管理 ----
export function uploadDocument(formData) {
  return request({ url: '/document/upload', method: 'post', data: formData,
    headers: { 'Content-Type': 'multipart/form-data' } })
}
export function getDocumentList() {
  return request({ url: '/document/list', method: 'get' })
}
export function deleteDocument(docId) {
  return request({ url: `/document/${docId}`, method: 'delete' })
}

// ---- 提取与导出 ----
export function batchExtract(docIds, targetFields) {
  return request({ url: '/extract/batch', method: 'post', data: { docIds, targetFields } })
}
export function exportExcel(dataList, fields) {
  return request({ url: '/extract/export', method: 'post', data: { dataList, fields }, responseType: 'blob' })
}

// ---- 认证 ----
export function login(data) {
  return request({ url: '/auth/login', method: 'post', data })
}
export function register(data) {
  return request({ url: '/auth/register', method: 'post', data })
}
export function getUserInfo() {
  return request({ url: '/auth/me', method: 'get' })
}

// ---- 验证码 ----
export function getCaptcha() {
  return request({ url: '/auth/captcha', method: 'get' })
}
export function sendVerificationCode(data) {
  return request({ url: '/auth/send-code', method: 'post', data })
}
export function verifyCode(data) {
  return request({ url: '/auth/verify-code', method: 'post', data })
}

// ---- 订阅 ----
export function getPlans() {
  return request({ url: '/subscription/plans', method: 'get' })
}
// ---- 密码重置 ----
export function requestPasswordReset(data) {
  return request({ url: '/auth/reset-password/request', method: 'post', data })
}
export function resetPassword(data) {
  return request({ url: '/auth/reset-password', method: 'post', data })
}

// ---- 兑换码 ----
export function redeemCode(code) {
  return request({ url: '/subscription/redeem', method: 'post', data: { code } })
}
export function redeemPreview(code) {
  return request({ url: '/subscription/redeem-preview', method: 'post', data: { code } })
}

// ---- 管理端 ----
export function getCodes(page, size) {
  return request({ url: '/admin/codes', method: 'get', params: { page, size } })
}
export function generateCodes(planId, count) {
  return request({ url: '/admin/codes/generate', method: 'post', data: { planId, count } })
}
export function voidCode(id) {
  return request({ url: `/admin/codes/${id}/void`, method: 'put' })
}
export function exportCodes() {
  return request({ url: '/admin/codes/export', method: 'get', responseType: 'blob' })
}
export function getFeedbackList(page, size) {
  return request({ url: '/admin/feedback', method: 'get', params: { page, size } })
}
export function getAdminStats() {
  return request({ url: '/admin/stats', method: 'get' })
}

// ---- 反馈 ----
export function submitFeedback(data) {
  return request({ url: '/feedback', method: 'post', data })
}
