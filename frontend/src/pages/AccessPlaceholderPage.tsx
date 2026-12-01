export default function AccessPlaceholderPage({
  mode,
}: {
  mode: 'setup' | 'login'
}) {
  const setup = mode === 'setup'
  return (
    <main className="flex min-h-dvh items-center justify-center bg-background px-6 text-foreground">
      <section className="flex max-w-md flex-col gap-4 text-center">
        <h1 className="text-2xl font-semibold">
          {setup ? '초기 설정' : '로그인'}
        </h1>
        <p className="text-sm text-muted-foreground">
          {setup
            ? '최초 MASTER 계정 설정 화면을 준비하고 있어요.'
            : '로그인 화면을 준비하고 있어요.'}
        </p>
      </section>
    </main>
  )
}
