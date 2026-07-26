<template>
  <div class="workspace">

    <!-- 1. 上传区 -->
    <section class="section upload-section" v-if="canGuestUpload">
      <el-upload
        drag
        action=""
        :http-request="customUpload"
        :show-file-list="false"
        :accept="acceptTypes"
        class="dropzone"
      >
        <div class="dropzone-body">
          <span class="dropzone-icon">📎</span>
          <div class="dropzone-title">拖拽文件到此处，或点击上传</div>
          <div class="dropzone-hint">PDF、Word、Excel、PPT、TXT、Markdown · 最大 50MB</div>
        </div>
      </el-upload>
      <p class="upload-status" v-if="uploading">{{ uploading }} 正在解析…</p>
    </section>
    <section class="section" v-else-if="!isLoggedIn()" style="text-align:center;color:var(--text-muted);font-size:13px;">
      游客模式仅限上传 1 个文档。<el-button link type="primary" @click="$emit('needLogin')">注册登录</el-button>解锁无限上传
    </section>

    <!-- 2. 已上传文档列表 -->
    <section class="section" v-if="docList.length > 0">
      <div class="section-label">已解析文档 <span class="count">{{ docList.length }}</span></div>
      <div class="doc-tags">
        <span
          v-for="doc in docList"
          :key="doc.docId"
          class="doc-chip"
          :class="{ selected: selectedDocIds.includes(doc.docId) }"
          @click="toggleDoc(doc.docId)"
        >
          {{ doc.fileName }}
          <span class="chip-meta">{{ doc.chunkCount }}切片</span>
          <span class="chip-del" @click.stop="handleDeleteDoc(doc.docId)" title="删除文档">×</span>
        </span>
      </div>
    </section>

    <!-- 3. 字段配置 -->
    <section class="section">
      <div class="section-label">提取字段</div>
      <div class="field-row">
        <el-tag
          v-for="tag in fields"
          :key="tag"
          closable
          effect="plain"
          size="large"
          @close="removeField(tag)"
        >{{ tag }}</el-tag>
        <el-input
          v-if="inputVisible" ref="fieldInputRef"
          v-model="inputValue" size="small" style="width:120px"
          placeholder="字段名" @keyup.enter="handleInputConfirm" @blur="handleInputConfirm"
        />
        <el-button v-else size="small" class="btn-dashed" @click="showInput">+ 添加字段</el-button>
        <el-button size="small" link @click="resetFields" style="margin-left: auto;">重置</el-button>
      </div>

      <div class="template-row" v-if="!inputVisible">
        <span class="template-hint">模板：</span>
        <el-button
          v-for="t in templates"
          :key="t.key"
          :type="activeTemplate === t.key ? 'primary' : ''"
          size="small"
          plain
          @click="applyTemplate(t.key)"
        >{{ t.label }}</el-button>
      </div>
    </section>

    <!-- 4. 操作按钮 -->
    <section class="section actions">
      <el-alert
        v-if="!user"
        type="info" :closable="false"
        title="游客模式：可免费体验 1 次提取。注册登录后可购买套餐获得更多次数。"
        style="margin-bottom: 12px;"
      />
      <el-button
        type="primary"
        size="large"
        :disabled="!canExtract"
        :loading="extracting"
        @click="handleExtract"
      >
        {{ extracting ? '正在提取…' : extractBtnText }}
      </el-button>
      <el-button
        size="large"
        :disabled="tableData.length === 0"
        @click="handleExport"
      >
        导出 Excel
      </el-button>
      <span class="action-hint" v-if="selectedDocIds.length === 0">
        请先在文档列表中点击选择文件
      </span>
      <span class="action-info" v-else>
        已选 {{ selectedDocIds.length }} 个文档
      </span>
    </section>

    <!-- 5. 结果表格 -->
    <section class="section">
      <el-table
        v-if="tableData.length > 0"
        :data="tableData"
        v-loading="extracting"
        stripe
        max-height="480"
      >
        <el-table-column prop="_fileName" label="源文件" width="180" />
        <el-table-column v-for="f in fields" :key="f" :prop="f" :label="f" min-width="130">
          <template #default="scope">
            <el-input v-model="scope.row[f]" size="small" placeholder="—" clearable />
          </template>
        </el-table-column>
      </el-table>

      <div class="empty-state" v-else-if="!extracting">
        <span class="empty-icon">📋</span>
        <div class="empty-title">等待提取</div>
        <div class="empty-desc">上传文档 → 选择文档 → 设置字段 → 点击提取</div>
      </div>
    </section>

  </div>
</template>

<script setup>
import { ref, computed, onMounted, nextTick } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  uploadDocument, getDocumentList, deleteDocument,
  batchExtract, exportExcel
} from '../api/kb'
import { isGuestExtracted, markGuestExtracted, isLoggedIn } from '../utils/request'

const GUEST_UPLOAD_KEY = 'media_matrix_guest_uploaded'
const isGuestUploaded = () => !!localStorage.getItem(GUEST_UPLOAD_KEY)
const markGuestUploaded = () => localStorage.setItem(GUEST_UPLOAD_KEY, '1')

const props = defineProps({ user: Object })
const emit = defineEmits(['needLogin', 'quotaChanged'])

/* ---- 模板 ---- */
const TEMPLATES = {
  resume:   ['姓名', '联系电话', '邮箱', '最高学历', '毕业院校', '工作年限', '当前公司', '当前职位'],
  contract: ['合同编号', '甲方', '乙方', '合同金额', '签订日期', '生效日期', '到期日期'],
  custom:   ['姓名', '联系电话', '最高学历', '毕业院校', '期望薪资'],
}
const templates = [
  { key: 'resume',   label: '简历' },
  { key: 'contract', label: '合同' },
  { key: 'custom',   label: '通用' },
]
const activeTemplate = ref('custom')
const fields = ref([...TEMPLATES.custom])

/* ---- 上传 ---- */
const acceptTypes = '.pdf,.doc,.docx,.xls,.xlsx,.ppt,.pptx,.txt,.csv,.rtf,.html,.htm,.md'
const docList = ref([])
const uploading = ref('')

const fetchDocList = async () => {
  try { const r = await getDocumentList(); if (r.code === 200) docList.value = r.data }
  catch (e) { console.error(e) }
}

const canGuestUpload = computed(() => isLoggedIn() || !isGuestUploaded())

const customUpload = async (options) => {
  if (!isLoggedIn() && isGuestUploaded()) {
    ElMessage.warning('游客模式仅限上传 1 个文档，请注册登录后继续')
    emit('needLogin'); return
  }
  const fd = new FormData(); fd.append('file', options.file)
  uploading.value = options.file.name
  try {
    const r = await uploadDocument(fd)
    if (r.code === 200) { ElMessage.success('文档解析成功'); await fetchDocList(); if (!isLoggedIn()) markGuestUploaded() }
  } catch (e) { /* handled */ }
  finally { uploading.value = '' }
}

/* ---- 文档选择 ---- */
const selectedDocIds = ref([])
const toggleDoc = (id) => {
  const i = selectedDocIds.value.indexOf(id)
  if (i >= 0) { selectedDocIds.value.splice(i, 1); return }
  if (!isLoggedIn() && selectedDocIds.value.length >= 1) {
    ElMessage.warning('游客模式每次只能选择 1 个文档进行提取')
    return
  }
  selectedDocIds.value.push(id)
}

const handleDeleteDoc = async (docId) => {
  try {
    await ElMessageBox.confirm('确定要移除该文档及其所有切片吗？', '确认删除', {
      confirmButtonText: '确定删除', cancelButtonText: '取消', type: 'warning',
    })
    const r = await deleteDocument(docId)
    if (r.code === 200) {
      ElMessage.success('文档已移除')
      selectedDocIds.value = selectedDocIds.value.filter(id => id !== docId)
      await fetchDocList()
    }
  } catch (e) { /* cancelled or error */ }
}

/* ---- 字段 ---- */
const inputVisible = ref(false)
const inputValue = ref('')
const fieldInputRef = ref(null)
const removeField = (t) => { fields.value = fields.value.filter(f => f !== t) }
const showInput = () => { inputVisible.value = true; nextTick(() => fieldInputRef.value?.focus()) }
const handleInputConfirm = () => {
  const v = inputValue.value.trim()
  if (v && !fields.value.includes(v)) fields.value.push(v)
  inputVisible.value = false; inputValue.value = ''
}
const resetFields = () => { fields.value = [...TEMPLATES.custom]; activeTemplate.value = 'custom' }
const applyTemplate = (k) => { activeTemplate.value = k; fields.value = [...TEMPLATES[k]] }

/* ---- 提取 ---- */
const tableData = ref([])
const extracting = ref(false)
const canExtract = computed(() => selectedDocIds.value.length > 0)
const extractBtnText = computed(() => {
  if (!selectedDocIds.value.length) return '请先选择文档'
  return '开始 AI 提取'
})

const handleExtract = async () => {
  if (!selectedDocIds.value.length) return

  // 游客限制
  if (!isLoggedIn() && isGuestExtracted()) {
    ElMessage.warning('免费体验已用完，请注册登录')
    emit('needLogin')
    return
  }

  extracting.value = true
  try {
    const res = await batchExtract(selectedDocIds.value, fields.value)
    if (res.code === 200) {
      tableData.value = res.data
      ElMessage.success(`提取完成：${res.data.length} 条记录`)
      // 游客标记
      if (!isLoggedIn()) markGuestExtracted()
      // 通知父组件刷新配额
      emit('quotaChanged')
    }
  } catch (e) { /* handled by interceptor */ }
  finally { extracting.value = false }
}

/* ---- 导出 ---- */
const handleExport = async () => {
  try {
    const r = await exportExcel(tableData.value, fields.value)
    const url = window.URL.createObjectURL(new Blob([r]))
    const a = document.createElement('a')
    a.href = url; a.download = `提取结果_${Date.now()}.xlsx`
    document.body.appendChild(a); a.click()
    document.body.removeChild(a); window.URL.revokeObjectURL(url)
    ElMessage.success('导出成功')
  } catch (e) { /* handled */ }
}

onMounted(fetchDocList)
</script>

<style scoped>
.workspace { display: flex; flex-direction: column; gap: 20px; }

.section { background: #fff; border: 1px solid var(--border); border-radius: var(--radius); padding: 20px; }
.section-label { font-size: 14px; font-weight: 600; margin-bottom: 10px; display: flex; align-items: center; gap: 8px; }
.count { font-size: 12px; color: var(--text-muted); background: #F1F5F9; padding: 1px 8px; border-radius: 10px; }

/* Upload */
.upload-section { background: #FAFBFC; border-style: dashed; }
.dropzone :deep(.el-upload-dragger) { border: none; background: transparent; width: 100%; height: auto; padding: 36px 0; }
.dropzone-body { display: flex; flex-direction: column; align-items: center; gap: 8px; }
.dropzone-icon { font-size: 32px; }
.dropzone-title { font-size: 15px; font-weight: 600; color: var(--text); }
.dropzone-hint { font-size: 12px; color: var(--text-muted); }
.upload-status { text-align: center; font-size: 13px; color: var(--primary); margin-top: 10px; }

/* Doc chips */
.doc-tags { display: flex; flex-wrap: wrap; gap: 8px; }
.doc-chip {
  display: inline-flex; align-items: center; gap: 6px;
  padding: 6px 12px; border: 1px solid var(--border); border-radius: 6px;
  font-size: 13px; cursor: pointer; transition: all .15s;
  background: #fff; user-select: none;
}
.doc-chip:hover { border-color: var(--primary); }
.doc-chip.selected { background: var(--primary-light); border-color: var(--primary); color: var(--primary); font-weight: 600; }
.chip-meta { font-size: 11px; color: var(--text-muted); font-weight: 400; }
.doc-chip.selected .chip-meta { color: var(--primary); }
.chip-del {
  font-size: 14px; color: var(--text-muted); width: 20px; height: 20px;
  display: flex; align-items: center; justify-content: center;
  border-radius: 50%; transition: all .15s; line-height: 1; margin-left: 2px;
}
.chip-del:hover { color: #fff; background: var(--danger); }

/* Fields */
.field-row { display: flex; align-items: center; flex-wrap: wrap; gap: 8px; }
.btn-dashed { border-style: dashed !important; border-color: var(--border) !important; color: var(--text-secondary); }

.template-row { display: flex; align-items: center; gap: 6px; margin-top: 10px; }
.template-hint { font-size: 12px; color: var(--text-muted); }

/* Actions */
.actions { display: flex; align-items: center; gap: 12px; flex-wrap: wrap; }
.action-hint { font-size: 12px; color: var(--text-muted); }
.action-info { font-size: 12px; color: var(--primary); font-weight: 600; }

/* Empty state */
.empty-state { text-align: center; padding: 48px 0; }
.empty-icon { font-size: 40px; display: block; margin-bottom: 10px; }
.empty-title { font-size: 16px; font-weight: 600; color: var(--text); margin-bottom: 4px; }
.empty-desc { font-size: 13px; color: var(--text-muted); }
</style>
