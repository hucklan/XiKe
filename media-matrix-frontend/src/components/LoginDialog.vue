<template>
  <el-dialog v-model="visible" width="420px" :close-on-click-modal="false" center @closed="reset" @keydown.esc="visible=false">
    <template #header>
      <div style="text-align:center;font-size:18px;font-weight:700;">
        <template v-if="isReset">重置密码</template>
        <template v-else-if="isLogin">登录 析客</template>
        <template v-else-if="regStep === 1">注册账号</template>
        <template v-else>验证邮箱</template>
      </div>
    </template>

    <!-- 登录 -->
    <template v-if="isLogin">
      <el-form label-position="top" @keyup.enter="doLogin">
        <el-form-item label="用户名">
          <el-input v-model="form.username" placeholder="请输入用户名" size="large" :disabled="loading" />
        </el-form-item>
        <el-form-item label="密码">
          <el-input v-model="form.password" type="password" placeholder="请输入密码" size="large" show-password :disabled="loading" @keyup.enter="doLogin" />
        </el-form-item>
        <el-button type="primary" size="large" style="width:100%;" :loading="loading" @click="doLogin">登录</el-button>
      </el-form>
      <div style="text-align:right;margin-top:8px;">
        <el-button link size="small" @click="goReset">忘记密码？</el-button>
      </div>
    </template>

    <!-- 密码重置 -->
    <template v-else-if="isReset">
      <template v-if="resetStep === 1">
        <el-form label-position="top">
          <el-form-item label="注册邮箱">
            <el-input v-model="resetForm.email" placeholder="输入注册时使用的邮箱" size="large" />
          </el-form-item>
          <el-form-item label="图形验证码">
            <div class="captcha-row">
              <el-input v-model="captchaAnswer" placeholder="输入验证码" size="large" style="flex:1;" />
              <img v-if="captchaImg" :src="captchaImg" class="captcha-img" @click="fetchCaptcha" title="点击刷新" />
              <span v-else class="captcha-loading" @click="fetchCaptcha">点击获取</span>
            </div>
          </el-form-item>
          <el-button size="large" style="width:100%;" :disabled="resetCooldown > 0" :loading="resetting" @click="handleResetRequest">
            <template v-if="resetCooldown > 0">{{ resetCooldown }} 秒后重试</template>
            <template v-else>发送验证码</template>
          </el-button>
        </el-form>
      </template>
      <template v-else>
        <el-form label-position="top" @keyup.enter="doReset">
          <el-form-item label="邮箱验证码">
            <el-input v-model.trim="emailCode" placeholder="请输入6位数字验证码" size="large" maxlength="6" />
          </el-form-item>
          <el-form-item label="新密码">
            <el-input v-model="resetForm.newPassword" type="password" placeholder="至少8位，必须包含字母和数字" size="large" show-password />
          </el-form-item>
          <el-form-item label="确认新密码">
            <el-input v-model="resetForm.confirm" type="password" placeholder="请再次输入新密码" size="large" show-password />
            <span v-if="resetForm.confirm && resetForm.newPassword !== resetForm.confirm" style="font-size:11px;color:var(--danger);">两次密码不一致</span>
          </el-form-item>
          <div class="step-actions">
            <el-button size="large" @click="resetStep = 1">上一步</el-button>
            <el-button type="primary" size="large" :loading="resetting" :disabled="emailCode.trim().length !== 6" @click="doReset">完成重置</el-button>
          </div>
        </el-form>
      </template>
    </template>

    <!-- 注册步骤1 -->
    <template v-else-if="regStep === 1">
      <el-form label-position="top" @keyup.enter="goStep2">
        <el-form-item label="用户名">
          <el-input v-model="form.username" placeholder="至少2个字符" size="large" />
        </el-form-item>
        <el-form-item label="密码">
          <el-input v-model="form.password" type="password" placeholder="至少8位，必须包含字母和数字" size="large" show-password />
          <span v-if="form.password && (form.password.length < 8 || !/(?=.*[a-zA-Z])(?=.*\d)/.test(form.password))" style="font-size:11px;color:var(--danger);">密码至少8位，必须包含字母和数字</span>
        </el-form-item>
        <el-form-item label="确认密码">
          <el-input v-model="form.confirmPassword" type="password" placeholder="请再次输入密码" size="large" show-password />
          <span v-if="form.confirmPassword && form.password !== form.confirmPassword" style="font-size:11px;color:var(--danger);">两次密码不一致</span>
        </el-form-item>
        <el-button type="primary" size="large" style="width:100%;" @click="goStep2">下一步 · 验证邮箱</el-button>
      </el-form>
    </template>

    <!-- 注册步骤2 -->
    <template v-else>
      <el-form label-position="top">
        <el-form-item label="邮箱">
          <el-input v-model="form.email" placeholder="example@qq.com" size="large" />
        </el-form-item>
        <el-form-item label="图形验证码">
          <div class="captcha-row">
            <el-input v-model="captchaAnswer" placeholder="输入验证码" size="large" style="flex:1;" />
            <img v-if="captchaImg" :src="captchaImg" class="captcha-img" @click="fetchCaptcha" title="点击刷新" />
            <span v-else class="captcha-loading" @click="fetchCaptcha">点击获取</span>
          </div>
        </el-form-item>
        <el-button size="large" style="width:100%;" :disabled="sendCooldown > 0" :loading="sending" @click="handleSendCode">
          <template v-if="sendCooldown > 0">{{ sendCooldown }} 秒后重试</template>
          <template v-else>发送验证码</template>
        </el-button>
        <el-form-item label="邮箱验证码" style="margin-top:14px;">
          <el-input v-model.trim="emailCode" placeholder="请输入6位数字验证码" size="large" maxlength="6" />
        </el-form-item>
        <div class="step-actions">
          <el-button size="large" @click="regStep = 1">上一步</el-button>
          <el-button type="primary" size="large" :loading="loading" :disabled="emailCode.trim().length !== 6" @click="doRegister">
            完成注册
          </el-button>
        </div>
      </el-form>
    </template>

    <div style="text-align:center;margin-top:14px;">
      <template v-if="isReset">
        <el-button link @click="leaveReset">返回登录</el-button>
      </template>
      <template v-else>
        <el-button link @click="switchMode">
          {{ isLogin ? '还没有账号？立即注册' : '已有账号？去登录' }}
        </el-button>
      </template>
    </div>
  </el-dialog>
</template>

<script setup>
import { ref, nextTick } from 'vue'
import { ElMessage } from 'element-plus'
import { login, register, getCaptcha, sendVerificationCode, verifyCode, requestPasswordReset, resetPassword } from '../api/kb'
import { setToken } from '../utils/request'

const visible = ref(false)
const emit = defineEmits(['success'])
const isLogin = ref(true)
const isReset = ref(false)
const resetStep = ref(1)
const regStep = ref(1)
const loading = ref(false)
const sending = ref(false)
const resetting = ref(false)
const resetCooldown = ref(0)
const form = ref({ username: '', password: '', email: '', confirmPassword: '' })
const resetForm = ref({ email: '', newPassword: '', confirm: '' })
let resetCdTimer = null
const captchaTicket = ref('')
const captchaImg = ref('')
const captchaAnswer = ref('')
const emailCode = ref('')
const sendCooldown = ref(0)
let cooldownTimer = null

function show(mode) {
  isLogin.value = mode === 'login'
  regStep.value = 1
  form.value = { username: '', password: '', email: '', confirmPassword: '' }
  captchaTicket.value = ''; captchaImg.value = ''; captchaAnswer.value = ''
  emailCode.value = ''; sendCooldown.value = 0
  if (cooldownTimer) { clearInterval(cooldownTimer); cooldownTimer = null }
  visible.value = true
  if (mode !== 'login') { nextTick(() => fetchCaptcha()) }
}
defineExpose({ show })

const fetchCaptcha = async () => {
  try { const r = await getCaptcha(); if (r.code === 200) { captchaTicket.value = r.data.ticketId; captchaImg.value = r.data.imageBase64 } } catch (e) {}
}

const reset = () => {
  isLogin.value = true; regStep.value = 1; loading.value = false; sending.value = false
  form.value = { username: '', password: '', email: '', confirmPassword: '' }
  captchaAnswer.value = ''; emailCode.value = ''; sendCooldown.value = 0
  if (cooldownTimer) { clearInterval(cooldownTimer); cooldownTimer = null }
}

const switchMode = () => {
  isLogin.value = !isLogin.value; regStep.value = 1
  form.value = { username: '', password: '', email: '', confirmPassword: '' }
  captchaTicket.value = ''; captchaImg.value = ''; captchaAnswer.value = ''
  emailCode.value = ''; sendCooldown.value = 0
  if (cooldownTimer) { clearInterval(cooldownTimer); cooldownTimer = null }
  if (!isLogin.value) fetchCaptcha()
}

const doLogin = async () => {
  const { username, password } = form.value
  if (!username || !password) return ElMessage.warning('请填写用户名和密码')
  loading.value = true
  try {
    const res = await login({ username, password })
    if (res.code === 200) {
      setToken(res.data.token)
      ElMessage.success('登录成功')
      visible.value = false
      emit('success', res.data)
    }
  } catch (e) { /* request.js interceptor already shows error */ } finally { loading.value = false }
}

const validatePassword = (pw) => {
  if (pw.length < 8) return '密码至少需要 8 位'
  if (!/(?=.*[a-zA-Z])(?=.*\d)/.test(pw)) return '密码必须包含字母和数字'
  return null
}

const goStep2 = () => {
  const { username, password, confirmPassword } = form.value
  if (!username || !password) return ElMessage.warning('请填写用户名和密码')
  if (username.length < 2) return ElMessage.warning('用户名至少需要 2 个字符')
  const pwdErr = validatePassword(password)
  if (pwdErr) return ElMessage.warning(pwdErr)
  if (password !== confirmPassword) return ElMessage.warning('两次密码不一致')
  regStep.value = 2; fetchCaptcha()
}

const handleSendCode = async () => {
  const email = form.value.email.trim()
  if (!email) return ElMessage.warning('请输入邮箱')
  if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) return ElMessage.warning('邮箱格式不正确')
  if (!captchaAnswer.value.trim()) return ElMessage.warning('请输入图形验证码')
  sending.value = true
  try {
    const res = await sendVerificationCode({ email, captchaTicket: captchaTicket.value, captchaAnswer: captchaAnswer.value.trim() })
    if (res.code === 200) {
      ElMessage.success('验证码已发送，请查收邮件')
      sendCooldown.value = 60
      cooldownTimer = setInterval(() => { sendCooldown.value--; if (sendCooldown.value <= 0) { clearInterval(cooldownTimer); cooldownTimer = null } }, 1000)
      captchaAnswer.value = ''; fetchCaptcha()
    }
  } catch (e) { /* request.js interceptor shows error */ } finally { sending.value = false }
}

const doRegister = async () => {
  if (emailCode.value.trim().length !== 6) return
  loading.value = true
  try {
    const vRes = await verifyCode({ email: form.value.email.trim(), code: emailCode.value.trim() })
    if (vRes.code !== 200) { loading.value = false; return }
  } catch (e) { loading.value = false; return }

  try {
    const rRes = await register({ username: form.value.username, password: form.value.password, email: form.value.email.trim() })
    if (rRes.code === 200) {
      setToken(rRes.data.token)
      ElMessage.success('注册成功')
      visible.value = false
      emit('success', rRes.data)
    }
  } catch (e) { /* request.js interceptor shows error */ } finally { loading.value = false }
}

/* ---- 密码重置 ---- */
const goReset = () => {
  isLogin.value = false; isReset.value = true; resetStep.value = 1
  resetForm.value = { email: '', newPassword: '', confirm: '' }
  captchaAnswer.value = ''; emailCode.value = ''; resetCooldown.value = 0
  if (resetCdTimer) { clearInterval(resetCdTimer); resetCdTimer = null }
  nextTick(() => fetchCaptcha())
}

const leaveReset = () => {
  isReset.value = false; isLogin.value = true
  resetForm.value = { email: '', newPassword: '', confirm: '' }
  captchaAnswer.value = ''; emailCode.value = ''; resetCooldown.value = 0
  if (resetCdTimer) { clearInterval(resetCdTimer); resetCdTimer = null }
}

const handleResetRequest = async () => {
  const email = resetForm.value.email.trim()
  if (!email) return ElMessage.warning('请输入邮箱')
  if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) return ElMessage.warning('邮箱格式不正确')
  if (!captchaAnswer.value.trim()) return ElMessage.warning('请输入图形验证码')
  resetting.value = true
  try {
    const res = await requestPasswordReset({ email, captchaTicket: captchaTicket.value, captchaAnswer: captchaAnswer.value.trim() })
    if (res.code === 200) {
      ElMessage.success('验证码已发送，请查收邮件')
      resetCooldown.value = 60
      resetCdTimer = setInterval(() => { resetCooldown.value--; if (resetCooldown.value <= 0) { clearInterval(resetCdTimer); resetCdTimer = null } }, 1000)
      captchaAnswer.value = ''; fetchCaptcha(); resetStep.value = 2
    }
  } catch (e) {} finally { resetting.value = false }
}

const doReset = async () => {
  if (emailCode.value.trim().length !== 6) return
  const { newPassword, confirm } = resetForm.value
  const pwdErr = validatePassword(newPassword)
  if (pwdErr) return ElMessage.warning(pwdErr)
  if (newPassword !== confirm) return ElMessage.warning('两次密码不一致')
  resetting.value = true
  try {
    const res = await resetPassword({ email: resetForm.value.email.trim(), code: emailCode.value.trim(), newPassword })
    if (res.code === 200) {
      ElMessage.success('密码已重置，请使用新密码登录')
      leaveReset()
    }
  } catch (e) {} finally { resetting.value = false }
}
</script>

<style scoped>
.captcha-row { display: flex; align-items: center; gap: 10px; }
.captcha-img { height: 40px; width: 120px; border-radius: 5px; border: 1px solid var(--border); cursor: pointer; object-fit: cover; }
.captcha-loading { height: 40px; width: 120px; display: flex; align-items: center; justify-content: center; border: 1px dashed var(--border); border-radius: 5px; font-size: 12px; color: var(--text-muted); cursor: pointer; user-select: none; }
.step-actions { display: flex; gap: 10px; margin-top: 14px; }
.step-actions > * { flex: 1; }
</style>
