import { download } from './http'
import type { QueryParams } from './types'

export function exportResults(params: QueryParams): Promise<void> {
  return download('/reports/results/export', params)
}

export function exportAlarms(params: QueryParams): Promise<void> {
  return download('/reports/alarms/export', params)
}
