import assert from 'node:assert/strict'
import { test } from 'node:test'
import { createCourt, updateCourt, listOwnerCourts, changeCourtStatus } from '../src/api/court.ts'

test('court status PATCH encodes the court ID and sends only the target status', async () => {
  await changeCourtStatus('court/id', 'INACTIVE', async (url, options) => {
    assert.equal(url, '/api/v1/court/court%2Fid/status')
    assert.equal(options.method, 'PATCH')
    assert.deepEqual(JSON.parse(options.body), { status: 'INACTIVE' })
    return Response.json({ id: 'court/id', name: 'Court', number: 1, price: 20 })
  })
})

test('court status failure is propagated without replaying the mutation', async () => {
  let calls = 0
  const failure = new Error('conflict')
  await assert.rejects(changeCourtStatus('court', 'ACTIVE', async () => {
    calls++
    throw failure
  }), error => error === failure)
  assert.equal(calls, 1)
})

test('update sends only editable fields to the encoded court path', async () => {
  await updateCourt('court/id', { name: 'New', number: 2, sportType: 'PICKLEBALL', pricePerHour: 0,
    facilityId: 'ignored', ownerId: 'ignored', status: 'INACTIVE' }, async (url, options) => {
    assert.equal(url, '/api/v1/court/court%2Fid')
    assert.equal(options.method, 'PUT')
    assert.deepEqual(JSON.parse(options.body), { name: 'New', number: 2, sportType: 'PICKLEBALL', pricePerHour: 0 })
    return new Response('{}', { status: 200 })
  })
})

test('owner list uses the protected path and retains editable fields', async () => {
  const courts = [{ id: 'court', name: 'Court', number: 1, sportType: 'BADMINTON', pricePerHour: 20, status: 'INACTIVE' }]
  assert.deepEqual(await listOwnerCourts('facility/id', async url => {
    assert.equal(url, '/api/v1/court/owner/facility/facility%2Fid')
    return Response.json(courts)
  }), courts)
})

test('update failure propagates without automatic retry', async () => {
  let calls = 0
  await assert.rejects(updateCourt('id', { name: 'Court', number: 1, sportType: 'BADMINTON', pricePerHour: 0 }, async () => {
    calls++
    throw new Error('network')
  }), /network/)
  assert.equal(calls, 1)
})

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
