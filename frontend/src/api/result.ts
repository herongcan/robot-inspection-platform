import { get } from './http'
import type { PageResult, QueryParams } from './types'

export interface ResultVO {
  id: number
  taskId: number
  taskNo: string
  taskName: string
  robotId: number
  robotName: string
  pointId: number
  pointName: string
  pointType: string
  seq: number
  valueType: string
  unit?: string | null
  normalMin?: number | null
  normalMax?: number | null
  criticalMin?: number | null
  criticalMax?: number | null
  expectedValue?: number | null
  readingValue?: number | null
  isAbnormal: boolean
  abnormalReason?: string | null
  imageUrl?: string | null
  executedAt?: string | null
  [key: string]: any
}

export interface ResultDetail extends ResultVO {
  images: { id: number; url: string; capturedAt?: string }[]
}

export function listResults(params: QueryParams): Promise<PageResult<ResultVO>> {
  return get<PageResult<ResultVO>>('/results', params)
}

export function getResult(id: number): Promise<ResultDetail> {
  return get<ResultDetail>(`/results/${id}`)
}
