import type { ReactNode } from 'react'
import { ApiError } from '@/api/client'

export const inputClass =
  'w-full rounded-md border border-border bg-background px-3 py-2 text-foreground focus:outline-none focus:ring-2 focus:ring-ring'
export const passwordHint =
  '8~20자, 영문 대문자·소문자·숫자·특수문자를 모두 포함해주세요. 공백은 사용할 수 없습니다.'

export function AccessForm({
  title,
  description,
  children,
}: {
  title: string
  description: string
  children: ReactNode
}) {
  return (
    <main className="flex min-h-dvh items-center justify-center bg-background px-6 py-12 text-foreground">
      <section className="w-full max-w-md rounded-xl border border-border bg-card p-8 shadow-sm">
        <p className="mb-6 text-sm font-semibold text-muted-foreground">
          LLM Router
        </p>
        <h1 className="text-2xl font-semibold">{title}</h1>
        <p className="mb-7 mt-2 text-sm text-muted-foreground">{description}</p>
        {children}
      </section>
    </main>
  )
}

export function ErrorNotice({ error }: { error: unknown }) {
  if (!error) return null
  const api = error instanceof ApiError ? error : null
  return (
    <div
      role="alert"
      className="rounded-md border border-destructive/30 p-3 text-sm text-destructive"
    >
      <p>{error instanceof Error ? error.message : String(error)}</p>
      {api?.violations.length ? (
        <ul className="mt-2 list-inside list-disc">
          {api.violations.map((v) => (
            <li key={`${v.field}-${v.code}`}>{v.message}</li>
          ))}
        </ul>
      ) : null}
      {api?.traceId && (
        <p className="mt-2 break-all text-xs text-muted-foreground">
          문의용 추적 ID: {api.traceId}
        </p>
      )}
    </div>
  )
}
