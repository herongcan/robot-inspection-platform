import { get, post, put, del } from './http'
import type { PageResult, QueryParams } from './types'

export interface Robot {
  id: number
  code: string
  name: string
  model?: string | null
  protocol?: string
  enabled: boolean
  status: string
  battery: number
  positionX: number
  positionY: number
  lastHeartbeatAt?: string | null
  remark?: string | null
  activeTask?: { id: number; taskNo: string; name: string; status: string; totalPoints: number; completedPoints: number } | null
  deviceToken?: string
  createdAt?: string
  updatedAt?: string
  [key: string]: any
}

export interface Command {
  id: number
  commandNo: string
  robotId: number
  robotName?: string
  type: string
  params?: string | null
  status: string
  resultMessage?: string | null
  createdByName?: string
  sentAt?: string | null
  ackedAt?: string | null
  createdAt?: string
  [key: string]: any
}

export interface TelemetryPoint {
  ts: string
  battery: number
  positionX: number
  positionY: number
}

export interface TelemetrySeries {
  robotId: number
  interval: string
  from: string
  to: string
  points: TelemetryPoint[]
}

export function listRobots(params: QueryParams): Promise<PageResult<Robot>> {
  return get<PageResult<Robot>>('/robots', params)
}

export function getRobot(id: number): Promise<Robot> {
  return get<Robot>(`/robots/${id}`)
}

export function createRobot(data: Record<string, unknown>): Promise<Robot> {
  return post<Robot>('/robots', data)
}

export function updateRobot(id: number, data: Record<string, unknown>): Promise<Robot> {
  return put<Robot>(`/robots/${id}`, data)
}

export function deleteRobot(id: number): Promise<void> {
  return del<void>(`/robots/${id}`)
}

export function rotateRobotToken(id: number): Promise<{ deviceToken: string }> {
  return post<{ deviceToken: string }>(`/robots/${id}/rotate-token`)
}

export function listCommands(robotId: number, params: QueryParams): Promise<PageResult<Command>> {
  return get<PageResult<Command>>(`/robots/${robotId}/commands`, params)
}

export function createCommand(robotId: number, data: { type: string; params?: string }): Promise<Command> {
  return post<Command>(`/robots/${robotId}/commands`, data)
}

export function getTelemetry(robotId: number, params: QueryParams): Promise<TelemetrySeries> {
  return get<TelemetrySeries>(`/robots/${robotId}/telemetry`, params)
}
