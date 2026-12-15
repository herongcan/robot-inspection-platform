import { get, post, put } from './http'

export interface UserInfo {
  id: number
  username: string
  displayName: string
  role: string
  status: number
  lastLoginAt: string | null
  permissions: string[]
}

export interface LoginResponse {
  token: string
  user: UserInfo
}

export function login(data: { username: string; password: string }): Promise<LoginResponse> {
  return post<LoginResponse>('/auth/login', data)
}

export function me(): Promise<UserInfo> {
  return get<UserInfo>('/auth/me')
}

export function changePassword(data: { oldPassword: string; newPassword: string }): Promise<void> {
  return put<void>('/auth/password', data)
}
