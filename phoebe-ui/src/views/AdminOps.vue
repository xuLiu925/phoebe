<template>
  <div class="pb-page">
    <div class="pb-crumb"><a @click="router.push('/admin')">运营管理</a> › <b>任务 / 告警 / 名单</b></div>
    <el-tabs v-model="tab" class="pb-panel" style="padding:8px 20px 20px" @tab-change="load">
      <el-tab-pane label="定时任务" name="tasks">
        <p class="muted">线上由 crontab 以 task 模式执行：<code>java -jar phoebe.jar --spring.profiles.active=mysql,task task 任务名 [参数]</code>；这里可以手动执行一次。</p>
        <el-table :data="taskList" border size="small">
          <el-table-column prop="name" label="任务名" width="300" />
          <el-table-column prop="desc" label="说明" min-width="300" />
          <el-table-column label="操作" width="220">
            <template #default="{ row }">
              <el-input v-model="row.arg" size="small" placeholder="参数（可空）" style="width:120px" />
              <el-button link type="primary" @click="runTask(row)">执行</el-button>
            </template>
          </el-table-column>
        </el-table>
        <h4>执行记录</h4>
        <el-table :data="taskLogs" border size="small">
          <el-table-column prop="id" label="ID" width="60" />
          <el-table-column prop="taskName" label="任务" width="280" />
          <el-table-column prop="args" label="参数" min-width="120" />
          <el-table-column prop="status" label="状态" width="90" />
          <el-table-column prop="message" label="信息" min-width="160" />
          <el-table-column prop="startedAt" label="开始" width="170" />
          <el-table-column prop="finishedAt" label="结束" width="170" />
        </el-table>
      </el-tab-pane>
      <el-tab-pane label="告警" name="alerts">
        <el-table :data="alerts" border size="small">
          <el-table-column prop="createdAt" label="时间" width="170" />
          <el-table-column prop="alertType" label="类型" width="110" />
          <el-table-column prop="level" label="级别" width="90" />
          <el-table-column prop="content" label="内容" min-width="400" />
        </el-table>
      </el-tab-pane>
      <el-tab-pane label="邮件发件箱" name="mails">
        <el-table :data="mails" border size="small">
          <el-table-column prop="createdAt" label="时间" width="170" />
          <el-table-column prop="title" label="标题" min-width="240" />
          <el-table-column prop="mailTo" label="收件人" min-width="200" />
          <el-table-column label="操作" width="80"><template #default="{ row }"><el-button link type="primary" @click="mail = row">查看</el-button></template></el-table-column>
        </el-table>
        <el-dialog :model-value="!!mail" :title="mail ? mail.title : ''" width="760px" @close="mail = null">
          <iframe v-if="mail" class="mail" :srcdoc="mail.content" sandbox=""></iframe>
        </el-dialog>
      </el-tab-pane>
      <el-tab-pane label="埋点事件" name="events">
        <el-table :data="eventTracks" border size="small">
          <el-table-column prop="createdAt" label="时间" width="170" />
          <el-table-column prop="eventType" label="类型" width="110" />
          <el-table-column prop="eventStage" label="环节" width="150" />
          <el-table-column prop="aderId" label="账户" width="70" />
          <el-table-column prop="bizId" label="业务 id" width="90" />
          <el-table-column prop="detail" label="明细" min-width="360" />
        </el-table>
      </el-tab-pane>
      <el-tab-pane label="华表关键词黑名单" name="words">
        <div class="pb-toolbar">
          <el-input v-model="w.word" placeholder="词" style="width:180px" />
          <el-select v-model="w.type" style="width:200px">
            <el-option label="精确匹配 HUABIAO" value="HUABIAO" />
            <el-option label="包含匹配 HUABIAO_LIKE" value="HUABIAO_LIKE" />
          </el-select>
          <el-input v-model="w.remark" placeholder="备注" style="width:180px" />
          <el-button type="primary" @click="add('/admin/decision-words', w)">添加</el-button>
        </div>
        <el-table :data="words" border size="small">
          <el-table-column prop="word" label="词" width="200" />
          <el-table-column prop="type" label="类型" width="160" />
          <el-table-column prop="remark" label="备注" min-width="200" />
          <el-table-column label="操作" width="80"><template #default="{ row }"><el-button link type="danger" @click="del('/admin/decision-words/' + row.id)">删除</el-button></template></el-table-column>
        </el-table>
      </el-tab-pane>
      <el-tab-pane label="名单" name="lists">
        <div class="pb-toolbar">
          <el-select v-model="l.type" style="width:280px">
            <el-option label="华表账户黑名单（值=账户ID）" value="HUABIAO_USER_ID_BLACKLIST" />
            <el-option label="CPT 短词白名单（值=词）" value="CPT_SHORT_KEYWORD_WHITE" />
            <el-option label="冲突邮件额外抄送账户（值=账户ID）" value="CPT_NOTIFY_ACCOUNT_IDS" />
            <el-option label="CPM 投放白名单（值=账户ID）" value="CPM_WHITE_ACCOUNT" />
          </el-select>
          <el-input v-model="l.value" placeholder="值" style="width:160px" />
          <el-input v-model="l.remark" placeholder="备注" style="width:180px" />
          <el-button type="primary" @click="add('/admin/white-list', l)">添加</el-button>
        </div>
        <el-table :data="lists" border size="small">
          <el-table-column prop="type" label="类型" width="280" />
          <el-table-column prop="itemValue" label="值" width="160" />
          <el-table-column prop="remark" label="备注" min-width="200" />
          <el-table-column label="操作" width="80"><template #default="{ row }"><el-button link type="danger" @click="del('/admin/white-list/' + row.id)">删除</el-button></template></el-table-column>
        </el-table>
      </el-tab-pane>
      <el-tab-pane label="华表已售排期" name="occupations">
        <p class="muted">模拟外部资源系统中“品专在华表的买词”。CPT 下单、可售词查询、冲突巡检任务都会检查这里。</p>
        <div class="pb-toolbar">
          <el-input v-model="o.word" placeholder="词" style="width:160px" />
          <el-date-picker v-model="o.range" type="daterange" value-format="YYYY-MM-DD" range-separator="~" />
          <el-button type="primary" @click="addOccupation">添加</el-button>
        </div>
        <el-table :data="occupations" border size="small">
          <el-table-column prop="word" label="词" width="160" />
          <el-table-column prop="startDate" label="开始" width="120" />
          <el-table-column prop="endDate" label="结束" width="120" />
          <el-table-column prop="source" label="来源" width="100" />
          <el-table-column label="操作" width="80"><template #default="{ row }"><el-button link type="danger" @click="del('/admin/huabiao-occupations/' + row.id)">删除</el-button></template></el-table-column>
        </el-table>
      </el-tab-pane>
      <el-tab-pane label="CPT 限时优惠" name="promotions">
        <p class="muted">对应原项目“限时优惠”：按套餐配置，开关打开且在有效期内才生效；隐藏的优惠不对广告主披露，只能由销售在询价单上指定。录入询价单时未指定优惠，自动使用优先级最高的未隐藏优惠。</p>
        <div class="pb-toolbar">
          <el-select v-model="pm.packageCode" placeholder="套餐" style="width:180px">
            <el-option v-for="p in packages" :key="p.code" :label="p.name" :value="p.code" />
          </el-select>
          <el-input v-model="pm.title" placeholder="优惠提示信息" style="width:170px" />
          <el-select v-model="pm.type" style="width:100px"><el-option label="打折" value="RATE" /><el-option label="每份立减" value="MINUS" /></el-select>
          <el-input-number v-model="pm.value" :min="0.01" :step="pm.type === 'RATE' ? 0.05 : 50" :precision="2" :controls="false" style="width:90px"
            :placeholder="pm.type === 'RATE' ? '0.9=九折' : '金额'" />
          <el-date-picker v-model="pm.range" type="datetimerange" value-format="YYYY-MM-DDTHH:mm:ss" range-separator="~" style="width:330px" />
          <el-input-number v-model="pm.promoOrder" :min="0" :controls="false" placeholder="优先级" style="width:70px" />
          <el-checkbox v-model="pm.hidden">隐藏</el-checkbox>
          <el-button type="primary" @click="addPromotion">添加</el-button>
        </div>
        <el-table :data="promotions" border size="small">
          <el-table-column prop="id" label="ID" width="50" />
          <el-table-column label="套餐" min-width="140"><template #default="{ row }">{{ packages.find(p => p.code === row.packageCode)?.name || row.packageCode }}</template></el-table-column>
          <el-table-column prop="title" label="优惠提示" min-width="150" />
          <el-table-column prop="discount" label="优惠配置" min-width="170" />
          <el-table-column label="有效期" min-width="290"><template #default="{ row }">{{ row.effectTime?.replace('T', ' ').slice(0, 19) }} ~ {{ row.expireTime?.replace('T', ' ').slice(0, 19) }}</template></el-table-column>
          <el-table-column prop="promoOrder" label="优先级" width="64" />
          <el-table-column label="隐藏" width="56"><template #default="{ row }">{{ row.hidden ? '是' : '否' }}</template></el-table-column>
          <el-table-column label="开关" width="70"><template #default="{ row }"><el-switch :model-value="row.status" @change="v => togglePromotion(row, v)" /></template></el-table-column>
        </el-table>
      </el-tab-pane>
    </el-tabs>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import http from '../api'

const router = useRouter()
const tab = ref('tasks')
const taskList = ref([])
const taskLogs = ref([])
const alerts = ref([])
const mails = ref([])
const mail = ref(null)
const words = ref([])
const eventTracks = ref([])
const lists = ref([])
const occupations = ref([])
const w = reactive({ word: '', type: 'HUABIAO', remark: '' })
const l = reactive({ type: 'HUABIAO_USER_ID_BLACKLIST', value: '', remark: '' })
const o = reactive({ word: '', range: null })
const promotions = ref([])
const packages = ref([])
const pm = reactive({ packageCode: 'ZSYX_CPT_STANDARD', title: '', type: 'RATE', value: 0.9, range: null, promoOrder: 0, hidden: false })

async function load() {
  if (tab.value === 'tasks') {
    const t = await http.get('/admin/tasks')
    taskList.value = Object.entries(t).map(([name, desc]) => ({ name, desc, arg: '' }))
    taskLogs.value = await http.get('/admin/tasks/logs')
  } else if (tab.value === 'alerts') alerts.value = await http.get('/admin/alerts')
  else if (tab.value === 'mails') mails.value = await http.get('/admin/mails')
  else if (tab.value === 'events') eventTracks.value = await http.get('/admin/event-tracks')
  else if (tab.value === 'words') words.value = await http.get('/admin/decision-words')
  else if (tab.value === 'lists') lists.value = await http.get('/admin/white-list')
  else if (tab.value === 'occupations') occupations.value = await http.get('/admin/huabiao-occupations')
  else if (tab.value === 'promotions') {
    if (!packages.value.length) packages.value = await http.get('/cpt/sales/packages')
    promotions.value = await http.get('/admin/cpt-promotions')
  }
}
async function runTask(row) {
  await ElMessageBox.confirm(`执行任务 ${row.name}？`, '确认', { type: 'warning' })
  try {
    const r = await http.post(`/admin/tasks/${row.name}/run`, { args: row.arg ? [row.arg] : [] })
    ElMessage.success('执行完成：' + r.status)
  } finally {
    load()
  }
}
async function add(url, body) {
  await http.post(url, body)
  ElMessage.success('已添加')
  load()
}
async function del(url) {
  await ElMessageBox.confirm('确认删除？', '删除', { type: 'warning' })
  await http.delete(url)
  load()
}
async function addOccupation() {
  if (!o.word || !o.range) return ElMessage.warning('请填写词和日期')
  await add('/admin/huabiao-occupations', { word: o.word, startDate: o.range[0], endDate: o.range[1] })
}
async function addPromotion() {
  if (!pm.title || !pm.range) return ElMessage.warning('请填写优惠提示和有效期')
  await add('/admin/cpt-promotions', { packageCode: pm.packageCode, title: pm.title, discount: JSON.stringify({ type: pm.type, value: pm.value }),
    effectTime: pm.range[0], expireTime: pm.range[1], promoOrder: pm.promoOrder, hidden: pm.hidden })
}
async function togglePromotion(row, v) {
  await http.post(`/admin/cpt-promotions/${row.id}/status`, null, { params: { status: v } })
  load()
}
onMounted(load)
</script>

<style scoped>
.mail { width: 100%; height: 480px; border: 1px solid #ebeef5; }
code { background: #f2f4f7; padding: 1px 4px; border-radius: 3px; }
</style>
