<template>
  <div class="task-detail" v-loading="loading">
    <div class="page-card">
      <div class="page-header">
        <div class="title-row">
          <el-button link @click="router.push('/tasks')">← 返回任务列表</el-button>
          <h2 class="page-title">{{ task?.name || '任务详情' }}</h2>
          <StatusTag v-if="task" :status="task.status" />
        </div>
        <div>
          <el-tag v-if="wsConnected" type="success" effect="plain" size="small">实时推送中</el-tag>
          <el-button v-if="task && canWrite && ['PENDING', 'RUNNING'].includes(task.status)" type="danger" plain @click="cancelCurrent">取消任务</el-button>
        </div>
      </div>

      <template v-if="task">
        <el-descriptions :column="3" border size="small">
          <el-descriptions-item label="任务编号">{{ task.taskNo }}</el-descriptions-item>
          <el-descriptions-item label="机器人">{{ task.robotName || '-' }}</el-descriptions-item>
          <el-descriptions-item label="路线">{{ task.routeName || '-' }}</el-descriptions-item>
          <el-descriptions-item label="执行方式">{{ task.scheduleType === 'SCHEDULED' ? '定时' : '立即' }}</el-descriptions-item>
          <el-descriptions-item label="计划执行时间">{{ task.scheduledAt || '-' }}</el-descriptions-item>
          <el-descriptions-item label="创建人">{{ task.createdByName || '-' }}</el-descriptions-item>
          <el-descriptions-item label="创建时间">{{ task.createdAt || '-' }}</el-descriptions-item>
          <el-descriptions-item label="开始时间">{{ task.startedAt || '-' }}</el-descriptions-item>
          <el-descriptions-item label="结束时间">{{ task.finishedAt || '-' }}</el-descriptions-item>
        </el-descriptions>

        <div class="progress-row">
          <span class="progress-label">执行进度 {{ task.completedPoints }} / {{ task.totalPoints }}</span>
          <el-progress :percentage="progressPercent" :status="progressStatus" :stroke-width="10" style="flex: 1" />
          <span class="muted">异常 {{ task.alarmCount }} 次</span>
        </div>
        <el-alert v-if="task.failReason" :title="`失败原因：${task.failReason}`" type="error" :closable="false" show-icon />

        <h3 class="section-title">点位结果</h3>
        <el-table :data="task.results" stripe>
          <el-table-column prop="seq" label="#" width="50" />
          <el-table-column prop="pointName" label="点位" min-width="130" />
          <el-table-column prop="pointType" label="类型" width="100" />
          <el-table-column label="读数" min-width="110">
            <template #default="{ row }">
              <span v-if="row.readingValue != null">{{ row.readingValue }}{{ row.unit || '' }}</span>
              <span v-else class="muted">-</span>
            </template>
          </el-table-column>
          <el-table-column label="阈值 / 期望" min-width="170">
            <template #default="{ row }">
              <span v-if="row.valueType === 'NUMBER'">正常 {{ rangeText(row.normalMin, row.normalMax) }} / 临界 {{ rangeText(row.criticalMin, row.criticalMax) }}</span>
              <span v-else>期望值 {{ row.expectedValue }}</span>
            </template>
          </el-table-column>
          <el-table-column label="结果" width="100">
            <template #default="{ row }">
              <el-tag v-if="row.status === 'DONE'" :type="row.isAbnormal ? 'danger' : 'success'" size="small">{{ row.isAbnormal ? '异常' : '正常' }}</el-tag>
              <StatusTag v-else :status="row.status" />
            </template>
          </el-table-column>
          <el-table-column prop="abnormalReason" label="异常说明" min-width="190" show-overflow-tooltip />
          <el-table-column label="图片" width="90">
            <template #default="{ row }">
              <el-image
                v-if="row.images && row.images.length"
                :src="row.images[0].url"
                :preview-src-list="row.images.map((img: any) => img.url)"
                fit="cover"
                class="thumb"
              />
              <span v-else class="muted">-</span>
            </template>
          </el-table-column>
          <el-table-column prop="executedAt" label="执行时间" width="170" />
        </el-table>
      </template>
      <el-empty v-else-if="!loading" description="任务不存在" />
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import StatusTag from '@/components/StatusTag.vue'
import { useAuthStore } from '@/stores/auth'
import { cancelTask, getTask, type TaskDetail } from '@/api/task'
import { useWebSocket } from '@/composables/useWebSocket'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const canWrite = computed(() => auth.hasPermission('task:write'))
const taskId = Number(route.params.id)
const loading = ref(false)
const task = ref<TaskDetail | null>(null)
let timer: number | null = null
let loadingTask = false

const progressPercent = computed(() => {
  if (!task.value || !task.value.totalPoints) return 0
  return Math.min(100, Math.round((task.value.completedPoints / task.value.totalPoints) * 100))
})
const progressStatus = computed(() => {
  if (!task.value) return undefined
  if (task.value.status === 'COMPLETED') return 'success'
  if (task.value.status === 'FAILED') return 'exception'
  return undefined
})

const { connected: wsConnected } = useWebSocket((event) => {
  if (event.type === 'task.progress' && Number(event.data.taskId) === taskId) {
    loadDetail()
  } else if (event.type === 'alarm.created' && task.value) {
    loadDetail()
  }
})

function rangeText(min?: number | null, max?: number | null) {
  if (min == null && max == null) return '-'
  return `[${min ?? '-∞'}, ${max ?? '+∞'}]`
}

async function loadDetail() {
  if (loadingTask) return
  loadingTask = true
  try {
    const detail = await getTask(taskId)
    task.value = detail
    if (!['PENDING', 'RUNNING'].includes(detail.status)) {
      stopPolling()
    }
  } catch {
    // handled by interceptor
  } finally {
    loadingTask = false
  }
}

function stopPolling() {
  if (timer) {
    window.clearInterval(timer)
    timer = null
  }
}

async function cancelCurrent() {
  try {
    await ElMessageBox.confirm('确定取消该任务吗？', '取消确认', { type: 'warning' })
  } catch {
    return
  }
  try {
    await cancelTask(taskId)
    ElMessage.success('任务已取消')
    loadDetail()
  } catch {
    // handled by interceptor
  }
}

onMounted(async () => {
  loading.value = true
  await loadDetail()
  loading.value = false
  if (task.value && ['PENDING', 'RUNNING'].includes(task.value.status)) {
    timer = window.setInterval(loadDetail, 3000)
  }
})

onBeforeUnmount(stopPolling)
</script>

<style scoped>
.title-row {
  display: flex;
  align-items: center;
  gap: 12px;
}

.progress-row {
  display: flex;
  align-items: center;
  gap: 14px;
  margin: 16px 0 12px;
}

.progress-label {
  font-size: 13px;
  color: #606266;
  white-space: nowrap;
}

.section-title {
  margin: 20px 0 10px;
  font-size: 15px;
}

.thumb {
  width: 52px;
  height: 36px;
  border-radius: 4px;
  cursor: pointer;
}
</style>
