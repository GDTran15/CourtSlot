import assert from 'node:assert/strict'
import { test } from 'node:test'
import { createAuthClient } from '../src/api/auth.ts'
import { createBooking } from '../src/api/booking.ts'

const interval = { courtId: 'north', startsAt: '2027-01-02T06:00:00Z', endsAt: '2027-01-02T08:00:00Z' }
const draft = { key: 'attempt', items: [{ ...interval, name: 'North Court', price: 500 }] }
const receipt = { bookingId: 'booking-id', totalPrice: 0 }

test('session refresh retries with identical booking details and key', async () => {
  const posts = []
  const client = createAuthClient(async (url, options) => {
    if (url.endsWith('/refresh')) return Response.json({ token: 'h.e30.s' })
    if (url.endsWith('/me')) return Response.json({ email: 'player@example.com' })
    assert.equal(url, '/api/v1/booking')
    assert.equal(options.method, 'POST')
    posts.push({ key: options.headers.get('Idempotency-Key'), body: JSON.parse(options.body) })
    if (posts.length === 1) return new Response(null, { status: 401 })
    assert.equal(options.headers.get('Authorization'), 'Bearer h.e30.s')
    return Response.json(receipt, { status: 201 })
  })
  assert.deepEqual(await createBooking(draft, client.request), receipt)
  const expected = { key: draft.key, body: { bookingItemRequestList: [interval] } }
  assert.deepEqual(posts, [expected, expected])
})

test('incomplete or invalid receipts cannot confirm a reservation', async () => {
  for (const result of [null, {}, { ...receipt, bookingId: ' ' }, { ...receipt, totalPrice: -1 }]) {
    await assert.rejects(createBooking(draft, async () => Response.json(result, { status: 201 })), { status: 502 })
  }
  await assert.rejects(createBooking(draft, async () => Response.json(receipt)), { status: 502 })
})
