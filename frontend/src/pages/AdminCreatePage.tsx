import { useState, type FormEvent } from 'react'
import { createAdmin } from '@/api/auth'
import { ApiError } from '@/api/client'
import { useSession } from '@/hooks/useSession'
import { ErrorNotice, inputClass, passwordHint } from '@/components/AccessForm'
import { Button } from '@/components/ui/button'

export default function AdminCreatePage() {
  const session = useSession()
  const [email, setEmail] = useState('')
  const [displayName, setDisplayName] = useState('')
  const [password, setPassword] = useState('')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<unknown>(null)
  const [created, setCreated] = useState('')
  if (session.account?.role !== 'MASTER')
    return (
      <p role="alert" className="p-6">
        관리자 생성은 MASTER만 사용할 수 있습니다.
      </p>
    )
  async function submit(event: FormEvent) {
    event.preventDefault()
    if (busy) return
    setBusy(true)
    setError(null)
    setCreated('')
    try {
      const account = await createAdmin({ email, displayName, password })
      setCreated(account.email ?? '')
      setEmail('')
      setDisplayName('')
      setPassword('')
    } catch (failure) {
      setError(failure)
      if (failure instanceof ApiError && failure.status === 401)
        session.setAccount(null)
    } finally {
      setBusy(false)
    }
  }
  return (
    <section className="m-6 max-w-lg rounded-xl border border-border bg-card p-6">
      <h2 className="text-xl font-semibold">관리자 생성</h2>
      <p className="mb-6 mt-2 text-sm text-muted-foreground">
        새 ADMIN은 일반 로그인 화면에서 이메일과 비밀번호로 로그인할 수
        있습니다.
      </p>
      <form className="flex flex-col gap-4" onSubmit={submit}>
        <label>
          이메일
          <input
            className={`${inputClass} mt-1`}
            type="email"
            required
            maxLength={254}
            autoComplete="off"
            value={email}
            onChange={(e) => setEmail(e.target.value)}
          />
        </label>
        <label>
          표시 이름
          <input
            className={`${inputClass} mt-1`}
            required
            maxLength={100}
            value={displayName}
            onChange={(e) => setDisplayName(e.target.value)}
          />
        </label>
        <label>
          비밀번호
          <input
            className={`${inputClass} mt-1`}
            type="password"
            required
            minLength={8}
            maxLength={20}
            autoComplete="new-password"
            value={password}
            onChange={(e) => setPassword(e.target.value)}
          />
        </label>
        <p className="text-xs text-muted-foreground">{passwordHint}</p>
        <ErrorNotice error={error} />
        {created && (
          <p role="status" className="text-sm">
            {created} 관리자를 생성했습니다.
          </p>
        )}
        <Button type="submit" disabled={busy}>
          {busy ? '생성 중…' : '관리자 생성'}
        </Button>
      </form>
    </section>
  )
}
