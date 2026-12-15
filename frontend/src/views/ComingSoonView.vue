<template>
  <div class="page-card">
    <div class="page-header">
      <h2 class="page-title">{{ route.meta.title }}</h2>
    </div>
    <el-empty :description="`${route.meta.title} 页面将在后续里程碑实现`" />
  </div>
</template>

<script setup lang="ts">
import { useRoute } from 'vue-router'

const route = useRoute()
</script>
