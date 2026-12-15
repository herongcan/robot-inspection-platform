<template>
  <div class="plane-map">
    <svg viewBox="0 0 100 100" preserveAspectRatio="xMidYMid meet">
      <defs>
        <pattern id="grid" width="10" height="10" patternUnits="userSpaceOnUse">
          <path d="M 10 0 L 0 0 0 10" fill="none" stroke="#e4ebf5" stroke-width="0.25" />
        </pattern>
      </defs>
      <rect x="0" y="0" width="100" height="100" fill="#f8fbff" />
      <rect x="0" y="0" width="100" height="100" fill="url(#grid)" />
      <g v-for="point in points" :key="point.id">
        <circle :cx="point.positionX" :cy="point.positionY" r="1.6" :fill="point.enabled ? '#409eff' : '#c0c4cc'" opacity="0.9" />
        <text :x="point.positionX + 2.2" :y="point.positionY + 0.8" font-size="2.6" fill="#4a5a75">{{ point.name }}</text>
        <title>{{ point.name }}（{{ point.pointType }}）</title>
      </g>
      <g v-for="robot in robots" :key="robot.id">
        <circle :cx="robot.positionX" :cy="robot.positionY" r="3.2" :class="['robot-dot', (robot.status || '').toLowerCase()]" />
        <circle :cx="robot.positionX" :cy="robot.positionY" r="1.2" fill="#fff" />
        <text :x="robot.positionX + 4" :y="robot.positionY + 1" font-size="2.9" font-weight="600" fill="#1f2d3d">{{ robot.name }}</text>
        <title>{{ robot.name }}（{{ robot.status }}，电量 {{ robot.battery }}%）</title>
      </g>
    </svg>
    <div class="legend">
      <span><i class="dot online" />在线</span>
      <span><i class="dot charging" />充电中</span>
      <span><i class="dot offline" />离线</span>
      <span><i class="dot fault" />故障</span>
    </div>
  </div>
</template>

<script setup lang="ts">
export interface MapPoint {
  id: number
  name: string
  pointType: string
  positionX: number
  positionY: number
  enabled: boolean
}

export interface MapRobot {
  id: number
  name: string
  status: string
  battery: number
  positionX: number
  positionY: number
}

defineProps<{ points: MapPoint[]; robots: MapRobot[] }>()
</script>

<style scoped>
.plane-map {
  position: relative;
  background: #f8fbff;
  border: 1px solid #e4ebf5;
  border-radius: 8px;
  overflow: hidden;
}

svg {
  display: block;
  width: 100%;
  height: 460px;
}

.robot-dot.online { fill: #67c23a; }
.robot-dot.charging { fill: #409eff; }
.robot-dot.offline { fill: #909399; }
.robot-dot.fault { fill: #f56c6c; }

.legend {
  position: absolute;
  left: 12px;
  bottom: 10px;
  display: flex;
  gap: 14px;
  padding: 5px 10px;
  background: rgba(255, 255, 255, 0.92);
  border-radius: 6px;
  font-size: 12px;
  color: #606266;
}

.dot {
  display: inline-block;
  width: 8px;
  height: 8px;
  border-radius: 50%;
  margin-right: 4px;
}

.dot.online { background: #67c23a; }
.dot.charging { background: #409eff; }
.dot.offline { background: #909399; }
.dot.fault { background: #f56c6c; }
</style>
