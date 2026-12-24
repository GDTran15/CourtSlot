import { test } from 'node:test'
import assert from 'node:assert/strict'
import { createBlackout, deleteBlackout, listBlackouts } from '../src/api/blackouts.ts'

const row = { courtId: 'court/1', blackoutId: 'b/2', startsAt: '2030-01-01T00:00:00Z', endsAt: '2030-01-02T00:00:00Z' }
const base = '/api/v1/court/court%2F1/blackouts'

test('list scopes blackout IDs to the requested court and rejects malformed intervals', async () => {
  const signal = new AbortController().signal
  const result = await listBlackouts(row.courtId, signal, async (url, options) => {
    assert.equal(url, base)
    assert.equal(options.signal, signal)
    return Response.json([row])
  })
  assert.deepEqual(result, [row])
  for (const body of [[row, row], [{ ...row, courtId: 'different' }], [{ ...row, endsAt: row.startsAt }], null]) {
    await assert.rejects(listBlackouts(row.courtId, signal, async () => Response.json(body)), { status: 502 })
  }
})

test('owner writes use local hours, encoded IDs and empty success responses', async () => {
  const input = { startsAt: '2030-01-01T10:00', endsAt: '2030-01-02T11:00', reason: 'Repairs' }
  await createBlackout(row.courtId, { ...input, ownerId: 'ignored', reason: ' Repairs ' }, async (url, options) => {
    assert.equal(url, base)
    assert.equal(options.method, 'POST')
    assert.deepEqual(JSON.parse(options.body), input)
    return new Response(null, { status: 201 })
  })
  await deleteBlackout(row.courtId, row.blackoutId, async (url, options) => {
    assert.equal(url, base + '/b%2F2')
    assert.deepEqual(options, { method: 'DELETE' })
    return new Response(null, { status: 204 })
  })
})
