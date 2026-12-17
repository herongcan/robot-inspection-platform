<template>
  <el-tag :type="config.type" size="small" effect="light">{{ config.label }}</el-tag>
</template>

<script setup lang="ts">
import { computed } from 'vue'

const props = defineProps<{ status?: string | null; kind?: 'robot' | 'task' | 'result' | 'alarm' | 'command' }>()

const maps: Record<string, { label: string; type: 'success' | 'info' | 'warning' | 'danger' | 'primary' }> = {
  ONLINE: { label: '在线', type: 'success' },
  OFFLINE: { label: '离线', type: 'info' },
  CHARGING: { label: '充电中', type: 'primary' },
  FAULT: { label: '故障', type: 'danger' },
  PENDING: { label: '待执行', type: 'info' },
  RUNNING: { label: '执行中', type: 'primary' },
  COMPLETED: { label: '已完成', type: 'success' },
  FAILED: { label: '失败', type: 'danger' },
  CANCELLED: { label: '已取消', type: 'info' },
  DONE: { label: '已完成', type: 'success' },
  SKIPPED: { label: '跳过', type: 'info' },
  OPEN: { label: '待确认', type: 'warning' },
  ACKNOWLEDGED: { label: '已确认', type: 'primary' },
  CLOSED: { label: '已关闭', type: 'success' },
  RECOVERED: { label: '已恢复', type: 'info' },
  ACKED: { label: '已确认', type: 'success' },
  SENT: { label: '已下发', type: 'primary' }
}

const config = computed(() => {
  const status = props.status || ''
  if (status === 'FAILED' && props.kind === 'command') {
    return { label: '失败', type: 'danger' as const }
  }
  return maps[status] || { label: status || '-', type: 'info' as const }
})
</script>
