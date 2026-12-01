// @vitest-environment jsdom
import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import { act, cleanup, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { BrowserRouter } from 'react-router'
import App from '@/App'
import { getSetupStatus } from '@/api/setup'

vi.mock('@/api/setup', () => ({ getSetupStatus: vi.fn(async () => true) }))
beforeEach(() => {
  vi.mocked(getSetupStatus).mockReset().mockResolvedValue(true)
  vi.stubGlobal(
    'fetch',
    vi.fn(
      async () =>
        new Response(JSON.stringify({ detail: '로그인이 필요합니다.' }), {
          status: 401,
        }),
    ),
  )
})

it('rechecks ambiguous setup once without sending a second POST', async () => {
  vi.mocked(getSetupStatus).mockResolvedValueOnce(false).mockResolvedValue(true)
  vi.stubGlobal(
    'fetch',
    vi.fn(async (url: string, init?: RequestInit) => {
      if (url === '/api/setup' && init?.method === 'POST')
        throw new TypeError('connection lost')
      return new Response('{}', { status: 401 })
    }),
  )
  open('/setup')
  const user = userEvent.setup()
  await user.type(await screen.findByLabelText('비밀번호'), 'Master123!')
  await user.type(screen.getByLabelText('비밀번호 확인'), 'Master123!')
  await user.click(screen.getByRole('button', { name: '초기 설정 완료' }))
  expect(
    await screen.findByRole('heading', { name: 'MASTER 로그인' }),
  ).toBeTruthy()
  expect(screen.getByRole('status').textContent).toContain('초기 설정이 완료')
  expect(
    vi
      .mocked(fetch)
      .mock.calls.filter(
        ([url, init]) => url === '/api/setup' && init?.method === 'POST',
      ),
  ).toHaveLength(1)
})

it('MASTER can login, create an ADMIN and logout with CSRF on every write', async () => {
  const writes: { url: string; token: string | null }[] = []
  const master = { id: 1, email: null, displayName: 'Root', role: 'MASTER' }
  vi.stubGlobal(
    'fetch',
    vi.fn(async (url: string, init?: RequestInit) => {
      if (url === '/api/auth/csrf')
        return new Response(
          JSON.stringify({ headerName: 'X-CSRF-TOKEN', token: 'test-csrf' }),
        )
      if (init?.method === 'POST') {
        writes.push({
          url,
          token: new Headers(init.headers).get('X-CSRF-TOKEN'),
        })
        if (url === '/api/auth/logout')
          return new Response(null, { status: 204 })
        return new Response(
          JSON.stringify(
            url === '/api/admins'
              ? {
                  id: 2,
                  email: 'admin@example.com',
                  displayName: '운영자',
                  role: 'ADMIN',
                }
              : master,
          ),
        )
      }
      return new Response('{}', { status: 401 })
    }),
  )
  open('/master/login')
  const user = userEvent.setup()
  await user.type(await screen.findByLabelText('비밀번호'), 'Master123!')
  await user.click(screen.getByRole('button', { name: '로그인' }))
  await user.click(await screen.findByRole('link', { name: '관리자 생성' }))
  await user.type(screen.getByLabelText('이메일'), 'admin@example.com')
  await user.type(screen.getByLabelText('표시 이름'), '운영자')
  await user.type(screen.getByLabelText('비밀번호'), 'Admin123!')
  await user.click(screen.getByRole('button', { name: '관리자 생성' }))
  expect((await screen.findByRole('status')).textContent).toContain(
    'admin@example.com',
  )
  expect((screen.getByLabelText('비밀번호') as HTMLInputElement).value).toBe('')
  await user.click(screen.getByRole('button', { name: '계정 및 화면 설정' }))
  await user.click(screen.getByRole('button', { name: '로그아웃' }))
  expect(await screen.findByLabelText('이메일')).toBeTruthy()
  expect(window.location.pathname).toBe('/login')
  expect(writes).toEqual([
    { url: '/api/auth/master/login', token: 'test-csrf' },
    { url: '/api/admins', token: 'test-csrf' },
    { url: '/api/auth/logout', token: 'test-csrf' },
  ])
})

it('a late initial session lookup cannot undo a successful login', async () => {
  let finishLookup!: (response: Response) => void
  vi.stubGlobal(
    'fetch',
    vi.fn(async (url: string) => {
      if (url === '/api/auth/me')
        return new Promise<Response>((resolve) => {
          finishLookup = resolve
        })
      if (url === '/api/auth/csrf')
        return new Response(
          JSON.stringify({ headerName: 'X-CSRF-TOKEN', token: 'test-csrf' }),
        )
      return new Response(
        JSON.stringify({
          id: 1,
          email: null,
          displayName: 'Root',
          role: 'MASTER',
        }),
      )
    }),
  )
  open('/master/login')
  const user = userEvent.setup()
  await user.type(await screen.findByLabelText('비밀번호'), 'Master123!')
  await user.click(screen.getByRole('button', { name: '로그인' }))
  await act(async () => finishLookup(new Response('{}', { status: 401 })))
  await waitFor(() => expect(window.location.pathname).toBe('/'))
  expect(
    await screen.findByRole('navigation', { name: '주 메뉴' }),
  ).toBeTruthy()
})
afterEach(() => {
  cleanup()
  vi.unstubAllGlobals()
  vi.clearAllMocks()
})
function open(path: string) {
  window.history.replaceState(null, '', path)
  render(
    <BrowserRouter>
      <App />
    </BrowserRouter>,
  )
}
it('shows the ADMIN login form without a MASTER entry link', async () => {
  open('/login')
  expect(await screen.findByLabelText('이메일')).toBeTruthy()
  expect(screen.getByLabelText('비밀번호')).toBeTruthy()
  expect(document.querySelector('a[href="/master/login"]')).toBeNull()
})
it('protects console routes when the session is missing', async () => {
  open('/projects')
  expect(await screen.findByLabelText('이메일')).toBeTruthy()
  expect(window.location.pathname).toBe('/login')
})
it('offers password-only MASTER login at the dedicated route', async () => {
  open('/master/login')
  expect(
    await screen.findByRole('heading', { name: 'MASTER 로그인' }),
  ).toBeTruthy()
  expect(screen.getByLabelText('비밀번호')).toBeTruthy()
  expect(screen.queryByLabelText('이메일')).toBeNull()
})
it('does not send setup when password confirmation differs', async () => {
  vi.mocked(getSetupStatus).mockResolvedValueOnce(false)
  open('/setup')
  const user = userEvent.setup()
  await user.type(await screen.findByLabelText('비밀번호'), 'Master123!')
  await user.type(screen.getByLabelText('비밀번호 확인'), 'Different123!')
  await user.click(screen.getByRole('button', { name: '초기 설정 완료' }))
  expect(screen.getByRole('alert').textContent).toContain('일치')
  expect(
    vi.mocked(fetch).mock.calls.filter(([, init]) => init?.method === 'POST'),
  ).toHaveLength(0)
})
