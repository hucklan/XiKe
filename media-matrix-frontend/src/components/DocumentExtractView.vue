<template>
  <div class="workspace">

    <!-- 上传区 -->
    <section class="section upload-section" v-if="canGuestUpload">
      <el-upload drag action="" :http-request="customUpload" :show-file-list="false" :accept="acceptTypes" class="dropzone">
        <div class="dropzone-body">
          <span class="dropzone-icon">📎</span>
          <div class="dropzone-title">拖拽文件到此处，或点击上传</div>
          <div class="dropzone-hint">PDF、Word、Excel、PPT、TXT、Markdown · 最大 10MB</div>
        </div>
      </el-upload>
      <p class="upload-status" v-if="uploading">{{ uploading }} 正在解析…</p>
      <p v-if="!isLoggedIn() && docList.length === 0" style="text-align:center;font-size:12px;color:var(--text-muted);margin-top:8px;">
        游客模式可免费上传 1 个文件并提取 1 次
      </p>
    </section>
    <section class="section" v-else-if="!isLoggedIn()" style="text-align:center;color:var(--text-muted);font-size:13px;padding:20px;">
      📦 游客上传额度已用完。<el-button link type="primary" @click="$emit('needLogin')">注册登录</el-button>解锁无限上传和提取
    </section>

    <!-- 已上传文档列表 -->
    <section class="section" v-if="docList.length > 0">
      <div class="section-label">已解析文档 <span class="count">{{ docList.length }}</span>
        <el-button v-if="tableData.length > 0" link size="small" style="margin-left:auto;" @click="tableData = []">✕ 清空结果</el-button>
      </div>
      <div class="doc-tags">
        <span v-for="doc in docList" :key="doc.docId" class="doc-chip" :class="{ selected: selectedDocIds.includes(doc.docId) }" @click="toggleDoc(doc.docId)">
          {{ doc.fileName }}
          <span class="chip-meta">{{ doc.chunkCount }}片</span>
          <span class="chip-meta">{{ fmtChars(doc.totalChars) }}字</span>
          <span class="chip-meta chip-size">{{ fmtSize(doc.fileSizeMb) }}</span>
          <span class="chip-del" @click.stop="handleDeleteDoc(doc.docId)" title="删除文档">×</span>
        </span>
      </div>
    </section>

    <!-- 字段配置 -->
    <section class="section">
      <div class="section-label">提取字段</div>
      <div class="field-row">
        <el-tag v-for="tag in fields" :key="tag" closable effect="plain" size="large" @close="removeField(tag)">{{ tag }}</el-tag>
        <el-input v-if="inputVisible" ref="fieldInputRef" v-model="inputValue" size="small" style="width:120px" placeholder="字段名" @keyup.enter="handleInputConfirm" @blur="handleInputConfirm" />
        <el-button v-else size="small" class="btn-dashed" @click="showInput">+ 添加字段</el-button>
        <el-button size="small" link @click="resetFields" style="margin-left: auto;">重置</el-button>
      </div>
      <div class="template-row" v-if="!inputVisible">
        <span class="template-hint">模板：</span>
        <el-button v-for="t in templates" :key="t.key" :type="activeTemplate === t.key ? 'primary' : ''" size="small" plain @click="applyTemplate(t.key)">{{ t.label }}</el-button>
      </div>
    </section>

    <!-- 操作按钮 -->
    <section class="section actions">
      <el-alert v-if="!user" type="info" :closable="false" title="游客模式：可免费体验 1 次提取。注册登录后可购买套餐获得更多次数。" style="margin-bottom: 12px;" />
      <div class="action-row">
        <el-button type="primary" size="large" :disabled="!canExtract" :loading="extracting" @click="handleExtract">
          <template v-if="extracting">正在提取… ({{ elapsed }}s)</template>
          <template v-else>{{ extractBtnText }}</template>
        </el-button>
        <el-button size="large" :disabled="tableData.length === 0" :loading="exporting" @click="handleExport">
          {{ exporting ? '导出中…' : '导出 Excel' }}
        </el-button>
        <el-button v-if="tableData.length > 0" size="large" @click="tableData = []">清空结果</el-button>
        <span class="action-hint" v-if="selectedDocIds.length === 0">请先在文档列表中点击选择文件</span>
        <span class="action-info" v-else>
          已选 {{ selectedDocIds.length }} 个 · {{ selectedTotalChars }} 字
          <span v-if="selectedTotalChars > 30000" style="color:var(--danger);"> ⚠ 超出 3 万字上限</span>
          <span v-else-if="selectedTotalChars > 20000" style="color:#E6A23C;"> · 接近上限</span>
        </span>
      </div>
    </section>

    <!-- 结果表格 -->
    <section class="section" style="overflow-x:auto;">
      <el-table v-if="tableData.length > 0" :data="tableData" v-loading="extracting" stripe max-height="480" style="min-width:600px;">
        <el-table-column prop="_fileName" label="源文件" width="160" fixed />
        <el-table-column v-for="(f, fi) in fields" :key="f" :prop="f" :label="f" min-width="130" :fixed="fi < 2 ? 'left' : false">
          <template #default="scope">
            <div class="cell-wrap">
              <el-input v-model="scope.row[f]" size="small" placeholder="—" clearable class="cell-input" />
              <el-button v-if="scope.row[f]" link size="small" class="cell-copy" @click="copyToClipboard(scope.row[f])" title="复制">📋</el-button>
            </div>
          </template>
        </el-table-column>
        <el-table-column v-if="hasErrorRows" prop="_error" label="⚠ 错误" width="140">
          <template #default="scope">
            <span v-if="scope.row._error" style="font-size:11px;color:var(--danger);">{{ scope.row._error }}</span>
          </template>
        </el-table-column>
      </el-table>

      <div class="empty-state" v-else-if="!extracting">
        <span class="empty-icon">📋</span>
        <div class="empty-title">{{ docList.length > 0 ? '选择文档，点击提取' : '上传你的第一个文档' }}</div>
        <div class="empty-desc">{{ docList.length > 0 ? '← 点击左侧文档芯片选择要提取的文件' : '支持 PDF、Word、Excel、PPT 等 13 种格式' }}</div>
      </div>
    </section>
  </div>
</template>

<script setup>
import { ref, computed, onMounted, nextTick, onUnmounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { uploadDocument, getDocumentList, deleteDocument, batchExtract, exportExcel } from '../api/kb'
import { isGuestExtracted, markGuestExtracted, isLoggedIn, isGuestUploaded, markGuestUploaded, clearGuestData } from '../utils/request'

const props = defineProps({ user: Object })
const emit = defineEmits(['needLogin', 'quotaChanged'])

/* ---- 模板 ---- */
const TEMPLATES = {
  resume:    ['姓名', '联系电话', '邮箱', '最高学历', '毕业院校', '专业', '工作年限', '当前公司', '当前职位'],
  contract:  ['合同编号', '甲方', '乙方', '合同金额', '签订日期', '生效日期', '到期日期', '付款方式'],
  invoice:   ['发票号码', '开票日期', '销售方', '购买方', '金额', '税额', '价税合计'],
  student:   ['姓名', '学号', '学校', '专业', '入学年份', '毕业年份', '学位', 'GPA'],
  cert:      ['证书名称', '持有人', '发证机构', '发证日期', '证书编号', '有效期至'],
  custom:    ['姓名', '联系电话', '最高学历', '毕业院校', '期望薪资'],
}
const templates = [
  { key: 'resume',   label: '简历' },
  { key: 'contract', label: '合同' },
  { key: 'invoice',  label: '发票' },
  { key: 'student',  label: '学籍' },
  { key: 'cert',     label: '证照' },
  { key: 'custom',   label: '通用' },
]
const activeTemplate = ref('custom')
const fields = ref([...TEMPLATES.custom])

/* ---- 上传 ---- */
const acceptTypes = '.pdf,.doc,.docx,.xls,.xlsx,.ppt,.pptx,.txt,.csv,.rtf,.html,.htm,.md'
const docList = ref([])
const uploading = ref('')

const fetchDocList = async () => {
  try { const r = await getDocumentList(); if (r.code === 200) docList.value = r.data } catch (e) {}
}
const canGuestUpload = computed(() => isLoggedIn() || !isGuestUploaded() || docList.value.length === 0)

const customUpload = async (options) => {
  if (!isLoggedIn() && isGuestUploaded() && docList.value.length > 0) {
    ElMessage.warning('游客模式仅限上传 1 个文档'); emit('needLogin'); return
  }
  const fd = new FormData(); fd.append('file', options.file)
  uploading.value = options.file.name
  try {
    const r = await uploadDocument(fd)
    if (r.code === 200) { ElMessage.success('文档解析成功'); await fetchDocList(); if (!isLoggedIn()) markGuestUploaded() }
  } catch (e) { /* request.js shows error */ } finally { uploading.value = '' }
}

/* ---- 文档选择 ---- */
const selectedDocIds = ref([])
const toggleDoc = (id) => {
  const i = selectedDocIds.value.indexOf(id)
  if (i >= 0) { selectedDocIds.value.splice(i, 1); return }
  if (!isLoggedIn() && selectedDocIds.value.length >= 1) { ElMessage.warning('游客模式每次只能选择 1 个文档'); return }
  selectedDocIds.value.push(id)
}

const handleDeleteDoc = async (docId) => {
  try {
    await ElMessageBox.confirm('确定要移除该文档及其所有切片吗？', '确认删除', { confirmButtonText: '确定删除', cancelButtonText: '取消', type: 'warning' })
    const r = await deleteDocument(docId)
    if (r.code === 200) {
      ElMessage.success('文档已移除')
      selectedDocIds.value = selectedDocIds.value.filter(id => id !== docId)
      await fetchDocList()
      // 游客删完所有文档后重置上传状态
      if (!isLoggedIn() && docList.value.length === 0) clearGuestData()
    }
  } catch (e) {
    if (e === 'cancel' || e?.toString?.() === 'cancel') return
    /* request.js shows error */
  }
}

/* ---- 字段 ---- */
const inputVisible = ref(false)
const inputValue = ref('')
const fieldInputRef = ref(null)
const removeField = (t) => { fields.value = fields.value.filter(f => f !== t) }
const showInput = () => { inputVisible.value = true; nextTick(() => fieldInputRef.value?.focus()) }
const handleInputConfirm = () => { const v = inputValue.value.trim(); if (v && !fields.value.includes(v)) fields.value.push(v); inputVisible.value = false; inputValue.value = '' }
const resetFields = () => { fields.value = [...TEMPLATES.custom]; activeTemplate.value = 'custom' }
const applyTemplate = (k) => { activeTemplate.value = k; fields.value = [...TEMPLATES[k]] }

/* ---- 辅助格式化 ---- */
const fmtChars = (n) => { if (!n && n !== 0) return '—'; return n >= 10000 ? (n / 10000).toFixed(1) + '万' : n >= 1000 ? (n / 1000).toFixed(1) + 'k' : String(n) }
const fmtSize = (mb) => { if (!mb && mb !== 0) return ''; const n = Number(mb); return isNaN(n) ? '' : (n >= 1 ? n.toFixed(1) + 'MB' : (n * 1024).toFixed(0) + 'KB') }
const selectedTotalChars = computed(() => {
  return selectedDocIds.value.reduce((sum, id) => {
    const doc = docList.value.find(d => d.docId === id)
    return sum + (doc?.totalChars || 0)
  }, 0)
})

/* ---- 提取 ---- */
const tableData = ref([])
const extracting = ref(false)
const elapsed = ref(0)
let elapsedTimer = null
const canExtract = computed(() => selectedDocIds.value.length > 0)
const extractBtnText = computed(() => selectedDocIds.value.length ? '开始 AI 提取' : '请先选择文档')
const hasErrorRows = computed(() => tableData.value.some(r => r._error))

const handleExtract = async () => {
  if (!selectedDocIds.value.length) return
  if (!isLoggedIn() && isGuestExtracted()) { ElMessage.warning('免费体验已用完（1 次），请注册登录继续使用'); emit('needLogin'); return }
  extracting.value = true; elapsed.value = 0
  elapsedTimer = setInterval(() => { elapsed.value++ }, 1000)
  try {
    const res = await batchExtract(selectedDocIds.value, fields.value)
    if (res.code === 200) {
      tableData.value = res.data
      const ok = res.data.filter(r => !r._error).length
      const err = res.data.filter(r => r._error).length
      let msg = `提取完成：${ok} 条记录`
      if (err > 0) msg += `，${err} 个文档提取失败`
      ElMessage.success(msg)
      if (!isLoggedIn()) markGuestExtracted()
      emit('quotaChanged')
    }
  } catch (e) { /* request.js shows error */ } finally {
    extracting.value = false; clearInterval(elapsedTimer)
  }
}
onUnmounted(() => { if (elapsedTimer) clearInterval(elapsedTimer) })

/* ---- 导出 ---- */
const exporting = ref(false)
const handleExport = async () => {
  exporting.value = true
  try {
    const r = await exportExcel(tableData.value, fields.value)
    const url = window.URL.createObjectURL(new Blob([r]))
    const a = document.createElement('a'); a.href = url; a.download = `提取结果_${Date.now()}.xlsx`
    document.body.appendChild(a); a.click(); document.body.removeChild(a); window.URL.revokeObjectURL(url)
    ElMessage.success('导出成功')
  } catch (e) { /* request.js shows error */ } finally { exporting.value = false }
}

const copyToClipboard = async (text) => {
  try { await navigator.clipboard.writeText(text); ElMessage.success({ message: '已复制', duration: 1000, showClose: false }) } catch (e) { /* ignore */ }
}

onMounted(fetchDocList)
</script>

<style scoped>
.workspace { display: flex; flex-direction: column; gap: 18px; }

.section { background: #fff; border: 1px solid var(--border); border-radius: var(--radius); padding: 18px; }
.section-label { font-size: 14px; font-weight: 600; margin-bottom: 10px; display: flex; align-items: center; gap: 8px; }
.count { font-size: 12px; color: var(--text-muted); background: #F1F5F9; padding: 1px 8px; border-radius: 10px; }

.upload-section { background: #FAFBFC; border-style: dashed; }
.dropzone :deep(.el-upload-dragger) { border: none; background: transparent; width: 100%; height: auto; padding: 32px 0; }
.dropzone-body { display: flex; flex-direction: column; align-items: center; gap: 8px; }
.dropzone-icon { font-size: 32px; }
.dropzone-title { font-size: 15px; font-weight: 600; color: var(--text); }
.dropzone-hint { font-size: 12px; color: var(--text-muted); }
.upload-status { text-align: center; font-size: 13px; color: var(--primary); margin-top: 8px; }

.doc-tags { display: flex; flex-wrap: wrap; gap: 8px; }
.doc-chip { display: inline-flex; align-items: center; gap: 6px; padding: 6px 12px; border: 1px solid var(--border); border-radius: 6px; font-size: 13px; cursor: pointer; transition: all .15s; background: #fff; user-select: none; }
.doc-chip:hover { border-color: var(--primary); }
.doc-chip.selected { background: var(--primary-light); border-color: var(--primary); color: var(--primary); font-weight: 600; }
.chip-meta { font-size: 11px; color: var(--text-muted); font-weight: 400; }
.doc-chip.selected .chip-meta { color: var(--primary); }
.chip-del { font-size: 14px; color: var(--text-muted); width: 20px; height: 20px; display: flex; align-items: center; justify-content: center; border-radius: 50%; transition: all .15s; line-height: 1; margin-left: 2px; }
.chip-del:hover { color: #fff; background: var(--danger); }

.field-row { display: flex; align-items: center; flex-wrap: wrap; gap: 8px; }
.btn-dashed { border-style: dashed !important; border-color: var(--border) !important; color: var(--text-secondary); }
.template-row { display: flex; align-items: center; gap: 6px; margin-top: 10px; flex-wrap: wrap; }
.template-hint { font-size: 12px; color: var(--text-muted); }

.actions { }
.action-row { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; }
.action-hint { font-size: 12px; color: var(--text-muted); }
.action-info { font-size: 12px; color: var(--primary); font-weight: 600; margin-left: auto; }

.cell-wrap { display: flex; align-items: center; gap: 2px; }
.cell-input :deep(.el-input__wrapper) { box-shadow: none !important; background: transparent; padding: 0 4px; }
.cell-copy { opacity: 0; transition: opacity .15s; font-size: 12px; padding: 2px; }
.cell-wrap:hover .cell-copy { opacity: 1; }

.empty-state { text-align: center; padding: 48px 0; }
.empty-icon { font-size: 40px; display: block; margin-bottom: 10px; }
.empty-title { font-size: 16px; font-weight: 600; color: var(--text); margin-bottom: 4px; }
.empty-desc { font-size: 13px; color: var(--text-muted); }

@media (max-width: 768px) {
  .workspace { gap: 12px; }
  .section { padding: 14px; }
  .dropzone-body { padding: 16px 0; }
}
</style>
