import { get, post } from './http'
import type { PageResult, QueryParams } from './types'

export interface Task {
  id: number
  taskNo: string
  name: string
  robotId: number
  robotName?: string
  routeId: number
  routeName?: string
  planId?: number | null
  scheduleType: string
  scheduledAt?: string | null
  status: string
  startedAt?: string | null
  finishedAt?: string | null
  totalPoints: number
  completedPoints: number
  alarmCount: number
  failReason?: string | null
  createdByName?: string
  remark?: string | null
  createdAt?: string
  [key: string]: any
}

export interface ResultItem {
  id: number
  seq: number
  pointId: number
  pointName: string
  pointType: string
  valueType: string
  unit?: string | null
  normalMin?: number | null
  normalMax?: number | null
  criticalMin?: number | null
  criticalMax?: number | null
  expectedValue?: number | null
  captureImage: boolean
  dwellSeconds: number
  status: string
  readingValue?: number | null
  isAbnormal: boolean
  abnormalReason?: string | null
  images: { id: number; url: string; capturedAt?: string }[]
  executedAt?: string | null
  [key: string]: any
}

export interface TaskDetail extends Task {
  results: ResultItem[]
}

export interface TaskProgress {
  id: number
  status: string
  totalPoints: number
  completedPoints: number
  currentPointName?: string | null
  robot?: { id: number; status: string; battery: number; positionX: number; positionY: number }
}

export function listTasks(params: QueryParams): Promise<PageResult<Task>> {
  return get<PageResult<Task>>('/tasks', params)
}

export function getTask(id: number): Promise<TaskDetail> {
  return get<TaskDetail>(`/tasks/${id}`)
}

export function getTaskProgress(id: number): Promise<TaskProgress> {
  return get<TaskProgress>(`/tasks/${id}/progress`)
}

export function createTask(data: Record<string, unknown>): Promise<TaskDetail> {
  return post<TaskDetail>('/tasks', data)
}

export function cancelTask(id: number): Promise<Task> {
  return post<Task>(`/tasks/${id}/cancel`)
}
