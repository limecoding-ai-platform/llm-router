import { useCallback, useEffect, useRef, useState } from 'react'

export type SetupState =
  | { status: 'loading' }
  | { status: 'success'; initialized: boolean }
  | { status: 'error'; message: string }

export type SetupStatusLoader = (signal: AbortSignal) => Promise<boolean>

// The loader is supplied by the caller so the HTTP contract stays outside the hook.
export function useSetupStatus(load: SetupStatusLoader) {
  const [state, setState] = useState<SetupState>({ status: 'loading' })
  const [attempt, setAttempt] = useState(0)
  const cancel = useRef<(() => void) | undefined>(undefined)

  useEffect(() => {
    const controller = new AbortController()
    let active = true
    const timer = window.setTimeout(() => {
      if (!active) return
      active = false
      controller.abort()
      setState({
        status: 'error',
        message: '서버 응답이 지연되고 있어요. 다시 시도해 주세요.',
      })
    }, 15_000)

    const dispose = () => {
      active = false
      window.clearTimeout(timer)
      controller.abort()
    }
    cancel.current = dispose

    async function check() {
      try {
        const initialized = await load(controller.signal)
        if (active) setState({ status: 'success', initialized })
      } catch {
        if (active) {
          setState({
            status: 'error',
            message:
              '서비스 상태를 확인하지 못했어요. 연결 상태를 확인하고 다시 시도해 주세요.',
          })
        }
      } finally {
        window.clearTimeout(timer)
      }
    }

    void check()
    return dispose
  }, [load, attempt])

  const retry = useCallback(() => {
    // Invalidate the old request immediately, before React runs effect cleanup.
    cancel.current?.()
    setState({ status: 'loading' })
    setAttempt((previous) => previous + 1)
  }, [])

  return { state, retry }
}
