<template>
  <el-dialog v-model="visible" width="440px" :close-on-click-modal="false" center @closed="reset">
    <template #header>
      <div style="text-align:center;font-size:18px;font-weight:700;">🎁 激活兑换码</div>
    </template>

    <div style="padding:0 10px;">
      <!-- 输入区 -->
      <div class="code-input-box">
        <span class="code-prefix">XK-</span>
        <input
          ref="input1"
          v-model="parts[0]"
          maxlength="4"
          class="code-seg"
          :class="{ error: errorMsg }"
          placeholder="____"
          @input="onSegmentInput(0, $event)"
          @keydown.delete="onSegmentDelete(0, $event)"
          @paste="onPaste"
        />
        <span class="code-dash">-</span>
        <input
          v-model="parts[1]"
          maxlength="4"
          class="code-seg"
          :class="{ error: errorMsg }"
          placeholder="____"
          @input="onSegmentInput(1, $event)"
          @keydown.delete="onSegmentDelete(1, $event)"
        />
        <span class="code-dash">-</span>
        <input
          v-model="parts[2]"
          maxlength="4"
          class="code-seg"
          :class="{ error: errorMsg }"
          placeholder="____"
          @input="onSegmentInput(2, $event)"
          @keydown.delete="onSegmentDelete(2, $event)"
        />
      </div>
      <p v-if="errorMsg" class="err-text">{{ errorMsg }}</p>

      <!-- 预览套餐信息 -->
      <div v-if="previewPlan" class="plan-preview">
        <span class="preview-icon">🎯</span>
        <span class="preview-name">{{ previewPlan.name }}</span>
        <span class="preview-meta">{{ previewPlan.extractionQuota }} 次提取 · {{ previewPlan.validityDays }} 天</span>
      </div>

      <p class="stack-hint" v-if="previewPlan">💡 已有套餐将自动叠加：配额累加、有效期延长</p>

      <!-- 按钮 -->
      <el-button type="primary" size="large" style="width:100%;margin-top:20px;"
        :loading="loading" :disabled="!isComplete" @click="handleRedeem">
        {{ loading ? '激活中…' : '立即激活' }}
      </el-button>
    </div>
  </el-dialog>
</template>

<script setup>
import { ref, computed, nextTick } from 'vue'
import { ElMessage } from 'element-plus'
import { redeemCode, redeemPreview } from '../api/kb'

const emit = defineEmits(['redeemed'])

const visible = ref(false)
const loading = ref(false)
const parts = ref(['', '', ''])
const errorMsg = ref('')
const previewPlan = ref(null)
const input1 = ref(null)

const fullCode = computed(() => 'XK-' + parts.value.join('-').toUpperCase())
const isComplete = computed(() => parts.value.every(p => p.length === 4))

defineExpose({ show })

function show() {
  visible.value = true
  nextTick(() => input1.value?.focus())
}

function reset() {
  parts.value = ['', '', '']
  errorMsg.value = ''
  previewPlan.value = null
}

const toUpper = (s) => s.toUpperCase().replace(/[^A-Z0-9]/g, '')

function onSegmentInput(idx, e) {
  const val = toUpper(parts.value[idx])
  parts.value[idx] = val
  errorMsg.value = ''
  previewPlan.value = null

  if (val.length === 4 && idx < 2) {
    // 自动跳到下一段
    const next = document.querySelectorAll('.code-seg')[idx + 1]
    next?.focus()
  }

  // 全部输完 → 自动预校验
  if (isComplete.value) {
    debouncePreview()
  }
}

function onSegmentDelete(idx, e) {
  if (parts.value[idx] === '' && idx > 0) {
    const prev = document.querySelectorAll('.code-seg')[idx - 1]
    prev?.focus()
  }
}

let previewTimer = null
function debouncePreview() {
  clearTimeout(previewTimer)
  previewTimer = setTimeout(async () => {
    try {
      const res = await redeemPreview(fullCode.value)
      if (res.code === 200) previewPlan.value = res.data
      else { previewPlan.value = null; errorMsg.value = res.message || '兑换码无效' }
    } catch (e) { previewPlan.value = null }
  }, 500)
}

async function onPaste(e) {
  e.preventDefault()
  const text = (e.clipboardData || window.clipboardData).getData('text').toUpperCase().replace(/[^A-Z0-9]/g, '')
  const match = text.match(/^XK(.{4})(.{4})(.{4})$/) || text.match(/^(.{4})(.{4})(.{4})$/)
  if (match) {
    parts.value = [match[1], match[2], match[3]]
    if (isComplete.value) debouncePreview()
  }
}

async function handleRedeem() {
  if (!isComplete.value) return
  loading.value = true; errorMsg.value = ''
  try {
    const res = await redeemCode(fullCode.value)
    if (res.code === 200) {
      ElMessage.success({ message: res.data.message, duration: 5000 })
      emit('redeemed')
      visible.value = false
    }
  } catch (e) { /* request.js shows error */ } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.code-input-box {
  display: flex; align-items: center; justify-content: center; gap: 2px;
  font-family: 'Courier New', monospace;
}
.code-prefix { font-size: 24px; font-weight: 800; color: var(--primary); letter-spacing: 1px; }
.code-seg {
  width: 64px; height: 56px; text-align: center; font-size: 24px; font-weight: 700;
  font-family: 'Courier New', monospace; letter-spacing: 6px;
  border: 2px solid var(--border); border-radius: 8px; outline: none; background: #fff;
  transition: border-color .15s; text-transform: uppercase; padding-left: 8px;
}
.code-seg:focus { border-color: var(--primary); box-shadow: 0 0 0 3px var(--primary-light); }
.code-seg.error { border-color: var(--danger); }
.code-dash { font-size: 24px; font-weight: 800; color: var(--text-muted); margin: 0 -4px; }
.err-text { text-align: center; font-size: 12px; color: var(--danger); margin-top: 8px; }
.plan-preview {
  display: flex; align-items: center; justify-content: center; gap: 10px;
  margin-top: 16px; padding: 12px; background: var(--primary-light);
  border-radius: 8px; border: 1px solid var(--primary);
}
.preview-icon { font-size: 20px; }
.preview-name { font-size: 15px; font-weight: 700; color: var(--primary); }
.preview-meta { font-size: 13px; color: var(--text-secondary); }
.stack-hint { text-align: center; font-size: 12px; color: var(--text-muted); margin-top: 10px; }
</style>
