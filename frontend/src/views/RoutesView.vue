<template>
  <div class="page-card">
    <div class="page-header">
      <h2 class="page-title">路线管理</h2>
      <el-button v-if="canWrite" type="primary" @click="openCreate">新增路线</el-button>
    </div>
    <el-form :inline="true" class="filters">
      <el-form-item label="关键字">
        <el-input v-model="query.keyword" placeholder="路线名称" clearable @keyup.enter="search" />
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
      <el-table-column prop="name" label="路线名称" min-width="160" />
      <el-table-column prop="description" label="描述" min-width="200" show-overflow-tooltip />
      <el-table-column prop="pointCount" label="点位数" width="90" />
      <el-table-column label="启用" width="90">
        <template #default="{ row }"><el-tag :type="row.enabled ? 'success' : 'info'" size="small">{{ row.enabled ? '启用' : '停用' }}</el-tag></template>
      </el-table-column>
      <el-table-column prop="updatedAt" label="更新时间" min-width="170" />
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

    <el-dialog v-model="dialogVisible" :title="editingId ? '编辑路线' : '新增路线'" width="760px">
      <el-form ref="formRef" :model="form" :rules="rules" label-width="86px">
        <el-form-item label="路线名称" prop="name"><el-input v-model="form.name" /></el-form-item>
        <el-form-item label="描述"><el-input v-model="form.description" /></el-form-item>
        <el-form-item label="启用"><el-switch v-model="form.enabled" /></el-form-item>
        <el-form-item label="路线点位">
          <div class="route-points">
            <div v-if="selected.length === 0" class="muted">至少添加一个点位</div>
            <div v-for="(item, index) in selected" :key="index" class="point-row">
              <span class="seq">{{ index + 1 }}</span>
              <el-select v-model="item.pointId" filterable placeholder="选择点位" style="flex: 1">
                <el-option
                  v-for="point in availablePoints"
                  :key="point.id"
                  :label="`${point.code} · ${point.name}${point.enabled ? '' : '（已停用）'}`"
                  :value="point.id"
                />
              </el-select>
              <el-input-number v-model="item.dwellSeconds" :min="1" :max="60" :step="1" style="width: 110px" />
              <el-button :disabled="index === 0" size="small" @click="move(index, -1)">上移</el-button>
              <el-button :disabled="index === selected.length - 1" size="small" @click="move(index, 1)">下移</el-button>
              <el-button type="danger" size="small" @click="selected.splice(index, 1)">移除</el-button>
            </div>
            <el-button type="primary" plain size="small" @click="addPoint">+ 添加点位</el-button>
          </div>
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
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import { useAuthStore } from '@/stores/auth'
import { createRoute, deleteRoute, getRoute, listRoutes, updateRoute, type RouteVO } from '@/api/route'
import { listPoints, type Point } from '@/api/point'

const auth = useAuthStore()
const canWrite = computed(() => auth.hasPermission('route:write'))
const loading = ref(false)
const submitting = ref(false)
const rows = ref<RouteVO[]>([])
const total = ref(0)
const points = ref<Point[]>([])
const query = reactive({ page: 1, size: 10, keyword: '', enabled: undefined as boolean | string | undefined })

const dialogVisible = ref(false)
const editingId = ref<number | null>(null)
const formRef = ref<FormInstance>()
const form = reactive({ name: '', description: '', enabled: true })
const selected = ref<{ pointId: number | null; dwellSeconds: number }[]>([])
const rules: FormRules = {
  name: [{ required: true, message: '请输入路线名称', trigger: 'blur' }]
}

const availablePoints = computed(() =>
  points.value.filter((p) => p.enabled || selected.value.some((item) => item.pointId === p.id))
)

async function load() {
  loading.value = true
  try {
    const params: Record<string, unknown> = { page: query.page, size: query.size }
    if (query.keyword.trim()) params.keyword = query.keyword.trim()
    if (query.enabled !== undefined && query.enabled !== '') params.enabled = query.enabled
    const res = await listRoutes(params)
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

function openCreate() {
  editingId.value = null
  Object.assign(form, { name: '', description: '', enabled: true })
  selected.value = []
  formRef.value?.clearValidate()
  dialogVisible.value = true
}

async function openEdit(row: RouteVO) {
  editingId.value = row.id
  const detail = await getRoute(row.id)
  Object.assign(form, { name: detail.name, description: detail.description || '', enabled: detail.enabled })
  selected.value = detail.points.map((p) => ({ pointId: p.pointId, dwellSeconds: p.dwellSeconds }))
  formRef.value?.clearValidate()
  dialogVisible.value = true
}

function addPoint() {
  selected.value.push({ pointId: null, dwellSeconds: 3 })
}

function move(index: number, delta: number) {
  const target = index + delta
  if (target < 0 || target >= selected.value.length) return
  const temp = selected.value[index]
  selected.value[index] = selected.value[target]
  selected.value[target] = temp
}

async function submit() {
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) return
  if (selected.value.length === 0) {
    ElMessage.warning('路线至少包含一个点位')
    return
  }
  if (selected.value.some((item) => !item.pointId)) {
    ElMessage.warning('请为每个位置选择点位')
    return
  }
  submitting.value = true
  try {
    const payload = {
      name: form.name.trim(),
      description: form.description.trim() || null,
      enabled: form.enabled,
      points: selected.value.map((item) => ({ pointId: item.pointId, dwellSeconds: item.dwellSeconds }))
    }
    if (editingId.value) {
      await updateRoute(editingId.value, payload)
      ElMessage.success('路线已更新')
    } else {
      await createRoute(payload)
      ElMessage.success('路线已创建')
    }
    dialogVisible.value = false
    load()
  } finally {
    submitting.value = false
  }
}

async function remove(row: RouteVO) {
  try {
    await ElMessageBox.confirm(`确定删除路线「${row.name}」吗？`, '删除确认', { type: 'warning' })
  } catch {
    return
  }
  try {
    await deleteRoute(row.id)
    ElMessage.success('路线已删除')
    load()
  } catch {
    // handled by interceptor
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

.route-points {
  width: 100%;
}

.point-row {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 8px;
}

.seq {
  width: 22px;
  text-align: center;
  color: #909399;
}
</style>
