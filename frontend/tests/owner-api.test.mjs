import assert from 'node:assert/strict'
import { test } from 'node:test'
import { createAuthClient } from '../src/api/auth.ts'
import { createFacility, listFacilities, listOwnerFacilities, getFacilityChanges, updateFacility, changeFacilityStatus } from '../src/api/facilities.ts'

const token = (role = 'OWNER', id = 'owner-id') => `header.${Buffer.from(JSON.stringify({ sub: 'owner@example.com', roles: [`ROLE_${role}`], user_id: id, exp: 4102444800 })).toString('base64url')}.signature`
const profile = () => Response.json({ email: 'owner@example.com', createdAt: '2026-12-01T00:00:00Z' })

test('login uses the existing endpoints and exposes the owner role', async () => {
  const calls = []
  const auth = createAuthClient(async (url, options) => {
    calls.push(url)
    assert.equal(options.credentials, 'include')
    if (url.endsWith('/sign-in')) {
      assert.deepEqual(JSON.parse(options.body), { email: 'owner@example.com', password: 'secret' })
      return Response.json({ token: token() })
    }
    assert.equal(new Headers(options.headers).get('Authorization'), `Bearer ${token()}`)
    return profile()
  })
  await auth.login({ email: 'owner@example.com', password: 'secret' })
  assert.deepEqual(calls, ['/api/v1/auth/sign-in', '/api/v1/auth/me'])
  assert.equal(auth.getSnapshot().user.isOwner, true)
  assert.equal(auth.getSnapshot().user.email, 'owner@example.com')
})

test('restores a session using the cookie without an Authorization header', async () => {
  const auth = createAuthClient(async (url, options) => {
    if (url.endsWith('/refresh')) {
      assert.equal(new Headers(options.headers).has('Authorization'), false)
      assert.equal(options.credentials, 'include')
      return Response.json({ token: token('CUSTOMER') })
    }
    return profile()
  })
  await auth.initialize()
  assert.equal(auth.getSnapshot().status, 'authenticated')
  assert.equal(auth.getSnapshot().user.isOwner, false)
})

test('concurrent 401 responses share one refresh and retry with the new token', async () => {
  let refreshes = 0
  let reads = 0
  const freshToken = token('OWNER', 'refreshed-id')
  const auth = createAuthClient(async (url, options) => {
    if (url.endsWith('/sign-in')) return Response.json({ token: token() })
    if (url.endsWith('/me')) return profile()
    if (url.endsWith('/refresh')) { refreshes++; return Response.json({ token: freshToken }) }
    reads++
    return new Headers(options.headers).get('Authorization') === `Bearer ${freshToken}`
      ? Response.json({ ok: true }) : new Response(null, { status: 401 })
  })
  await auth.login({ email: 'owner@example.com', password: 'secret' })
  const results = await Promise.all([auth.request('/api/v1/facility'), auth.request('/api/v1/facility')])
  assert.ok(results.every(response => response.ok))
  assert.equal(refreshes, 1)
  assert.equal(reads, 4)
})

test('forbidden writes are not retried and validation errors stay available', async () => {
  let refreshes = 0
  const auth = createAuthClient(async url => {
    if (url.endsWith('/sign-in')) return Response.json({ token: token() })
    if (url.endsWith('/me')) return profile()
    if (url.endsWith('/refresh')) refreshes++
    return Response.json({ detail: 'Owner permission required' }, { status: 403 })
  })
  await auth.login({ email: 'owner@example.com', password: 'secret' })
  await assert.rejects(auth.request('/api/v1/facility', { method: 'POST' }), error => error.status === 403)
  assert.equal(refreshes, 0)
})

test('failed refresh signs the user out without a retry loop', async () => {
  let refreshes = 0
  const auth = createAuthClient(async url => {
    if (url.endsWith('/sign-in')) return Response.json({ token: token() })
    if (url.endsWith('/me')) return profile()
    if (url.endsWith('/refresh')) refreshes++
    return new Response(null, { status: 401 })
  })
  await auth.login({ email: 'owner@example.com', password: 'secret' })
  await assert.rejects(auth.request('/api/v1/facility'), error => error.status === 401)
  assert.equal(refreshes, 1)
  assert.equal(auth.getSnapshot().status, 'anonymous')
})

test('logout clears the session and a late refresh cannot restore it', async () => {
  let finishRefresh
  const auth = createAuthClient(async (url, options) => {
    if (url.endsWith('/refresh')) return new Promise(resolve => { finishRefresh = resolve })
    if (url.endsWith('/logout')) {
      assert.equal(options.method, 'POST')
      assert.equal(new Headers(options.headers).has('Authorization'), false)
      return new Response(null, { status: 204 })
    }
    return profile()
  })
  const restoring = auth.initialize()
  await auth.logout()
  finishRefresh(Response.json({ token: token() }))
  await restoring
  assert.equal(auth.getSnapshot().status, 'anonymous')
})

test('facility helpers use only existing list and create contracts', async () => {
  const calls = []
  const body = { name: 'Harbour Courts', address: '1 Test St', area: 'Sydney', timezone: 'Australia/Sydney' }
  const request = async (url, options) => {
    calls.push(url)
    if (options?.method === 'POST') {
      assert.deepEqual(JSON.parse(options.body), body)
      return new Response(null, { status: 201, headers: { Location: '/api/v1/facility/new-id' } })
    }
    return Response.json({ content: [], page: { number: 1, size: 8, totalElements: 0, totalPages: 0 } })
  }
  const page = await listFacilities(1, undefined, request)
  assert.equal(page.page.number, 1)
  await createFacility(body, request)
  assert.equal(calls[0], '/api/v1/facility?page=1&size=8&sort=createdAt,desc&sort=id,desc')
  assert.equal(calls[1], '/api/v1/facility')
})

test('owner list uses the protected owner endpoint and preserves status and timezone', async () => {
  const controller = new AbortController()
  const facility = { id: 'own-id', name: 'Own court', address: '1 Test St', area: 'Sydney',
    timezone: 'Australia/Sydney', status: 'INACTIVE', canEdit: true, createdAt: '2026-12-01T00:00:00Z' }
  const result = await listOwnerFacilities(2, controller.signal, async (url, options) => {
    assert.equal(url, '/api/v1/facility/owner/facilities?page=2&size=8&sort=createdAt,desc&sort=id,desc')
    assert.equal(options.signal, controller.signal)
    return Response.json({ content: [facility], page: { number: 2, size: 8, totalElements: 17, totalPages: 3 } })
  })
  assert.deepEqual(result.content, [facility])
  assert.equal(result.page.totalElements, 17)
})

test('edit payload includes only changed editable fields and leaves untouched whitespace alone', () => {
  const original = { name: 'Harbour Courts', address: ' 1 Test St ', area: 'Sydney', timezone: 'Australia/Sydney' }
  assert.deepEqual(getFacilityChanges(original, original), {})
  assert.deepEqual(getFacilityChanges(original, { ...original, name: ' New name ' }), { name: 'New name' })
  assert.deepEqual(getFacilityChanges(original, { ...original, name: ' Harbour Courts ' }), {})
  assert.deepEqual(getFacilityChanges(original, { ...original, area: 'Melbourne', timezone: 'UTC' }),
    { area: 'Melbourne', timezone: 'UTC' })
})

test('update uses PATCH, strips response-only fields and returns the server response', async () => {
  const updated = { id: 'venue-1', name: 'Updated name', status: 'INACTIVE', canEdit: true }
  const result = await updateFacility('venue-1', { name: 'Updated name', status: 'ACTIVE', ownerId: 'forged', canEdit: false }, async (url, options) => {
    assert.equal(url, '/api/v1/facility/venue-1')
    assert.equal(options.method, 'PATCH')
    assert.deepEqual(JSON.parse(options.body), { name: 'Updated name' })
    return Response.json(updated)
  })
  assert.deepEqual(result, updated)
})

test('status changes send only the target state and accept an empty 204 response', async () => {
  for (const status of ['ACTIVE', 'INACTIVE']) {
    const result = await changeFacilityStatus('venue-1', status, async (url, options) => {
      assert.equal(url, '/api/v1/facility/venue-1/status')
      assert.equal(options.method, 'PATCH')
      assert.deepEqual(JSON.parse(options.body), { status })
      return new Response(null, { status: 204 })
    })
    assert.equal(result, undefined)
  }
})

test('status helper propagates a rejected request without retrying', async () => {
  let calls = 0
  const conflict = new Error('Unfinished confirmed bookings')
  await assert.rejects(changeFacilityStatus('venue-1', 'INACTIVE', async () => {
    calls++
    throw conflict
  }), error => error === conflict)
  assert.equal(calls, 1)
})

test('refresh cannot replay a write as a different account', async () => {
  let changedAccount = false
  let writes = 0
  const auth = createAuthClient(async url => {
    if (url.endsWith('/sign-in')) return Response.json({ token: token() })
    if (url.endsWith('/me')) return changedAccount
      ? Response.json({ email: 'other@example.com', createdAt: '2026-12-01T00:00:00Z' }) : profile()
    if (url.endsWith('/refresh')) {
      changedAccount = true
      return Response.json({ token: token('OWNER', 'other-id') })
    }
    writes++
    return new Response(null, { status: 401 })
  })
  await auth.login({ email: 'owner@example.com', password: 'secret' })
  await assert.rejects(auth.request('/api/v1/facility', { method: 'POST' }), error => error.status === 401)
  assert.equal(writes, 1)
  assert.equal(auth.getSnapshot().status, 'anonymous')
})

test('requests and recovery cannot start while logout is pending', async () => {
  let finishLogout
  let protectedCalls = 0
  const auth = createAuthClient(async url => {
    if (url.endsWith('/sign-in')) return Response.json({ token: token() })
    if (url.endsWith('/me')) return profile()
    if (url.endsWith('/logout')) return new Promise(resolve => { finishLogout = resolve })
    protectedCalls++
    return new Response(null, { status: 401 })
  })
  await auth.login({ email: 'owner@example.com', password: 'secret' })
  const signingOut = auth.logout()
  await assert.rejects(auth.request('/api/v1/facility'), error => error.status === 401)
  await auth.initialize()
  finishLogout(new Response(null, { status: 204 }))
  await signingOut
  assert.equal(protectedCalls, 0)
  assert.equal(auth.getSnapshot().status, 'anonymous')
})
