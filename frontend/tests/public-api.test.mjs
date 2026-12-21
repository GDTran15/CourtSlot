import assert from 'node:assert/strict'
import { test } from 'node:test'
import { browseFacilities, getPublicFacility, listPublicCourts, getPublicCourt, getPublicHours,
  publicRequest, directoryPage, localTimeLabel, priceLabel } from '../src/api/public.ts'

const facility = { id: 'facility/id', name: 'Riverside', address: '1 Road', area: 'Bangkok', timezone: 'Asia/Bangkok', status: 'ACTIVE', canEdit: true }
const court = { id: 'court/id', name: 'Court 1', number: 1, price: 0 }
const page = { content: [facility], page: { number: 2, size: 8, totalPages: 3, totalElements: 17 } }

test('public directory uses stable server pagination and removes owner-only fields', async () => {
  const controller = new AbortController()
  const data = await browseFacilities(2, controller.signal, async (url, options) => {
    assert.equal(url, '/api/v1/facility?page=2&size=8&sort=createdAt,desc&sort=id,desc')
    assert.equal(options.signal, controller.signal)
    return Response.json(page)
  })
  assert.equal(data.content[0].canEdit, undefined)
  assert.equal(data.page.number, 2)
})

test('public transport does not add bearer tokens or depend on refresh', async () => {
  const original = globalThis.fetch
  const calls = []
  globalThis.fetch = async (url, options) => {
    calls.push(url)
    assert.equal(new Headers(options.headers).has('Authorization'), false)
    return Response.json({})
  }
  try { await publicRequest('/api/v1/facility') } finally { globalThis.fetch = original }
  assert.deepEqual(calls, ['/api/v1/facility'])
})

test('detail paths encode identifiers and reject mismatched response identity', async () => {
  assert.equal((await getPublicFacility(facility.id, undefined, async url => {
    assert.equal(url, '/api/v1/facility/facility%2Fid')
    return Response.json(facility)
  })).name, 'Riverside')
  assert.deepEqual(await getPublicCourt(court.id, undefined, async url => {
    assert.equal(url, '/api/v1/court/court%2Fid')
    return Response.json(court)
  }), court)
  await assert.rejects(getPublicCourt('other', undefined, async () => Response.json(court)), error => error.status === 502)
  await assert.rejects(getPublicFacility('other', undefined, async () => Response.json(facility)), error => error.status === 502)
})

test('court list uses facility scope and price DTO, retaining zero and sorting by number', async () => {
  const list = await listPublicCourts(facility.id, undefined, async url => {
    assert.equal(url, '/api/v1/court/facility/facility%2Fid')
    return Response.json([{ ...court, id: 'second', number: 2, price: 25.5 }, court])
  })
  assert.deepEqual(list, [court, { ...court, id: 'second', number: 2, price: 25.5 }])
  assert.equal(priceLabel(list[0].price), '0.00')
  assert.equal(priceLabel(list[1].price), '25.50')
})

test('hours reuse strict week validation with injected public transport and preserve local precision', async () => {
  const week = Array.from({ length: 7 }, (_, i) => ({ dayOfWeek: i + 1, open: i === 0,
    opensAt: i === 0 ? '08:00:00.123456' : null, closesAt: i === 0 ? '20:00:00' : null }))
  const data = await getPublicHours(facility.id, undefined, async url => {
    assert.equal(url, '/api/v1/facility/facility%2Fid/hours')
    return Response.json(week)
  })
  assert.equal(localTimeLabel(data[0].opensAt), '08:00:00.123456')
  assert.equal(localTimeLabel(data[0].closesAt), '20:00')
  await assert.rejects(getPublicHours('id', undefined, async () => Response.json([])), error => error.status === 502)
})

test('bad page queries normalize safely', () => {
  for (const input of [null, '-1', '1.5', 'NaN', 'Infinity', '2147483648', '9007199254740992']) assert.equal(directoryPage(input), 0)
  assert.equal(directoryPage('2'), 2)
})

test('malformed and inactive data cannot become invented facility or court facts', async () => {
  await assert.rejects(getPublicFacility(facility.id, undefined, async () => Response.json({ ...facility, status: 'INACTIVE' })), error => error.status === 404)
  for (const invalid of [{ ...court, price: -1 }, { ...court, price: '25' }, { ...court, number: 0 }, { ...court, name: '' }]) {
    await assert.rejects(getPublicCourt(court.id, undefined, async () => Response.json(invalid)), error => error.status === 502)
  }
  await assert.rejects(browseFacilities(0, undefined, async () => Response.json(page)), error => error.status === 502)
  await assert.rejects(listPublicCourts('id', undefined, async () => Response.json([court, court])), error => error.status === 502)
})

test('read errors propagate without retry loops or writes', async () => {
  let calls = 0
  const error = new Error('network')
  await assert.rejects(getPublicCourt('id', undefined, async () => { calls++; throw error }), failure => failure === error)
  assert.equal(calls, 1)
})
