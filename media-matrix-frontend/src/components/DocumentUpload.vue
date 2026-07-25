<template>
  <div class="upload-page">
    <!-- 统计概览 -->
    <div class="stats-row" v-if="docList.length > 0">
      <div class="stat-tile">
        <div class="stat-icon docs-icon"><el-icon><Document /></el-icon></div>
        <div class="stat-body">
          <span class="stat-value">{{ docList.length }}</span>
          <span class="stat-label">文档总数</span>
        </div>
      </div>
      <div class="stat-tile">
        <div class="stat-icon chunks-icon"><el-icon><Grid /></el-icon></div>
        <div class="stat-body">
          <span class="stat-value">{{ totalChunks }}</span>
          <span class="stat-label">切片总数</span>
        </div>
      </div>
      <div class="stat-tile">
        <div class="stat-icon size-icon"><el-icon><Coin /></el-icon></div>
        <div class="stat-body">
          <span class="stat-value">{{ totalSize.toFixed(1) }} MB</span>
          <span class="stat-label">存储总量</span>
        </div>
      </div>
    </div>

    <!-- 上传拖拽区 -->
    <div class="upload-dropzone" :class="{ 'is-dragover': isDragover }"
      @dragover.prevent="isDragover = true"
      @dragleave.prevent="isDragover = false"
      @drop.prevent="onDrop"
    >
      <div class="dropzone-inner">
        <div class="dropzone-icon">
          <el-icon :size="40"><UploadFilled /></el-icon>
        </div>
        <h3 class="dropzone-title">拖拽文件到此处上传</h3>
        <p class="dropzone-desc">支持 PDF、Word、Excel、PPT、TXT、Markdown 等格式，单文件最大 50MB</p>
        <el-upload
          action=""
          :http-request="customUpload"
          :show-file-list="false"
          :accept="acceptTypes"
          class="upload-trigger"
        >
          <el-button type="primary" size="large" round>
            <el-icon style="margin-right: 4px;"><Plus /></el-icon>
            选择文件上传
          </el-button>
        </el-upload>
        <p class="dropzone-hint" v-if="uploadingFile">{{ uploadingFile }} 正在解析中…</p>
      </div>
    </div>

    <el-divider v-if="docList.length > 0">
      <span class="divider-label">知识库文档</span>
    </el-divider>

    <!-- 文档卡片网格 -->
    <div class="doc-grid" v-if="docList.length > 0">
      <div
        v-for="doc in docList"
        :key="doc.docId"
        class="doc-card"
      >
        <button class="doc-card-delete" @click="handleDelete(doc.docId)" title="删除文档">
          <el-icon :size="14"><Close /></el-icon>
        </button>
        <div class="doc-card-icon" :class="fileTypeClass(doc.fileName)">
          <el-icon :size="22"><component :is="fileTypeIcon(doc.fileName)" /></el-icon>
        </div>
        <div class="doc-card-body">
          <span class="doc-card-name" :title="doc.fileName">{{ doc.fileName }}</span>
          <div class="doc-card-meta">
            <span>{{ doc.chunkCount }} 切片</span>
            <span class="meta-dot">·</span>
            <span>{{ doc.fileSizeMb.toFixed(1) }} MB</span>
          </div>
        </div>
      </div>
    </div>

    <!-- 空状态 -->
    <div class="upload-empty" v-else>
      <el-empty description="还没有上传任何文档，拖拽文件或点击上方按钮开始">
        <template #image>
          <div class="empty-illustration">
            <el-icon :size="64" color="#CBD5E1"><FolderOpened /></el-icon>
          </div>
        </template>
      </el-empty>
    </div>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import {
  UploadFilled, Plus, Close, Document, Grid, Coin, FolderOpened,
  Files, Tickets, Notebook
} from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { uploadDocument, getDocumentList, deleteDocument } from '../api/kb'

const emit = defineEmits(['stats-change'])

const acceptTypes = '.pdf,.doc,.docx,.xls,.xlsx,.ppt,.pptx,.txt,.csv,.rtf,.html,.htm,.md'

const docList = ref([])
const isDragover = ref(false)
const uploadingFile = ref('')

const totalChunks = computed(() => docList.value.reduce((s, d) => s + (d.chunkCount || 0), 0))
const totalSize = computed(() => docList.value.reduce((s, d) => s + (d.fileSizeMb || 0), 0))

const emitStats = () => {
  emit('stats-change', { totalDocs: docList.value.length, totalChunks: totalChunks.value })
}

const fetchDocList = async () => {
  try {
    const res = await getDocumentList()
    if (res.code === 200) {
      docList.value = res.data
      emitStats()
    }
  } catch (err) {
    console.error('加载文档列表失败', err)
  }
}

const customUpload = async (options) => {
  const formData = new FormData()
  formData.append('file', options.file)
  uploadingFile.value = options.file.name
  try {
    const res = await uploadDocument(formData)
    if (res.code === 200) {
      ElMessage.success({ message: '文档解析成功！切片已存入知识库', showClose: true })
      await fetchDocList()
    }
  } catch (err) {
    ElMessage.error({ message: '上传失败：' + (err.message || '未知错误'), showClose: true })
  } finally {
    uploadingFile.value = ''
  }
}

const onDrop = (e) => {
  isDragover.value = false
  const file = e.dataTransfer.files?.[0]
  if (file) customUpload({ file })
}

const handleDelete = (docId) => {
  ElMessageBox.confirm('确定要从知识库中移除该文档及其所有切片吗？', '确认删除', {
    confirmButtonText: '确定删除',
    cancelButtonText: '取消',
    type: 'warning',
  }).then(async () => {
    const res = await deleteDocument(docId)
    if (res.code === 200) {
      ElMessage.success('文档已移除')
      await fetchDocList()
    }
  }).catch(() => {})
}

const fileTypeIcon = (name) => {
  if (!name) return Document
  const ext = name.split('.').pop()?.toLowerCase()
  if (['xls','xlsx','csv'].includes(ext)) return Grid
  if (['ppt','pptx'].includes(ext)) return Tickets
  if (['txt','md','html','htm','rtf'].includes(ext)) return Notebook
  if (['pdf'].includes(ext)) return Files
  return Document
}

const fileTypeClass = (name) => {
  if (!name) return 'type-other'
  const ext = name.split('.').pop()?.toLowerCase()
  if (['pdf'].includes(ext)) return 'type-pdf'
  if (['doc','docx'].includes(ext)) return 'type-word'
  if (['xls','xlsx','csv'].includes(ext)) return 'type-excel'
  if (['ppt','pptx'].includes(ext)) return 'type-ppt'
  if (['txt','md'].includes(ext)) return 'type-text'
  return 'type-other'
}

onMounted(() => fetchDocList())
</script>

<style scoped>
.upload-page { max-width: 1200px; }

/* Stats Row */
.stats-row {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 16px;
  margin-bottom: 20px;
}
.stat-tile {
  background: var(--bg-card);
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
  padding: 18px 20px;
  display: flex;
  align-items: center;
  gap: 14px;
  box-shadow: var(--shadow-sm);
}
.stat-icon {
  width: 44px; height: 44px;
  border-radius: var(--radius-sm);
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 20px;
}
.docs-icon  { background: var(--primary-light); color: var(--primary); }
.chunks-icon{ background: var(--success-light); color: var(--success); }
.size-icon  { background: var(--warning-light); color: var(--warning); }
.stat-body { display: flex; flex-direction: column; }
.stat-value { font-size: 20px; font-weight: 700; color: var(--text-primary); line-height: 1.2; }
.stat-label { font-size: 12px; color: var(--text-secondary); }

/* Upload Dropzone */
.upload-dropzone {
  border: 2px dashed var(--border);
  border-radius: var(--radius-lg);
  background: var(--bg-card);
  transition: all 0.25s ease;
  cursor: pointer;
}
.upload-dropzone:hover,
.upload-dropzone.is-dragover {
  border-color: var(--primary);
  background: var(--primary-light);
  box-shadow: 0 0 0 4px rgba(99,102,241,0.06);
}
.dropzone-inner {
  padding: 48px 24px;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 12px;
}
.dropzone-icon {
  width: 72px; height: 72px;
  border-radius: 50%;
  background: var(--primary-light);
  display: flex;
  align-items: center;
  justify-content: center;
  color: var(--primary);
}
.dropzone-title {
  font-size: 17px;
  font-weight: 600;
  color: var(--text-primary);
  margin: 0;
}
.dropzone-desc {
  font-size: 13px;
  color: var(--text-secondary);
  margin: 0;
  max-width: 420px;
  text-align: center;
}
.dropzone-hint {
  font-size: 12px;
  color: var(--primary);
  margin: 0;
}
.upload-trigger { margin-top: 4px; }

/* Divider */
.divider-label {
  font-size: 13px;
  font-weight: 600;
  color: var(--text-secondary);
  padding: 0 12px;
}

/* Document Grid */
.doc-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(240px, 1fr));
  gap: 12px;
}
.doc-card {
  background: var(--bg-card);
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
  padding: 18px 16px;
  display: flex;
  align-items: center;
  gap: 12px;
  position: relative;
  box-shadow: var(--shadow-sm);
  transition: all 0.2s ease;
}
.doc-card:hover {
  transform: translateY(-2px);
  box-shadow: var(--shadow-md);
  border-color: var(--primary-500);
}
.doc-card-delete {
  position: absolute;
  top: 6px; right: 6px;
  border: none;
  background: transparent;
  color: var(--text-muted);
  cursor: pointer;
  padding: 4px;
  border-radius: var(--radius-sm);
  line-height: 0;
  transition: all 0.15s;
}
.doc-card-delete:hover {
  color: var(--danger);
  background: var(--danger-light);
}
.doc-card-icon {
  width: 40px; height: 40px;
  border-radius: var(--radius-sm);
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}
.type-pdf   { background: #FEF2F2; color: #EF4444; }
.type-word  { background: #EFF6FF; color: #3B82F6; }
.type-excel { background: #ECFDF5; color: #10B981; }
.type-ppt   { background: #FFF7ED; color: #F97316; }
.type-text  { background: #F8FAFC; color: #64748B; }
.type-other { background: var(--primary-light); color: var(--primary); }

.doc-card-body {
  flex: 1; min-width: 0;
  display: flex; flex-direction: column; gap: 3px;
}
.doc-card-name {
  font-size: 13px;
  font-weight: 600;
  color: var(--text-primary);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.doc-card-meta {
  font-size: 11px;
  color: var(--text-muted);
  display: flex; align-items: center; gap: 4px;
}
.meta-dot { color: var(--border); }

/* Empty */
.upload-empty {
  margin-top: 40px;
  display: flex;
  justify-content: center;
}
.empty-illustration {
  margin-bottom: 8px;
}
</style>
