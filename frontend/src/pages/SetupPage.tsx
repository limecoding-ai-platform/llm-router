import { useState, type FormEvent } from 'react'
import { useNavigate } from 'react-router'
import { apiRequest, ApiError } from '@/api/client'
import { getSetupStatus } from '@/api/setup'
import { useSetupRefresh } from '@/hooks/useSetupRefresh'
import {
  AccessForm,
  ErrorNotice,
  inputClass,
  passwordHint,
} from '@/components/AccessForm'
import { Button } from '@/components/ui/button'

export default function SetupPage() {
  const [password, setPassword] = useState('')
  const [confirmation, setConfirmation] = useState('')
  const [busy, setBusy] = useState(false)
  const [uncertain, setUncertain] = useState(false)
  const [error, setError] = useState<unknown>(null)
  const refresh = useSetupRefresh()
  const navigate = useNavigate()
  function complete() {
    setPassword('')
    setConfirmation('')
    navigate('/master/login', { replace: true, state: { setupComplete: true } })
    refresh()
  }
  async function checkStatus() {
    setBusy(true)
    try {
      const initialized = await getSetupStatus(AbortSignal.timeout(10000))
      if (initialized) {
        complete()
        return
      }
      setUncertain(false)
      setError(
        new Error(
          '초기 설정이 완료되지 않았습니다. 입력 내용을 확인하고 다시 시도해주세요.',
        ),
      )
    } catch (failure) {
      setUncertain(true)
      setError(failure)
    } finally {
      setBusy(false)
    }
  }
  async function submit(event: FormEvent) {
    event.preventDefault()
    if (busy || uncertain) return
    if (password !== confirmation) {
      setError(new Error('비밀번호가 일치하지 않습니다.'))
      return
    }
    setBusy(true)
    setError(null)
    try {
      await apiRequest('/setup', {
        method: 'POST',
        json: { password },
        signal: AbortSignal.timeout(15000),
      })
      complete()
    } catch (failure) {
      if (
        !(failure instanceof ApiError) ||
        failure.kind !== 'http' ||
        (failure.status ?? 500) >= 500 ||
        failure.status === 409
      ) {
        await checkStatus()
      } else {
        setError(failure)
      }
    } finally {
      setBusy(false)
    }
  }
  return (
    <AccessForm
      title="초기 설정"
      description="이 서버의 최초 MASTER 계정을 설정합니다. 설정이 끝나면 로그인하여 바로 운영하거나 관리자를 추가할 수 있어요."
    >
      <form onSubmit={submit} className="flex flex-col gap-4">
        <label className="text-sm">
          비밀번호
          <input
            className={`${inputClass} mt-1`}
            type="password"
            autoComplete="new-password"
            required
            minLength={8}
            maxLength={20}
            value={password}
            onChange={(e) => setPassword(e.target.value)}
            aria-describedby="password-policy"
          />
        </label>
        <p id="password-policy" className="text-xs text-muted-foreground">
          {passwordHint}
        </p>
        <label className="text-sm">
          비밀번호 확인
          <input
            className={`${inputClass} mt-1`}
            type="password"
            autoComplete="new-password"
            required
            value={confirmation}
            onChange={(e) => setConfirmation(e.target.value)}
          />
        </label>
        <ErrorNotice error={error} />
        {uncertain ? (
          <Button
            type="button"
            disabled={busy}
            onClick={() => void checkStatus()}
          >
            초기 설정 상태 다시 확인
          </Button>
        ) : (
          <Button type="submit" disabled={busy}>
            {busy ? '설정 확인 중…' : '초기 설정 완료'}
          </Button>
        )}
      </form>
    </AccessForm>
  )
}
