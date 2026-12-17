import { get, post, put, del } from './http'
import type { PageResult, QueryParams } from './types'

export interface AlarmRule {
  id: number
  name: string
  pointId: number
  pointName?: string
  valueType?: string
  unit?: string | null
  operator: string
  threshold: number
  alarmLevel: string
  enabled: boolean
  remark?: string | null
  createdAt?: string
  updatedAt?: string
  [key: string]: any
}

export function listAlarmRules(params: QueryParams): Promise<PageResult<AlarmRule>> {
  return get<PageResult<AlarmRule>>('/alarm-rules', params)
}

export function createAlarmRule(data: Record<string, unknown>): Promise<AlarmRule> {
  return post<AlarmRule>('/alarm-rules', data)
}

export function updateAlarmRule(id: number, data: Record<string, unknown>): Promise<AlarmRule> {
  return put<AlarmRule>(`/alarm-rules/${id}`, data)
}

export function deleteAlarmRule(id: number): Promise<void> {
  return del<void>(`/alarm-rules/${id}`)
}
