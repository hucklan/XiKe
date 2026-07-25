<template>
  <el-dialog v-model="visible" width="420px" :close-on-click-modal="false" center @closed="reset">
    <template #header>
      <div style="text-align:center;font-size:18px;font-weight:700;">
        <template v-if="isLogin">登录 析客</template>
        <template v-else-if="regStep === 1">注册账号</template>
        <template v-else>验证邮箱</template>
      </div>
    </template>

    <!-- ========== 登录 ========== -->
    <template v-if="isLogin">
      <el-form label-position="top" @keyup.enter="doLogin">
        <el-form-item label="用户名">
          <el-input v-model="form.username" placeholder="请输入用户名" size="large" />
        </el-form-item>
        <el-form-item label="密码">
          <el-input v-model="form.password" type="password" placeholder="请输入密码" size="large" show-password />
        </el-form-item>
        <el-button type="primary" size="large" style="width:100%;" :loading="loading" @click="doLogin">登录</el-button>
      </el-form>
    </template>

    <!-- ========== 注册 - 步骤 1：凭证 ========== -->
    <template v-else-if="regStep === 1">
      <el-form label-position="top" @keyup.enter="goStep2">
        <el-form-item label="用户名">
          <el-input v-model="form.username" placeholder="请输入用户名" size="large" />
        </el-form-item>
        <el-form-item label="密码">
          <el-input v-model="form.password" type="password" placeholder="请输入密码（至少6位）" size="large" show-password />
        </el-form-item>
        <el-form-item label="确认密码">
          <el-input v-model="form.confirmPassword" type="password" placeholder="请再次输入密码" size="large" show-password />
        </el-form-item>
        <el-button type="primary" size="large" style="width:100%;" @click="goStep2">下一步 · 验证邮箱</el-button>
      </el-form>
    </template>

    <!-- ========== 注册 - 步骤 2：邮箱验证 ========== -->
    <template v-else>
      <el-form label-position="top">
        <el-form-item label="邮箱">
          <el-input v-model="form.email" placeholder="请输入邮箱地址" size="large" />
        </el-form-item>

        <!-- 图形验证码 -->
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
          <el-input v-model="emailCode" placeholder="请输入6位数字验证码" size="large" maxlength="6" />
        </el-form-item>

        <div class="step-actions">
          <el-button size="large" @click="regStep = 1">上一步</el-button>
          <el-button type="primary" size="large" :loading="loading" :disabled="emailCode.length !== 6" @click="doRegister">
            完成注册
          </el-button>
        </div>
      </el-form>
    </template>

    <!-- 底部切换 -->
    <div style="text-align:center;margin-top:14px;">
      <el-button link @click="switchMode">
        {{ isLogin ? '还没有账号？立即注册' : '已有账号？去登录' }}
      </el-button>
    </div>
  </el-dialog>
</template>

<script setup>
import { ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { login, register, getCaptcha, sendVerificationCode, verifyCode } from '../api/kb'
import { setToken } from '../utils/request'

const props = defineProps({ initialTab: { type: String, default: 'login' } })
const visible = defineModel('visible', { default: false })
const emit = defineEmits(['success'])

const isLogin = ref(true)
const regStep = ref(1)
const loading = ref(false)
const sending = ref(false)
const form = ref({ username: '', password: '', email: '', confirmPassword: '' })

// 验证码
const captchaTicket = ref('')
const captchaImg = ref('')
const captchaAnswer = ref('')
const emailCode = ref('')
const sendCooldown = ref(0)
let cooldownTimer = null

const fetchCaptcha = async () => {
  try {
    const r = await getCaptcha()
    if (r.code === 200) {
      captchaTicket.value = r.data.ticketId
      captchaImg.value = r.data.imageBase64
    }
  } catch (e) { /* handled */ }
}

// 打开时重置
watch(visible, (v) => {
  if (v) {
    isLogin.value = props.initialTab === 'login'
    regStep.value = 1
    form.value = { username: '', password: '', email: '', confirmPassword: '' }
    captchaTicket.value = ''; captchaImg.value = ''; captchaAnswer.value = ''
    emailCode.value = ''; sendCooldown.value = 0
    if (cooldownTimer) { clearInterval(cooldownTimer); cooldownTimer = null }
    if (!isLogin.value) fetchCaptcha()
  }
})

const reset = () => {
  isLogin.value = true; regStep.value = 1
  form.value = { username: '', password: '', email: '', confirmPassword: '' }
  captchaAnswer.value = ''; emailCode.value = ''; sendCooldown.value = 0
  if (cooldownTimer) { clearInterval(cooldownTimer); cooldownTimer = null }
}

const switchMode = () => {
  isLogin.value = !isLogin.value
  regStep.value = 1
  form.value = { username: '', password: '', email: '', confirmPassword: '' }
  captchaTicket.value = ''; captchaImg.value = ''; captchaAnswer.value = ''
  emailCode.value = ''; sendCooldown.value = 0
  if (cooldownTimer) { clearInterval(cooldownTimer); cooldownTimer = null }
  if (!isLogin.value) fetchCaptcha()
}

// ---- 登录 ----
const doLogin = async () => {
  const { username, password } = form.value
  if (!username || !password) return ElMessage.warning('请填写完整')
  loading.value = true
  try {
    const res = await login({ username, password })
    if (res.code === 200) {
      setToken(res.data.token)
      ElMessage.success('登录成功')
      visible.value = false
      emit('success', res.data)
    }
  } catch (e) { /* handled */ } finally { loading.value = false }
}

// ---- 注册步骤 1 → 2 ----
const goStep2 = () => {
  const { username, password, confirmPassword } = form.value
  if (!username || !password) return ElMessage.warning('请填写完整')
  if (password.length < 6) return ElMessage.warning('密码至少6位')
  if (password !== confirmPassword) return ElMessage.warning('两次密码不一致')
  regStep.value = 2
  fetchCaptcha()
}

// ---- 发送验证码 ----
const handleSendCode = async () => {
  const email = form.value.email
  if (!email) return ElMessage.warning('请输入邮箱')
  if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) return ElMessage.warning('邮箱格式不正确')
  if (!captchaAnswer.value) return ElMessage.warning('请输入图形验证码')
  sending.value = true
  try {
    const res = await sendVerificationCode({
      email, captchaTicket: captchaTicket.value, captchaAnswer: captchaAnswer.value,
    })
    if (res.code === 200) {
      ElMessage.success('验证码已发送，请查收邮件')
      // 60 秒冷却
      sendCooldown.value = 60
      cooldownTimer = setInterval(() => {
        sendCooldown.value--
        if (sendCooldown.value <= 0) { clearInterval(cooldownTimer); cooldownTimer = null }
      }, 1000)
      // 刷新图形验证码
      captchaAnswer.value = ''
      fetchCaptcha()
    }
  } catch (e) { /* handled */ } finally { sending.value = false }
}

// ---- 完成注册 ----
const doRegister = async () => {
  if (emailCode.value.length !== 6) return

  // 先验证邮箱验证码
  loading.value = true
  try {
    const vRes = await verifyCode({ email: form.value.email, code: emailCode.value })
    if (vRes.code !== 200) { loading.value = false; return }
  } catch (e) { loading.value = false; return }

  // 再注册
  try {
    const rRes = await register({
      username: form.value.username, password: form.value.password, email: form.value.email,
    })
    if (rRes.code === 200) {
      setToken(rRes.data.token)
      ElMessage.success('注册成功')
      visible.value = false
      emit('success', rRes.data)
    }
  } catch (e) { /* handled */ } finally { loading.value = false }
}
</script>

<style scoped>
.captcha-row {
  display: flex; align-items: center; gap: 10px;
}
.captcha-img {
  height: 40px; width: 120px; border-radius: 5px; border: 1px solid var(--border);
  cursor: pointer; object-fit: cover;
}
.captcha-loading {
  height: 40px; width: 120px; display: flex; align-items: center; justify-content: center;
  border: 1px dashed var(--border); border-radius: 5px; font-size: 12px; color: var(--text-muted);
  cursor: pointer; user-select: none;
}
.step-actions {
  display: flex; gap: 10px; margin-top: 14px;
}
.step-actions > * { flex: 1; }
</style>
