import { get, post } from './http'
import type { PageResult, QueryParams } from './types'

export interface Alarm {
  id: number
  alarmNo: string
  alarmLevel: string
  title: string
  description?: string | null
  status: string
  robotId: number
  robotName?: string
  taskId: number
  taskNo?: string
  pointId: number
  pointName?: string
  resultId: number
  ruleId?: number | null
  ruleKey?: string | null
  occurrenceCount?: number
  firstOccurredAt?: string | null
  lastOccurredAt?: string | null
  recoveredAt?: string | null
  readingValue?: number | null
  unit?: string | null
  createdAt?: string
  acknowledgedBy?: number | null
  acknowledgedByName?: string | null
  acknowledgedAt?: string | null
  closedBy?: number | null
  closedByName?: string | null
  closedAt?: string | null
  [key: string]: any
}

export interface AlarmHandle {
  id: number
  action: string
  operatorId: number
  operatorName: string
  comment?: string | null
  createdAt?: string
}

export interface AlarmDetail extends Alarm {
  normalMin?: number | null
  normalMax?: number | null
  criticalMin?: number | null
  criticalMax?: number | null
  imageUrl?: string | null
  handles: AlarmHandle[]
}

export function listAlarms(params: QueryParams): Promise<PageResult<Alarm>> {
  return get<PageResult<Alarm>>('/alarms', params)
}

export function getAlarm(id: number): Promise<AlarmDetail> {
  return get<AlarmDetail>(`/alarms/${id}`)
}

export function acknowledgeAlarm(id: number, comment?: string): Promise<AlarmDetail> {
  return post<AlarmDetail>(`/alarms/${id}/acknowledge`, { comment })
}

export function commentAlarm(id: number, comment: string): Promise<AlarmDetail> {
  return post<AlarmDetail>(`/alarms/${id}/comments`, { comment })
}

export function closeAlarm(id: number, comment: string): Promise<AlarmDetail> {
  return post<AlarmDetail>(`/alarms/${id}/close`, { comment })
}
