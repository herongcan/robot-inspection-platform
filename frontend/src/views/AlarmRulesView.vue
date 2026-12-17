<template>
  <div class="page-card">
    <div class="page-header">
      <h2 class="page-title">告警规则</h2>
      <el-button v-if="canWrite" type="primary" @click="openCreate">新增规则</el-button>
    </div>
    <el-alert
      type="info"
      :closable="false"
      show-icon
      title="自定义规则与点位内置阈值规则叠加生效：同一结果命中多条规则时，取级别最高（CRITICAL > WARNING）的一条；活动告警按 机器人+点位+规则 去重，读数恢复正常后自动恢复。"
      style="margin-bottom: 12px"
    />
    <el-form :inline="true" class="filters">
      <el-form-item label="关键字">
        <el-input v-model="query.keyword" placeholder="规则名称" clearable @keyup.enter="search" />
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
      <el-table-column prop="name" label="规则名称" min-width="150" />
      <el-table-column prop="pointName" label="点位" min-width="140" />
      <el-table-column label="条件" min-width="130">
        <template #default="{ row }">
          <code class="expr">{{ row.operator }} {{ row.threshold }}{{ row.valueType === 'NUMBER' ? (row.unit || '') : '' }}</code>
        </template>
      </el-table-column>
      <el-table-column label="级别" width="90">
        <template #default="{ row }">
          <el-tag :type="row.alarmLevel === 'CRITICAL' ? 'danger' : 'warning'" size="small">{{ row.alarmLevel === 'CRITICAL' ? '严重' : '警告' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="启用" width="80">
        <template #default="{ row }">
          <el-tag :type="row.enabled ? 'success' : 'info'" size="small">{{ row.enabled ? '启用' : '停用' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="remark" label="备注" min-width="160" show-overflow-tooltip />
      <el-table-column label="操作" width="140" fixed="right">
        <template #default="{ row }">
          <template v-if="canWrite">
            <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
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

    <el-dialog v-model="dialogVisible" :title="editingId ? '编辑告警规则' : '新增告警规则'" width="560px">
      <el-form label-width="90px">
        <el-form-item label="规则名称" required>
          <el-input v-model="form.name" placeholder="如：高温预警" />
        </el-form-item>
        <el-form-item label="巡检点位" required>
          <el-select v-model="form.pointId" placeholder="选择点位" filterable style="width: 100%" @change="onPointChange">
            <el-option
              v-for="point in points"
              :key="point.id"
              :label="`${point.name}（${point.pointType}，${point.valueType === 'BOOLEAN' ? '开关量' : '数值'}）`"
              :value="point.id"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="条件" required>
          <div class="condition-row">
            <el-select v-model="form.operator" style="width: 110px">
              <el-option v-for="op in operatorOptions" :key="op.value" :label="op.label" :value="op.value" />
            </el-select>
            <el-input-number
              v-model="form.threshold"
              :min="isBooleanPoint ? 0 : undefined"
              :max="isBooleanPoint ? 1 : undefined"
              :step="isBooleanPoint ? 1 : 1"
              :precision="isBooleanPoint ? 0 : 3"
              style="width: 150px"
            />
            <span v-if="isBooleanPoint" class="muted">开关量阈值只能是 0 或 1</span>
            <span v-else-if="selectedPoint?.unit" class="muted">{{ selectedPoint.unit }}</span>
          </div>
        </el-form-item>
        <el-form-item label="告警级别" required>
          <el-radio-group v-model="form.alarmLevel">
            <el-radio-button label="WARNING">警告</el-radio-button>
            <el-radio-button label="CRITICAL">严重</el-radio-button>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="启用">
          <el-switch v-model="form.enabled" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="form.remark" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submit">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { useAuthStore } from '@/stores/auth'
import {
  createAlarmRule,
  deleteAlarmRule,
  listAlarmRules,
  updateAlarmRule,
  type AlarmRule
} from '@/api/alarmRule'
import { listPoints, type Point } from '@/api/point'

const auth = useAuthStore()
const canWrite = computed(() => auth.hasPermission('alarm:write'))
const loading = ref(false)
const submitting = ref(false)
const rows = ref<AlarmRule[]>([])
const points = ref<Point[]>([])
const total = ref(0)
const query = reactive({ page: 1, size: 10, keyword: '', enabled: undefined as boolean | string | undefined })

const dialogVisible = ref(false)
const editingId = ref<number | null>(null)
const form = reactive({
  name: '',
  pointId: undefined as number | undefined,
  operator: 'GT',
  threshold: 0 as number | undefined,
  alarmLevel: 'WARNING',
  enabled: true,
  remark: ''
})

const selectedPoint = computed(() => points.value.find((point) => point.id === form.pointId))
const isBooleanPoint = computed(() => selectedPoint.value?.valueType === 'BOOLEAN')
const operatorOptions = computed(() =>
  isBooleanPoint.value
    ? [{ value: 'EQ', label: 'EQ (=)' }, { value: 'NE', label: 'NE (!=)' }]
    : [
        { value: 'GT', label: 'GT (>)' },
        { value: 'GTE', label: 'GTE (>=)' },
        { value: 'LT', label: 'LT (<)' },
        { value: 'LTE', label: 'LTE (<=)' },
        { value: 'EQ', label: 'EQ (=)' },
        { value: 'NE', label: 'NE (!=)' }
      ]
)

async function load() {
  loading.value = true
  try {
    const params: Record<string, unknown> = { page: query.page, size: query.size }
    if (query.keyword.trim()) params.keyword = query.keyword.trim()
    if (query.enabled !== undefined && query.enabled !== '') params.enabled = query.enabled
    const res = await listAlarmRules(params)
    rows.value = res.list
    total.value = res.total
  } finally {
    loading.value = false
  }
}

async function loadPoints() {
  const res = await listPoints({ page: 1, size: 100 })
  points.value = res.list
}

function search() {
  query.page = 1
  load()
}

function resetQuery() {
  query.keyword = ''
  query.enabled = undefined
  search()
}

function onPointChange() {
  if (isBooleanPoint.value) {
    if (form.operator !== 'EQ' && form.operator !== 'NE') form.operator = 'EQ'
    if (form.threshold !== 0 && form.threshold !== 1) form.threshold = 0
  }
}

function openCreate() {
  editingId.value = null
  Object.assign(form, { name: '', pointId: undefined, operator: 'GT', threshold: 0, alarmLevel: 'WARNING', enabled: true, remark: '' })
  dialogVisible.value = true
}

function openEdit(row: AlarmRule) {
  editingId.value = row.id
  Object.assign(form, {
    name: row.name,
    pointId: row.pointId,
    operator: row.operator,
    threshold: row.threshold,
    alarmLevel: row.alarmLevel,
    enabled: row.enabled,
    remark: row.remark || ''
  })
  dialogVisible.value = true
}

async function submit() {
  if (!form.name.trim()) {
    ElMessage.warning('请输入规则名称')
    return
  }
  if (!form.pointId) {
    ElMessage.warning('请选择巡检点位')
    return
  }
  if (form.threshold === undefined || form.threshold === null) {
    ElMessage.warning('请输入阈值')
    return
  }
  submitting.value = true
  try {
    const payload = {
      name: form.name.trim(),
      pointId: form.pointId,
      operator: form.operator,
      threshold: Number(form.threshold),
      alarmLevel: form.alarmLevel,
      enabled: form.enabled,
      remark: form.remark.trim() || null
    }
    if (editingId.value) {
      await updateAlarmRule(editingId.value, payload)
      ElMessage.success('规则已更新')
    } else {
      await createAlarmRule(payload)
      ElMessage.success('规则已创建')
    }
    dialogVisible.value = false
    load()
  } finally {
    submitting.value = false
  }
}

async function remove(row: AlarmRule) {
  try {
    await ElMessageBox.confirm(`确定删除告警规则「${row.name}」吗？`, '删除确认', { type: 'warning' })
  } catch {
    return
  }
  try {
    await deleteAlarmRule(row.id)
    ElMessage.success('规则已删除')
    load()
  } catch {
    // 由拦截器统一处理
  }
}

onMounted(() => {
  load()
  loadPoints()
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

.expr {
  font-size: 12px;
  color: #606266;
  background: #f5f7fa;
  padding: 2px 6px;
  border-radius: 4px;
}

.condition-row {
  display: flex;
  align-items: center;
  gap: 10px;
}
</style>
