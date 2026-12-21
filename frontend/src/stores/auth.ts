import { defineStore } from 'pinia'
import { api } from '@/api/client'
import type { AuthResponse, Profile } from '@/api/types'

export const useAuthStore = defineStore('auth', {
  state: () => ({
    profile: null as Profile | null,
    booted: false
  }),
  getters: {
    loggedIn: (state) => Boolean(state.profile),
    isDemo: (state) => Boolean(state.profile?.demo)
  },
  actions: {
    async fetchProfile() {
      try {
        this.profile = await api<Profile>('/api/auth/profile')
      } catch {
        this.profile = null
      } finally {
        this.booted = true
      }
      return this.profile
    },
    async login(username: string, password: string) {
      await api<AuthResponse>('/api/auth/login', { method: 'POST', body: { username, password } })
      await this.fetchProfile()
    },
    async register(username: string, password: string, inviteCode: string) {
      await api<AuthResponse>('/api/auth/register', { method: 'POST', body: { username, password, inviteCode } })
      await this.fetchProfile()
    },
    async demoLogin() {
      await api<AuthResponse>('/api/auth/demo', { method: 'POST' })
      await this.fetchProfile()
    },
    async logout() {
      try {
        await api('/api/auth/logout', { method: 'POST' })
      } catch {
        /* session already gone */
      }
      this.profile = null
    },
    clearLocal() {
      this.profile = null
    },
    async uploadAvatar(avatarData: string) {
      await api('/api/auth/avatar', { method: 'POST', body: { avatarData } })
      if (this.profile) this.profile.avatarData = avatarData
    },
    async rotateToken() {
      const result = await api<{ token: string }>('/api/auth/token/rotate', { method: 'POST' })
      if (this.profile) this.profile.apiToken = result.token
      return result.token
    },
    async changePassword(currentPassword: string, newPassword: string) {
      await api('/api/auth/change-password', { method: 'POST', body: { currentPassword, newPassword } })
      this.profile = null
    }
  }
})
