import { get } from './http'

export interface MonitorRobot {
  id: number
  code: string
  name: string
  enabled: boolean
  status: string
  battery: number
  positionX: number
  positionY: number
  lastHeartbeatAt?: string | null
  currentTaskId?: number | null
}

export interface MonitorTask {
  id: number
  taskNo: string
  name: string
  robotId: number
  robotName?: string
  routeId: number
  routeName?: string
  scheduleType: string
  scheduledAt?: string | null
  status: string
  totalPoints: number
  completedPoints: number
  currentPointName?: string | null
  startedAt?: string | null
}

export interface MonitorOverview {
  counts: { robotTotal: number; robotOnline: number; taskRunning: number; taskPending: number }
  robots: MonitorRobot[]
  runningTasks: MonitorTask[]
  pendingTasks: MonitorTask[]
}

export function getMonitorOverview(): Promise<MonitorOverview> {
  return get<MonitorOverview>('/monitor/overview')
}
