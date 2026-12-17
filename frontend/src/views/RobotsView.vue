<template>
  <div class="page-card">
    <div class="page-header">
      <h2 class="page-title">机器人管理</h2>
      <el-button v-if="canWrite" type="primary" @click="openCreate">新增机器人</el-button>
    </div>
    <el-form :inline="true" class="filters">
      <el-form-item label="关键字">
        <el-input v-model="query.keyword" placeholder="编号/名称" clearable @keyup.enter="search" />
      </el-form-item>
      <el-form-item label="状态">
        <el-select v-model="query.status" clearable placeholder="全部" style="width: 120px">
          <el-option label="在线" value="ONLINE" />
          <el-option label="离线" value="OFFLINE" />
          <el-option label="充电中" value="CHARGING" />
          <el-option label="故障" value="FAULT" />
        </el-select>
      </el-form-item>
      <el-form-item label="启用">
        <el-select v-model="query.enabled" clearable placeholder="全部" style="width: 100px">
          <el-option label="启用" :value="true" />
          <el-option label="停用" :value="false" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-button type="primary" @click="search">查询</el-button>
        <el-button @click="resetQuery">重置</el-button>
      </el-form-item>
    </el-form>

    <el-table v-loading="loading" :data="rows" stripe>
      <el-table-column prop="code" label="编号" width="120" />
      <el-table-column prop="name" label="名称" min-width="140" />
      <el-table-column prop="model" label="型号" width="100" />
      <el-table-column label="协议" width="90">
        <template #default="{ row }">
          <el-tag effect="plain" size="small" :type="row.protocol === 'MQTT' ? 'success' : row.protocol === 'TCP' ? 'warning' : 'primary'">{{ row.protocol || 'MQTT' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="100">
        <template #default="{ row }"><StatusTag :status="row.status" /></template>
      </el-table-column>
      <el-table-column label="电量" width="80">
        <template #default="{ row }">{{ row.battery }}%</template>
      </el-table-column>
      <el-table-column label="当前任务" min-width="150">
        <template #default="{ row }">
          <span v-if="row.activeTask">{{ row.activeTask.name }}（{{ row.activeTask.completedPoints }}/{{ row.activeTask.totalPoints }}）</span>
          <span v-else class="muted">-</span>
        </template>
      </el-table-column>
      <el-table-column prop="lastHeartbeatAt" label="最近心跳" width="170">
        <template #default="{ row }">{{ row.lastHeartbeatAt || '-' }}</template>
      </el-table-column>
      <el-table-column label="启用" width="80">
        <template #default="{ row }"><el-tag :type="row.enabled ? 'success' : 'info'" size="small">{{ row.enabled ? '启用' : '停用' }}</el-tag></template>
      </el-table-column>
      <el-table-column label="操作" width="290" fixed="right">
        <template #default="{ row }">
          <el-button v-if="canCommand" link type="primary" @click="openCommands(row)">指令</el-button>
          <el-button link type="primary" @click="openTelemetry(row)">遥测</el-button>
          <template v-if="canWrite">
            <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button link type="warning" @click="rotateToken(row)">重置令牌</el-button>
            <el-button link type="danger" @click="remove(row)">删除</el-button>
          </template>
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

    <el-dialog v-model="dialogVisible" :title="editingId ? '编辑机器人' : '新增机器人'" width="480px">
      <el-form ref="formRef" :model="form" :rules="rules" label-width="86px">
        <el-form-item label="机器人编号" prop="code"><el-input v-model="form.code" placeholder="如 RBT-001" /></el-form-item>
        <el-form-item label="名称" prop="name"><el-input v-model="form.name" /></el-form-item>
        <el-form-item label="型号"><el-input v-model="form.model" /></el-form-item>
        <el-form-item label="设备协议">
          <el-select v-model="form.protocol" style="width: 100%">
            <el-option label="MQTT（心跳/指令/ACK，任务与图片走 HTTP）" value="MQTT" />
            <el-option label="TCP（行协议心跳/指令/ACK，任务与图片走 HTTP）" value="TCP" />
            <el-option label="HTTP（心跳 + 指令轮询/ACK，任务与图片走 HTTP）" value="HTTP" />
          </el-select>
        </el-form-item>
        <el-form-item label="备注"><el-input v-model="form.remark" /></el-form-item>
        <el-form-item v-if="editingId" label="启用"><el-switch v-model="form.enabled" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submit">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="tokenVisible" title="设备接入令牌" width="520px">
      <el-alert type="warning" :closable="false" show-icon title="令牌仅本次展示，请立即保存；旧令牌在重置后立即失效。" />
      <div class="token-box">
        <code>{{ tokenValue }}</code>
        <el-button type="primary" size="small" @click="copyToken">复制</el-button>
      </div>
      <template #footer><el-button type="primary" @click="tokenVisible = false">我已保存</el-button></template>
    </el-dialog>

    <el-dialog v-model="commandsVisible" :title="`设备指令 - ${currentRobot?.name || ''}`" width="760px">
      <div class="command-bar">
        <el-select v-model="commandType" style="width: 190px">
          <el-option label="开始充电 START_CHARGE" value="START_CHARGE" />
          <el-option label="停止充电 STOP_CHARGE" value="STOP_CHARGE" />
        </el-select>
        <el-button type="primary" :loading="commandSending" :disabled="currentRobot?.status === 'OFFLINE'" @click="sendCommand">下发指令</el-button>
        <el-button @click="loadCommands">刷新</el-button>
        <span class="muted">指令经 MQTT 下发，等待设备 ACK</span>
      </div>
      <el-table :data="commands" size="small" max-height="320">
        <el-table-column prop="commandNo" label="指令编号" width="180" />
        <el-table-column label="类型" width="130">
          <template #default="{ row }">{{ row.type === 'START_CHARGE' ? '开始充电' : '停止充电' }}</template>
        </el-table-column>
        <el-table-column label="状态" width="100">
          <template #default="{ row }"><StatusTag :status="row.status" /></template>
        </el-table-column>
        <el-table-column prop="resultMessage" label="结果说明" min-width="150" />
        <el-table-column prop="ackedAt" label="ACK 时间" width="165" />
      </el-table>
    </el-dialog>

    <el-drawer v-model="telemetryVisible" :title="`遥测曲线 - ${currentRobot?.name || ''}`" size="640px" @closed="disposeTelemetry">
      <div class="telemetry-bar">
        <span>聚合粒度</span>
        <el-radio-group v-model="telemetryInterval" size="small" @change="loadTelemetry">
          <el-radio-button label="1m">1 分钟</el-radio-button>
          <el-radio-button label="5m">5 分钟</el-radio-button>
          <el-radio-button label="1h">1 小时</el-radio-button>
        </el-radio-group>
        <el-button size="small" @click="loadTelemetry">刷新</el-button>
      </div>
      <div v-if="telemetryPoints.length === 0" class="muted" style="padding: 12px 0">近 1 小时暂无遥测数据</div>
      <div ref="telemetryChartRef" class="telemetry-chart"></div>
    </el-drawer>
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import * as echarts from 'echarts'
import StatusTag from '@/components/StatusTag.vue'
import { useAuthStore } from '@/stores/auth'
import {
  createCommand,
  createRobot,
  deleteRobot,
  getTelemetry,
  listCommands,
  listRobots,
  rotateRobotToken,
  updateRobot,
  type Command,
  type Robot,
  type TelemetryPoint
} from '@/api/robot'

const auth = useAuthStore()
const canWrite = computed(() => auth.hasPermission('robot:write'))
const canCommand = computed(() => auth.hasPermission('robot:command'))
const loading = ref(false)
const submitting = ref(false)
const rows = ref<Robot[]>([])
const total = ref(0)
const query = reactive({ page: 1, size: 10, keyword: '', status: '', enabled: undefined as boolean | string | undefined })

const dialogVisible = ref(false)
const editingId = ref<number | null>(null)
const formRef = ref<FormInstance>()
const form = reactive({ code: '', name: '', model: '', protocol: 'MQTT', remark: '', enabled: true })
const rules: FormRules = {
  code: [
    { required: true, message: '请输入机器人编号', trigger: 'blur' },
    { pattern: /^[A-Za-z0-9_-]{1,50}$/, message: '只能包含字母、数字、- 和 _', trigger: 'blur' }
  ],
  name: [{ required: true, message: '请输入机器人名称', trigger: 'blur' }]
}

const tokenVisible = ref(false)
const tokenValue = ref('')
const currentRobot = ref<Robot | null>(null)

const commandsVisible = ref(false)
const commandType = ref('START_CHARGE')
const commandSending = ref(false)
const commands = ref<Command[]>([])

const telemetryVisible = ref(false)
const telemetryInterval = ref('1m')
const telemetryPoints = ref<TelemetryPoint[]>([])
const telemetryChartRef = ref<HTMLElement>()
let telemetryChart: echarts.ECharts | null = null
let commandTimer: number | null = null

async function load() {
  loading.value = true
  try {
    const params: Record<string, unknown> = { page: query.page, size: query.size }
    if (query.keyword.trim()) params.keyword = query.keyword.trim()
    if (query.status) params.status = query.status
    if (query.enabled !== undefined && query.enabled !== '') params.enabled = query.enabled
    const res = await listRobots(params)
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
  query.enabled = undefined
  search()
}

function openCreate() {
  editingId.value = null
  Object.assign(form, { code: '', name: '', model: '', protocol: 'MQTT', remark: '', enabled: true })
  formRef.value?.clearValidate()
  dialogVisible.value = true
}

function openEdit(row: Robot) {
  editingId.value = row.id
  Object.assign(form, { code: row.code, name: row.name, model: row.model || '', protocol: row.protocol || 'MQTT', remark: row.remark || '', enabled: row.enabled })
  formRef.value?.clearValidate()
  dialogVisible.value = true
}

async function submit() {
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) return
  submitting.value = true
  try {
    if (editingId.value) {
      await updateRobot(editingId.value, {
        code: form.code.trim(),
        name: form.name.trim(),
        model: form.model.trim() || null,
        protocol: form.protocol,
        remark: form.remark.trim() || null,
        enabled: form.enabled
      })
      ElMessage.success('机器人已更新')
      dialogVisible.value = false
    } else {
      const created = await createRobot({
        code: form.code.trim(),
        name: form.name.trim(),
        model: form.model.trim() || null,
        protocol: form.protocol,
        remark: form.remark.trim() || null
      })
      ElMessage.success('机器人已创建')
      dialogVisible.value = false
      if (created.deviceToken) {
        tokenValue.value = created.deviceToken
        tokenVisible.value = true
      }
    }
    load()
  } finally {
    submitting.value = false
  }
}

async function rotateToken(row: Robot) {
  try {
    await ElMessageBox.confirm(`重置后「${row.name}」的旧设备令牌立即失效，确定继续吗？`, '重置设备令牌', { type: 'warning' })
  } catch {
    return
  }
  try {
    const res = await rotateRobotToken(row.id)
    tokenValue.value = res.deviceToken
    tokenVisible.value = true
    load()
  } catch {
    // 由拦截器统一处理
  }
}

async function remove(row: Robot) {
  try {
    await ElMessageBox.confirm(`确定删除机器人「${row.name}」吗？`, '删除确认', { type: 'warning' })
  } catch {
    return
  }
  try {
    await deleteRobot(row.id)
    ElMessage.success('机器人已删除')
    load()
  } catch {
    // 由拦截器统一处理
  }
}

async function copyToken() {
  try {
    await navigator.clipboard.writeText(tokenValue.value)
    ElMessage.success('已复制到剪贴板')
  } catch {
    ElMessage.warning('复制失败，请手动选择复制')
  }
}

async function openCommands(row: Robot) {
  currentRobot.value = row
  commandType.value = 'START_CHARGE'
  commands.value = []
  commandsVisible.value = true
  await loadCommands()
}

async function loadCommands() {
  if (!currentRobot.value) return
  try {
    const res = await listCommands(currentRobot.value.id, { page: 1, size: 20 })
    commands.value = res.list
  } catch {
    // 由拦截器统一处理
  }
}

async function sendCommand() {
  if (!currentRobot.value) return
  commandSending.value = true
  try {
    await createCommand(currentRobot.value.id, { type: commandType.value })
    ElMessage.success('指令已下发，等待设备 ACK')
    if (commandTimer) window.clearTimeout(commandTimer)
    commandTimer = window.setTimeout(() => {
      loadCommands()
      load()
    }, 1500)
  } finally {
    commandSending.value = false
  }
}

async function openTelemetry(row: Robot) {
  currentRobot.value = row
  telemetryInterval.value = '1m'
  telemetryPoints.value = []
  telemetryVisible.value = true
  await nextTick()
  loadTelemetry()
}

async function loadTelemetry() {
  if (!currentRobot.value) return
  try {
    const series = await getTelemetry(currentRobot.value.id, { interval: telemetryInterval.value })
    telemetryPoints.value = series.points || []
    await nextTick()
    renderTelemetry()
  } catch {
    // 由拦截器统一处理
  }
}

function renderTelemetry() {
  if (!telemetryChartRef.value) return
  telemetryChart = telemetryChart || echarts.init(telemetryChartRef.value)
  const points = telemetryPoints.value
  telemetryChart.setOption({
    tooltip: { trigger: 'axis' },
    legend: { data: ['电量', 'X 坐标', 'Y 坐标'], top: 0 },
    grid: { left: 42, right: 20, top: 36, bottom: 42 },
    xAxis: { type: 'category', data: points.map((p) => p.ts.slice(11, 16)) },
    yAxis: { type: 'value', min: 0, max: 100 },
    series: [
      { name: '电量', type: 'line', smooth: true, data: points.map((p) => p.battery), itemStyle: { color: '#67c23a' } },
      { name: 'X 坐标', type: 'line', smooth: true, data: points.map((p) => p.positionX), itemStyle: { color: '#409eff' } },
      { name: 'Y 坐标', type: 'line', smooth: true, data: points.map((p) => p.positionY), itemStyle: { color: '#e6a23c' } }
    ]
  }, true)
}

function disposeTelemetry() {
  telemetryChart?.dispose()
  telemetryChart = null
}

function handleResize() {
  telemetryChart?.resize()
}

onMounted(() => {
  load()
  window.addEventListener('resize', handleResize)
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', handleResize)
  if (commandTimer) window.clearTimeout(commandTimer)
  telemetryChart?.dispose()
})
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

.token-box {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-top: 14px;
  padding: 12px;
  background: #f5f7fa;
  border-radius: 6px;
  word-break: break-all;
}

.token-box code {
  flex: 1;
  font-size: 13px;
}

.command-bar {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 12px;
}

.telemetry-bar {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 12px;
}

.telemetry-chart {
  width: 100%;
  height: 340px;
}
</style>
