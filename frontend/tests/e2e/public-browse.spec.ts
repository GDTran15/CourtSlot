import { expect, test } from '@playwright/test'
import type { Page } from '@playwright/test'

const hours = () => Array.from({ length: 7 }, (_, i) => ({ dayOfWeek: i + 1, open: i === 0 || i === 6,
  opensAt: i === 0 ? '08:00:00.123456' : i === 6 ? '10:00:00' : null,
  closesAt: i === 0 ? '20:00:00' : i === 6 ? '16:00:00' : null }))

async function backend(page: Page) {
  const state = {
    session: 'guest', failSession: false, directoryError: 0, detailError: 0, hoursError: 0, courtsError: 0, courtError: 0,
    emptyDirectory: false, emptyCourts: false, allClosed: false, malformedHours: false, malformedCourt: false,
    requests: [] as { method: string; path: string; search: string; authorization?: string }[],
    gates: new Map<string, Promise<void>>(),
  }
  const facilities = Array.from({ length: 9 }, (_, i) => ({ id: `facility-${i}`, name: i === 0 ? 'Harbour Sports Centre' : `Community Courts ${i}`,
    address: `${i + 1} Riverside Road`, area: i === 0 ? 'Bangkok' : 'Sydney', timezone: i === 0 ? 'Asia/Bangkok' : 'Australia/Sydney',
    createdAt: '2026-12-01T00:00:00Z', canEdit: true, status: 'ACTIVE' }))
  const courts = [{ id: 'court-2', name: 'Garden Court', number: 2, price: 25.5 }, { id: 'court-1', name: 'Community Court', number: 1, price: 0 }]
  await page.route('**/api/v1/**', async route => {
    const request = route.request(), url = new URL(request.url())
    state.requests.push({ method: request.method(), path: url.pathname, search: url.search, authorization: request.headers().authorization })
    if (url.pathname.endsWith('/refresh')) {
      if (state.failSession) return route.fulfill({ status: 503, json: {} })
      if (state.session === 'guest') return route.fulfill({ status: 401, json: {} })
      const token = `header.${Buffer.from(JSON.stringify({ roles: [`ROLE_${state.session}`], user_id: 'viewer', exp: 4102444800 })).toString('base64url')}.signature`
      return route.fulfill({ json: { token } })
    }
    if (url.pathname.endsWith('/me')) return route.fulfill({ json: { email: 'viewer@example.com', createdAt: '2026-12-01T00:00:00Z' } })
    if (url.pathname.startsWith('/api/v1/auth/')) return route.fulfill({ status: 404, json: {} })
    expect(request.method()).toBe('GET')
    expect(request.headers().authorization).toBeUndefined()
    expect(url.pathname).not.toContain('/owner/')
    const gate = state.gates.get(url.pathname + url.search) ?? state.gates.get(url.pathname)
    if (gate) await gate
    if (url.pathname.endsWith('/availability')) return route.fulfill({ status: 404, json: { detail: 'Facility hour not found' } })
    if (url.pathname === '/api/v1/facility') {
      if (state.directoryError) return route.fulfill({ status: state.directoryError, json: {} })
      const number = Number(url.searchParams.get('page') ?? 0)
      const items = state.emptyDirectory ? [] : facilities
      return route.fulfill({ json: { content: items.slice(number * 8, number * 8 + 8), page: {
        number, size: 8, totalElements: items.length, totalPages: Math.ceil(items.length / 8),
      } } }).catch(() => {})
    }
    if (/^\/api\/v1\/facility\/[^/]+\/hours$/.test(url.pathname)) {
      if (state.hoursError) return route.fulfill({ status: state.hoursError, json: {} })
      return route.fulfill({ json: state.malformedHours ? [] : state.allClosed ? hours().map(day => ({ ...day, open: false, opensAt: null, closesAt: null })) : hours() }).catch(() => {})
    }
    if (url.pathname.startsWith('/api/v1/facility/')) {
      if (state.detailError) return route.fulfill({ status: state.detailError, json: {} })
      const facility = facilities.find(item => url.pathname.endsWith(`/${item.id}`))
      return route.fulfill(facility ? { json: facility } : { status: 404, json: {} }).catch(() => {})
    }
    if (url.pathname.startsWith('/api/v1/court/facility/')) {
      if (state.courtsError) return route.fulfill({ status: state.courtsError, json: {} })
      return route.fulfill({ json: state.emptyCourts ? [] : url.pathname.endsWith('/facility-0') ? courts : [{ id: 'other-court', name: 'Other Court', number: 1, price: 12 }] }).catch(() => {})
    }
    if (url.pathname.startsWith('/api/v1/court/')) {
      if (state.courtError) return route.fulfill({ status: state.courtError, json: {} })
      const court = courts.find(item => url.pathname.endsWith(`/${item.id}`))
      return route.fulfill(court ? { json: state.malformedCourt ? { ...court, price: 'bad' } : court } : { status: 404, json: {} }).catch(() => {})
    }
    return route.fulfill({ status: 404, json: {} })
  })
  return state
}

for (const mobile of [false, true]) test(`guest browses facilities courts and local hours ${mobile ? 'mobile' : 'desktop'}`, async ({ page }, testInfo) => {
  if (mobile) await page.setViewportSize({ width: 390, height: 844 })
  const state = await backend(page)
  await page.goto('/')
  await page.getByRole('navigation', { name: 'Main navigation' }).getByRole('link', { name: 'Browse facilities' }).click()
  await expect(page).toHaveURL('/facilities')
  await expect(page.getByRole('heading', { name: 'Harbour Sports Centre' })).toBeVisible()
  await expect(page.getByRole('button', { name: 'Previous', exact: true })).toBeDisabled()
  await page.screenshot({ path: testInfo.outputPath('directory.png'), fullPage: true })
  await page.getByRole('link', { name: 'View courts and hours at Harbour Sports Centre' }).click()
  await expect(page.getByRole('heading', { name: 'Harbour Sports Centre', level: 1 })).toBeVisible()
  await expect(page.getByRole('heading', { name: 'Community Court' })).toBeVisible()
  await expect(page.getByRole('row', { name: /Monday/ })).toContainText('08:00:00.123456')
  await expect(page.getByRole('row', { name: /Tuesday/ })).toContainText('Closed')
  await expect(page.getByText('Local time in Asia/Bangkok')).toBeVisible()
  await expect(page.getByText('0.00', { exact: true })).toBeVisible()
  await page.screenshot({ path: testInfo.outputPath('facility.png'), fullPage: true })
  await page.getByRole('link', { name: 'View Garden Court', exact: true }).click()
  await expect(page).toHaveURL('/facilities/facility-0/courts/court-2')
  await expect(page.getByRole('heading', { name: 'Garden Court', exact: true })).toBeVisible()
  await expect(page.getByText('Currency is not specified for this rate.')).toBeVisible()
  await expect(page.getByText(/Online reservations are not available yet/)).toBeVisible()
  await expect(page.getByRole('button', { name: /Book|Save|Edit|Activate/ })).toHaveCount(0)
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true)
  await page.screenshot({ path: testInfo.outputPath('court.png'), fullPage: true })
  const publicReads = state.requests.filter(item => !item.path.startsWith('/api/v1/auth/'))
  expect(publicReads.every(item => item.method === 'GET' && !item.authorization)).toBe(true)
  expect(publicReads.map(item => item.path)).toEqual(expect.arrayContaining([
    '/api/v1/facility', '/api/v1/facility/facility-0', '/api/v1/facility/facility-0/hours',
    '/api/v1/court/facility/facility-0', '/api/v1/court/court-2',
  ]))
})

test('pagination is server-backed and survives detail navigation and browser history', async ({ page }) => {
  const state = await backend(page)
  await page.goto('/facilities')
  await page.getByRole('button', { name: 'Next', exact: true }).click()
  await expect(page).toHaveURL('/facilities?page=1')
  await expect(page.getByRole('heading', { name: 'Community Courts 8', exact: true })).toBeVisible()
  await expect(page.getByRole('button', { name: 'Next', exact: true })).toBeDisabled()
  await page.getByRole('link', { name: 'View courts and hours at Community Courts 8' }).click()
  await expect(page.getByRole('heading', { name: 'Community Courts 8', level: 1 })).toBeVisible()
  await page.goBack()
  await expect(page).toHaveURL('/facilities?page=1')
  await expect(page.getByText('Page 2 of 2')).toBeVisible()
  expect(state.requests.some(item => item.search.includes('page=1'))).toBe(true)
  await page.getByRole('button', { name: 'Previous', exact: true }).click()
  await expect(page).toHaveURL('/facilities')
})

test('invalid and out-of-range page URLs recover without invented results', async ({ page }) => {
  await backend(page)
  await page.goto('/facilities?page=-2')
  await expect(page).toHaveURL('/facilities')
  await expect(page.getByRole('heading', { name: 'Harbour Sports Centre' })).toBeVisible()
  await page.goto('/facilities?page=100')
  await expect(page.getByRole('heading', { name: 'No facilities on this page' })).toBeVisible()
  await page.getByRole('link', { name: 'Back to first page' }).click()
  await expect(page.getByRole('heading', { name: 'Harbour Sports Centre' })).toBeVisible()
})

test('empty directory and failed directory have different states and retry', async ({ page }) => {
  const state = await backend(page)
  state.directoryError = 500
  await page.goto('/facilities')
  await expect(page.getByRole('alert')).toContainText("couldn't load facilities")
  state.directoryError = 0; state.emptyDirectory = true
  await page.getByRole('button', { name: 'Retry facilities' }).click()
  await expect(page.getByRole('heading', { name: 'More places to play, soon' })).toBeVisible()
  state.emptyDirectory = false
  await page.getByRole('button', { name: 'Refresh facilities' }).click()
  await expect(page.getByRole('heading', { name: 'Harbour Sports Centre' })).toBeVisible()
})

for (const error of [400, 404]) test(`facility ${error} does not load children or show stale facts`, async ({ page }) => {
  const state = await backend(page)
  state.detailError = error
  await page.goto('/facilities/facility-0')
  await expect(page.getByRole('heading', { name: 'Facility unavailable' })).toBeVisible()
  await expect(page.getByRole('alert')).toContainText('no longer available')
  expect(state.requests.some(item => item.path.endsWith('/hours') || item.path.startsWith('/api/v1/court'))).toBe(false)
  state.detailError = 0
  await page.getByRole('button', { name: 'Retry facility', exact: true }).click()
  await expect(page.getByRole('heading', { name: 'Harbour Sports Centre', level: 1 })).toBeVisible()
})

test('failed hours preserve court browsing and retry distinguishes all-closed schedule', async ({ page }) => {
  const state = await backend(page)
  state.hoursError = 500
  await page.goto('/facilities/facility-0')
  await expect(page.getByRole('heading', { name: 'Garden Court' })).toBeVisible()
  await expect(page.getByRole('alert')).toContainText("couldn't load opening hours")
  await expect(page.getByText('Closed all week')).toHaveCount(0)
  state.hoursError = 0; state.allClosed = true
  await page.getByRole('button', { name: 'Retry opening hours' }).click()
  await expect(page.getByText('Closed all week')).toBeVisible()
  await expect(page.getByRole('row')).toHaveCount(8)
})

test('malformed hours never imply a closed week', async ({ page }) => {
  const state = await backend(page)
  state.malformedHours = true
  await page.goto('/facilities/facility-0')
  await expect(page.getByRole('alert')).toContainText("couldn't load opening hours")
  await expect(page.getByText('Closed all week')).toHaveCount(0)
  await expect(page.getByRole('table')).toHaveCount(0)
})

test('court-list errors and empty list keep facility hours visible', async ({ page }) => {
  const state = await backend(page)
  state.courtsError = 500
  await page.goto('/facilities/facility-0')
  await expect(page.getByRole('row', { name: /Monday/ })).toBeVisible()
  await expect(page.getByRole('alert')).toContainText("couldn't load courts")
  state.courtsError = 0; state.emptyCourts = true
  await page.getByRole('button', { name: 'Retry courts', exact: true }).click()
  await expect(page.getByRole('heading', { name: 'No courts to show yet' })).toBeVisible()
  state.emptyCourts = false
  await page.getByRole('button', { name: 'Refresh courts' }).click()
  await expect(page.getByRole('heading', { name: 'Garden Court' })).toBeVisible()
})

test('deep court link verifies membership before requesting court details', async ({ page }) => {
  const state = await backend(page)
  await page.goto('/facilities/facility-1/courts/court-2')
  await expect(page.getByRole('alert')).toContainText('not available at this facility')
  expect(state.requests.some(item => item.path === '/api/v1/court/court-2')).toBe(false)
  await expect(page.getByRole('heading', { name: 'Garden Court' })).toHaveCount(0)
  await page.goto('/facilities/facility-0/courts/court-2')
  await expect(page.getByRole('heading', { name: 'Garden Court' })).toBeVisible()
})

for (const error of [404, 500]) test(`court-detail ${error} supports independent recovery`, async ({ page }) => {
  const state = await backend(page)
  state.courtError = error
  await page.goto('/facilities/facility-0/courts/court-2')
  await expect(page.getByRole('alert')).toContainText(error === 404 ? 'no longer available' : "couldn't load court")
  await expect(page.getByRole('row', { name: /Monday/ })).toBeVisible()
  state.courtError = 0
  await page.getByRole('button', { name: 'Retry court', exact: true }).click()
  await expect(page.getByRole('heading', { name: 'Garden Court' })).toBeVisible()
})

test('malformed court price never becomes a guessed rate', async ({ page }) => {
  const state = await backend(page)
  state.malformedCourt = true
  await page.goto('/facilities/facility-0/courts/court-2')
  await expect(page.getByRole('alert')).toContainText("couldn't load court")
  await expect(page.getByText('NaN')).toHaveCount(0)
  await expect(page.getByRole('heading', { name: 'Garden Court' })).toHaveCount(0)
})

for (const session of ['CUSTOMER', 'OWNER', 'failed']) test(`${session} session does not gate or authorize public reads`, async ({ page }) => {
  const state = await backend(page)
  if (session === 'failed') state.failSession = true
  else state.session = session
  await page.goto('/facilities/facility-0')
  await expect(page.getByRole('heading', { name: 'Harbour Sports Centre', level: 1 })).toBeVisible()
  await expect(page.getByRole('heading', { name: 'Garden Court' })).toBeVisible()
  await expect(page).toHaveURL('/facilities/facility-0')
  await expect(page.getByRole('button', { name: /Edit|Save|Activate|Add court/ })).toHaveCount(0)
  expect(state.requests.some(item => item.path.includes('/owner/'))).toBe(false)
})

test('late directory response cannot replace a different page selected by browser history', async ({ page }) => {
  const state = await backend(page)
  await page.goto('/facilities')
  await expect(page.getByRole('heading', { name: 'Harbour Sports Centre' })).toBeVisible()
  let release!: () => void
  state.gates.set('/api/v1/facility?page=1&size=8&sort=createdAt,desc&sort=id,desc', new Promise<void>(resolve => { release = resolve }))
  await page.getByRole('button', { name: 'Next', exact: true }).click()
  await expect(page.getByRole('status')).toContainText('Loading facilities')
  await page.goBack()
  await expect(page.getByRole('heading', { name: 'Harbour Sports Centre' })).toBeVisible()
  release()
  await expect(page.getByText('Page 1 of 2')).toBeVisible()
  await expect(page.getByRole('heading', { name: 'Community Courts 8' })).toHaveCount(0)
})

test('loading facility can be abandoned without a late response replacing the new route', async ({ page }) => {
  const state = await backend(page)
  let release!: () => void
  state.gates.set('/api/v1/facility/facility-0', new Promise<void>(resolve => { release = resolve }))
  await page.goto('/facilities')
  await page.getByRole('link', { name: 'View courts and hours at Harbour Sports Centre' }).click()
  await expect(page.getByRole('status')).toContainText('Loading facility')
  await page.getByRole('link', { name: 'All facilities', exact: true }).click()
  await page.getByRole('link', { name: 'View courts and hours at Community Courts 1' }).click()
  await expect(page.getByRole('heading', { name: 'Community Courts 1', level: 1 })).toBeVisible()
  release()
  await expect(page.getByRole('heading', { name: 'Harbour Sports Centre' })).toHaveCount(0)
})

test('legacy booking placeholder redirects and landing section links work from browsing', async ({ page }) => {
  await backend(page)
  await page.goto('/booking')
  await expect(page).toHaveURL('/facilities')
  await page.getByRole('link', { name: 'Why CourtSlot', exact: true }).click()
  await expect(page).toHaveURL('/#pickleball')
  await expect(page.locator('#pickleball')).toBeInViewport()
})
