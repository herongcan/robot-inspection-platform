<template>
  <div class="page-card">
    <div class="page-header">
      <h2 class="page-title">巡检结果</h2>
      <el-button v-if="canExport" type="primary" plain :loading="exporting" @click="handleExport">导出 Excel</el-button>
    </div>
    <el-form :inline="true" class="filters">
      <el-form-item label="关键字">
        <el-input v-model="query.keyword" placeholder="点位名称/任务编号" clearable @keyup.enter="search" />
      </el-form-item>
      <el-form-item label="结果">
        <el-select v-model="query.abnormal" clearable placeholder="全部" style="width: 110px">
          <el-option label="异常" :value="true" />
          <el-option label="正常" :value="false" />
        </el-select>
      </el-form-item>
      <el-form-item label="执行日期">
        <el-date-picker
          v-model="dateRange"
          type="daterange"
          value-format="YYYY-MM-DD"
          start-placeholder="开始日期"
          end-placeholder="结束日期"
          style="width: 240px"
        />
      </el-form-item>
      <el-form-item>
        <el-button type="primary" @click="search">查询</el-button>
        <el-button @click="resetQuery">重置</el-button>
      </el-form-item>
    </el-form>

    <el-table v-loading="loading" :data="rows" stripe>
      <el-table-column prop="taskNo" label="任务编号" width="190" />
      <el-table-column prop="pointName" label="点位" min-width="130" />
      <el-table-column prop="pointType" label="类型" width="100" />
      <el-table-column label="读数" min-width="100">
        <template #default="{ row }">
          <span v-if="row.readingValue != null">{{ row.readingValue }}{{ row.unit || '' }}</span>
          <span v-else>-</span>
        </template>
      </el-table-column>
      <el-table-column label="结果" width="80">
        <template #default="{ row }">
          <el-tag :type="row.isAbnormal ? 'danger' : 'success'" size="small">{{ row.isAbnormal ? '异常' : '正常' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="abnormalReason" label="异常说明" min-width="200" show-overflow-tooltip />
      <el-table-column prop="robotName" label="机器人" width="130" />
      <el-table-column prop="executedAt" label="执行时间" width="170" />
      <el-table-column label="图片" width="90">
        <template #default="{ row }">
          <el-image
            v-if="row.imageUrl"
            :src="row.imageUrl"
            :preview-src-list="[row.imageUrl]"
            fit="cover"
            class="thumb"
            preview-teleported
          />
          <span v-else class="muted">-</span>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="80" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="openDetail(row)">详情</el-button>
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

    <el-drawer v-model="detailVisible" title="巡检结果详情" size="520px">
      <div v-loading="detailLoading">
        <template v-if="detail">
          <el-descriptions :column="1" border size="small">
            <el-descriptions-item label="点位">{{ detail.pointName }}（{{ detail.pointType }}）</el-descriptions-item>
            <el-descriptions-item label="读数">
              {{ detail.readingValue != null ? `${detail.readingValue}${detail.unit || ''}` : '-' }}
              <el-tag :type="detail.isAbnormal ? 'danger' : 'success'" size="small" style="margin-left: 8px">{{ detail.isAbnormal ? '异常' : '正常' }}</el-tag>
            </el-descriptions-item>
            <el-descriptions-item label="阈值 / 期望">
              <span v-if="detail.valueType === 'NUMBER'">正常 {{ rangeText(detail.normalMin, detail.normalMax) }}，临界 {{ rangeText(detail.criticalMin, detail.criticalMax) }}</span>
              <span v-else>期望值 {{ detail.expectedValue }}</span>
            </el-descriptions-item>
            <el-descriptions-item label="异常说明">{{ detail.abnormalReason || '-' }}</el-descriptions-item>
            <el-descriptions-item label="机器人">{{ detail.robotName || '-' }}</el-descriptions-item>
            <el-descriptions-item label="任务">{{ detail.taskNo }} · {{ detail.taskName }}</el-descriptions-item>
            <el-descriptions-item label="执行时间">{{ detail.executedAt || '-' }}</el-descriptions-item>
          </el-descriptions>
          <h3 class="section-title">巡检图片</h3>
          <div v-if="detail.images && detail.images.length" class="image-list">
            <el-image
              v-for="image in detail.images"
              :key="image.id"
              :src="image.url"
              :preview-src-list="detail.images.map((img) => img.url)"
              fit="cover"
              class="detail-image"
              preview-teleported
            />
          </div>
          <el-empty v-else description="该点位未上传图片" :image-size="60" />
        </template>
      </div>
    </el-drawer>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { useAuthStore } from '@/stores/auth'
import { getResult, listResults, type ResultDetail, type ResultVO } from '@/api/result'
import { exportResults } from '@/api/report'

const auth = useAuthStore()
const canExport = computed(() => auth.hasPermission('report:export'))
const loading = ref(false)
const exporting = ref(false)
const rows = ref<ResultVO[]>([])
const total = ref(0)
const dateRange = ref<[string, string] | null>(null)
const query = reactive({ page: 1, size: 10, keyword: '', abnormal: undefined as boolean | string | undefined })

const detailVisible = ref(false)
const detailLoading = ref(false)
const detail = ref<ResultDetail | null>(null)

const detailImages = computed(() => detail.value?.images || [])

function rangeText(min?: number | null, max?: number | null) {
  if (min == null && max == null) return '-'
  return `[${min ?? '-∞'}, ${max ?? '+∞'}]`
}

function buildParams(withPage = true): Record<string, unknown> {
  const params: Record<string, unknown> = {}
  if (withPage) {
    params.page = query.page
    params.size = query.size
  }
  if (query.keyword.trim()) params.keyword = query.keyword.trim()
  if (query.abnormal !== undefined && query.abnormal !== '') params.abnormal = query.abnormal
  if (dateRange.value?.length === 2) {
    params.dateFrom = dateRange.value[0]
    params.dateTo = dateRange.value[1]
  }
  return params
}

async function load() {
  loading.value = true
  try {
    const res = await listResults(buildParams(true))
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
  query.abnormal = undefined
  dateRange.value = null
  search()
}

async function openDetail(row: ResultVO) {
  detailVisible.value = true
  detailLoading.value = true
  try {
    detail.value = await getResult(row.id)
  } finally {
    detailLoading.value = false
  }
}

async function handleExport() {
  exporting.value = true
  try {
    await exportResults(buildParams(false))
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

.thumb {
  width: 52px;
  height: 36px;
  border-radius: 4px;
  cursor: pointer;
}

.section-title {
  margin: 18px 0 10px;
  font-size: 15px;
}

.image-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.detail-image {
  width: 100%;
  max-height: 320px;
  border-radius: 6px;
  cursor: pointer;
}
</style>
