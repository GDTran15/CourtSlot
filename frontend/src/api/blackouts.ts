import { auth } from './auth.ts'
import { ApiError } from './http.ts'

export type Blackout = { courtId: string; blackoutId: string; startsAt: string; endsAt: string }
export type BlackoutInput = { startsAt: string; endsAt: string; reason: string }

const path = (courtId: string) => `/api/v1/court/${encodeURIComponent(courtId)}/blackouts`
const invalid = () => new ApiError('Unable to read court blackouts.', 502)

export async function listBlackouts(courtId: string, signal?: AbortSignal, request = auth.request): Promise<Blackout[]> {
  const response = await request(path(courtId), { signal, cache: 'no-store' })
  const rows = await response.json().catch(() => { throw invalid() })
  if (!Array.isArray(rows)) throw invalid()
  const ids = new Set<string>()
  return rows.map(row => {
    if (row?.courtId !== courtId || typeof row.blackoutId !== 'string' || !row.blackoutId.trim()
      || ids.has(row.blackoutId) || typeof row.startsAt !== 'string' || typeof row.endsAt !== 'string'
      || !row.startsAt.endsWith('Z') || !row.endsAt.endsWith('Z')
      || !(Date.parse(row.startsAt) < Date.parse(row.endsAt))) throw invalid()
    ids.add(row.blackoutId)
    return { courtId, blackoutId: row.blackoutId, startsAt: row.startsAt, endsAt: row.endsAt }
  })
}

export async function createBlackout(courtId: string, input: BlackoutInput, request = auth.request) {
  const { startsAt, endsAt, reason } = input
  await request(path(courtId), {
    method: 'POST', body: JSON.stringify({ startsAt, endsAt, reason: reason.trim() }),
  })
}

export async function deleteBlackout(courtId: string, blackoutId: string, request = auth.request) {
  await request(`${path(courtId)}/${encodeURIComponent(blackoutId)}`, { method: 'DELETE' })
}
