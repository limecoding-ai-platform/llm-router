import { apiRequest, ApiError } from './client'

export type Account = {
  id: number
  email: string | null
  displayName: string
  role: 'MASTER' | 'ADMIN'
}

export async function getCurrentAccount(
  signal?: AbortSignal,
): Promise<Account | null> {
  try {
    return await apiRequest<Account>('/auth/me', {
      signal,
      cache: 'no-store',
      credentials: 'include',
    })
  } catch (error) {
    if (error instanceof ApiError && error.status === 401) return null
    throw error
  }
}

export async function authenticatedPost<T>(
  path: string,
  json?: unknown,
): Promise<T> {
  const csrf = await apiRequest<{ headerName: string; token: string }>(
    '/auth/csrf',
    { cache: 'no-store', credentials: 'include' },
  )
  return apiRequest<T>(path, {
    method: 'POST',
    credentials: 'include',
    json,
    headers: { [csrf.headerName]: csrf.token },
  })
}

export function login(master: boolean, password: string, email?: string) {
  return authenticatedPost<Account>(
    master ? '/auth/master/login' : '/auth/login',
    master ? { password } : { email, password },
  )
}

export function logout() {
  return authenticatedPost<void>('/auth/logout')
}

export function createAdmin(input: {
  email: string
  displayName: string
  password: string
}) {
  return authenticatedPost<Account>('/admins', input)
}
