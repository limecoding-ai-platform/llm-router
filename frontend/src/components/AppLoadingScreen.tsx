import { ArrowUpRight } from "lucide-react";

export function AppLoadingScreeen() {
    return (
        <main className="flex min-h-dvh items-center justify-center bg-[#191b1d] px-6">
            <div className="flex flex-col items-center">
                <div
                    aria-hidden="true"
                    className="relative flex size-36 items-center justify-center"
                >
                    {/* 은은한 원형 트랙 */}
                    <div className="absolute inset-2 rounded-full border-8 border-[#9a8bf5]/10" />

                    {/* 회전하는 보라색 링 */}
                    <div
                        className="absolute inset-2 rounded-full border-8 border-transparent border-t-[#9a8bf5] animate-spin animation-duration-[1.5s] motion-reduce:animate-none"
                    />

                    {/* 중앙에 고정된 로고 */}
                    <div className="relative flex size-18 items-center justify-center rounded-[19px] bg-[#9a8bf5] shadow-[0_0_32px_#9a8bf538]">
                        <ArrowUpRight
                            className="size-9 text-[#121416]"
                            strokeWidth={3}
                        />
                    </div>
                </div>

                <h1 className="mt-6 text-3xl font-semibold tracking-tight text-[#f4f5f7]">
                    routekit
                </h1>

                <p
                    role="status"
                    className="mt-10 text-s text-[#a8afb7]"
                >
                    서비스 상태를 확인하고 있어요
                </p>
            </div>
        </main>
    )
}