<template>
  <div class="page">
    <!-- 顶部导航 -->
    <header class="nav">
      <div class="nav-inner">
        <div class="nav-left">
          <span class="logo">析</span>
          <span class="brand">析客</span>
          <span class="brand-tag">智能AI文档提取</span>
        </div>
        <div class="nav-right">
          <el-button link @click="showPricing = true" v-if="!user">
            <el-icon><Present /></el-icon> 套餐
          </el-button>
          <template v-if="user">
            <span class="quota-badge">剩余 {{ user.quota }} 次</span>
            <el-button link type="primary" @click="redeemDialog?.show()">兑换码</el-button>
            <el-button link type="primary" @click="showPricing = true">续费</el-button>
            <el-button v-if="user.isAdmin" link @click="adminPanel?.show()" style="color:var(--warning);">管理</el-button>
            <el-dropdown trigger="click">
              <span class="user-name">
                {{ user.username }} <el-icon><ArrowDown /></el-icon>
              </span>
              <template #dropdown>
                <el-dropdown-menu>
                  <el-dropdown-item disabled>剩余: {{ user.quota }} 次</el-dropdown-item>
                  <el-dropdown-item divided @click="handleLogout">退出登录</el-dropdown-item>
                </el-dropdown-menu>
              </template>
            </el-dropdown>
          </template>
          <template v-else>
            <el-button size="small" @click="loginDialog?.show('login')">登录</el-button>
            <el-button size="small" type="primary" @click="loginDialog?.show('register')">注册</el-button>
          </template>
        </div>
      </div>
    </header>

    <!-- 主内容 -->
    <main class="main">
      <DocumentExtractView
        :user="user"
        @need-login="onNeedLogin"
        @quota-changed="refreshUser"
      />
    </main>

    <!-- 页脚 -->
    <footer class="footer">
      <span>© 2026 析客 Xike · 智能AI文档提取平台</span>
      <span class="footer-dot">·</span>
      <span>由 DeepSeek AI 驱动</span>
      <span class="footer-dot">·</span>
      <el-button link size="small" @click="showFeedback = true">意见反馈</el-button>
    </footer>

    <!-- 登录弹窗 -->
    <LoginDialog ref="loginDialog" @success="onLoginSuccess" />

    <!-- 套餐弹窗 -->
    <PricingDialog v-model:visible="showPricing" :user="user" @purchased="onPurchased" @require-login="onNeedLogin" @redeem="onRedeem" />

    <!-- 兑换码弹窗 -->
    <RedeemDialog ref="redeemDialog" @redeemed="onPurchased" />

    <!-- 管理面板 -->
    <AdminPanel ref="adminPanel" />

    <!-- 反馈弹窗 -->
    <FeedbackDialog v-model:visible="showFeedback" />
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { Present, ArrowDown } from '@element-plus/icons-vue'
import { getUserInfo } from './api/kb'
import { getToken, setToken, clearToken, setLoginRequiredHandler, isLoggedIn, clearGuestData } from './utils/request'
import DocumentExtractView from './components/DocumentExtractView.vue'
import LoginDialog from './components/LoginDialog.vue'
import PricingDialog from './components/PricingDialog.vue'
import RedeemDialog from './components/RedeemDialog.vue'
import AdminPanel from './components/AdminPanel.vue'
import FeedbackDialog from './components/FeedbackDialog.vue'

const loginDialog = ref(null)
const redeemDialog = ref(null)
const adminPanel = ref(null)
const user = ref(null)
const showPricing = ref(false)
const showFeedback = ref(false)

const refreshUser = async () => {
  if (!isLoggedIn()) { user.value = null; return }
  try {
    const res = await getUserInfo()
    if (res.code === 200) user.value = res.data
  } catch { user.value = null }
}

const onLoginSuccess = (data) => {
  user.value = { userId: data.userId, username: data.username, quota: data.quota ?? 0, isAdmin: data.isAdmin }
}
const onPurchased = async () => { await refreshUser() }
const onRedeem = () => { showPricing.value = false; redeemDialog.value?.show() }

const handleLogout = () => {
  clearToken()
  clearGuestData()
  user.value = null
}

const onNeedLogin = () => {
  loginDialog.value?.show('login')
}

// 全局注册：401/402 时自动弹出登录框
setLoginRequiredHandler(() => {
  user.value = null
  clearToken()
  loginDialog.value?.show('login')
})

onMounted(() => { if (getToken()) refreshUser() })
</script>

<style scoped>
.page {
  display: flex;
  flex-direction: column;
  min-height: 100vh;
}

/* Nav */
.nav {
  background: #fff;
  border-bottom: 1px solid var(--border);
  position: sticky;
  top: 0;
  z-index: 50;
}
.nav-inner {
  max-width: 960px;
  margin: 0 auto;
  display: flex;
  justify-content: space-between;
  align-items: center;
  height: 56px;
  padding: 0 24px;
}
.nav-left { display: flex; align-items: center; gap: 8px; }
.logo { font-size: 20px; color: #fff; background: var(--primary); width: 32px; height: 32px; border-radius: 8px; display: flex; align-items: center; justify-content: center; font-weight: 800; font-size: 16px; }
.brand { font-weight: 700; font-size: 16px; color: var(--text); }
.brand-tag {
  font-size: 11px;
  color: var(--text-muted);
  background: #F1F5F9;
  padding: 2px 8px;
  border-radius: 10px;
}
.nav-right { display: flex; align-items: center; gap: 10px; }
.quota-badge {
  font-size: 12px;
  color: var(--primary);
  background: var(--primary-light);
  padding: 3px 10px;
  border-radius: 12px;
  font-weight: 600;
}
.user-name {
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
  display: flex;
  align-items: center;
  gap: 4px;
  color: var(--text);
}
.user-name:hover { color: var(--primary); }

/* Main */
.main {
  flex: 1;
  max-width: 960px;
  width: 100%;
  margin: 0 auto;
  padding: 28px 24px 48px;
}

/* Footer */
.footer {
  text-align: center;
  padding: 18px;
  font-size: 12px;
  color: var(--text-muted);
  border-top: 1px solid var(--border-light);
  background: #fff;
}
.footer-dot { margin: 0 6px; }
</style>
