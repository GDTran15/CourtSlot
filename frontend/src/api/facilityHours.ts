import { auth } from './auth.ts'
import { ApiError } from './http.ts'

export type FacilityHoursInput = { dayOfWeek: number; opensAt: string; closesAt: string }
export type FacilityHours = { dayOfWeek: number; open: boolean; opensAt: string | null; closesAt: string | null }
export type HoursDraft = { dayOfWeek: number; open: boolean; opensAt: string; closesAt: string }
export const weekdays = ['Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday', 'Sunday'] as const
type Request = (url: string, options?: RequestInit) => Promise<Response>

// Compare wall-clock times without Date, offsets, browser timezone or precision loss.
export function localTimeValue(value: string): number | null {
  if (!/^(?:[01]\d|2[0-3]):[0-5]\d(?::[0-5]\d(?:\.\d{1,6})?)?$/.test(value)) return null
  const [hours, minutes, seconds = '0'] = value.split(':')
  const [whole, fraction = ''] = seconds.split('.')
  return (Number(hours) * 3600 + Number(minutes) * 60 + Number(whole)) * 1_000_000 + Number(fraction.padEnd(6, '0'))
}

export function validateDraft(week: HoursDraft[]): Record<number, string> {
  const errors: Record<number, string> = {}
  for (const day of week) {
    if (!day.open) continue
    const start = localTimeValue(day.opensAt)
    const end = localTimeValue(day.closesAt)
    if (start === null || end === null) errors[day.dayOfWeek] = 'Enter both times in 24-hour format, e.g. 08:00 and 20:00.'
    else if (start >= end) errors[day.dayOfWeek] = 'Closing time must be after opening time on the same day.'
  }
  return errors
}

export function hoursDraft(week: FacilityHours[]): HoursDraft[] {
  const display = (time: string | null) => time?.replace(/^(\d{2}:\d{2}):00$/, '$1') ?? ''
  return week.map(day => ({ ...day, opensAt: display(day.opensAt), closesAt: display(day.closesAt) }))
}

export function hoursInput(week: HoursDraft[]): FacilityHoursInput[] {
  return week.filter(day => day.open).map(({ dayOfWeek, opensAt, closesAt }) => ({ dayOfWeek, opensAt, closesAt }))
}

export function hoursChanged(week: HoursDraft[], baseline: FacilityHours[]): boolean {
  return week.some((day, index) => {
    const old = baseline[index]
    return day.open !== old.open || (day.open && (localTimeValue(day.opensAt) !== localTimeValue(old.opensAt ?? '')
      || localTimeValue(day.closesAt) !== localTimeValue(old.closesAt ?? '')))
  })
}

function parseWeek(value: unknown): FacilityHours[] {
  if (!Array.isArray(value) || value.length !== 7) throw new Error('Incomplete weekly hours')
  const seen = new Set<number>()
  const week = value.map((day: unknown) => {
    if (!day || typeof day !== 'object') throw new Error('Invalid hours')
    const row = day as Record<string, unknown>
    const { dayOfWeek, open, opensAt, closesAt } = row
    if (typeof dayOfWeek !== 'number' || !Number.isInteger(dayOfWeek) || dayOfWeek < 1 || dayOfWeek > 7
      || seen.has(dayOfWeek) || typeof open !== 'boolean') throw new Error('Invalid weekday')
    seen.add(dayOfWeek)
    if (open) {
      if (typeof opensAt !== 'string' || typeof closesAt !== 'string') throw new Error('Missing times')
      const start = localTimeValue(opensAt), end = localTimeValue(closesAt)
      if (start === null || end === null || start >= end) throw new Error('Invalid interval')
    } else if (opensAt !== null || closesAt !== null) throw new Error('Invalid closed day')
    return { dayOfWeek, open, opensAt, closesAt } as FacilityHours
  })
  return week.sort((a, b) => a.dayOfWeek - b.dayOfWeek)
}

export async function getFacilityHours(id: string, signal?: AbortSignal, request: Request = auth.request): Promise<FacilityHours[]> {
  const response = await request(`/api/v1/facility/${encodeURIComponent(id)}/hours`, { signal })
  try { return parseWeek(await response.json()) }
  catch { throw new ApiError('The saved hours could not be read. Please reload hours.', 502) }
}

export async function replaceFacilityHours(id: string, week: FacilityHoursInput[], request: Request = auth.request): Promise<FacilityHours[] | null> {
  const response = await request(`/api/v1/facility/${encodeURIComponent(id)}/hours`, {
    method: 'PUT', body: JSON.stringify(week.map(({ dayOfWeek, opensAt, closesAt }) => ({ dayOfWeek, opensAt, closesAt }))),
  })
  // HTTP success confirms the save even when the returned representation cannot be displayed.
  try { return parseWeek(await response.json()) }
  catch { return null }
}
