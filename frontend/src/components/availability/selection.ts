import { HOUR } from '../../api/availability.ts'
import type { Court } from '../../api/availability.ts'

export type Selection = { courtId: string; startsAt: string; endsAt: string }
export const MAX_HOURS = 4

export function canStartBooking(startsAt: string, now: number) {
  const lead = Date.parse(startsAt) - now
  return lead >= HOUR && lead <= 7 * 24 * HOUR
}

export function duration(range: Selection) {
  return (Date.parse(range.endsAt) - Date.parse(range.startsAt)) / HOUR
}

// Walk from the anchor so a fast drag cannot skip a blocked or missing hour.
export function selectRange(court: Court, anchor: number, target = anchor): Selection | null {
  const { slots, courtId } = court
  if (!slots[anchor]?.available) return null
  const step = target < anchor ? -1 : 1
  let last = anchor
  while (last !== target && Math.abs(last - anchor) + 1 < MAX_HOURS) {
    const next = last + step
    if (!slots[next]?.available) break
    const earlier = slots[Math.min(last, next)], later = slots[Math.max(last, next)]
    if (Date.parse(earlier.endsAt) !== Date.parse(later.startsAt)) break
    last = next
  }
  return { courtId, startsAt: slots[Math.min(anchor, last)].startsAt, endsAt: slots[Math.max(anchor, last)].endsAt }
}

export function validSelection(courts: Court[], range: Selection) {
  const court = courts.find(item => item.courtId === range.courtId)
  if (!court) return false
  const start = court.slots.findIndex(slot => slot.startsAt === range.startsAt)
  return selectRange(court, start, start + duration(range) - 1)?.endsAt === range.endsAt
}
