<template>
  <div class="pb-page">
    <div class="pb-crumb"><a @click="router.push('/tools')">工具中心</a> › <b>可售卖词查询</b></div>
    <div class="pb-panel" style="padding:20px 24px">
      <el-form label-width="90px" style="max-width:900px">
        <el-form-item label="查询词：">
          <el-input v-model="text" type="textarea" :rows="5" placeholder="一行一个，或用逗号分隔，最多 100 个" />
        </el-form-item>
        <el-form-item label="日期：">
          <el-date-picker v-model="range" type="daterange" value-format="YYYY-MM-DD" range-separator="~" />
          <el-button type="primary" style="margin-left:12px" :loading="loading" @click="query">查询</el-button>
        </el-form-item>
      </el-form>
      <p class="muted">同时检查：其他 CPT 订单的排期、品专华表买词、华表账户黑名单、华表关键词黑名单（精确/模糊）、短词白名单。可售时段已剔除 CPT 与华表冲突。</p>
      <el-table :data="rows" border size="small">
        <el-table-column prop="id" label="#" width="50" />
        <el-table-column prop="questionText" label="词" min-width="140" />
        <el-table-column label="可售时段" min-width="220">
          <template #default="{ row }">
            <span v-if="row.timeRange">{{ row.timeRange }}</span>
            <el-tag v-else type="danger" size="small">不可售</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="CPT 冲突" width="90"><template #default="{ row }">{{ row.isConflict ? '有' : '无' }}</template></el-table-column>
        <el-table-column label="华表冲突" min-width="160">
          <template #default="{ row }">{{ row.isConflictWithHuabiao ? row.huabiaoConflictIntervals.join('，') : '无' }}</template>
        </el-table-column>
        <el-table-column label="关键词黑名单" width="140">
          <template #default="{ row }">{{ row.isHitQueryBlackList ? ('命中' + (row.blackKeywords.length ? '（' + row.blackKeywords.join('、') + '）' : '')) : '否' }}</template>
        </el-table-column>
        <el-table-column label="账户黑名单" width="100"><template #default="{ row }">{{ row.isHitAccountBlackList ? '是' : '否' }}</template></el-table-column>
        <el-table-column label="短词" width="80"><template #default="{ row }">{{ row.isNotShortKeywordsWhite ? '是' : '否' }}</template></el-table-column>
        <el-table-column label="非法字符" width="80"><template #default="{ row }"><span :style="row.hasIllegalChar ? 'color:#f56c6c' : ''">{{ row.hasIllegalChar ? '有' : '无' }}</span></template></el-table-column>
      </el-table>
    </div>
  </div>
</template>

<script setup>
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import http from '../api'
import { fmtDate } from '../labels'

const router = useRouter()
const text = ref('眼霜\n面霜\n医美护肤')
const range = ref([fmtDate(new Date()), fmtDate(new Date(Date.now() + 13 * 86400000))])
const rows = ref([])
const loading = ref(false)
async function query() {
  loading.value = true
  try {
    rows.value = await http.post('/cpt/tool/sales/question/list', { questionText: text.value, startTime: range.value[0], endTime: range.value[1] })
  } finally {
    loading.value = false
  }
}
</script>
