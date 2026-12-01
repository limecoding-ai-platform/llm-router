import { ApiError, apiRequest } from '@/api/client'

export async function getSetupStatus(signal: AbortSignal): Promise<boolean> {
  const data = await apiRequest<unknown>('/setup', {
    signal,
    cache: 'no-store',
  })
  if (
    typeof data !== 'object' ||
    data === null ||
    !('initialized' in data) ||
    typeof data.initialized !== 'boolean'
  ) {
    throw new ApiError(
      'invalid_response',
      '초기화 상태 응답 형식이 올바르지 않습니다.',
    )
  }
  return data.initialized
}
