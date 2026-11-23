// @vitest-environment jsdom
import { act, cleanup, renderHook, waitFor } from '@testing-library/react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { useSetupStatus } from './useSetupStatus'

afterEach(() => {
  cleanup()
  vi.useRealTimers()
})

describe('useSetupStatus', () => {
  it('loads the server result and rechecks after setup completes', async () => {
    const load = vi
      .fn()
      .mockResolvedValueOnce(false)
      .mockResolvedValueOnce(true)
    const { result } = renderHook(() => useSetupStatus(load))
    expect(result.current.state.status).toBe('loading')
    await waitFor(() =>
      expect(result.current.state).toEqual({
        status: 'success',
        initialized: false,
      }),
    )
    act(() => result.current.retry())
    expect(result.current.state.status).toBe('loading')
    await waitFor(() =>
      expect(result.current.state).toEqual({
        status: 'success',
        initialized: true,
      }),
    )
  })

  it('keeps failures separate from uninitialized and allows retry', async () => {
    const load = vi
      .fn()
      .mockRejectedValueOnce(new Error('연결 오류'))
      .mockResolvedValueOnce(true)
    const { result } = renderHook(() => useSetupStatus(load))
    await waitFor(() => expect(result.current.state.status).toBe('error'))
    act(() => result.current.retry())
    await waitFor(() =>
      expect(result.current.state).toEqual({
        status: 'success',
        initialized: true,
      }),
    )
  })

  it('aborts replaced requests and ignores late results', async () => {
    let finishOld!: (value: boolean) => void
    let oldSignal!: AbortSignal
    const load = vi
      .fn()
      .mockImplementationOnce((signal: AbortSignal) => {
        oldSignal = signal
        return new Promise<boolean>((resolve) => {
          finishOld = resolve
        })
      })
      .mockResolvedValueOnce(true)
    const { result, unmount } = renderHook(() => useSetupStatus(load))
    act(() => result.current.retry())
    expect(oldSignal.aborted).toBe(true)
    await waitFor(() =>
      expect(result.current.state).toEqual({
        status: 'success',
        initialized: true,
      }),
    )
    await act(async () => finishOld(false))
    expect(result.current.state).toEqual({
      status: 'success',
      initialized: true,
    })
    const latestSignal = load.mock.calls[1][0] as AbortSignal
    unmount()
    expect(latestSignal.aborted).toBe(true)
  })

  it('ends loading on timeout even if the request does not settle', async () => {
    vi.useFakeTimers()
    const load = vi.fn(() => new Promise<boolean>(() => {}))
    const { result } = renderHook(() => useSetupStatus(load))
    await act(async () => {
      vi.advanceTimersByTime(15_000)
    })
    expect(result.current.state.status).toBe('error')
    expect(load.mock.calls[0]?.length).toBe(1)
  })
})
