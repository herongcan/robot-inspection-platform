import { get } from './http'

export interface DashboardOverview {
  robot: { total: number; online: number; charging: number; offline: number; fault: number; onlineRate: number }
  task: { todayTotal: number; running: number; completedToday: number; failedToday: number; successRate: number }
  alarm: { openTotal: number; openCritical: number; openWarning: number; todayTotal: number }
}

export interface AlarmTrendPoint {
  date: string
  warning: number
  critical: number
  total: number
}

export interface TaskTrendPoint {
  date: string
  total: number
  completed: number
  failed: number
}

export function getDashboardOverview(): Promise<DashboardOverview> {
  return get<DashboardOverview>('/dashboard/overview')
}

export function getAlarmTrend(days = 7): Promise<AlarmTrendPoint[]> {
  return get<AlarmTrendPoint[]>('/dashboard/alarm-trend', { days })
}

export function getTaskTrend(days = 7): Promise<TaskTrendPoint[]> {
  return get<TaskTrendPoint[]>('/dashboard/task-trend', { days })
}
