import { afterEach, describe, expect, it, vi } from 'vitest'
import { getSetupStatus } from './setup'

afterEach(() => vi.unstubAllGlobals())

describe('getSetupStatus', () => {
  it.each([true, false])(
    'reads initialized=%s with the request signal',
    async (initialized) => {
      const fetch = vi
        .fn()
        .mockResolvedValue(new Response(JSON.stringify({ initialized })))
      vi.stubGlobal('fetch', fetch)
      const controller = new AbortController()
      expect(await getSetupStatus(controller.signal)).toBe(initialized)
      expect(fetch).toHaveBeenCalledWith(
        '/api/setup/status',
        expect.objectContaining({
          signal: controller.signal,
          cache: 'no-store',
        }),
      )
    },
  )

  it.each([{}, { initialized: 'false' }, null])(
    'rejects malformed payload %j',
    async (body) => {
      vi.stubGlobal(
        'fetch',
        vi.fn().mockResolvedValue(new Response(JSON.stringify(body))),
      )
      await expect(
        getSetupStatus(new AbortController().signal),
      ).rejects.toThrow()
    },
  )

  it('does not interpret HTTP failure as an uninitialized server', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn().mockResolvedValue(new Response('{}', { status: 503 })),
    )
    await expect(getSetupStatus(new AbortController().signal)).rejects.toThrow()
  })
})
