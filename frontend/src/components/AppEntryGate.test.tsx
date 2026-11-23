// @vitest-environment jsdom
import { cleanup, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes, useLocation } from 'react-router'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { AppEntryGate } from './AppEntryGate'
import { useSetupRefresh } from '@/hooks/useSetupRefresh'

function SetupPage() {
  const refresh = useSetupRefresh()
  return (
    <>
      <h1>초기 설정</h1>
      <button onClick={refresh}>설정 완료 후 재조회</button>
    </>
  )
}

afterEach(() => {
  cleanup()
  vi.unstubAllGlobals()
})

function CurrentPath() {
  return <span aria-label="current path">{useLocation().pathname}</span>
}
function renderAt(path: string) {
  return render(
    <MemoryRouter initialEntries={[path]}>
      <CurrentPath />
      <AppEntryGate>
        <Routes>
          <Route path="/setup" element={<SetupPage />} />
          <Route path="/login" element={<h1>로그인</h1>} />
          <Route path="/projects" element={<h1>프로젝트</h1>} />
        </Routes>
      </AppEntryGate>
    </MemoryRouter>,
  )
}

describe('AppEntryGate', () => {
  it('rechecks after setup and moves to login', async () => {
    vi.stubGlobal(
      'fetch',
      vi
        .fn()
        .mockResolvedValueOnce(new Response('{"initialized":false}'))
        .mockResolvedValueOnce(new Response('{"initialized":true}')),
    )
    renderAt('/setup')
    await userEvent
      .setup()
      .click(await screen.findByRole('button', { name: '설정 완료 후 재조회' }))
    expect(await screen.findByRole('heading', { name: '로그인' })).toBeTruthy()
  })
  it('shows only loading before a response arrives', () => {
    vi.stubGlobal(
      'fetch',
      vi.fn(() => new Promise(() => {})),
    )
    renderAt('/projects')
    expect(screen.getByRole('status').textContent).toContain('서비스 상태')
    expect(screen.queryByRole('heading', { name: '프로젝트' })).toBeNull()
  })

  it.each(['/projects', '/setup', '/setup/'])(
    'allows setup without redirect loops from %s',
    async (path) => {
      vi.stubGlobal(
        'fetch',
        vi.fn().mockResolvedValue(new Response('{"initialized":false}')),
      )
      renderAt(path)
      expect(
        await screen.findByRole('heading', { name: '초기 설정' }),
      ).toBeTruthy()
    },
  )

  it('redirects completed setup to login', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn().mockResolvedValue(new Response('{"initialized":true}')),
    )
    renderAt('/setup')
    expect(await screen.findByRole('heading', { name: '로그인' })).toBeTruthy()
    expect(screen.getByLabelText('current path').textContent).toBe('/login')
  })

  it('leaves other completed routes to their own authentication checks', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn().mockResolvedValue(new Response('{"initialized":true}')),
    )
    renderAt('/projects')
    expect(
      await screen.findByRole('heading', { name: '프로젝트' }),
    ).toBeTruthy()
  })

  it('keeps the URL on failure and supports retry', async () => {
    const fetch = vi
      .fn()
      .mockRejectedValueOnce(new TypeError('network'))
      .mockResolvedValueOnce(new Response('{"initialized":false}'))
    vi.stubGlobal('fetch', fetch)
    renderAt('/projects')
    expect(await screen.findByRole('alert')).toBeTruthy()
    expect(screen.getByLabelText('current path').textContent).toBe('/projects')
    await userEvent
      .setup()
      .click(screen.getByRole('button', { name: '다시 시도' }))
    await waitFor(() =>
      expect(screen.getByLabelText('current path').textContent).toBe('/setup'),
    )
  })
})
