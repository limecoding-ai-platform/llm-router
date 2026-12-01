import type { ReactNode } from 'react'
import { Navigate, matchPath, useLocation } from 'react-router'
import { getSetupStatus } from '@/api/setup'
import { useSetupStatus } from '@/hooks/useSetupStatus'
import { SetupRefreshContext } from '@/hooks/useSetupRefresh'
import { AppLoadingScreeen } from './AppLoadingScreen'
import { Button } from './ui/button'

export function AppEntryGate({ children }: { children: ReactNode }) {
  const { state, retry } = useSetupStatus(getSetupStatus)
  const { pathname } = useLocation()
  const onSetupPage = Boolean(
    matchPath({ path: '/setup', end: true }, pathname),
  )

  if (state.status === 'loading') return <AppLoadingScreeen />

  if (state.status === 'error') {
    return (
      <main className="flex min-h-dvh items-center justify-center bg-background px-6 text-foreground">
        <section
          className="flex max-w-md flex-col items-center gap-5 text-center"
          aria-labelledby="entry-error-title"
        >
          <h1 id="entry-error-title" className="text-xl font-semibold">
            서비스에 연결하지 못했어요
          </h1>
          <p role="alert" className="text-sm text-muted-foreground">
            {state.message}
          </p>
          <Button type="button" onClick={retry}>
            다시 시도
          </Button>
        </section>
      </main>
    )
  }

  if (!state.initialized && !onSetupPage)
    return <Navigate to="/setup" replace />
  if (state.initialized && onSetupPage) return <Navigate to="/login" replace />

  // Initialization does not establish a session. Console authentication is separate.
  return (
    <SetupRefreshContext.Provider value={retry}>
      {children}
    </SetupRefreshContext.Provider>
  )
}
