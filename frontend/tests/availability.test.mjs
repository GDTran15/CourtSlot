import { test } from 'node:test'
import assert from 'node:assert/strict'
import { getAvailability } from '../src/api/availability.ts'
import { canStartBooking, selectRange, duration, validSelection } from '../src/components/availability/selection.ts'
import { dateWindow, timeLabels } from '../src/components/availability/time.ts'

const at = hour => new Date(Date.UTC(2026, 11, 24, hour)).toISOString()
const slots = Array.from({ length: 7 }, (_, hour) => ({
  startsAt: at(hour), endsAt: at(hour + 1), available: true,
}))
const court = { courtId: 'a', courtName: 'North', courtNumber: 1, slots }

test('single hour and both drag directions preserve original instants', () => {
  assert.deepEqual(selectRange(court, 1), { courtId: 'a', startsAt: at(1), endsAt: at(2) })
  assert.deepEqual(selectRange(court, 1, 3), selectRange(court, 3, 1))
  assert.equal(duration(selectRange(court, 1, 3)), 3)
  assert.equal(duration(selectRange(court, 0, 6)), 4)
  assert.equal(duration(selectRange(court, 6, 0)), 4)
})

test('cannot start on or jump over a blocked hour, gap or another court', () => {
  const blocked = { ...court, slots: slots.map((slot, i) => ({ ...slot, available: i !== 2 })) }
  const sparse = { ...court, slots: slots.filter((_, i) => i !== 2) }
  assert.equal(selectRange(blocked, 2), null)
  assert.equal(selectRange(blocked, 0, 6).endsAt, at(2))
  assert.equal(selectRange(blocked, 4, 0).startsAt, at(3))
  assert.equal(selectRange(sparse, 1, 4).endsAt, at(2))
  const range = selectRange(court, 1, 3)
  for (const other of [blocked, sparse, { ...court, courtId: 'b' }]) assert.equal(validSelection([other], range), false)
  assert.ok(validSelection([court], range))
})

test('calendar days follow the facility across year end and DST', () => {
  assert.deepEqual(dateWindow('Australia/Sydney', new Date('2026-12-30T15:00Z'), 2), ['2026-12-31', '2027-01-01'])
  assert.equal(dateWindow('America/New_York', new Date('2026-11-01T05:00Z'))[6], '2026-11-07')
})

test('Java fixed offsets work for the facility date and slot labels', () => {
  const instant = '2026-12-23T21:00:00Z'
  assert.equal(dateWindow('GMT+11', new Date(instant))[0], '2026-12-24')
  assert.equal(timeLabels('GMT+11', [instant])(instant), '08:00')
  assert.equal(timeLabels('UTC-03:30', [instant])(instant), '17:30')
  assert.equal(timeLabels('GMT+7', [instant])(instant), '04:00')
})

test('fold hours remain unique and spring gaps use elapsed hours', () => {
  const fold = ['2026-11-01T05:00:00Z', '2026-11-01T06:00:00Z']
  const label = timeLabels('America/New_York', fold)
  assert.match(label(fold[0]), /01:00 GMT-4/)
  assert.match(label(fold[1]), /01:00 GMT-5/)
  const gap = ['2026-03-08T06:00:00Z', '2026-03-08T07:00:00Z']
  assert.deepEqual(gap.map(timeLabels('America/New_York', gap)), ['01:00', '03:00'])
  assert.equal(duration({ startsAt: gap[0], endsAt: gap[1] }), 1)
})

test('public GET validates identity, orders slots and rejects ambiguous data', async () => {
  const data = { facilityId: 'a/b', timezone: 'UTC', date: '2026-12-24', opensAt: at(0), closesAt: at(7), courts: [court] }
  const load = body => getAvailability('a/b', data.date, 'UTC', undefined, async url => {
    assert.equal(url, '/api/v1/facilities/a%2Fb/availability?date=2026-12-24')
    return Response.json(body)
  })
  const result = await load({ ...data, courts: [{ ...court, slots: slots.toReversed() }] })
  assert.deepEqual(result.courts, [court])
  for (const change of [{ date: '2026-12-25' }, { facilityId: 'b' }, { timezone: 'Asia/Bangkok' },
    { courts: [court, court] }, { courts: [{ ...court, slots: [slots[0], slots[0]] }] }]) {
    await assert.rejects(load({ ...data, ...change }), { status: 502 })
  }
})

test('booking window includes exactly one hour and seven elapsed days', () => {
  const now = Date.parse(at(0))
  assert.equal(canStartBooking(at(0), now), false)
  assert.equal(canStartBooking(at(1), now + 1), false)
  assert.equal(canStartBooking(at(1), now), true)
  assert.equal(canStartBooking(at(168), now), true)
  assert.equal(canStartBooking(at(168), now - 1), false)
})
