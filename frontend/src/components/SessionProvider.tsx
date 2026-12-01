import { useCallback, useEffect, useRef, useState, type ReactNode } from 'react'
import { getCurrentAccount, type Account } from '@/api/auth'
import { SessionContext } from '@/hooks/useSession'

export function SessionProvider({ children }: { children: ReactNode }) {
  const [account, setAccount] = useState<Account | null>(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)
  const [revision, setRevision] = useState(0)
  const pending = useRef<AbortController | null>(null)
  const commitAccount = useCallback((value: Account | null) => {
    pending.current?.abort()
    setAccount(value)
    setLoading(false)
    setError(null)
  }, [])
  const refresh = useCallback(() => {
    setLoading(true)
    setRevision((n) => n + 1)
  }, [])
  useEffect(() => {
    const controller = new AbortController()
    pending.current = controller
    getCurrentAccount(controller.signal)
      .then((value) => {
        if (!controller.signal.aborted) {
          setAccount(value)
          setError(null)
          setLoading(false)
        }
      })
      .catch(() => {
        if (!controller.signal.aborted) {
          setError('로그인 상태를 확인하지 못했습니다. 다시 시도해주세요.')
          setLoading(false)
        }
      })
    return () => controller.abort()
  }, [revision])
  return (
    <SessionContext.Provider
      value={{ account, loading, error, setAccount: commitAccount, refresh }}
    >
      {children}
    </SessionContext.Provider>
  )
}
