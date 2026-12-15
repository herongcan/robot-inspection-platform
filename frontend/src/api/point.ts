import { get, post, put, del } from './http'
import type { PageResult, QueryParams } from './types'

export interface Point {
  id: number
  code: string
  name: string
  pointType: string
  valueType: string
  unit?: string | null
  normalMin?: number | null
  normalMax?: number | null
  criticalMin?: number | null
  criticalMax?: number | null
  expectedValue?: number | null
  captureImage: boolean
  positionX: number
  positionY: number
  enabled: boolean
  remark?: string | null
  [key: string]: any
}

export function listPoints(params: QueryParams): Promise<PageResult<Point>> {
  return get<PageResult<Point>>('/points', params)
}

export function getPointTypes(): Promise<string[]> {
  return get<string[]>('/points/types')
}

export function createPoint(data: Record<string, unknown>): Promise<Point> {
  return post<Point>('/points', data)
}

export function updatePoint(id: number, data: Record<string, unknown>): Promise<Point> {
  return put<Point>(`/points/${id}`, data)
}

export function deletePoint(id: number): Promise<void> {
  return del<void>(`/points/${id}`)
}
