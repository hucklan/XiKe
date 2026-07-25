<template>
  <el-dialog v-model="visible" width="440px" :close-on-click-modal="false" center @closed="reset">
    <template #header>
      <div style="text-align:center;font-size:18px;font-weight:700;">意见反馈</div>
    </template>

    <el-form label-position="top">
      <el-form-item label="反馈内容">
        <el-input
          v-model="content"
          type="textarea"
          :rows="5"
          placeholder="请描述您遇到的问题或建议…"
          maxlength="1000"
          show-word-limit
        />
      </el-form-item>
      <el-form-item label="联系方式（选填）">
        <el-input v-model="contact" placeholder="邮箱或微信号，方便我们回复" />
      </el-form-item>
      <el-button type="primary" size="large" style="width:100%;" :loading="sending" :disabled="!content.trim()" @click="submit">
        提交反馈
      </el-button>
    </el-form>
  </el-dialog>
</template>

<script setup>
import { ref } from 'vue'
import { ElMessage } from 'element-plus'
import { submitFeedback } from '../api/kb'

const visible = defineModel('visible', { default: false })
const content = ref('')
const contact = ref('')
const sending = ref(false)

const reset = () => { content.value = ''; contact.value = '' }

const submit = async () => {
  if (!content.value.trim()) return
  sending.value = true
  try {
    const r = await submitFeedback({ content: content.value, contact: contact.value })
    if (r.code === 200) {
      ElMessage.success('感谢反馈！我们会认真对待每一条建议')
      visible.value = false
    }
  } catch (e) { /* handled */ }
  finally { sending.value = false }
}
</script>
