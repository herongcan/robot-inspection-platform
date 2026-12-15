<template>
  <div class="page-card">
    <div class="page-header">
      <h2 class="page-title">点位管理</h2>
      <el-button v-if="canWrite" type="primary" @click="openCreate">新增点位</el-button>
    </div>
    <el-form :inline="true" class="filters">
      <el-form-item label="关键字">
        <el-input v-model="query.keyword" placeholder="编号/名称" clearable @keyup.enter="search" />
      </el-form-item>
      <el-form-item label="点位类型">
        <el-select v-model="query.pointType" clearable placeholder="全部" style="width: 150px">
          <el-option v-for="type in types" :key="type" :label="type" :value="type" />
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
      <el-table-column prop="code" label="编号" min-width="120" />
      <el-table-column prop="name" label="名称" min-width="140" />
      <el-table-column prop="pointType" label="点位类型" width="120" />
      <el-table-column label="读数类型" width="100">
        <template #default="{ row }">
          <el-tag :type="row.valueType === 'NUMBER' ? 'primary' : 'success'" effect="plain">{{ row.valueType === 'NUMBER' ? '数值' : '开关量' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="正常范围 / 期望值" min-width="150">
        <template #default="{ row }">
          <span v-if="row.valueType === 'NUMBER'">{{ rangeText(row.normalMin, row.normalMax) }} {{ row.unit || '' }}</span>
          <span v-else>期望值 {{ row.expectedValue }}</span>
        </template>
      </el-table-column>
      <el-table-column label="临界范围" min-width="150">
        <template #default="{ row }">
          <span v-if="row.valueType === 'NUMBER'">{{ rangeText(row.criticalMin, row.criticalMax) }}</span>
          <span v-else>-</span>
        </template>
      </el-table-column>
      <el-table-column label="拍照" width="80">
        <template #default="{ row }"><el-tag :type="row.captureImage ? 'success' : 'info'" size="small">{{ row.captureImage ? '是' : '否' }}</el-tag></template>
      </el-table-column>
      <el-table-column label="坐标" width="110">
        <template #default="{ row }">({{ row.positionX }}, {{ row.positionY }})</template>
      </el-table-column>
      <el-table-column label="启用" width="80">
        <template #default="{ row }"><el-tag :type="row.enabled ? 'success' : 'info'" size="small">{{ row.enabled ? '启用' : '停用' }}</el-tag></template>
      </el-table-column>
      <el-table-column v-if="canWrite" label="操作" width="140" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
          <el-button link type="danger" @click="remove(row)">删除</el-button>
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

    <el-dialog v-model="dialogVisible" :title="editingId ? '编辑点位' : '新增点位'" width="640px">
      <el-form ref="formRef" :model="form" :rules="rules" label-width="98px">
        <el-row :gutter="14">
          <el-col :span="12">
            <el-form-item label="点位编号" prop="code"><el-input v-model="form.code" /></el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="点位名称" prop="name"><el-input v-model="form.name" /></el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="点位类型" prop="pointType">
              <el-select v-model="form.pointType" filterable allow-create default-first-option placeholder="选择或输入类型" style="width: 100%">
                <el-option v-for="type in types" :key="type" :label="type" :value="type" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="读数类型" prop="valueType">
              <el-radio-group v-model="form.valueType">
                <el-radio-button label="NUMBER">数值</el-radio-button>
                <el-radio-button label="BOOLEAN">开关量</el-radio-button>
              </el-radio-group>
            </el-form-item>
          </el-col>
        </el-row>

        <template v-if="form.valueType === 'NUMBER'">
          <el-row :gutter="14">
            <el-col :span="12">
              <el-form-item label="单位"><el-input v-model="form.unit" placeholder="如 ℃ / % / kV" /></el-form-item>
            </el-col>
          </el-row>
          <el-row :gutter="14">
            <el-col :span="12"><el-form-item label="正常下限"><el-input v-model="form.normalMin" type="number" placeholder="可为空" /></el-form-item></el-col>
            <el-col :span="12"><el-form-item label="正常上限"><el-input v-model="form.normalMax" type="number" placeholder="可为空" /></el-form-item></el-col>
            <el-col :span="12"><el-form-item label="临界下限"><el-input v-model="form.criticalMin" type="number" placeholder="可为空" /></el-form-item></el-col>
            <el-col :span="12"><el-form-item label="临界上限"><el-input v-model="form.criticalMax" type="number" placeholder="可为空" /></el-form-item></el-col>
          </el-row>
        </template>
        <template v-else>
          <el-form-item label="期望值" prop="expectedValue">
            <el-radio-group v-model="form.expectedValue">
              <el-radio :label="0">0（关闭/正常）</el-radio>
              <el-radio :label="1">1（开启/异常）</el-radio>
            </el-radio-group>
          </el-form-item>
        </template>

        <el-row :gutter="14">
          <el-col :span="12"><el-form-item label="示意坐标 X"><el-input-number v-model="form.positionX" :min="0" :max="100" style="width: 100%" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="示意坐标 Y"><el-input-number v-model="form.positionY" :min="0" :max="100" style="width: 100%" /></el-form-item></el-col>
        </el-row>
        <el-form-item label="是否拍照">
          <el-switch v-model="form.captureImage" />
        </el-form-item>
        <el-form-item label="启用">
          <el-switch v-model="form.enabled" />
        </el-form-item>
        <el-form-item label="备注"><el-input v-model="form.remark" /></el-form-item>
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
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import { useAuthStore } from '@/stores/auth'
import {
  createPoint,
  deletePoint,
  getPointTypes,
  listPoints,
  updatePoint,
  type Point
} from '@/api/point'

const auth = useAuthStore()
const canWrite = computed(() => auth.hasPermission('point:write'))
const loading = ref(false)
const submitting = ref(false)
const rows = ref<Point[]>([])
const total = ref(0)
const types = ref<string[]>([])
const query = reactive({ page: 1, size: 10, keyword: '', pointType: '', enabled: undefined as boolean | string | undefined })

const dialogVisible = ref(false)
const editingId = ref<number | null>(null)
const formRef = ref<FormInstance>()
const form = reactive({
  code: '',
  name: '',
  pointType: '',
  valueType: 'NUMBER',
  unit: '',
  normalMin: '',
  normalMax: '',
  criticalMin: '',
  criticalMax: '',
  expectedValue: 0,
  captureImage: true,
  positionX: 50,
  positionY: 50,
  enabled: true,
  remark: ''
})
const rules: FormRules = {
  code: [{ required: true, message: '请输入点位编号', trigger: 'blur' }],
  name: [{ required: true, message: '请输入点位名称', trigger: 'blur' }],
  pointType: [{ required: true, message: '请选择或输入点位类型', trigger: 'change' }],
  valueType: [{ required: true, message: '请选择读数类型', trigger: 'change' }]
}

function rangeText(min?: number | null, max?: number | null) {
  if (min == null && max == null) return '-'
  return `[${min ?? '-∞'}, ${max ?? '+∞'}]`
}

function toText(value?: number | null) {
  return value == null ? '' : String(value)
}

function toNumberOrNull(value: string | number | null | undefined) {
  if (value === '' || value === null || value === undefined) return null
  return Number(value)
}

async function load() {
  loading.value = true
  try {
    const params: Record<string, unknown> = { page: query.page, size: query.size }
    if (query.keyword.trim()) params.keyword = query.keyword.trim()
    if (query.pointType) params.pointType = query.pointType
    if (query.enabled !== undefined && query.enabled !== '') params.enabled = query.enabled
    const res = await listPoints(params)
    rows.value = res.list
    total.value = res.total
  } finally {
    loading.value = false
  }
}

async function loadTypes() {
  types.value = await getPointTypes()
}

function search() {
  query.page = 1
  load()
}

function resetQuery() {
  query.keyword = ''
  query.pointType = ''
  query.enabled = undefined
  search()
}

function openCreate() {
  editingId.value = null
  Object.assign(form, {
    code: '', name: '', pointType: '', valueType: 'NUMBER', unit: '',
    normalMin: '', normalMax: '', criticalMin: '', criticalMax: '',
    expectedValue: 0, captureImage: true, positionX: 50, positionY: 50, enabled: true, remark: ''
  })
  formRef.value?.clearValidate()
  dialogVisible.value = true
}

function openEdit(row: Point) {
  editingId.value = row.id
  Object.assign(form, {
    code: row.code,
    name: row.name,
    pointType: row.pointType,
    valueType: row.valueType,
    unit: row.unit || '',
    normalMin: toText(row.normalMin),
    normalMax: toText(row.normalMax),
    criticalMin: toText(row.criticalMin),
    criticalMax: toText(row.criticalMax),
    expectedValue: row.expectedValue ?? 0,
    captureImage: row.captureImage,
    positionX: row.positionX,
    positionY: row.positionY,
    enabled: row.enabled,
    remark: row.remark || ''
  })
  formRef.value?.clearValidate()
  dialogVisible.value = true
}

async function submit() {
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) return
  submitting.value = true
  try {
    const isNumber = form.valueType === 'NUMBER'
    const payload: Record<string, unknown> = {
      code: form.code.trim(),
      name: form.name.trim(),
      pointType: form.pointType.trim(),
      valueType: form.valueType,
      unit: isNumber ? (form.unit.trim() || null) : null,
      normalMin: isNumber ? toNumberOrNull(form.normalMin) : null,
      normalMax: isNumber ? toNumberOrNull(form.normalMax) : null,
      criticalMin: isNumber ? toNumberOrNull(form.criticalMin) : null,
      criticalMax: isNumber ? toNumberOrNull(form.criticalMax) : null,
      expectedValue: isNumber ? null : Number(form.expectedValue),
      captureImage: form.captureImage,
      positionX: Number(form.positionX),
      positionY: Number(form.positionY),
      enabled: form.enabled,
      remark: form.remark || null
    }
    if (editingId.value) {
      await updatePoint(editingId.value, payload)
      ElMessage.success('点位已更新')
    } else {
      await createPoint(payload)
      ElMessage.success('点位已创建')
    }
    dialogVisible.value = false
    load()
    loadTypes()
  } finally {
    submitting.value = false
  }
}

async function remove(row: Point) {
  try {
    await ElMessageBox.confirm(`确定删除点位「${row.name}」吗？`, '删除确认', { type: 'warning' })
  } catch {
    return
  }
  try {
    await deletePoint(row.id)
    ElMessage.success('点位已删除')
    load()
  } catch {
    // handled by interceptor
  }
}

onMounted(() => {
  load()
  loadTypes()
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
</style>
