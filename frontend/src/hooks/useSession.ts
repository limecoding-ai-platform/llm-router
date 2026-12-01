import { createContext, useContext } from 'react'
import type { Account } from '@/api/auth'

export type SessionState = {
  account: Account | null
  loading: boolean
  error: string | null
  setAccount: (account: Account | null) => void
  refresh: () => void
}
export const SessionContext = createContext<SessionState | null>(null)
export function useSession() {
  const context = useContext(SessionContext)
  if (!context) throw new Error('SessionProvider is required')
  return context
}
