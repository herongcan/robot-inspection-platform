<template>
  <div class="page-card">
    <div class="page-header">
      <h2 class="page-title">
        告警中心
        <el-tag v-if="wsConnected" type="success" effect="plain" size="small" style="margin-left: 8px">实时刷新中</el-tag>
      </h2>
      <el-button v-if="canExport" type="primary" plain :loading="exporting" @click="handleExport">导出 Excel</el-button>
    </div>
    <el-form :inline="true" class="filters">
      <el-form-item label="关键字">
        <el-input v-model="query.keyword" placeholder="告警编号/标题/点位" clearable @keyup.enter="search" />
      </el-form-item>
      <el-form-item label="状态">
        <el-select v-model="query.status" clearable placeholder="全部" style="width: 120px">
          <el-option label="待确认" value="OPEN" />
          <el-option label="已确认" value="ACKNOWLEDGED" />
          <el-option label="已关闭" value="CLOSED" />
          <el-option label="已恢复" value="RECOVERED" />
        </el-select>
      </el-form-item>
      <el-form-item label="级别">
        <el-select v-model="query.level" clearable placeholder="全部" style="width: 110px">
          <el-option label="严重" value="CRITICAL" />
          <el-option label="警告" value="WARNING" />
        </el-select>
      </el-form-item>
      <el-form-item label="产生日期">
        <el-date-picker v-model="dateRange" type="daterange" value-format="YYYY-MM-DD" start-placeholder="开始日期" end-placeholder="结束日期" style="width: 240px" />
      </el-form-item>
      <el-form-item>
        <el-button type="primary" @click="search">查询</el-button>
        <el-button @click="resetQuery">重置</el-button>
      </el-form-item>
    </el-form>

    <el-table v-loading="loading" :data="rows" stripe>
      <el-table-column prop="alarmNo" label="告警编号" width="190" />
      <el-table-column label="级别" width="90">
        <template #default="{ row }">
          <el-tag :type="row.alarmLevel === 'CRITICAL' ? 'danger' : 'warning'" size="small">{{ row.alarmLevel === 'CRITICAL' ? '严重' : '警告' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="title" label="标题" min-width="170" show-overflow-tooltip />
      <el-table-column prop="pointName" label="点位" width="130" />
      <el-table-column label="读数" width="100">
        <template #default="{ row }">{{ row.readingValue != null ? `${row.readingValue}${row.unit || ''}` : '-' }}</template>
      </el-table-column>
      <el-table-column prop="robotName" label="机器人" width="120" />
      <el-table-column label="状态" width="100">
        <template #default="{ row }"><StatusTag :status="row.status" /></template>
      </el-table-column>
      <el-table-column prop="createdAt" label="产生时间" width="170" />
      <el-table-column label="操作" width="90" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="openDetail(row)">{{ ['CLOSED', 'RECOVERED'].includes(row.status) ? '查看' : '处理' }}</el-button>
        </template>
      </el-table-column>
    </el-table>

    <div class="pager">
      <el-pagination
        v-model:current-page="query.page"
        v-model:page-size="query.size"
        :total="total"
        :page-sizes="[10, 20, 50]"
        layout="total, sizes, prev, pager, next"
        @current-change="load"
        @size-change="search"
      />
    </div>

    <el-drawer v-model="detailVisible" title="告警详情" size="540px">
      <div v-loading="detailLoading">
        <template v-if="detail">
          <el-descriptions :column="1" border size="small">
            <el-descriptions-item label="告警编号">{{ detail.alarmNo }}</el-descriptions-item>
            <el-descriptions-item label="标题">
              {{ detail.title }}
              <el-tag :type="detail.alarmLevel === 'CRITICAL' ? 'danger' : 'warning'" size="small" style="margin-left: 8px">{{ detail.alarmLevel === 'CRITICAL' ? '严重' : '警告' }}</el-tag>
              <StatusTag :status="detail.status" style="margin-left: 6px" />
            </el-descriptions-item>
            <el-descriptions-item label="描述">{{ detail.description || '-' }}</el-descriptions-item>
            <el-descriptions-item label="机器人">{{ detail.robotName || '-' }}</el-descriptions-item>
            <el-descriptions-item label="点位">{{ detail.pointName }}（任务 {{ detail.taskNo }}）</el-descriptions-item>
            <el-descriptions-item label="来源读数">
              {{ detail.readingValue != null ? `${detail.readingValue}${detail.unit || ''}` : '-' }}
              <span class="muted" style="margin-left: 8px">正常 {{ rangeText(detail.normalMin, detail.normalMax) }} / 临界 {{ rangeText(detail.criticalMin, detail.criticalMax) }}</span>
            </el-descriptions-item>
            <el-descriptions-item label="产生时间">{{ detail.createdAt || '-' }}</el-descriptions-item>
            <el-descriptions-item label="触发规则">
              {{ detail.ruleKey === 'THRESHOLD' || !detail.ruleKey ? '点位阈值规则' : `自定义规则 ${detail.ruleKey}` }}
              · 命中 {{ detail.occurrenceCount || 1 }} 次
            </el-descriptions-item>
            <el-descriptions-item label="异常时间">
              首次 {{ detail.firstOccurredAt || detail.createdAt || '-' }} / 最近 {{ detail.lastOccurredAt || '-' }}
            </el-descriptions-item>
            <el-descriptions-item v-if="detail.recoveredAt" label="自动恢复">{{ detail.recoveredAt }}</el-descriptions-item>
            <el-descriptions-item label="确认">
              {{ detail.acknowledgedByName || '-' }} {{ detail.acknowledgedAt || '' }}
            </el-descriptions-item>
            <el-descriptions-item label="关闭">
              {{ detail.closedByName || '-' }} {{ detail.closedAt || '' }}
            </el-descriptions-item>
          </el-descriptions>
          <div v-if="detail.imageUrl" class="alarm-image">
            <el-image :src="detail.imageUrl" :preview-src-list="[detail.imageUrl]" fit="cover" preview-teleported />
          </div>

          <h3 class="section-title">处理时间线</h3>
          <el-timeline v-if="detail.handles && detail.handles.length">
            <el-timeline-item v-for="handle in detail.handles" :key="handle.id" :timestamp="handle.createdAt" placement="top">
              <div><strong>{{ handle.operatorName }}</strong> · {{ actionLabel(handle.action) }}</div>
              <div v-if="handle.comment" class="muted">{{ handle.comment }}</div>
            </el-timeline-item>
          </el-timeline>
          <el-empty v-else description="暂无处理记录" :image-size="50" />

          <template v-if="!['CLOSED', 'RECOVERED'].includes(detail.status)">
            <h3 class="section-title">处理操作</h3>
            <el-input v-model="actionComment" type="textarea" :rows="3" maxlength="500" show-word-limit placeholder="填写备注或处理说明（关闭告警时必填）" />
            <div class="action-buttons">
              <el-button v-if="detail.status === 'OPEN'" type="primary" :loading="acting" @click="handleAck">确认告警</el-button>
              <el-button v-if="detail.status === 'ACKNOWLEDGED'" type="success" :loading="acting" @click="handleClose">关闭告警</el-button>
              <el-button plain :loading="acting" @click="handleComment">添加备注</el-button>
            </div>
          </template>
        </template>
      </div>
    </el-drawer>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import StatusTag from '@/components/StatusTag.vue'
import { useAuthStore } from '@/stores/auth'
import {
  acknowledgeAlarm,
  closeAlarm,
  commentAlarm,
  getAlarm,
  listAlarms,
  type Alarm,
  type AlarmDetail
} from '@/api/alarm'
import { exportAlarms } from '@/api/report'
import { useWebSocket } from '@/composables/useWebSocket'

const auth = useAuthStore()
const canExport = computed(() => auth.hasPermission('report:export'))
const loading = ref(false)
const exporting = ref(false)
const rows = ref<Alarm[]>([])
const total = ref(0)
const dateRange = ref<[string, string] | null>(null)
const query = reactive({ page: 1, size: 10, keyword: '', status: '', level: '' })

const detailVisible = ref(false)
const detailLoading = ref(false)
const acting = ref(false)
const detail = ref<AlarmDetail | null>(null)
const actionComment = ref('')

const { connected: wsConnected } = useWebSocket((event) => {
  if (event.type === 'alarm.created' || event.type === 'alarm.recovered') {
    load()
  }
})

function rangeText(min?: number | null, max?: number | null) {
  if (min == null && max == null) return '-'
  return `[${min ?? '-∞'}, ${max ?? '+∞'}]`
}

function actionLabel(action: string) {
  return action === 'ACKNOWLEDGE' ? '确认告警' : action === 'CLOSE' ? '关闭告警' : '添加备注'
}

function buildParams(withPage = true): Record<string, unknown> {
  const params: Record<string, unknown> = {}
  if (withPage) {
    params.page = query.page
    params.size = query.size
  }
  if (query.keyword.trim()) params.keyword = query.keyword.trim()
  if (query.status) params.status = query.status
  if (query.level) params.level = query.level
  if (dateRange.value?.length === 2) {
    params.dateFrom = dateRange.value[0]
    params.dateTo = dateRange.value[1]
  }
  return params
}

async function load() {
  loading.value = true
  try {
    const res = await listAlarms(buildParams(true))
    rows.value = res.list
    total.value = res.total
  } finally {
    loading.value = false
  }
}

function search() {
  query.page = 1
  load()
}

function resetQuery() {
  query.keyword = ''
  query.status = ''
  query.level = ''
  dateRange.value = null
  search()
}

async function openDetail(row: Alarm) {
  detailVisible.value = true
  detailLoading.value = true
  actionComment.value = ''
  try {
    detail.value = await getAlarm(row.id)
  } finally {
    detailLoading.value = false
  }
}

async function runAction(action: () => Promise<AlarmDetail>, successMessage: string) {
  acting.value = true
  try {
    detail.value = await action()
    actionComment.value = ''
    ElMessage.success(successMessage)
    load()
  } finally {
    acting.value = false
  }
}

async function handleAck() {
  if (!detail.value) return
  await runAction(() => acknowledgeAlarm(detail.value!.id, actionComment.value.trim() || undefined), '告警已确认')
}

async function handleComment() {
  if (!detail.value) return
  if (!actionComment.value.trim()) {
    ElMessage.warning('请填写备注')
    return
  }
  await runAction(() => commentAlarm(detail.value!.id, actionComment.value.trim()), '备注已添加')
}

async function handleClose() {
  if (!detail.value) return
  if (!actionComment.value.trim()) {
    ElMessage.warning('关闭告警必须填写处理说明')
    return
  }
  await runAction(() => closeAlarm(detail.value!.id, actionComment.value.trim()), '告警已关闭')
}

async function handleExport() {
  exporting.value = true
  try {
    await exportAlarms(buildParams(false))
    ElMessage.success('导出成功')
  } finally {
    exporting.value = false
  }
}

onMounted(load)
</script>

<style scoped>
.filters {
  margin-bottom: 12px;
}

.pager {
  display: flex;
  justify-content: flex-end;
  margin-top: 14px;
}

.section-title {
  margin: 18px 0 10px;
  font-size: 15px;
}

.alarm-image {
  margin-top: 14px;
}

.alarm-image .el-image {
  width: 100%;
  max-height: 240px;
  border-radius: 6px;
}

.action-buttons {
  display: flex;
  gap: 10px;
  margin-top: 12px;
}
</style>
