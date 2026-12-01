import { useState, type FormEvent } from 'react'
import { Navigate, useLocation, useNavigate } from 'react-router'
import { login } from '@/api/auth'
import { useSession } from '@/hooks/useSession'
import { AccessForm, ErrorNotice, inputClass } from '@/components/AccessForm'
import { Button } from '@/components/ui/button'

export default function LoginPage({ master = false }: { master?: boolean }) {
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<unknown>(null)
  const session = useSession()
  const navigate = useNavigate()
  const location = useLocation()
  if (session.account) return <Navigate to="/" replace />
  async function submit(event: FormEvent) {
    event.preventDefault()
    if (busy) return
    setBusy(true)
    setError(null)
    try {
      session.setAccount(await login(master, password, email))
      setPassword('')
      navigate('/', { replace: true })
    } catch (failure) {
      setError(failure)
      setPassword('')
    } finally {
      setBusy(false)
    }
  }
  return (
    <AccessForm
      title={master ? 'MASTER 로그인' : '로그인'}
      description={
        master
          ? '최초 설정에서 지정한 비밀번호로 로그인하세요.'
          : '관리자 계정으로 콘솔에 로그인하세요.'
      }
    >
      {location.state?.setupComplete && (
        <p role="status" className="mb-4 text-sm">
          초기 설정이 완료된 상태입니다. 로그인해주세요.
        </p>
      )}
      <form onSubmit={submit} className="flex flex-col gap-4">
        {!master && (
          <label className="text-sm">
            이메일
            <input
              className={`${inputClass} mt-1`}
              type="email"
              autoComplete="username"
              required
              value={email}
              onChange={(e) => setEmail(e.target.value)}
            />
          </label>
        )}
        <label className="text-sm">
          비밀번호
          <input
            className={`${inputClass} mt-1`}
            type="password"
            autoComplete="current-password"
            required
            value={password}
            onChange={(e) => setPassword(e.target.value)}
          />
        </label>
        <ErrorNotice error={error} />
        <Button type="submit" disabled={busy}>
          {busy ? '로그인 중…' : '로그인'}
        </Button>
      </form>
    </AccessForm>
  )
}
