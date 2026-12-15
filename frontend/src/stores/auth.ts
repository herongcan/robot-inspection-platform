import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import * as authApi from '@/api/auth'
import type { UserInfo } from '@/api/auth'

function readStoredUser(): UserInfo | null {
  try {
    const raw = localStorage.getItem('rip_user')
    return raw ? (JSON.parse(raw) as UserInfo) : null
  } catch {
    return null
  }
}

export const useAuthStore = defineStore('auth', () => {
  const token = ref(localStorage.getItem('rip_token') || '')
  const user = ref<UserInfo | null>(readStoredUser())

  const isLoggedIn = computed(() => Boolean(token.value))
  const permissions = computed(() => user.value?.permissions ?? [])

  function persist() {
    if (token.value) {
      localStorage.setItem('rip_token', token.value)
    } else {
      localStorage.removeItem('rip_token')
    }
    if (user.value) {
      localStorage.setItem('rip_user', JSON.stringify(user.value))
    } else {
      localStorage.removeItem('rip_user')
    }
  }

  function hasPermission(code: string): boolean {
    return permissions.value.includes(code)
  }

  async function login(username: string, password: string) {
    const result = await authApi.login({ username, password })
    token.value = result.token
    user.value = result.user
    persist()
  }

  async function fetchMe() {
    const info = await authApi.me()
    user.value = info
    persist()
    return info
  }

  function logout() {
    token.value = ''
    user.value = null
    persist()
  }

  return { token, user, isLoggedIn, permissions, hasPermission, login, fetchMe, logout, persist }
})
