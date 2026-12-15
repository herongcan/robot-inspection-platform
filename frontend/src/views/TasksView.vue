<template>
  <div class="page-card">
    <div class="page-header">
      <h2 class="page-title">巡检任务</h2>
      <el-button v-if="canWrite" type="primary" @click="openCreate">新建任务</el-button>
    </div>
    <el-form :inline="true" class="filters">
      <el-form-item label="关键字">
        <el-input v-model="query.keyword" placeholder="任务编号/名称" clearable @keyup.enter="search" />
      </el-form-item>
      <el-form-item label="状态">
        <el-select v-model="query.status" clearable placeholder="全部" style="width: 130px">
          <el-option v-for="(label, value) in statusLabels" :key="value" :label="label" :value="value" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-button type="primary" @click="search">查询</el-button>
        <el-button @click="resetQuery">重置</el-button>
      </el-form-item>
    </el-form>

    <el-table v-loading="loading" :data="rows" stripe @row-click="goDetail">
      <el-table-column prop="taskNo" label="任务编号" width="190" />
      <el-table-column prop="name" label="任务名称" min-width="150" show-overflow-tooltip />
      <el-table-column prop="robotName" label="机器人" width="130" />
      <el-table-column prop="routeName" label="路线" width="150" show-overflow-tooltip />
      <el-table-column label="执行方式" width="90">
        <template #default="{ row }">{{ row.scheduleType === 'SCHEDULED' ? '定时' : '立即' }}</template>
      </el-table-column>
      <el-table-column label="状态" width="100">
        <template #default="{ row }"><StatusTag :status="row.status" /></template>
      </el-table-column>
      <el-table-column label="进度" width="150">
        <template #default="{ row }">
          <div>{{ row.completedPoints }} / {{ row.totalPoints }}</div>
          <el-progress :percentage="percent(row)" :stroke-width="5" :show-text="false" :status="row.status === 'FAILED' ? 'exception' : row.status === 'COMPLETED' ? 'success' : undefined" />
        </template>
      </el-table-column>
      <el-table-column prop="alarmCount" label="异常" width="70" />
      <el-table-column prop="createdAt" label="创建时间" width="170" />
      <el-table-column label="操作" width="140" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click.stop="goDetail(row)">详情</el-button>
          <el-button v-if="canWrite && ['PENDING', 'RUNNING'].includes(row.status)" link type="danger" @click.stop="cancel(row)">取消</el-button>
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

    <el-dialog v-model="dialogVisible" title="新建巡检任务" width="520px">
      <el-form :model="form" label-width="90px">
        <el-form-item label="任务名称" required>
          <el-input v-model="form.name" placeholder="如：上午例行巡检" />
        </el-form-item>
        <el-form-item label="机器人" required>
          <el-select v-model="form.robotId" placeholder="选择机器人" style="width: 100%">
            <el-option
              v-for="robot in robots"
              :key="robot.id"
              :label="`${robot.name}（${robot.code}，${statusLabels[robot.status] || robot.status}）`"
              :value="robot.id"
              :disabled="!robot.enabled"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="路线" required>
          <el-select v-model="form.routeId" placeholder="选择路线" style="width: 100%" @change="onRouteChange">
            <el-option
              v-for="route in routes"
              :key="route.id"
              :label="`${route.name}（${route.pointCount} 个点位）${route.enabled ? '' : '（已停用）'}`"
              :value="route.id"
              :disabled="!route.enabled"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="执行方式">
          <el-radio-group v-model="form.scheduleType">
            <el-radio-button label="IMMEDIATE">立即执行</el-radio-button>
            <el-radio-button label="SCHEDULED">定时执行</el-radio-button>
          </el-radio-group>
        </el-form-item>
        <el-form-item v-if="form.scheduleType === 'SCHEDULED'" label="执行时间" required>
          <el-date-picker
            v-model="form.scheduledAt"
            type="datetime"
            value-format="YYYY-MM-DD HH:mm:ss"
            placeholder="选择执行时间"
            style="width: 100%"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submit">创建</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import StatusTag from '@/components/StatusTag.vue'
import { useAuthStore } from '@/stores/auth'
import { cancelTask, createTask, listTasks, type Task } from '@/api/task'
import { listRobots, type Robot } from '@/api/robot'
import { listRoutes, type RouteVO } from '@/api/route'

const auth = useAuthStore()
const router = useRouter()
const canWrite = computed(() => auth.hasPermission('task:write'))
const loading = ref(false)
const rows = ref<Task[]>([])
const total = ref(0)
const query = reactive({ page: 1, size: 10, keyword: '', status: '' })
const statusLabels: Record<string, string> = {
  PENDING: '待执行',
  RUNNING: '执行中',
  COMPLETED: '已完成',
  FAILED: '失败',
  CANCELLED: '已取消',
  ONLINE: '在线',
  OFFLINE: '离线',
  CHARGING: '充电中',
  FAULT: '故障'
}

const dialogVisible = ref(false)
const submitting = ref(false)
const robots = ref<Robot[]>([])
const routes = ref<RouteVO[]>([])
const form = reactive({
  name: '',
  robotId: undefined as number | undefined,
  routeId: undefined as number | undefined,
  scheduleType: 'IMMEDIATE',
  scheduledAt: ''
})

function percent(row: Task) {
  if (!row.totalPoints) return 0
  return Math.min(100, Math.round((row.completedPoints / row.totalPoints) * 100))
}

async function load() {
  loading.value = true
  try {
    const params: Record<string, unknown> = { page: query.page, size: query.size }
    if (query.keyword.trim()) params.keyword = query.keyword.trim()
    if (query.status) params.status = query.status
    const res = await listTasks(params)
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
  search()
}

async function openCreate() {
  form.name = ''
  form.robotId = undefined
  form.routeId = undefined
  form.scheduleType = 'IMMEDIATE'
  form.scheduledAt = ''
  const [robotRes, routeRes] = await Promise.all([
    listRobots({ page: 1, size: 100 }),
    listRoutes({ page: 1, size: 100 })
  ])
  robots.value = robotRes.list
  routes.value = routeRes.list
  dialogVisible.value = true
}

function onRouteChange() {
  if (form.name.trim()) return
  const route = routes.value.find((r) => r.id === form.routeId)
  if (!route) return
  const now = new Date()
  const pad = (n: number) => String(n).padStart(2, '0')
  form.name = `${route.name}-${pad(now.getMonth() + 1)}${pad(now.getDate())}${pad(now.getHours())}${pad(now.getMinutes())}`
}

async function submit() {
  if (!form.name.trim()) {
    ElMessage.warning('请输入任务名称')
    return
  }
  if (!form.robotId) {
    ElMessage.warning('请选择机器人')
    return
  }
  if (!form.routeId) {
    ElMessage.warning('请选择路线')
    return
  }
  if (form.scheduleType === 'SCHEDULED' && !form.scheduledAt) {
    ElMessage.warning('请选择定时执行时间')
    return
  }
  submitting.value = true
  try {
    const task = await createTask({
      name: form.name.trim(),
      robotId: form.robotId,
      routeId: form.routeId,
      scheduleType: form.scheduleType,
      scheduledAt: form.scheduleType === 'SCHEDULED' ? form.scheduledAt : null
    })
    ElMessage.success('任务已创建')
    dialogVisible.value = false
    router.push(`/tasks/${task.id}`)
  } finally {
    submitting.value = false
  }
}

function goDetail(row: Task) {
  router.push(`/tasks/${row.id}`)
}

async function cancel(row: Task) {
  try {
    await ElMessageBox.confirm(`确定取消任务「${row.name}」吗？`, '取消确认', { type: 'warning' })
  } catch {
    return
  }
  try {
    await cancelTask(row.id)
    ElMessage.success('任务已取消')
    load()
  } catch {
    // handled by interceptor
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

:deep(.el-table__row) {
  cursor: pointer;
}
</style>
