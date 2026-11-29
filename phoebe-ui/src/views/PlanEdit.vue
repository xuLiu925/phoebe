<template>
  <div class="pb-page">
    <div class="pb-crumb"><a @click="router.back()">返回</a> › <b>{{ id ? '编辑推广计划' : '新建推广计划' }}</b></div>
    <div class="pb-panel" style="padding:24px 32px">
      <el-form :model="f" label-width="130px" class="pb-form" style="max-width:860px">
        <el-form-item label="推广计划名称：" required>
          <el-input v-model="f.name" placeholder="推广计划名称" maxlength="30" style="width:280px" />
          <span class="hint">不能超过30个字符</span>
        </el-form-item>
        <el-form-item label="计划类型：" required>
          <el-radio-group v-model="f.planType" :disabled="!!id">
            <el-radio value="CPC">CPC（按点击）</el-radio>
            <el-radio value="CPM">CPM（按千次展现）</el-radio>
            <el-radio value="CPT">CPT（包词包时段）</el-radio>
          </el-radio-group>
          <span class="hint">创建后不能修改。CPM 出价为千次展现价（最低 5.00 元），需账户开通 CPM 投放权限；CPT 计划只通过 CPT 订单展现，不参与 CPC 竞价</span>
        </el-form-item>
        <el-form-item v-if="f.planType === 'CPT'" label="CPT 询价单：" required>
          <template v-if="id">
            <span>询价单 #{{ cptInfo.askOrderId }}，订单 #{{ cptInfo.orderId }}，投放 {{ cptInfo.onlineDate }} ~ {{ cptInfo.offlineDate }}</span>
          </template>
          <template v-else>
            <el-select v-model="f.askOrderId" placeholder="选择已确认的询价单" style="width:420px">
              <el-option v-for="a in askOrders" :key="a.id" :value="a.id"
                :label="`#${a.id} ${a.packageName} ${a.periodDays}天×${a.copies}份（${a.effectDate} ~ ${a.expireDate}）`" />
            </el-select>
            <span class="hint">计划绑定询价单最新的等待上线/已上线订单，上下线日期取订单投放日期。
              <a @click="router.push('/cpt/sales')">去确认询价单</a></span>
          </template>
        </el-form-item>
        <el-form-item label="推广计划预算：" required>
          <el-radio-group v-model="unlimited">
            <el-radio :value="true">不限预算</el-radio>
            <el-radio :value="false">日预算（元）</el-radio>
          </el-radio-group>
          <el-input-number v-if="!unlimited" v-model="f.budget" :min="50" :step="50" :precision="2" style="margin-left:12px;width:150px" />
          <span class="hint">预算消耗完后当日停止展现</span>
        </el-form-item>
        <el-form-item label="移动出价比例：" required>
          <template v-if="f.planType === 'CPM'"><span>1.00（CPM 计划固定）</span></template>
          <template v-else>
            <el-input-number v-model="f.mobileBidRatio" :min="0.1" :max="10" :step="0.1" :precision="2" :controls="false" style="width:280px" />
            <span class="hint">请输入0.10~10.00之间，保留2位小数的数值。移动端出价 = 出价 × 比例</span>
          </template>
        </el-form-item>
        <el-form-item label="设置推广电话：">
          <el-input v-model="f.mobilePhone" placeholder="电话" style="width:280px" />
          <span class="hint">建议填写推广电话，以提升无线投放效果</span>
        </el-form-item>
        <el-form-item label="投放时段：" required>
          <div>
            <el-radio-group v-model="allTime">
              <el-radio :value="true">不限时间</el-radio>
              <el-radio :value="false">自选时间</el-radio>
            </el-radio-group>
            <ScheduleGrid v-if="!allTime" v-model="schedule" style="margin-top:8px" />
          </div>
        </el-form-item>
        <el-form-item label="投放地域：" required>
          <div>
            <el-radio-group v-model="allRegion">
              <el-radio :value="true">不限地域</el-radio>
              <el-radio :value="false">自选地域</el-radio>
            </el-radio-group>
            <div v-if="!allRegion" class="regions">
              <el-checkbox-group v-model="f.regions">
                <el-checkbox v-for="p in PROVINCES" :key="p" :value="p" :label="p" />
              </el-checkbox-group>
            </div>
          </div>
        </el-form-item>
        <el-form-item label="IP排除：">
          <div>
            <el-radio-group v-model="allIp">
              <el-radio :value="true">不限IP</el-radio>
              <el-radio :value="false">排除IP</el-radio>
            </el-radio-group>
            <div v-if="!allIp" style="margin-top:8px">
              <el-input v-model="ipText" type="textarea" :rows="5" placeholder="每行一个，例如：&#10;202.108.22.5&#10;61.135.169.*" style="width:360px" />
              <div class="muted">支持精确 IP 与 IP 段（末尾用 * 通配，如 61.135.169.*），最多 100 条。来自被排除 IP 的检索不展现本计划的问答。</div>
            </div>
          </div>
        </el-form-item>
      </el-form>
    </div>
    <div class="pb-form-actions">
      <el-button type="primary" @click="save('page')" v-if="!id">保存并新建中间页</el-button>
      <el-button :type="id ? 'primary' : ''" @click="save('list')">{{ id ? '保存' : '仅保存' }}</el-button>
      <el-button @click="router.back()">取消</el-button>
      <span class="muted">投放流程：新建计划 → 新建中间页（审核）→ 新建单元 → 编写问答（审核）→ 竞价展现</span>
    </div>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import http from '../api'
import { PROVINCES } from '../labels'
import ScheduleGrid from '../components/ScheduleGrid.vue'

const route = useRoute()
const router = useRouter()
const id = route.params.id
const f = reactive({ name: '', budget: 300, mobileBidRatio: 1, regions: [], mobilePhone: '', planType: route.query.planType || 'CPC',
  askOrderId: route.query.askOrderId ? Number(route.query.askOrderId) : null })
const askOrders = ref([])
const cptInfo = reactive({})
const unlimited = ref(true)
const allRegion = ref(true)
const allTime = ref(true)
const schedule = ref('1'.repeat(168))
const allIp = ref(true)
const ipText = ref('')

onMounted(async () => {
  if (!id) {
    askOrders.value = (await http.get('/cpt/sales/ask-orders')).filter(a => a.status === 'ORDERED')
    return
  }
  const { plan: p } = await http.get(`/plans/${id}`)
  Object.assign(cptInfo, { askOrderId: p.cptAskOrderId, orderId: p.cptOrderId, onlineDate: p.onlineDate, offlineDate: p.offlineDate })
  Object.assign(f, { planType: p.planType || 'CPC', name: p.name, budget: p.budget ?? 300, mobileBidRatio: p.mobileBidRatio, regions: p.regions ? p.regions.split(',') : [], mobilePhone: p.mobilePhone || '' })
  unlimited.value = p.budget == null
  allRegion.value = !p.regions
  allTime.value = !p.schedule
  if (p.schedule) schedule.value = p.schedule
  allIp.value = !p.excludedIps
  ipText.value = (p.excludedIps || '').split(',').filter(Boolean).join(String.fromCharCode(10))
})

async function save(next) {
  const body = {
    ...f, budget: unlimited.value ? null : f.budget, regions: allRegion.value ? [] : f.regions,
    schedule: allTime.value ? null : schedule.value,
    excludedIps: allIp.value ? [] : ipText.value.split(/[,，\s]+/).filter(Boolean)
  }
  const p = id ? await http.put(`/plans/${id}`, body) : await http.post('/plans', body)
  ElMessage.success('保存成功')
  if (next === 'page') router.push({ path: '/middle-pages/new', query: { planId: p.id } })
  else router.push({ path: '/promotion/plan', query: id ? {} : { planId: p.id } })
}
</script>

<style scoped>
.regions { margin-top: 8px; padding: 10px 12px; border: 1px solid #ebeef5; background: #fafbfc; width: 620px; }
.regions .el-checkbox { width: 80px; margin-right: 6px; }
</style>
