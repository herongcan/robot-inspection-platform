<template>
  <div class="dashboard">
    <div class="stat-grid">
      <el-card shadow="never" class="stat-card">
        <div class="stat-label">机器人在线率</div>
        <div class="stat-value">{{ percent(overview.robot.onlineRate) }}</div>
        <div class="stat-sub">在线 {{ overview.robot.online }} / 总数 {{ overview.robot.total }} · 充电中 {{ overview.robot.charging }} · 离线 {{ overview.robot.offline }}</div>
      </el-card>
      <el-card shadow="never" class="stat-card">
        <div class="stat-label">今日任务</div>
        <div class="stat-value">{{ overview.task.todayTotal }}</div>
        <div class="stat-sub">执行中 {{ overview.task.running }} · 完成 {{ overview.task.completedToday }} · 失败 {{ overview.task.failedToday }} · 成功率 {{ percent(overview.task.successRate) }}</div>
      </el-card>
      <el-card shadow="never" class="stat-card">
        <div class="stat-label">未关闭告警</div>
        <div class="stat-value danger">{{ overview.alarm.openTotal }}</div>
        <div class="stat-sub">严重 {{ overview.alarm.openCritical }} · 警告 {{ overview.alarm.openWarning }}</div>
      </el-card>
      <el-card shadow="never" class="stat-card">
        <div class="stat-label">今日新增告警</div>
        <div class="stat-value warning">{{ overview.alarm.todayTotal }}</div>
        <div class="stat-sub">近 7 天告警 {{ alarmTotal7d }} 条</div>
      </el-card>
    </div>

    <div class="chart-row">
      <el-card shadow="never" class="chart-card">
        <template #header>近 7 天告警趋势</template>
        <div ref="alarmChartRef" class="chart"></div>
      </el-card>
      <el-card shadow="never" class="chart-card">
        <template #header>近 7 天任务趋势</template>
        <div ref="taskChartRef" class="chart"></div>
      </el-card>
    </div>

    <el-card shadow="never">
      <template #header>
        <div class="card-header">
          <span>最近告警</span>
          <el-button link type="primary" @click="router.push('/alarms')">查看全部</el-button>
        </div>
      </template>
      <el-table :data="recentAlarms" size="small">
        <el-table-column prop="alarmNo" label="告警编号" width="190" />
        <el-table-column label="级别" width="90">
          <template #default="{ row }">
            <el-tag :type="row.alarmLevel === 'CRITICAL' ? 'danger' : 'warning'" size="small">{{ row.alarmLevel }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="title" label="标题" min-width="180" show-overflow-tooltip />
        <el-table-column prop="robotName" label="机器人" width="140" />
        <el-table-column label="状态" width="100">
          <template #default="{ row }"><StatusTag :status="row.status" /></template>
        </el-table-column>
        <el-table-column prop="createdAt" label="产生时间" width="170" />
      </el-table>
    </el-card>
  </div>
</template>

<script setup lang="ts">
import { nextTick, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import * as echarts from 'echarts'
import {
  getDashboardOverview,
  getAlarmTrend,
  getTaskTrend,
  type AlarmTrendPoint,
  type DashboardOverview,
  type TaskTrendPoint
} from '@/api/dashboard'
import { listAlarms, type Alarm } from '@/api/alarm'

const router = useRouter()
const overview = reactive<DashboardOverview>({
  robot: { total: 0, online: 0, charging: 0, offline: 0, fault: 0, onlineRate: 0 },
  task: { todayTotal: 0, running: 0, completedToday: 0, failedToday: 0, successRate: 0 },
  alarm: { openTotal: 0, openCritical: 0, openWarning: 0, todayTotal: 0 }
})
const recentAlarms = ref<Alarm[]>([])
const alarmTrend = ref<AlarmTrendPoint[]>([])
const taskTrend = ref<TaskTrendPoint[]>([])
const alarmChartRef = ref<HTMLElement>()
const taskChartRef = ref<HTMLElement>()
let alarmChart: echarts.ECharts | null = null
let taskChart: echarts.ECharts | null = null

const alarmTotal7d = ref(0)

function percent(value: number) {
  return `${(value * 100).toFixed(1)}%`
}

function renderCharts() {
  if (alarmChartRef.value) {
    alarmChart = alarmChart || echarts.init(alarmChartRef.value)
    alarmChart.setOption({
      tooltip: { trigger: 'axis' },
      legend: { data: ['警告', '严重'], top: 0 },
      grid: { left: 40, right: 20, top: 36, bottom: 30 },
      xAxis: { type: 'category', data: alarmTrend.value.map((p) => p.date.slice(5)) },
      yAxis: { type: 'value' },
      series: [
        { name: '警告', type: 'bar', stack: 'alarm', data: alarmTrend.value.map((p) => p.warning), itemStyle: { color: '#e6a23c' } },
        { name: '严重', type: 'bar', stack: 'alarm', data: alarmTrend.value.map((p) => p.critical), itemStyle: { color: '#f56c6c' } }
      ]
    })
  }
  if (taskChartRef.value) {
    taskChart = taskChart || echarts.init(taskChartRef.value)
    taskChart.setOption({
      tooltip: { trigger: 'axis' },
      legend: { data: ['总数', '完成', '失败'], top: 0 },
      grid: { left: 40, right: 20, top: 36, bottom: 30 },
      xAxis: { type: 'category', data: taskTrend.value.map((p) => p.date.slice(5)) },
      yAxis: { type: 'value' },
      series: [
        { name: '总数', type: 'line', smooth: true, data: taskTrend.value.map((p) => p.total), itemStyle: { color: '#409eff' } },
        { name: '完成', type: 'line', smooth: true, data: taskTrend.value.map((p) => p.completed), itemStyle: { color: '#67c23a' } },
        { name: '失败', type: 'line', smooth: true, data: taskTrend.value.map((p) => p.failed), itemStyle: { color: '#f56c6c' } }
      ]
    })
  }
}

function handleResize() {
  alarmChart?.resize()
  taskChart?.resize()
}

async function loadData() {
  const [ov, alarmTrendRes, taskTrendRes, alarmsRes] = await Promise.all([
    getDashboardOverview(),
    getAlarmTrend(7),
    getTaskTrend(7),
    listAlarms({ page: 1, size: 5 })
  ])
  Object.assign(overview.robot, ov.robot)
  Object.assign(overview.task, ov.task)
  Object.assign(overview.alarm, ov.alarm)
  alarmTrend.value = alarmTrendRes
  taskTrend.value = taskTrendRes
  alarmTotal7d.value = alarmTrendRes.reduce((sum, p) => sum + p.total, 0)
  recentAlarms.value = alarmsRes.list
  await nextTick()
  renderCharts()
}

onMounted(() => {
  loadData()
  window.addEventListener('resize', handleResize)
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', handleResize)
  alarmChart?.dispose()
  taskChart?.dispose()
})
</script>

<style scoped>
.dashboard {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.stat-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(220px, 1fr));
  gap: 14px;
}

.stat-card {
  border-radius: 8px;
}

.stat-label {
  color: #909399;
  font-size: 13px;
}

.stat-value {
  margin: 8px 0 6px;
  font-size: 28px;
  font-weight: 700;
  color: #303133;
}

.stat-value.danger { color: #f56c6c; }
.stat-value.warning { color: #e6a23c; }

.stat-sub {
  color: #909399;
  font-size: 12px;
  line-height: 1.6;
}

.chart-row {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 14px;
}

.chart {
  height: 280px;
}

.card-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

@media (max-width: 1000px) {
  .chart-row {
    grid-template-columns: 1fr;
  }
}
</style>
