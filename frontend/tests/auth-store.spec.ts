import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import { useAuthStore } from '@/stores/auth'

function jsonResponse(status: number, body: unknown): Response {
  return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } })
}

const profile = {
  username: 'tiantian',
  ownerKey: 'user_abc',
  apiToken: 'ak_old',
  avatarData: null,
  createdAt: '2026-05-25T00:00:00Z'
}

describe('auth store', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
  })
  afterEach(() => {
    vi.restoreAllMocks()
  })

  it('logs in and loads the profile without keeping tokens in storage', async () => {
    const fetchMock = vi
      .fn()
      .mockResolvedValueOnce(jsonResponse(200, { username: 'tiantian', token: 'ak_old' }))
      .mockResolvedValueOnce(jsonResponse(200, profile))
    vi.stubGlobal('fetch', fetchMock)

    const auth = useAuthStore()
    await auth.login('tiantian', 'tiantian123')

    expect(auth.loggedIn).toBe(true)
    expect(auth.profile?.username).toBe('tiantian')
    expect(fetchMock.mock.calls[1][0]).toBe('/api/auth/profile')
    expect(JSON.stringify(localStorage)).not.toContain('ak_old')
  })

  it('treats an expired session as logged out', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(jsonResponse(401, { error: 'Unauthorized' })))
    const auth = useAuthStore()
    await auth.fetchProfile()
    expect(auth.profile).toBeNull()
    expect(auth.booted).toBe(true)
  })

  it('rotates the device token and updates the profile', async () => {
    vi.stubGlobal(
      'fetch',
      vi
        .fn()
        .mockResolvedValueOnce(jsonResponse(200, profile))
        .mockResolvedValueOnce(jsonResponse(200, { token: 'ak_new' }))
    )
    const auth = useAuthStore()
    await auth.fetchProfile()
    const token = await auth.rotateToken()
    expect(token).toBe('ak_new')
    expect(auth.profile?.apiToken).toBe('ak_new')
  })

  it('logs out and clears local state even if the request fails', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn().mockResolvedValueOnce(jsonResponse(200, profile)).mockRejectedValueOnce(new TypeError('offline'))
    )
    const auth = useAuthStore()
    await auth.fetchProfile()
    await auth.logout()
    expect(auth.profile).toBeNull()
  })
})
