<template>
  <el-dialog v-model="visible" width="960px" :close-on-click-modal="false" center @open="onOpen">
    <template #header>
      <div style="text-align:center;font-size:18px;font-weight:700;">⚙️ 管理面板</div>
    </template>

    <el-tabs v-model="activeTab" @tab-change="onTabChange">
      <!-- ========== 数据概览 ========== -->
      <el-tab-pane label="📊 数据概览" name="stats">
        <div class="stat-cards" v-loading="statsLoading">
          <div class="stat-card"><div class="stat-num">{{ stats.userCount || 0 }}</div><div class="stat-label">注册用户</div></div>
          <div class="stat-card"><div class="stat-num">{{ stats.activeSubs || 0 }}</div><div class="stat-label">有效订阅</div></div>
          <div class="stat-card"><div class="stat-num">{{ stats.codeCount || 0 }}</div><div class="stat-label">兑换码总数</div></div>
          <div class="stat-card"><div class="stat-num">{{ stats.feedbackCount || 0 }}</div><div class="stat-label">反馈条数</div></div>
        </div>
      </el-tab-pane>

      <!-- ========== 兑换码 ========== -->
      <el-tab-pane label="🎫 兑换码" name="codes">
        <div class="gen-bar">
          <el-select v-model="genPlanId" placeholder="选择套餐" style="width:180px;">
            <el-option v-for="p in plans" :key="p.id" :label="p.name + ' · ¥' + fmtPrice(p.price)" :value="p.id" />
          </el-select>
          <el-input-number v-model="genCount" :min="1" :max="1000" style="width:130px;" />
          <el-button type="primary" :loading="generating" @click="handleGenerate">
            {{ generating ? '生成中…' : `生成 ${genCount} 个` }}
          </el-button>
          <el-button style="margin-left:auto;" @click="handleExport">导出 CSV</el-button>
        </div>
        <div v-if="genResult.length > 0" class="gen-result">
          <div class="gen-result-title">✅ 已生成 {{ genResult.length }} 个兑换码（点击复制全部）</div>
          <div class="gen-codes" @click="copyAllCodes">
            <code v-for="c in genResult" :key="c" class="gen-code-item">{{ c }}</code>
          </div>
          <el-button size="small" link @click="genResult = []">关闭</el-button>
        </div>
        <el-table :data="codeList" stripe max-height="340" style="margin-top:16px;" v-loading="loadingCodes">
          <el-table-column prop="code" label="兑换码" width="200" />
          <el-table-column label="套餐" width="130">
            <template #default="{ row }">{{ planName(row.planId) }}</template>
          </el-table-column>
          <el-table-column label="批次" width="110">
            <template #default="{ row }">{{ row.batchId ? row.batchId.slice(0, 8) + '…' : '—' }}</template>
          </el-table-column>
          <el-table-column label="状态" width="90">
            <template #default="{ row }">
              <el-tag :type="row.status === 0 ? 'success' : row.status === 1 ? 'info' : 'danger'" size="small">
                {{ row.status === 0 ? '未使用' : row.status === 1 ? '已使用' : '已作废' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="usedBy" label="使用者" width="75" />
          <el-table-column label="时间" width="140">
            <template #default="{ row }">
              <span style="font-size:12px;color:var(--text-muted);">
                {{ row.usedAt ? row.usedAt.slice(0,16) : row.createdAt?.slice(0,16) || '—' }}
              </span>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="70">
            <template #default="{ row }">
              <el-button v-if="row.status === 0" link type="danger" size="small" @click="handleVoid(row.id)">作废</el-button>
              <span v-else style="font-size:12px;color:var(--text-muted);">—</span>
            </template>
          </el-table-column>
        </el-table>
        <div style="display:flex;justify-content:center;margin-top:12px;" v-if="codeTotal > pageSize">
          <el-pagination small background layout="prev, pager, next" :total="codeTotal"
            :page-size="pageSize" v-model:current-page="codePage" @current-change="fetchCodes" />
        </div>
      </el-tab-pane>

      <!-- ========== 用户反馈 ========== -->
      <el-tab-pane label="💬 用户反馈" name="feedback">
        <div class="feedback-list" v-loading="loadingFb">
          <div v-if="fbList.length === 0" class="no-fb">暂无反馈</div>
          <div v-for="fb in fbList" :key="fb.id" class="fb-card">
            <div class="fb-head">
              <span class="fb-user">用户#{{ fb.userId || '匿名' }}</span>
              <span v-if="fb.contact" class="fb-contact">📧 {{ fb.contact }}</span>
              <span class="fb-time">{{ fb.createdAt?.slice(0,16) }}</span>
            </div>
            <div class="fb-content">{{ fb.content }}</div>
          </div>
        </div>
        <div style="display:flex;justify-content:center;margin-top:12px;" v-if="fbTotal > fbPageSize">
          <el-pagination small background layout="prev, pager, next" :total="fbTotal"
            :page-size="fbPageSize" v-model:current-page="fbPage" @current-change="fetchFeedback" />
        </div>
      </el-tab-pane>
    </el-tabs>
  </el-dialog>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { getPlans, getCodes, generateCodes, voidCode, exportCodes, getFeedbackList, getAdminStats } from '../api/kb'

const visible = ref(false)
defineExpose({ show: () => visible.value = true })

const activeTab = ref('stats')

/* ---- 概览 ---- */
const stats = ref({})
const statsLoading = ref(false)
const fetchStats = async () => {
  statsLoading.value = true
  try { const r = await getAdminStats(); if (r.code === 200) stats.value = r.data } catch (e) {}
  statsLoading.value = false
}

/* ---- 兑换码 ---- */
const plans = ref([])
const genPlanId = ref(null)
const genCount = ref(10)
const generating = ref(false)
const genResult = ref([])
const codeList = ref([])
const codeTotal = ref(0)
const codePage = ref(1)
const pageSize = 20
const loadingCodes = ref(false)

const fmtPrice = (p) => { const n = Number(p); return isNaN(n) ? String(p) : n.toFixed(2) }
const planName = (id) => plans.value.find(p => p.id === id)?.name || '套餐' + id

onMounted(async () => {
  try { const r = await getPlans(); if (r.code === 200) { plans.value = r.data; genPlanId.value = r.data[0]?.id } } catch (e) {}
})

const fetchCodes = async () => {
  loadingCodes.value = true
  try {
    const r = await getCodes(codePage.value, pageSize)
    if (r.code === 200) { codeList.value = r.data.list; codeTotal.value = r.data.total }
  } catch (e) {} finally { loadingCodes.value = false }
}

const handleGenerate = async () => {
  if (!genPlanId.value) { ElMessage.warning('请选择套餐'); return }
  generating.value = true
  try {
    const r = await generateCodes(genPlanId.value, genCount.value)
    if (r.code === 200) { genResult.value = r.data.codes; ElMessage.success(`已生成 ${r.data.count} 个`); fetchCodes(); fetchStats() }
  } catch (e) {} finally { generating.value = false }
}

const handleVoid = async (id) => {
  try {
    await ElMessageBox.confirm('确定作废该兑换码？', '确认', { type: 'warning' })
    const r = await voidCode(id)
    if (r.code === 200) { ElMessage.success('已作废'); fetchCodes() }
  } catch (e) { if (e === 'cancel' || e?.toString?.() === 'cancel') return }
}

const handleExport = async () => {
  try {
    const blob = await exportCodes()
    const url = window.URL.createObjectURL(blob)
    const a = document.createElement('a'); a.href = url; a.download = 'redeem_codes.csv'
    document.body.appendChild(a); a.click(); document.body.removeChild(a); window.URL.revokeObjectURL(url)
    ElMessage.success('导出成功')
  } catch (e) {}
}

const copyAllCodes = async () => {
  try { await navigator.clipboard.writeText(genResult.value.join('\n')); ElMessage.success('已复制') } catch (e) {}
}

/* ---- 反馈 ---- */
const fbList = ref([])
const fbTotal = ref(0)
const fbPage = ref(1)
const fbPageSize = 10
const loadingFb = ref(false)

const fetchFeedback = async () => {
  loadingFb.value = true
  try {
    const r = await getFeedbackList(fbPage.value, fbPageSize)
    if (r.code === 200) { fbList.value = r.data.list; fbTotal.value = r.data.total }
  } catch (e) {} finally { loadingFb.value = false }
}

/* ---- tab 切换 ---- */
const onOpen = () => { activeTab.value = 'stats'; fetchStats() }
const onTabChange = (name) => {
  if (name === 'stats') fetchStats()
  else if (name === 'codes') fetchCodes()
  else if (name === 'feedback') fetchFeedback()
}
</script>

<style scoped>
.stat-cards { display: grid; grid-template-columns: repeat(4, 1fr); gap: 16px; }
.stat-card { text-align: center; padding: 24px 16px; background: var(--primary-light); border-radius: 12px; border: 1px solid var(--primary); }
.stat-num { font-size: 32px; font-weight: 800; color: var(--primary); }
.stat-label { font-size: 13px; color: var(--text-secondary); margin-top: 4px; }

.gen-bar { display: flex; align-items: center; gap: 10px; }
.gen-result { margin-top: 14px; padding: 14px; background: #F0FDF4; border: 1px solid #86EFAC; border-radius: 8px; }
.gen-result-title { font-size: 13px; font-weight: 600; color: #166534; margin-bottom: 8px; }
.gen-codes { display: flex; flex-wrap: wrap; gap: 6px; cursor: pointer; }
.gen-code-item { background: #fff; padding: 2px 8px; border: 1px solid #86EFAC; border-radius: 4px; font-size: 12px; font-family: 'Courier New', monospace; }
.gen-code-item:hover { background: #DCFCE7; }

.feedback-list { min-height: 100px; }
.no-fb { text-align: center; padding: 40px; color: var(--text-muted); }
.fb-card { padding: 14px; border: 1px solid var(--border); border-radius: 8px; margin-bottom: 10px; }
.fb-head { display: flex; align-items: center; gap: 12px; margin-bottom: 8px; }
.fb-user { font-weight: 600; font-size: 13px; color: var(--primary); }
.fb-contact { font-size: 12px; color: var(--text-muted); }
.fb-time { font-size: 12px; color: var(--text-muted); margin-left: auto; }
.fb-content { font-size: 13px; color: var(--text); line-height: 1.6; white-space: pre-wrap; }
</style>
