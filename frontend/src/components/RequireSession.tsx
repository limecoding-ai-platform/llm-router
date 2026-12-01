import { Navigate, Outlet } from 'react-router'
import { useSession } from '@/hooks/useSession'
import { Button } from './ui/button'

export default function RequireSession() {
  const session = useSession()
  if (session.loading)
    return (
      <main className="p-8" role="status">
        로그인 상태 확인 중…
      </main>
    )
  if (session.error)
    return (
      <main className="p-8">
        <p role="alert">{session.error}</p>
        <Button onClick={session.refresh}>다시 시도</Button>
      </main>
    )
  if (!session.account) return <Navigate to="/login" replace />
  return <Outlet />
}
