export class ApiError extends Error {
  status: number

  constructor(status: number, message: string) {
    super(message)
    this.name = 'ApiError'
    this.status = status
  }
}

type UnauthorizedHandler = () => void

let onUnauthorized: UnauthorizedHandler | null = null

export function setUnauthorizedHandler(handler: UnauthorizedHandler) {
  onUnauthorized = handler
}

const STATUS_MESSAGES: Record<number, string> = {
  400: '请求参数有误',
  401: '登录已失效，请重新登录',
  403: '没有权限',
  404: '内容不存在',
  409: '数据冲突',
  429: '操作过于频繁，请稍后再试'
}

function messageFor(status: number, fallback?: string): string {
  if (status === 429) return STATUS_MESSAGES[429]
  if (status === 401) return STATUS_MESSAGES[401]
  return fallback || STATUS_MESSAGES[status] || '操作失败'
}

interface ApiOptions extends Omit<RequestInit, 'body'> {
  body?: unknown
  raw?: boolean
}

export async function api<T>(path: string, options: ApiOptions = {}): Promise<T> {
  const { body, raw, headers, ...rest } = options
  const init: RequestInit = {
    credentials: 'same-origin',
    ...rest,
    headers: { ...(headers || {}) }
  }
  if (body instanceof FormData) {
    init.body = body
  } else if (body !== undefined) {
    ;(init.headers as Record<string, string>)['Content-Type'] = 'application/json'
    init.body = JSON.stringify(body)
  }

  let response: Response
  try {
    response = await fetch(path, init)
  } catch {
    throw new ApiError(0, '网络异常，请检查连接')
  }

  if (!response.ok) {
    if (response.status === 401 && !path.startsWith('/api/auth/')) {
      onUnauthorized?.()
    }
    let detail: string | undefined
    try {
      const data = await response.json()
      detail =
        typeof data?.error === 'string' ? data.error : typeof data?.message === 'string' ? data.message : undefined
    } catch {
      /* ignore non-json error body */
    }
    throw new ApiError(response.status, messageFor(response.status, detail))
  }

  if (raw) {
    return response as unknown as T
  }
  if (response.status === 204) {
    return undefined as T
  }
  return (await response.json()) as T
}

export function downloadBlob(filename: string, blob: Blob) {
  const url = URL.createObjectURL(blob)
  const anchor = document.createElement('a')
  anchor.href = url
  anchor.download = filename
  document.body.appendChild(anchor)
  anchor.click()
  anchor.remove()
  URL.revokeObjectURL(url)
}
