import assert from 'node:assert/strict'
import { test } from 'node:test'
import { getFacilityHours, replaceFacilityHours, hoursDraft, hoursInput, hoursChanged, validateDraft, localTimeValue } from '../src/api/facilityHours.ts'

const week = () => Array.from({ length: 7 }, (_, i) => ({ dayOfWeek: i + 1, open: i === 0,
  opensAt: i === 0 ? '08:00:00.123456' : null, closesAt: i === 0 ? '20:00:00' : null }))

test('hours GET encodes selected facility ID and forwards abort signal', async () => {
  const controller = new AbortController()
  const result = await getFacilityHours('facility/id', controller.signal, async (url, options) => {
    assert.equal(url, '/api/v1/facility/facility%2Fid/hours')
    assert.equal(options.signal, controller.signal)
    return Response.json(week().reverse())
  })
  assert.deepEqual(result, week())
})

test('invalid or incomplete read is rejected instead of creating a closed schedule', async () => {
  for (const invalid of [[], null, [...week().slice(0, 6)], [...week().slice(0, 6), week()[0]],
    week().map(day => day.dayOfWeek === 1 ? { ...day, opensAt: '20:00', closesAt: '08:00' } : day)]) {
    await assert.rejects(getFacilityHours('id', undefined, async () => Response.json(invalid)), error => error.status === 502)
  }
})

test('PUT allowlists each open-day entry and uses returned authoritative schedule', async () => {
  const input = [{ dayOfWeek: 1, opensAt: '08:00:00.123456', closesAt: '20:00', open: true, ownerId: 'ignored' }]
  assert.deepEqual(await replaceFacilityHours('id/1', input, async (url, options) => {
    assert.equal(url, '/api/v1/facility/id%2F1/hours')
    assert.equal(options.method, 'PUT')
    assert.deepEqual(JSON.parse(options.body), [{ dayOfWeek: 1, opensAt: '08:00:00.123456', closesAt: '20:00' }])
    return Response.json(week())
  }), week())
})

test('empty week sends [] and successful malformed response does not imply failed save', async () => {
  const result = await replaceFacilityHours('id', [], async (_url, options) => {
    assert.equal(options.body, '[]')
    return new Response('invalid-json', { status: 200 })
  })
  assert.equal(result, null)
})

test('failed mutation propagates without replay', async () => {
  let calls = 0
  await assert.rejects(replaceFacilityHours('id', [], async () => { calls++; throw new Error('network') }), /network/)
  assert.equal(calls, 1)
})

test('local-time comparison preserves microseconds and rejects overnight/date/offset formats', () => {
  assert.equal(localTimeValue('08:00:00.000001'), localTimeValue('08:00') + 1)
  for (const bad of ['24:00', '8:00', '08:60', '08:00Z', '2026-12-21T08:00', '08:00:00.1234567', '']) assert.equal(localTimeValue(bad), null)
  for (const [opensAt, closesAt] of [['20:00', '08:00'], ['08:00', '08:00'], ['', '20:00']]) {
    assert.ok(validateDraft([{ dayOfWeek: 1, open: true, opensAt, closesAt }])[1])
  }
})

test('draft round trip keeps stored precision and ignores unsubmitted closed-day times', () => {
  const baseline = week()
  const draft = hoursDraft(baseline)
  assert.equal(draft[0].opensAt, '08:00:00.123456')
  assert.equal(draft[0].closesAt, '20:00')
  assert.equal(hoursChanged(draft, baseline), false)
  draft[1].opensAt = '09:00'
  draft[1].closesAt = '17:00'
  assert.equal(hoursChanged(draft, baseline), false)
  assert.equal(hoursInput(draft).length, 1)
  draft[1].open = true
  assert.equal(hoursChanged(draft, baseline), true)
  assert.deepEqual(validateDraft(draft), {})
  assert.equal(hoursInput(draft).length, 2)
})
