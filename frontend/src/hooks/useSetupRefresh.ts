import { createContext, useContext } from 'react'

export const SetupRefreshContext = createContext<(() => void) | null>(null)

// Call after successful setup or an already-initialized response.
export function useSetupRefresh() {
  const refresh = useContext(SetupRefreshContext)
  if (!refresh)
    throw new Error('useSetupRefresh must be used inside AppEntryGate')
  return refresh
}
