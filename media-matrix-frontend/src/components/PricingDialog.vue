<template>
  <el-dialog v-model="visible" width="760px" :close-on-click-modal="false" center>
    <template #header>
      <div style="text-align: center; font-size: 20px; font-weight: 700;">
        选择适合你的方案
      </div>
    </template>

    <div class="plan-grid">
      <div
        v-for="plan in plans"
        :key="plan.id"
        class="plan-card"
        :class="{ 'plan-active': activePlanId === plan.id }"
        @click="activePlanId = plan.id"
      >
        <div class="plan-name">{{ plan.name }}</div>
        <div class="plan-price">
          <span class="plan-currency">¥</span>{{ fmtPrice(plan.price) }}
        </div>
        <div class="plan-features">
          <div class="plan-feature">
            <span class="feat-val">{{ plan.extractionQuota }}</span> 次提取
          </div>
          <div class="plan-feature">
            <span class="feat-val">{{ plan.validityDays }}</span> 天有效
          </div>
          <div class="plan-feature">
            无限上传
          </div>
        </div>
        <el-button
          :type="activePlanId === plan.id ? 'primary' : ''"
          size="large"
          style="width:100%; margin-top: 14px;"
          @click.stop="activePlanId = plan.id"
        >
          {{ activePlanId === plan.id ? '已选' : '选择' }}
        </el-button>
      </div>
    </div>

    <el-button type="primary" size="large" style="width:100%;margin-top:20px;"
      :disabled="!selectedPlan" @click="handleRedeem">
      🎁 使用兑换码激活 · ¥{{ fmtPrice(selectedPlan?.price) }}
    </el-button>
    <p style="text-align:center;font-size:12px;color:var(--text-muted);margin-top:8px;">
      已有兑换码？在导航栏点击「兑换码」输入
    </p>
  </el-dialog>
</template>

<script setup>
import { ref, computed, watch } from 'vue'
import { getPlans } from '../api/kb'

defineProps({ user: { type: Object, default: null } })
const visible = defineModel('visible', { default: false })
const emit = defineEmits(['purchased', 'requireLogin', 'redeem'])

const handleRedeem = () => { emit('redeem') }

const plans = ref([])
const activePlanId = ref(null)

const fmtPrice = (p) => {
  if (p === undefined || p === null) return ''
  const n = Number(p)
  return isNaN(n) ? String(p) : n.toFixed(2)
}

const selectedPlan = computed(() => plans.value.find(p => p.id === activePlanId.value))

watch(visible, async (v) => {
  if (v) {
    const res = await getPlans()
    if (res.code === 200) {
      plans.value = res.data
      activePlanId.value = res.data[0]?.id || null
    }
  }
})
</script>

<style scoped>
.plan-grid {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 14px;
}
.plan-card {
  border: 2px solid var(--border);
  border-radius: 12px;
  padding: 20px 16px;
  text-align: center;
  cursor: pointer;
  transition: all 0.2s ease;
}
.plan-card:hover { border-color: var(--primary); }
.plan-active {
  border-color: var(--primary);
  background: var(--primary-light);
  transform: scale(1.03);
}
.plan-name {
  font-size: 14px;
  font-weight: 600;
  color: var(--text-secondary);
  margin-bottom: 8px;
}
.plan-price {
  font-size: 36px;
  font-weight: 800;
  color: var(--text);
  line-height: 1;
  margin-bottom: 14px;
}
.plan-currency {
  font-size: 18px;
  vertical-align: super;
}
.plan-features {
  display: flex;
  flex-direction: column;
  gap: 6px;
}
.plan-feature {
  font-size: 13px;
  color: var(--text-secondary);
}
.feat-val {
  font-weight: 700;
  color: var(--primary);
}
</style>
