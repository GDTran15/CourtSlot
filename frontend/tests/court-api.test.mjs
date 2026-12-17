import assert from 'node:assert/strict'
import { test } from 'node:test'
import { createCourt } from '../src/api/court.ts'

test('court creation encodes the facility ID, allowlists fields and accepts an empty 201', async () => {
  let calls = 0
  const result = await createCourt('facility/id', {
    name: 'Court 1', number: 1, sportType: 'BADMINTON', pricePerHour: 0, ownerId: 'ignored', status: 'INACTIVE',
  }, async (url, options) => {
    calls++
    assert.equal(url, '/api/v1/court/facility/facility%2Fid')
    assert.equal(options.method, 'POST')
    assert.deepEqual(JSON.parse(options.body), { name: 'Court 1', number: 1, sportType: 'BADMINTON', pricePerHour: 0 })
    return new Response(null, { status: 201 })
  })
  assert.equal(result, undefined)
  assert.equal(calls, 1)
})

test('court helper propagates failure without replaying creation', async () => {
  let calls = 0
  const failure = new Error('conflict')
  await assert.rejects(createCourt('facility', { name: 'Court', number: 1, sportType: 'PICKLEBALL', pricePerHour: 20 }, async () => {
    calls++
    throw failure
  }), error => error === failure)
  assert.equal(calls, 1)
})
