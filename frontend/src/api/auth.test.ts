import { afterEach, expect, it, vi } from 'vitest'
import { getCurrentAccount, login } from './auth'

afterEach(() => vi.unstubAllGlobals())

it('includes session cookies for current account, csrf and login requests', async () => {
  const account = { id: 1, email: null, displayName: 'Master', role: 'MASTER' }
  const fetch = vi
    .fn()
    .mockResolvedValueOnce(Response.json(account))
    .mockResolvedValueOnce(
      Response.json({ headerName: 'X-CSRF-TOKEN', token: 'token' }),
    )
    .mockResolvedValueOnce(Response.json(account))
  vi.stubGlobal('fetch', fetch)
  await getCurrentAccount()
  await login(true, 'Master123!')
  expect(fetch).toHaveBeenCalledTimes(3)
  for (const [, options] of fetch.mock.calls) {
    expect(options.credentials).toBe('include')
  }
})
