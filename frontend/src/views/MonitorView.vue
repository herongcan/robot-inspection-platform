<template>
  <div ref="pageRef" class="monitor-page" :class="{ 'is-fullscreen': isFullscreen }">
    <div class="page-header">
      <h2 class="page-title">实时监控</h2>
      <div class="header-actions">
        <el-tag :type="wsConnected ? 'success' : 'info'" effect="plain" size="small">
          {{ wsConnected ? 'WebSocket 已连接' : '轮询兜底中' }}
        </el-tag>
        <el-button size="small" @click="toggleFullscreen">{{ isFullscreen ? '退出全屏' : '全屏监控' }}</el-button>
      </div>
    </div>

    <div class="stat-row">
      <div class="mini-card"><div class="mini-label">机器人在线</div><div class="mini-value">{{ overview.counts.robotOnline }} <small>/ {{ overview.counts.robotTotal }}</small></div></div>
      <div class="mini-card"><div class="mini-label">执行中任务</div><div class="mini-value">{{ overview.counts.taskRunning }}</div></div>
      <div class="mini-card"><div class="mini-label">待执行任务</div><div class="mini-value">{{ overview.counts.taskPending }}</div></div>
      <div class="mini-card"><div class="mini-label">刷新时间</div><div class="mini-value time">{{ lastRefresh }}</div></div>
    </div>

    <div class="monitor-body">
      <div class="page-card map-panel">
        <div class="panel-title">示意平面图 <span class="muted">（坐标 0–100，非真实地图）</span></div>
        <PlaneMap :points="mapPoints" :robots="mapRobots" />
      </div>
      <div class="page-card robot-panel">
        <div class="panel-title">机器人状态</div>
        <div v-if="overview.robots.length === 0" class="muted">暂无机器人</div>
        <div v-for="robot in overview.robots" :key="robot.id" class="robot-card">
          <div class="robot-head">
            <span class="robot-name">{{ robot.name }}</span>
            <StatusTag :status="robot.status" />
          </div>
          <div class="muted">{{ robot.code }} · 电量 {{ robot.battery }}% · 位置 ({{ fixed(robot.positionX) }}, {{ fixed(robot.positionY) }})</div>
          <el-progress :percentage="robot.battery" :stroke-width="6" :show-text="false" :status="robot.battery <= 20 ? 'exception' : undefined" />
        </div>
      </div>
    </div>

    <div class="page-card task-panel">
      <div class="panel-title">执行中任务 <span class="muted">{{ overview.runningTasks.length }} 个</span></div>
      <el-table :data="overview.runningTasks" size="small" @row-click="goTask">
        <el-table-column prop="taskNo" label="任务编号" width="190" />
        <el-table-column prop="name" label="任务名称" min-width="160" show-overflow-tooltip />
        <el-table-column prop="robotName" label="机器人" width="140" />
        <el-table-column prop="routeName" label="路线" width="160" show-overflow-tooltip />
        <el-table-column label="进度" width="180">
          <template #default="{ row }">{{ row.completedPoints }} / {{ row.totalPoints }}</template>
        </el-table-column>
        <el-table-column prop="currentPointName" label="当前点位" min-width="140" />
        <el-table-column label="状态" width="100"><template #default="{ row }"><StatusTag :status="row.status" /></template></el-table-column>
      </el-table>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import PlaneMap, { type MapPoint, type MapRobot } from '@/components/PlaneMap.vue'
import StatusTag from '@/components/StatusTag.vue'
import { getMonitorOverview, type MonitorOverview } from '@/api/monitor'
import { listPoints, type Point } from '@/api/point'
import { useWebSocket } from '@/composables/useWebSocket'

const router = useRouter()
const pageRef = ref<HTMLElement>()
const isFullscreen = ref(false)
const lastRefresh = ref('-')
const points = ref<Point[]>([])
const overview = reactive<MonitorOverview>({
  counts: { robotTotal: 0, robotOnline: 0, taskRunning: 0, taskPending: 0 },
  robots: [],
  runningTasks: [],
  pendingTasks: []
})
let timer: number | null = null
let loading = false

const mapPoints = computed<MapPoint[]>(() =>
  points.value
    .filter((p) => p.enabled)
    .map((p) => ({
      id: p.id,
      name: p.name,
      pointType: p.pointType,
      positionX: p.positionX,
      positionY: p.positionY,
      enabled: p.enabled
    }))
)
const mapRobots = computed<MapRobot[]>(() => overview.robots.map((r) => ({
  id: r.id,
  name: r.name,
  status: r.status,
  battery: r.battery,
  positionX: r.positionX,
  positionY: r.positionY
})))

const { connected: wsConnected } = useWebSocket((event) => {
  if (['robot.status', 'task.progress', 'alarm.created'].includes(event.type)) {
    loadOverview()
  }
})

async function loadOverview() {
  if (loading) return
  loading = true
  try {
    const [ov, pointRes] = await Promise.all([
      getMonitorOverview(),
      points.value.length ? Promise.resolve(null) : listPoints({ page: 1, size: 100 })
    ])
    overview.counts = ov.counts
    overview.robots = ov.robots
    overview.runningTasks = ov.runningTasks
    overview.pendingTasks = ov.pendingTasks
    if (pointRes) points.value = pointRes.list
    const now = new Date()
    const pad = (n: number) => String(n).padStart(2, '0')
    lastRefresh.value = `${pad(now.getHours())}:${pad(now.getMinutes())}:${pad(now.getSeconds())}`
  } catch {
    // handled by interceptor
  } finally {
    loading = false
  }
}

function fixed(value: number) {
  return Number(value ?? 0).toFixed(1)
}

function goTask(row: any) {
  router.push(`/tasks/${row.id}`)
}

async function toggleFullscreen() {
  try {
    if (!document.fullscreenElement) {
      await pageRef.value?.requestFullscreen?.()
      isFullscreen.value = true
    } else {
      await document.exitFullscreen()
      isFullscreen.value = false
    }
  } catch {
    ElMessage.warning('当前环境不支持全屏')
  }
}

function onFullscreenChange() {
  isFullscreen.value = Boolean(document.fullscreenElement)
}

onMounted(() => {
  loadOverview()
  timer = window.setInterval(loadOverview, 3000)
  document.addEventListener('fullscreenchange', onFullscreenChange)
})

onBeforeUnmount(() => {
  if (timer) window.clearInterval(timer)
  document.removeEventListener('fullscreenchange', onFullscreenChange)
})
</script>

<style scoped>
.monitor-page {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.monitor-page.is-fullscreen {
  background: #0b1220;
  padding: 16px;
  color: #e6eefc;
  overflow: auto;
}

.header-actions {
  display: flex;
  align-items: center;
  gap: 10px;
}

.stat-row {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(180px, 1fr));
  gap: 12px;
}

.mini-card {
  background: #fff;
  border-radius: 8px;
  padding: 14px 18px;
  box-shadow: 0 1px 4px rgba(0, 21, 41, 0.06);
}

.mini-label {
  color: #909399;
  font-size: 13px;
}

.mini-value {
  margin-top: 6px;
  font-size: 26px;
  font-weight: 700;
}

.mini-value small {
  font-size: 14px;
  color: #909399;
  font-weight: 400;
}

.mini-value.time {
  font-size: 18px;
}

.monitor-body {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 320px;
  gap: 14px;
}

.panel-title {
  font-size: 15px;
  font-weight: 600;
  margin-bottom: 10px;
}

.robot-panel {
  max-height: 520px;
  overflow: auto;
}

.robot-card {
  padding: 10px 0;
  border-bottom: 1px solid #f0f2f5;
}

.robot-card:last-child {
  border-bottom: none;
}

.robot-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 4px;
}

.robot-name {
  font-weight: 600;
}

.robot-card .el-progress {
  margin: 6px 0;
}

.task-panel :deep(.el-table__row) {
  cursor: pointer;
}

@media (max-width: 1100px) {
  .monitor-body {
    grid-template-columns: 1fr;
  }
}
</style>
