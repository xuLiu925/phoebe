<template>
  <div class="pb-page">
    <div class="pb-crumb"><a @click="router.back()">返回</a> › <b>CPT 询价单与订单</b></div>
    <el-alert type="info" :closable="false" show-icon style="margin-bottom:12px"
      title="CPT 售卖流程：销售录入询价单（套餐 × 周期 × 份数）→ 广告主确认付款生成订单 → 新建 CPT 计划绑定订单（上下线日期取订单投放日期）→ 在计划下新建问题，问题标题锁定订单投放时段；问题数上限 = 每份问题数 × 份数。销售可为问题补量，订单下线时按未投放天数退款并释放时段。" />
    <div class="pb-panel" style="padding:12px 16px">
      <el-tabs v-model="tab" @tab-change="load">
        <el-tab-pane label="询价单" name="ask">
          <div class="pb-toolbar">
            <el-button v-if="isAdmin" type="primary" icon="Plus" @click="openAsk">录入询价单</el-button>
            <span class="muted" v-else>询价单由销售录入，确认后从账户余额扣款生成订单</span>
          </div>
          <el-table :data="askOrders" border size="small" v-loading="loading">
            <el-table-column prop="id" label="询价单" width="70" />
            <el-table-column v-if="isAdmin" prop="accountId" label="账户" width="60" />
            <el-table-column prop="packageName" label="套餐" min-width="150" />
            <el-table-column label="周期 × 份数" width="110"><template #default="{ row }">{{ row.periodDays }} 天 × {{ row.copies }} 份</template></el-table-column>
            <el-table-column label="可建问题数" width="100"><template #default="{ row }">{{ row.ideaLimitSize * row.copies }}（每份 {{ row.ideaLimitSize }}）</template></el-table-column>
            <el-table-column label="投放日期" width="190"><template #default="{ row }">{{ row.effectDate }} ~ {{ row.expireDate }}</template></el-table-column>
            <el-table-column label="总价（元）" width="150">
              <template #default="{ row }">{{ row.totalPrice }}
                <div v-if="row.promotionTitle" class="promo">{{ row.promotionTitle }}（原价 {{ (row.originalUnitPrice * row.copies).toFixed(2) }}）</div>
              </template>
            </el-table-column>
            <el-table-column prop="salesEmail" label="销售邮箱" min-width="140" />
            <el-table-column label="状态" width="80"><template #default="{ row }"><span :class="['st', ASK[row.status]?.c]">{{ ASK[row.status]?.t }}</span></template></el-table-column>
            <el-table-column label="操作" width="170" fixed="right">
              <template #default="{ row }">
                <el-button v-if="row.status === 'ASKING' && hasAccount" link type="primary" @click="confirm(row)">确认下单</el-button>
                <el-button v-if="row.status === 'ASKING' && isAdmin" link type="danger" @click="cancelAsk(row)">作废</el-button>
                <el-button v-if="row.status === 'ORDERED' && hasAccount" link type="primary"
                  @click="router.push({ path: '/plans/new', query: { planType: 'CPT', askOrderId: row.id } })">新建 CPT 计划</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>
        <el-tab-pane label="订单" name="order">
          <el-table :data="orders" border size="small" v-loading="loading">
            <el-table-column prop="id" label="订单" width="60" />
            <el-table-column prop="askOrderId" label="询价单" width="70" />
            <el-table-column v-if="isAdmin" prop="accountId" label="账户" width="60" />
            <el-table-column prop="packageName" label="套餐" min-width="140" />
            <el-table-column label="投放日期" width="190"><template #default="{ row }">{{ row.effectDate }} ~ {{ row.expireDate }}</template></el-table-column>
            <el-table-column label="问题数" width="80"><template #default="{ row }">{{ row.ideaCount }} / {{ row.ideaLimit }}</template></el-table-column>
            <el-table-column prop="amount" label="金额（元）" width="90" />
            <el-table-column label="退款（元）" width="90"><template #default="{ row }">{{ Number(row.refundAmount) ? row.refundAmount : '—' }}</template></el-table-column>
            <el-table-column label="CPT 计划" min-width="120"><template #default="{ row }">{{ row.planName || '未绑定' }}</template></el-table-column>
            <el-table-column label="状态" width="80"><template #default="{ row }"><span :class="['st', ORDER[row.status]?.c]">{{ ORDER[row.status]?.t }}</span></template></el-table-column>
            <el-table-column label="操作" width="180" fixed="right">
              <template #default="{ row }">
                <el-button link type="primary" @click="showSchedules(row)">排期</el-button>
                <el-button v-if="isAdmin && row.status !== 'OFFLINE' && row.planId" link type="primary" @click="openSupplement(row)">补量</el-button>
                <el-button v-if="row.status !== 'OFFLINE'" link type="danger" @click="offline(row)">下线退款</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>
      </el-tabs>
    </div>

    <el-dialog v-model="askDlg" title="录入询价单" width="520px">
      <el-form :model="af" label-width="110px">
        <el-form-item label="广告账户" required>
          <el-select v-model="af.accountId" style="width:300px">
            <el-option v-for="a in accounts" :key="a.id" :label="`#${a.id} ${a.companyName}`" :value="a.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="套餐" required>
          <el-select v-model="af.packageCode" style="width:300px" @change="onPackage">
            <el-option v-for="p in packages" :key="p.code" :label="p.name" :value="p.code" />
          </el-select>
        </el-form-item>
        <el-form-item label="周期" required>
          <el-radio-group v-model="af.periodDays">
            <el-radio v-for="p in pkg?.periods || []" :key="p.days" :value="p.days">{{ p.days }} 天（每份 {{ p.ideaLimitSize }} 个问题，{{ p.price }} 元）</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="份数" required><el-input-number v-model="af.copies" :min="1" :max="100" /></el-form-item>
        <el-form-item label="限时优惠">
          <el-select v-model="af.promotionId" clearable placeholder="自动使用优先级最高的公开优惠" style="width:300px">
            <el-option v-for="p in promos" :key="p.id" :value="p.id" :label="p.title + (p.hidden ? '（隐藏）' : '')" />
          </el-select>
        </el-form-item>
        <el-form-item label="投放开始日期" required>
          <el-date-picker v-model="af.effectDate" type="date" value-format="YYYY-MM-DD" :disabled-date="d => d < today()" />
        </el-form-item>
        <el-form-item label="销售邮箱"><el-input v-model="af.salesEmail" style="width:300px" placeholder="华表冲突巡检邮件抄送" /></el-form-item>
        <el-form-item label="备注"><el-input v-model="af.remark" style="width:300px" /></el-form-item>
        <el-form-item label="合计"><b>{{ askTotal }}</b>&nbsp;元<span v-if="promo" class="promo">&nbsp;（{{ promo.title }}，原价 {{ askOriginal }}）</span>，可建 {{ askLimit }} 个问题</el-form-item>
      </el-form>
      <template #footer><el-button @click="askDlg = false">取消</el-button><el-button type="primary" @click="createAsk">提交</el-button></template>
    </el-dialog>

    <el-dialog v-model="schDlg" :title="`订单 #${cur?.id} 排期`" width="820px">
      <el-table :data="schedules" border size="small">
        <el-table-column prop="question" label="问题（锁定标题）" min-width="220" />
        <el-table-column label="锁定日期" width="190"><template #default="{ row }">{{ row.startDate }} ~ {{ row.endDate }}</template></el-table-column>
        <el-table-column label="类型" width="70"><template #default="{ row }">{{ row.supplement ? '补量' : '订单' }}</template></el-table-column>
        <el-table-column prop="phase" label="状态" width="80" />
      </el-table>
    </el-dialog>

    <el-dialog v-model="supDlg" :title="`订单 #${cur?.id} 补量`" width="520px">
      <el-form :model="sf" label-width="90px">
        <el-form-item label="问题" required>
          <el-select v-model="sf.qaId" style="width:340px">
            <el-option v-for="q in supQas" :key="q.qaId" :label="q.question" :value="q.qaId" />
          </el-select>
        </el-form-item>
        <el-form-item label="补量日期" required>
          <el-date-picker v-model="sf.range" type="daterange" value-format="YYYY-MM-DD" :disabled-date="d => d < today()" />
        </el-form-item>
        <el-form-item label="冲突处理"><el-checkbox v-model="sf.ignoreConflict">部分日期冲突时忽略冲突，只锁定可用日期</el-checkbox></el-form-item>
      </el-form>
      <template #footer><el-button @click="supDlg = false">取消</el-button><el-button type="primary" @click="supplement">提交</el-button></template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import http from '../api'
import { auth } from '../auth'

const route = useRoute()
const router = useRouter()
const ASK = { ASKING: { t: '待确认', c: 'warn' }, ORDERED: { t: '已下单', c: 'ok' }, CANCELED: { t: '已作废', c: 'off' }, REFUND: { t: '已退款', c: 'off' } }
const ORDER = { WAIT_ONLINE: { t: '等待上线', c: 'warn' }, ONLINE: { t: '已上线', c: 'ok' }, OFFLINE: { t: '已下线', c: 'off' } }
const isAdmin = computed(() => auth.role === 'ADMIN')
const hasAccount = computed(() => auth.hasAccount)
const tab = ref(route.query.tab === 'order' ? 'order' : 'ask')
const loading = ref(false)
const askOrders = ref([])
const orders = ref([])
const packages = ref([])
const accounts = ref([])
const askDlg = ref(false)
const af = reactive({ accountId: null, packageCode: '', periodDays: null, copies: 1, effectDate: '', salesEmail: '', remark: '', promotionId: null })
const pkg = computed(() => packages.value.find(p => p.code === af.packageCode))
const period = computed(() => pkg.value?.periods.find(p => p.days === af.periodDays))
const promos = ref([])
const promo = computed(() => af.promotionId ? promos.value.find(p => p.id === af.promotionId) : promos.value.find(p => !p.hidden))
const unitAfter = computed(() => {
  if (!period.value) return 0
  const price = Number(period.value.price)
  if (!promo.value) return price
  const d = JSON.parse(promo.value.discount)
  return Math.max(0, d.type === 'RATE' ? Math.round(price * d.value * 100) / 100 : price - d.value)
})
const askTotal = computed(() => period.value ? (unitAfter.value * af.copies).toFixed(2) : '—')
const askOriginal = computed(() => period.value ? (Number(period.value.price) * af.copies).toFixed(2) : '—')
async function onPackage() {
  af.periodDays = pkg.value?.periods[0]?.days
  af.promotionId = null
  promos.value = af.packageCode ? await http.get('/cpt/sales/promotions', { params: { packageCode: af.packageCode } }) : []
}
const askLimit = computed(() => period.value ? period.value.ideaLimitSize * af.copies : 0)
const cur = ref(null)
const schDlg = ref(false)
const schedules = ref([])
const supDlg = ref(false)
const supQas = ref([])
const sf = reactive({ qaId: null, range: [], ignoreConflict: false })

const today = () => { const d = new Date(); d.setHours(0, 0, 0, 0); return d }
const fmt = d => `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`

async function load() {
  loading.value = true
  try {
    if (tab.value === 'ask') askOrders.value = await http.get('/cpt/sales/ask-orders')
    else orders.value = await http.get('/cpt/sales/orders')
  } finally { loading.value = false }
}

async function openAsk() {
  if (!packages.value.length) packages.value = await http.get('/cpt/sales/packages')
  if (!accounts.value.length) accounts.value = await http.get('/admin/accounts')
  const t = today(); t.setDate(t.getDate() + 1)
  Object.assign(af, { accountId: auth.actingAccountId ? Number(auth.actingAccountId) : accounts.value[0]?.id, packageCode: packages.value[0]?.code,
    periodDays: packages.value[0]?.periods[0]?.days, copies: 1, effectDate: fmt(t), salesEmail: 'sales@example.com', remark: '' })
  await onPackage()
  askDlg.value = true
}
async function createAsk() {
  await http.post('/cpt/sales/ask-orders', af)
  ElMessage.success('询价单已录入，等待广告主确认')
  askDlg.value = false
  load()
}
async function cancelAsk(row) {
  await ElMessageBox.confirm(`作废询价单 #${row.id}？`, '提示', { type: 'warning' })
  await http.post(`/cpt/sales/ask-orders/${row.id}/cancel`)
  load()
}
async function confirm(row) {
  await ElMessageBox.confirm(`确认询价单 #${row.id}：${row.packageName} ${row.periodDays} 天 × ${row.copies} 份，将从账户余额扣款 ${row.totalPrice} 元。`, '确认下单', { type: 'warning' })
  const o = await http.post(`/cpt/sales/ask-orders/${row.id}/confirm`)
  ElMessage.success(`已生成订单 #${o.id}，下一步新建 CPT 计划`)
  load()
}
async function offline(row) {
  const msg = row.status === 'WAIT_ONLINE' ? `订单尚未上线，下线将全额退款 ${row.amount} 元。` : '订单投放中，下线将退还明天起未投放天数对应的金额。'
  await ElMessageBox.confirm(`${msg}下线后问题锁定的时段全部释放，CPT 计划暂停。`, `下线订单 #${row.id}`, { type: 'warning' })
  const o = await http.post(`/cpt/sales/orders/${row.id}/offline`)
  ElMessage.success(`订单已下线，退款 ${o.refundAmount} 元`)
  load()
}
async function showSchedules(row) {
  cur.value = row
  schedules.value = await http.get(`/cpt/sales/orders/${row.id}/schedules`)
  schDlg.value = true
}
async function openSupplement(row) {
  cur.value = row
  const list = await http.get(`/cpt/sales/orders/${row.id}/schedules`)
  const seen = new Map()
  list.filter(s => s.status === 'ACTIVE').forEach(s => seen.set(s.qaId, { qaId: s.qaId, question: s.question }))
  supQas.value = [...seen.values()]
  if (!supQas.value.length) return ElMessage.warning('该订单下还没有锁定时段的问题')
  const s = new Date(row.expireDate); s.setDate(s.getDate() + 1)
  const e = new Date(row.expireDate); e.setDate(e.getDate() + 3)
  Object.assign(sf, { qaId: supQas.value[0].qaId, range: [fmt(s), fmt(e)], ignoreConflict: false })
  supDlg.value = true
}
async function supplement() {
  const created = await http.post(`/cpt/sales/orders/${cur.value.id}/supplements`,
    { qaId: sf.qaId, startDate: sf.range[0], endDate: sf.range[1], ignoreConflict: sf.ignoreConflict })
  ElMessage.success(`补量成功：${created.map(c => c.startDate + '~' + c.endDate).join('，')}`)
  supDlg.value = false
}

onMounted(load)
</script>

<style scoped>
.st.ok { color: #18a058; }
.st.warn { color: #e6a23c; }
.st.off { color: #909399; }
.promo { color: #e6a23c; font-size: 12px; }
</style>
