<template>
  <div class="page-card">
    <div class="page-header">
      <h2 class="page-title">巡检计划</h2>
      <el-button v-if="canWrite" type="primary" @click="openCreate">新增计划</el-button>
    </div>
    <el-form :inline="true" class="filters">
      <el-form-item label="关键字">
        <el-input v-model="query.keyword" placeholder="计划名称" clearable @keyup.enter="search" />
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
      <el-table-column prop="name" label="计划名称" min-width="150" />
      <el-table-column prop="routeName" label="路线" min-width="130" show-overflow-tooltip />
      <el-table-column label="cron" min-width="140">
        <template #default="{ row }"><code class="cron">{{ row.cron }}</code></template>
      </el-table-column>
      <el-table-column label="启用" width="80">
        <template #default="{ row }">
          <el-tag :type="row.enabled ? 'success' : 'info'" size="small">{{ row.enabled ? '启用' : '停用' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="下次触发" width="170">
        <template #default="{ row }">{{ row.nextFireAt || '-' }}</template>
      </el-table-column>
      <el-table-column label="最近触发" width="170">
        <template #default="{ row }">{{ row.lastFiredAt || '-' }}</template>
      </el-table-column>
      <el-table-column prop="lastResult" label="最近结果" min-width="220" show-overflow-tooltip />
      <el-table-column v-if="canWrite" label="操作" width="210" fixed="right">
        <template #default="{ row }">
          <el-button link type="success" @click="runNow(row)">立即执行</el-button>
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

    <el-dialog v-model="dialogVisible" :title="editingId ? '编辑巡检计划' : '新增巡检计划'" width="560px">
      <el-form label-width="90px">
        <el-form-item label="计划名称" required>
          <el-input v-model="form.name" placeholder="如：每日例行巡检" />
        </el-form-item>
        <el-form-item label="巡检路线" required>
          <el-select v-model="form.routeId" placeholder="选择路线" style="width: 100%">
            <el-option
              v-for="route in routes"
              :key="route.id"
              :label="`${route.name}（${route.pointCount} 个点位）`"
              :value="route.id"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="cron" required>
          <el-input v-model="form.cron" placeholder="0 0 9 * * *" />
          <div class="muted cron-hint">6 位 Spring cron：秒 分 时 日 月 周。例如 <code>0 0 9 * * *</code> 表示每天 09:00；<code>0 */30 * * * *</code> 表示每 30 分钟。</div>
        </el-form-item>
        <el-form-item label="启用">
          <el-switch v-model="form.enabled" />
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
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { useAuthStore } from '@/stores/auth'
import { createPlan, deletePlan, listPlans, runPlanNow, updatePlan, type Plan } from '@/api/plan'
import { listRoutes, type RouteVO } from '@/api/route'

const auth = useAuthStore()
const router = useRouter()
const canWrite = computed(() => auth.hasPermission('task:write'))
const loading = ref(false)
const submitting = ref(false)
const rows = ref<Plan[]>([])
const total = ref(0)
const routes = ref<RouteVO[]>([])
const query = reactive({ page: 1, size: 10, keyword: '', enabled: undefined as boolean | string | undefined })

const dialogVisible = ref(false)
const editingId = ref<number | null>(null)
const form = reactive({ name: '', routeId: undefined as number | undefined, cron: '0 0 9 * * *', enabled: true })

async function load() {
  loading.value = true
  try {
    const params: Record<string, unknown> = { page: query.page, size: query.size }
    if (query.keyword.trim()) params.keyword = query.keyword.trim()
    if (query.enabled !== undefined && query.enabled !== '') params.enabled = query.enabled
    const res = await listPlans(params)
    rows.value = res.list
    total.value = res.total
  } finally {
    loading.value = false
  }
}

async function loadRoutes() {
  const res = await listRoutes({ page: 1, size: 100, enabled: true })
  routes.value = res.list.filter((route) => route.enabled)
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
  Object.assign(form, { name: '', routeId: undefined, cron: '0 0 9 * * *', enabled: true })
  dialogVisible.value = true
}

function openEdit(row: Plan) {
  editingId.value = row.id
  Object.assign(form, { name: row.name, routeId: row.routeId, cron: row.cron, enabled: row.enabled })
  dialogVisible.value = true
}

async function submit() {
  if (!form.name.trim()) {
    ElMessage.warning('请输入计划名称')
    return
  }
  if (!form.routeId) {
    ElMessage.warning('请选择巡检路线')
    return
  }
  if (!form.cron.trim()) {
    ElMessage.warning('请输入 cron 表达式')
    return
  }
  submitting.value = true
  try {
    const payload = { name: form.name.trim(), routeId: form.routeId, cron: form.cron.trim(), enabled: form.enabled }
    if (editingId.value) {
      await updatePlan(editingId.value, payload)
      ElMessage.success('计划已更新')
    } else {
      await createPlan(payload)
      ElMessage.success('计划已创建')
    }
    dialogVisible.value = false
    load()
  } finally {
    submitting.value = false
  }
}

async function runNow(row: Plan) {
  try {
    await ElMessageBox.confirm(`立即按计划「${row.name}」生成一次任务并由系统自动选择机器人？`, '立即执行', { type: 'info' })
  } catch {
    return
  }
  try {
    const task = await runPlanNow(row.id)
    ElMessage.success(`已生成任务，机器人：${task.robotName || '-'}`)
    router.push(`/tasks/${task.id}`)
  } catch {
    // 由拦截器统一处理
  }
}

async function remove(row: Plan) {
  try {
    await ElMessageBox.confirm(`确定删除巡检计划「${row.name}」吗？已生成的任务会保留。`, '删除确认', { type: 'warning' })
  } catch {
    return
  }
  try {
    await deletePlan(row.id)
    ElMessage.success('计划已删除')
    load()
  } catch {
    // 由拦截器统一处理
  }
}

onMounted(() => {
  load()
  loadRoutes()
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

.cron {
  font-size: 12px;
  color: #606266;
  background: #f5f7fa;
  padding: 2px 6px;
  border-radius: 4px;
}

.cron-hint {
  width: 100%;
  margin-top: 6px;
  font-size: 12px;
  line-height: 1.5;
}
</style>
