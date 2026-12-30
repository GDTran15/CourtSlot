import { ApiError } from './http.ts'
import { publicRequest } from './public.ts'

export type Slot = { startsAt: string; endsAt: string; available: boolean; added?: boolean }
export type Court = { courtId: string; courtName: string; courtNumber: number; slots: Slot[] }
export type Schedule = { timezone: string; courts: Court[] }

export const HOUR = 3_600_000
const invalid = () => new ApiError('Invalid availability response.', 502)
const text = (value: unknown) => typeof value === 'string' && value.trim().length > 0

function instant(value: string) {
  if (typeof value !== 'string' || !value.endsWith('Z') || !Number.isFinite(Date.parse(value))) throw invalid()
  return Date.parse(value)
}

function validateCourt(court: Court, open: number, close: number): Court {
  if (!text(court?.courtId) || !text(court.courtName) || !Number.isSafeInteger(court.courtNumber)
    || court.courtNumber < 1 || !Array.isArray(court.slots)) throw invalid()

  const slots = court.slots.map(slot => {
    if (typeof slot?.available !== 'boolean') throw invalid()
    const start = instant(slot.startsAt), end = instant(slot.endsAt)
    if (start < open || end > close || (start - open) % HOUR || end - start !== HOUR) throw invalid()
    return { startsAt: slot.startsAt, endsAt: slot.endsAt, available: slot.available }
  }).sort((a, b) => Date.parse(a.startsAt) - Date.parse(b.startsAt))
  if (new Set(slots.map(slot => Date.parse(slot.startsAt))).size !== slots.length) throw invalid()
  return { courtId: court.courtId, courtName: court.courtName, courtNumber: court.courtNumber, slots }
}

export async function getAvailability(id: string, date: string, timezone: string, signal: AbortSignal,
  request = publicRequest): Promise<Schedule | 'closed'> {
  const url = `/api/v1/facilities/${encodeURIComponent(id)}/availability?date=${encodeURIComponent(date)}`
  try {
    const response = await request(url, { signal, cache: 'no-store' })
    const data = await response.json().catch(() => { throw invalid() })
    if (data?.facilityId !== id || data.date !== date || data.timezone !== timezone || !Array.isArray(data.courts)) throw invalid()
    const open = instant(data.opensAt), close = instant(data.closesAt)
    if (close <= open) throw invalid()
    const courts: Court[] = data.courts.map((court: Court) => validateCourt(court, open, close))
    if (new Set(courts.map(court => court.courtId)).size !== courts.length) throw invalid()
    return { timezone: data.timezone, courts: courts.sort((a, b) => a.courtNumber - b.courtNumber) }
  } catch (error) {
    if (error instanceof ApiError && error.status === 404 && error.message === 'Facility hour not found') return 'closed'
    throw error
  }
}
