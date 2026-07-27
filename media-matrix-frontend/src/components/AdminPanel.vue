<template>
  <el-dialog v-model="visible" width="900px" :close-on-click-modal="false" center @open="fetchList">
    <template #header>
      <div style="text-align:center;font-size:18px;font-weight:700;">🔑 兑换码管理</div>
    </template>

    <!-- 生成区 -->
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

    <!-- 生成结果 -->
    <div v-if="genResult.length > 0" class="gen-result">
      <div class="gen-result-title">✅ 已生成 {{ genResult.length }} 个兑换码（点击复制全部）</div>
      <div class="gen-codes" @click="copyAllCodes">
        <code v-for="c in genResult" :key="c" class="gen-code-item">{{ c }}</code>
      </div>
      <el-button size="small" link @click="genResult = []">关闭</el-button>
    </div>

    <!-- 码列表 -->
    <el-table :data="codeList" stripe max-height="420" style="margin-top:16px;" v-loading="loadingList">
      <el-table-column prop="code" label="兑换码" width="200" />
      <el-table-column label="套餐" width="130">
        <template #default="{ row }">{{ planName(row.planId) }}</template>
      </el-table-column>
      <el-table-column label="批次" width="130">
        <template #default="{ row }">{{ row.batchId ? row.batchId.slice(0, 8) + '…' : '—' }}</template>
      </el-table-column>
      <el-table-column label="状态" width="90">
        <template #default="{ row }">
          <el-tag :type="row.status === 0 ? 'success' : row.status === 1 ? 'info' : 'danger'" size="small">
            {{ row.status === 0 ? '未使用' : row.status === 1 ? '已使用' : '已作废' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="usedBy" label="使用者" width="80">
        <template #default="{ row }">{{ row.usedBy || '—' }}</template>
      </el-table-column>
      <el-table-column label="使用/生成时间" width="150">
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

    <div style="display:flex;justify-content:center;margin-top:14px;">
      <el-pagination small background layout="prev, pager, next" :total="total"
        :page-size="pageSize" v-model:current-page="currentPage" @current-change="fetchList" />
    </div>
  </el-dialog>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { getPlans, getCodes, generateCodes, voidCode, exportCodes } from '../api/kb'

const visible = ref(false)
defineExpose({ show: () => visible.value = true })

const plans = ref([])
const genPlanId = ref(null)
const genCount = ref(10)
const generating = ref(false)
const genResult = ref([])

const codeList = ref([])
const total = ref(0)
const currentPage = ref(1)
const pageSize = 20
const loadingList = ref(false)

const fmtPrice = (p) => { const n = Number(p); return isNaN(n) ? String(p) : n.toFixed(2) }
const planName = (id) => plans.value.find(p => p.id === id)?.name || '套餐' + id

onMounted(async () => {
  try { const r = await getPlans(); if (r.code === 200) { plans.value = r.data; genPlanId.value = r.data[0]?.id } } catch (e) {}
})

async function fetchList() {
  loadingList.value = true
  try {
    const r = await getCodes(currentPage.value, pageSize)
    if (r.code === 200) { codeList.value = r.data.list; total.value = r.data.total }
  } catch (e) {} finally { loadingList.value = false }
}

async function handleGenerate() {
  if (!genPlanId.value) { ElMessage.warning('请选择套餐'); return }
  generating.value = true
  try {
    const r = await generateCodes(genPlanId.value, genCount.value)
    if (r.code === 200) { genResult.value = r.data.codes; ElMessage.success(`已生成 ${r.data.count} 个兑换码`); fetchList() }
  } catch (e) {} finally { generating.value = false }
}

async function handleVoid(id) {
  try {
    await ElMessageBox.confirm('确定作废该兑换码？', '确认', { type: 'warning' })
    const r = await voidCode(id)
    if (r.code === 200) { ElMessage.success('已作废'); fetchList() }
  } catch (e) { if (e === 'cancel' || e?.toString?.() === 'cancel') return }
}

async function handleExport() {
  try {
    const blob = await exportCodes()
    const url = window.URL.createObjectURL(blob)
    const a = document.createElement('a'); a.href = url; a.download = 'redeem_codes.csv'
    document.body.appendChild(a); a.click(); document.body.removeChild(a); window.URL.revokeObjectURL(url)
    ElMessage.success('导出成功')
  } catch (e) {}
}

async function copyAllCodes() {
  const text = genResult.value.join('\n')
  try { await navigator.clipboard.writeText(text); ElMessage.success({ message: '已复制全部兑换码', duration: 1500 }) } catch (e) {}
}
</script>

<style scoped>
.gen-bar { display: flex; align-items: center; gap: 10px; }
.gen-result { margin-top: 14px; padding: 14px; background: #F0FDF4; border: 1px solid #86EFAC; border-radius: 8px; }
.gen-result-title { font-size: 13px; font-weight: 600; color: #166534; margin-bottom: 8px; }
.gen-codes { display: flex; flex-wrap: wrap; gap: 6px; cursor: pointer; }
.gen-code-item { background: #fff; padding: 2px 8px; border: 1px solid #86EFAC; border-radius: 4px; font-size: 12px; font-family: 'Courier New', monospace; }
.gen-code-item:hover { background: #DCFCE7; }
</style>
