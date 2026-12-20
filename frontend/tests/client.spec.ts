import { afterEach, describe, expect, it, vi } from 'vitest'
import { api, ApiError, setUnauthorizedHandler } from '@/api/client'

function jsonResponse(status: number, body: unknown): Response {
  return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } })
}

describe('api client', () => {
  afterEach(() => {
    vi.restoreAllMocks()
    setUnauthorizedHandler(() => {})
  })

  it('sends same-origin credentials and json bodies', async () => {
    const fetchMock = vi.fn().mockResolvedValue(jsonResponse(200, { username: 'tiantian' }))
    vi.stubGlobal('fetch', fetchMock)

    const result = await api<{ username: string }>('/api/auth/login', {
      method: 'POST',
      body: { username: 'tiantian', password: 'secret' }
    })

    expect(result.username).toBe('tiantian')
    const [url, init] = fetchMock.mock.calls[0]
    expect(url).toBe('/api/auth/login')
    expect(init.credentials).toBe('same-origin')
    expect(init.headers['Content-Type']).toBe('application/json')
    expect(init.body).toBe('{"username":"tiantian","password":"secret"}')
  })

  it('does not force a content type for FormData uploads', async () => {
    const fetchMock = vi.fn().mockResolvedValue(jsonResponse(200, { status: 'ok', imported: 1, total: 1 }))
    vi.stubGlobal('fetch', fetchMock)
    const form = new FormData()
    form.append('file', new Blob(['a,b']), 'bill.csv')

    await api('/api/transactions/import', { method: 'POST', body: form })

    const init = fetchMock.mock.calls[0][1]
    expect(init.headers['Content-Type']).toBeUndefined()
    expect(init.body).toBeInstanceOf(FormData)
  })

  it('maps status codes to friendly errors', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(jsonResponse(429, { error: 'Too many requests' })))
    await expect(api('/api/process', { method: 'POST', body: {} })).rejects.toMatchObject({
      name: 'ApiError',
      status: 429,
      message: '操作过于频繁，请稍后再试'
    })
  })

  it('calls the unauthorized handler only for non-auth endpoints', async () => {
    const handler = vi.fn()
    setUnauthorizedHandler(handler)
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(jsonResponse(401, { error: 'Unauthorized' })))

    await expect(api('/api/transactions')).rejects.toBeInstanceOf(ApiError)
    expect(handler).toHaveBeenCalledTimes(1)

    await expect(api('/api/auth/login', { method: 'POST', body: {} })).rejects.toMatchObject({ status: 401 })
    expect(handler).toHaveBeenCalledTimes(1)
  })

  it('wraps network errors', async () => {
    vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new TypeError('Failed to fetch')))
    await expect(api('/api/transactions')).rejects.toMatchObject({ status: 0, message: '网络异常，请检查连接' })
  })
})
