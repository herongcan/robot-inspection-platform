import { get, post, put, del } from './http'
import type { PageResult, QueryParams } from './types'
import type { TaskDetail } from './task'

export interface Plan {
  id: number
  name: string
  routeId: number
  routeName?: string
  cron: string
  enabled: boolean
  nextFireAt?: string | null
  lastFiredAt?: string | null
  lastResult?: string | null
  createdByName?: string
  createdAt?: string
  updatedAt?: string
  [key: string]: any
}

export function listPlans(params: QueryParams): Promise<PageResult<Plan>> {
  return get<PageResult<Plan>>('/plans', params)
}

export function createPlan(data: Record<string, unknown>): Promise<Plan> {
  return post<Plan>('/plans', data)
}

export function updatePlan(id: number, data: Record<string, unknown>): Promise<Plan> {
  return put<Plan>(`/plans/${id}`, data)
}

export function deletePlan(id: number): Promise<void> {
  return del<void>(`/plans/${id}`)
}

export function runPlanNow(id: number): Promise<TaskDetail> {
  return post<TaskDetail>(`/plans/${id}/run-now`)
}
