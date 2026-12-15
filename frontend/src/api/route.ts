import { get, post, put, del } from './http'
import type { PageResult, QueryParams } from './types'

export interface RouteVO {
  id: number
  name: string
  description?: string | null
  enabled: boolean
  pointCount: number
  createdAt?: string
  updatedAt?: string
  [key: string]: any
}

export interface RoutePoint {
  pointId: number
  pointCode: string
  pointName: string
  pointType: string
  seq: number
  dwellSeconds: number
}

export interface RouteDetail extends RouteVO {
  points: RoutePoint[]
}

export function listRoutes(params: QueryParams): Promise<PageResult<RouteVO>> {
  return get<PageResult<RouteVO>>('/routes', params)
}

export function getRoute(id: number): Promise<RouteDetail> {
  return get<RouteDetail>(`/routes/${id}`)
}

export function createRoute(data: Record<string, unknown>): Promise<RouteDetail> {
  return post<RouteDetail>('/routes', data)
}

export function updateRoute(id: number, data: Record<string, unknown>): Promise<RouteDetail> {
  return put<RouteDetail>(`/routes/${id}`, data)
}

export function deleteRoute(id: number): Promise<void> {
  return del<void>(`/routes/${id}`)
}
