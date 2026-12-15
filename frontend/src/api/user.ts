import { get, post, put, del } from './http'
import type { PageResult, QueryParams } from './types'

export interface UserVO {
  id: number
  username: string
  displayName: string
  role: string
  status: number
  lastLoginAt?: string | null
  createdAt?: string
  [key: string]: any
}

export function listUsers(params: QueryParams): Promise<PageResult<UserVO>> {
  return get<PageResult<UserVO>>('/users', params)
}

export function createUser(data: Record<string, unknown>): Promise<UserVO> {
  return post<UserVO>('/users', data)
}

export function updateUser(id: number, data: Record<string, unknown>): Promise<UserVO> {
  return put<UserVO>(`/users/${id}`, data)
}

export function resetUserPassword(id: number, newPassword: string): Promise<void> {
  return put<void>(`/users/${id}/password`, { newPassword })
}

export function deleteUser(id: number): Promise<void> {
  return del<void>(`/users/${id}`)
}
