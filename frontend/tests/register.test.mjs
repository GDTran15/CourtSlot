import assert from 'node:assert/strict'
import { test } from 'node:test'
import { register } from '../src/api/register.ts'

test('registration handles the backend contract and failures', async (t) => {
  const credentials = { email: 'player@example.com', password: 'court-secret' }
  const fetchMock = t.mock.method(globalThis, 'fetch', async (url, options) => {
    assert.equal(url, '/api/v1/auth/sign-up')
    assert.equal(options.method, 'POST')
    assert.equal(options.headers['Content-Type'], 'application/json')
    assert.deepEqual(JSON.parse(options.body), credentials)
    return new Response(null, { status: 204 })
  })
  await register(credentials)

  for (const [status, body, message] of [
    [409, { detail: 'Email already used' }, 'Email already used'],
    [400, { error: { email: 'Email invalid', password: 'Password too short' } }, 'Email invalid Password too short'],
    [403, {}, 'Registration was rejected (403). Please check the backend security configuration.'],
  ]) {
    fetchMock.mock.mockImplementation(async () => Response.json(body, { status }))
    await assert.rejects(register(credentials), { message })
  }

  fetchMock.mock.mockImplementation(async () => new Response('<html>Bad gateway</html>', { status: 502 }))
  await assert.rejects(register(credentials), { message: 'Unable to create your account (502). Please try again.' })

  fetchMock.mock.mockImplementation(async () => { throw new TypeError('Failed to fetch') })
  await assert.rejects(register(credentials), { message: 'Cannot reach the server. Please try again later.' })
})
