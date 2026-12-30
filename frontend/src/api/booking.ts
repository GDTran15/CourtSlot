import { auth } from './auth.ts'
import { ApiError } from './http.ts'
import type { Selection } from '../components/availability/selection.ts'

export type BookingTime = Selection & { name: string; date: string; label: string }
export type BookingDraft = { facilityId: string; name: string; timezone: string; items: BookingTime[]; key: string }
export type Receipt = { bookingId: string; totalPrice: number }

export async function createBooking(draft: BookingDraft, request = auth.request): Promise<Receipt> {
  const bookingItemRequestList = draft.items.map(({ courtId, startsAt, endsAt }) => ({ courtId, startsAt, endsAt }))
  const response = await request('/api/v1/booking', {
    method: 'POST',
    headers: { 'Idempotency-Key': draft.key },
    body: JSON.stringify({ bookingItemRequestList }),
    signal: AbortSignal.timeout(30_000),
  })
  const result = await response.json().catch(() => null)
  if (response.status !== 201 || typeof result?.bookingId !== 'string' || !result.bookingId.trim()
    || !Number.isFinite(result.totalPrice) || result.totalPrice < 0) {
    throw new ApiError('Unable to verify the booking receipt.', 502)
  }
  return { bookingId: result.bookingId, totalPrice: result.totalPrice }
}
