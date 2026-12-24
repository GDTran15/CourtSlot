import { expect, test } from '@playwright/test'
import type { Page } from '@playwright/test'

async function backend(page: Page, role = 'OWNER') {
  const state = { signedIn: false, failList: false, emptyList: false, denyUpdate: false,
    missingUpdate: false, history: false, readOnlyId: '', patches: [] as unknown[], requests: [] as string[],
    statusError: 0, statusChanges: [] as { id: string; status: string }[] }
  const token = `header.${Buffer.from(JSON.stringify({ sub: 'owner@example.com', roles: [`ROLE_${role}`], user_id: 'owner-id', exp: 4102444800 })).toString('base64url')}.signature`
  const venues = Array.from({ length: 9 }, (_, index) => ({ id: `venue-${index}`, name: ['Harbour Sports Centre', 'Riverside Pickleball Club', 'The Green Courts'][index % 3] + (index > 2 ? ` ${index + 1}` : ''), address: `${index + 1} Harbour Road`, area: ['Sydney', 'Parramatta', 'Surry Hills'][index % 3], createdAt: '2026-12-01T00:00:00Z', timezone: 'Australia/Sydney', canEdit: true, status: index === 1 ? 'INACTIVE' : 'ACTIVE' }))
  await page.route('**/api/v1/**', async route => {
    const request = route.request()
    const url = new URL(request.url())
    state.requests.push(`${request.method()} ${url.pathname}`)
    if (url.pathname.endsWith('/sign-in')) { state.signedIn = true; return route.fulfill({ json: { token } }) }
    if (url.pathname.endsWith('/refresh')) return route.fulfill(state.signedIn ? { json: { token } } : { status: 401 })
    if (url.pathname.endsWith('/me')) return route.fulfill({ json: { email: 'owner@example.com', createdAt: '2026-12-01T00:00:00Z' } })
    if (url.pathname.endsWith('/logout')) { state.signedIn = false; return route.fulfill({ status: 204 }) }
    if (request.method() === 'PATCH' && url.pathname.endsWith('/status')) {
      expect(request.headers().authorization).toBe('Bearer ' + token)
      const venue = venues.find(item => url.pathname === `/api/v1/facility/${item.id}/status`)
      if (!venue) return route.fulfill({ status: 404 })
      const input = request.postDataJSON()
      expect(Object.keys(input)).toEqual(['status'])
      state.statusChanges.push({ id: venue.id, status: input.status })
      if (state.statusError) return route.fulfill({ status: state.statusError })
      if (venue.id === state.readOnlyId) return route.fulfill({ status: 403 })
      venue.status = input.status
      return route.fulfill({ status: 204 })
    }
    if (request.method() === 'PATCH' && url.pathname.startsWith('/api/v1/facility/')) {
      const venue = venues.find(item => url.pathname.endsWith(`/${item.id}`))
      if (!venue) return route.fulfill({ status: 404 })
      if (state.missingUpdate) return route.fulfill({ status: 404 })
      if (!venue.canEdit || state.denyUpdate) return route.fulfill({ status: 403 })
      const input = request.postDataJSON()
      state.patches.push(input)
      if (input.name === 'Duplicate') return route.fulfill({ status: 409 })
      if (input.timezone === 'banana') return route.fulfill({ status: 400, json: { error: { timezone: 'must be a valid timezone' } } })
      if (state.history && input.timezone && input.timezone !== venue.timezone) return route.fulfill({ status: 422 })
      Object.assign(venue, input)
      return route.fulfill({ json: venue })
    }
    if (url.pathname === '/api/v1/facility' || url.pathname === '/api/v1/facility/owner/facilities') {
      if (request.method() === 'POST') {
        expect(request.headers().authorization).toBe(`Bearer ${token}`)
        const input = request.postDataJSON()
        if (input.name === 'Duplicate') return route.fulfill({ status: 409, json: { detail: 'A facility with this name and address already exists' } })
        if (input.timezone === 'banana') return route.fulfill({ status: 400, json: { error: { timezone: 'must be a valid timezone' } } })
        venues.unshift({ ...input, id: 'created', createdAt: '2026-12-11T00:00:00Z', status: 'ACTIVE', canEdit: true })
        return route.fulfill({ status: 201, headers: { Location: '/api/v1/facility/created' } })
      }
      if (url.pathname === '/api/v1/facility') return route.fulfill({ json: { content: [{ id: 'foreign', name: 'Other owner facility', status: 'ACTIVE' }], page: { number: 0, size: 8, totalElements: 1, totalPages: 1 } } })
      expect(request.headers().authorization).toBe('Bearer ' + token)
      if (state.emptyList) return route.fulfill({ json: { content: [], page: { number: 0, size: 8, totalElements: 0, totalPages: 0 } } })
      if (state.failList) return route.fulfill({ status: 503, json: { detail: 'Temporarily unavailable' } })
      const number = Number(url.searchParams.get('page') ?? 0)
      return route.fulfill({ json: { content: venues.slice(number * 8, number * 8 + 8).map(venue => ({ ...venue, canEdit: venue.id !== state.readOnlyId })), page: { number, size: 8, totalElements: venues.length, totalPages: Math.ceil(venues.length / 8) } } })
    }
    throw new Error(`Unexpected backend endpoint: ${request.method()} ${url.pathname}`)
  })
  return state
}

async function openBlackouts(page: Page, inactive = false) {
  const session = await backend(page)
  session.signedIn = true
  const state = { post: 201, remove: 204, read: 200, writes: [] as string[], exists: inactive,
    wait: Promise.resolve() }
  const venue = inactive ? 'Riverside Pickleball Club' : 'Harbour Sports Centre'
  const court = { id: 'court-7', name: 'North', number: 7, status: inactive ? 'INACTIVE' : 'ACTIVE',
    sportType: 'BADMINTON', pricePerHour: 20 }
  const base = '/api/v1/court/court-7/blackouts'
  await page.route('**/api/v1/court/**', async route => {
    const request = route.request()
    const url = new URL(request.url())
    expect(request.headers().authorization).toMatch(/^Bearer /)
    if (url.pathname === '/api/v1/court/owner/facility/venue-' + (inactive ? 1 : 0)) return route.fulfill({ json: [court] })
    if (request.method() === 'GET') {
      expect(url.pathname).toBe(base)
      if (state.read !== 200) return route.fulfill({ status: state.read })
      return route.fulfill({ json: state.exists ? [{ courtId: court.id, blackoutId: 'block-a',
        startsAt: '2030-01-12T11:00:00Z', endsAt: '2030-01-13T19:00:00Z' }] : [] })
    }
    state.writes.push(request.method())
    await state.wait
    if (request.method() === 'POST') {
      expect(url.pathname).toBe(base)
      expect(request.postDataJSON()).toEqual({ startsAt: '2030-01-12T22:00', endsAt: '2030-01-14T06:00', reason: 'Resurfacing' })
      if (state.post === 201) state.exists = true
      if (state.post === 400) return route.fulfill({ status: 400, json: { detail: 'Local time is nonexistent or ambiguous' } })
      return route.fulfill({ status: state.post })
    }
    expect(request.method()).toBe('DELETE')
    expect(url.pathname).toBe(base + '/block-a')
    if (state.remove === 204) state.exists = false
    return route.fulfill({ status: state.remove })
  })
  await page.goto('/owner/facilities')
  await page.getByRole('button', { name: 'Manage courts at ' + venue, exact: true }).click()
  await page.getByRole('button', { name: 'Blackouts for North' }).click()
  return state
}

test('owner blackouts validate, preserve conflict input and confirm deletion', async ({ page }, testInfo) => {
  const state = await openBlackouts(page)
  await expect(page.getByText('No blackouts for this court.')).toBeVisible()
  await page.getByRole('button', { name: 'Add blackout' }).click()
  await page.getByLabel('Start date').fill('2030-01-12')
  await page.getByLabel('Start hour').selectOption('22:00')
  await page.getByLabel('End date').fill('2030-01-12')
  await page.getByLabel('End hour').selectOption('06:00')
  await page.getByLabel('Reason').fill('Resurfacing')
  const submit = page.getByRole('button', { name: 'Create blackout' })
  await submit.click()
  await expect(page.getByRole('alert')).toContainText('after the start')
  expect(state.writes).toHaveLength(0)
  await page.getByLabel('End date').fill('2030-01-14')
  state.post = 409
  await submit.click()
  await expect(page.getByRole('alert')).toContainText('overlaps')
  await expect(page.getByLabel('Reason')).toHaveValue('Resurfacing')
  await page.locator('.blackout-dialog').screenshot({ path: testInfo.outputPath('form.png') })
  state.post = 201
  await submit.click()
  await expect(page.getByText('Blackout added.')).toBeVisible()
  await expect(page.locator('.blackout-interval')).toContainText('12 Jan 2030, 22:00 GMT+11')
  await page.getByRole('button', { name: 'Remove', exact: true }).click()
  await page.keyboard.press('Escape')
  expect(state.writes).toEqual(['POST', 'POST'])
  await page.getByRole('button', { name: 'Remove', exact: true }).click()
  await page.getByRole('button', { name: 'Confirm removal' }).click()
  await expect(page.getByText('No blackouts for this court.')).toBeVisible()
  expect(state.writes).toEqual(['POST', 'POST', 'DELETE'])
  await page.keyboard.press('Escape')
  await expect(page.getByRole('button', { name: 'Blackouts for North' })).toBeFocused()
})

test('owner blackouts preserve a rejected draft and retry only the list after a successful save', async ({ page }) => {
  await page.setViewportSize({ width: 360, height: 760 })
  const state = await openBlackouts(page)
  await page.getByRole('button', { name: 'Add blackout' }).click()
  await page.getByLabel('Start date').fill('2030-01-12')
  await page.getByLabel('Start hour').selectOption('22:00')
  await page.getByLabel('End date').fill('2030-01-14')
  await page.getByLabel('End hour').selectOption('06:00')
  await page.getByLabel('Reason').fill('Resurfacing')
  expect(await page.locator('.blackout-dialog').evaluate(el => el.scrollWidth <= el.clientWidth)).toBe(true)
  state.post = 400
  await page.getByRole('button', { name: 'Create blackout' }).click()
  await expect(page.getByRole('alert')).toContainText('daylight saving')
  await expect(page.getByLabel('Start hour')).toHaveValue('22:00')
  state.post = 201
  let release!: () => void
  state.wait = new Promise<void>(resolve => { release = resolve })
  await page.getByRole('button', { name: 'Create blackout' }).click()
  await page.keyboard.press('Escape')
  await expect(page.getByRole('button', { name: 'Saving…' })).toBeDisabled()
  state.read = 503
  release()
  await expect(page.getByText('Blackout added.')).toBeVisible()
  await expect(page.getByRole('alert')).toContainText('Unable to load')
  state.read = 200
  await page.getByRole('button', { name: 'Reload blackouts' }).click()
  await expect(page.getByRole('button', { name: 'Remove', exact: true })).toBeVisible()
  expect(state.writes).toEqual(['POST', 'POST'])
})

test('owner blackouts on mobile allow inactive removal and recover from stale data', async ({ page }, testInfo) => {
  await page.setViewportSize({ width: 390, height: 844 })
  const state = await openBlackouts(page, true)
  await expect(page.getByText(/Activate both/)).toBeVisible()
  await expect(page.getByRole('button', { name: 'Add blackout' })).toHaveCount(0)
  const dialog = page.locator('.blackout-dialog')
  expect(await dialog.evaluate(el => el.scrollWidth <= el.clientWidth)).toBe(true)
  await dialog.screenshot({ path: testInfo.outputPath('inactive.png') })
  await page.getByRole('button', { name: 'Remove', exact: true }).click()
  state.remove = 404
  await page.getByRole('button', { name: 'Confirm removal' }).click()
  await expect(page.getByRole('alert')).toContainText('no longer exists')
  state.read = 403
  await page.getByRole('button', { name: 'Reload blackouts' }).click()
  await expect(page.getByRole('alert')).toContainText('permission')
  state.read = 200
  state.exists = false
  await page.getByRole('button', { name: 'Reload blackouts' }).click()
  await expect(page.getByText('No blackouts for this court.')).toBeVisible()
  expect(state.writes).toEqual(['DELETE'])
})

async function signIn(page: Page) {
  await page.goto('/login')
  await page.getByLabel('Email', { exact: true }).fill('owner@example.com')
  await page.getByLabel('Password', { exact: true }).fill('court-secret')
  await page.getByRole('button', { name: 'Sign In', exact: true }).click()
}

test('owner overview, create errors/success, restore and logout use existing APIs', async ({ page }, testInfo) => {
  const state = await backend(page)
  await signIn(page)
  await expect(page).toHaveURL('/owner')
  await expect(page.getByRole('heading', { name: 'Welcome back.' })).toBeVisible()
  await expect(page.getByRole('heading', { name: 'Harbour Sports Centre', exact: true })).toBeVisible()
  await page.screenshot({ path: testInfo.outputPath('owner-home.png'), fullPage: true })
  await page.getByRole('link', { name: 'Facilities', exact: true }).click()
  await expect(page.getByRole('heading', { name: 'My facilities' })).toBeVisible()
  await expect(page.getByText('Only facilities owned by your account appear here.')).toBeVisible()
  await expect(page.getByRole('row', { name: /Riverside Pickleball Club.*Inactive/ })).toBeVisible()
  await expect(page.getByText('Other owner facility')).toHaveCount(0)
  await expect(page.getByRole('button', { name: /Previous/ })).toBeDisabled()
  await page.screenshot({ path: testInfo.outputPath('facilities-desktop.png'), fullPage: true })
  await page.getByRole('button', { name: 'Next →' }).click()
  await expect(page.getByText('Page 2 of 2')).toBeVisible()
  await expect(page.getByRole('button', { name: /Next/ })).toBeDisabled()
  await page.getByRole('button', { name: 'Add facility', exact: true }).click()
  await page.getByLabel('Facility name').fill('Duplicate')
  await page.getByLabel('Street address').fill('10 Harbour Road')
  await page.getByLabel('Area / suburb').fill('Sydney')
  await page.getByLabel('Timezone').fill('Australia/Sydney')
  await page.getByRole('button', { name: 'Create facility', exact: true }).click()
  await expect(page.getByRole('alert')).toContainText('already exists')
  await expect(page.getByLabel('Facility name')).toHaveValue('Duplicate')
  await page.getByLabel('Facility name').fill('Sunrise Courts')
  await page.getByLabel('Timezone').fill('banana')
  await page.getByRole('button', { name: 'Create facility', exact: true }).click()
  await expect(page.getByText('must be a valid timezone', { exact: true })).toBeVisible()
  await page.getByLabel('Timezone').fill('Australia/Sydney')
  await page.getByRole('button', { name: 'Create facility', exact: true }).click()
  await expect(page.getByRole('dialog')).not.toBeVisible()
  await expect(page.getByRole('status', { name: 'Facility notification' })).toContainText('Sunrise Courts has been added')
  await expect(page.getByRole('button', { name: 'Edit Sunrise Courts', exact: true })).toBeVisible()
  await page.reload()
  await expect(page.getByRole('heading', { name: 'My facilities' })).toBeVisible()
  await page.getByRole('button', { name: 'Sign out', exact: true }).click()
  await expect(page).toHaveURL('/login')
  await page.goto('/owner')
  await expect(page).toHaveURL('/login')
  expect(state.requests).toContain('POST /api/v1/auth/logout')
  expect(state.requests).toContain('GET /api/v1/facility/owner/facilities')
  expect(state.requests).not.toContain('GET /api/v1/facility')
})

test('customer cannot enter the owner workspace', async ({ page }) => {
  await backend(page, 'CUSTOMER')
  await signIn(page)
  await expect(page).toHaveURL('/')
  await page.goto('/owner/facilities')
  await expect(page.getByRole('heading', { name: 'Owner access required' })).toBeVisible()
  await expect(page.getByRole('button', { name: 'Add facility' })).toHaveCount(0)
})

test('empty owner list shows an honest first-facility state', async ({ page }) => {
  const state = await backend(page)
  state.emptyList = true
  await signIn(page)
  await page.getByRole('link', { name: 'Facilities', exact: true }).click()
  await expect(page.getByRole('heading', { name: 'Your first facility starts here.' })).toBeVisible()
  await expect(page.getByRole('button', { name: 'Add your first facility' })).toBeVisible()
  await expect(page.getByRole('navigation', { name: 'Facility pages' })).toHaveCount(0)
})

test('guest cannot load the owner facility list', async ({ page }) => {
  const state = await backend(page)
  await page.goto('/owner/facilities')
  await expect(page).toHaveURL('/login')
  expect(state.requests).not.toContain('GET /api/v1/facility/owner/facilities')
})

test('owner list shows loading until its response arrives', async ({ page }) => {
  await backend(page)
  await signIn(page)
  await expect(page.getByRole('heading', { name: 'Harbour Sports Centre', exact: true })).toBeVisible()
  let release!: () => void
  const waiting = new Promise<void>(resolve => { release = resolve })
  await page.route('**/api/v1/facility/owner/facilities?*', async route => {
    await waiting
    await route.fallback()
  })
  await page.getByRole('link', { name: 'Facilities', exact: true }).click()
  try {
    await expect(page.getByRole('status')).toContainText('Loading facilities')
    await expect(page.getByRole('table')).toHaveCount(0)
  } finally {
    release()
  }
  await expect(page.getByRole('row', { name: /Harbour Sports Centre/ }).first()).toBeVisible()
})

test('owner edits only their facilities and preserves values after errors', async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 844 })
  const state = await backend(page)
  await signIn(page)
  await page.getByRole('link', { name: 'Facilities', exact: true }).click()
  await expect(page.getByRole('button', { name: /^Edit / })).toHaveCount(8)
  await page.getByRole('button', { name: 'Edit Harbour Sports Centre', exact: true }).click()
  await expect(page.getByLabel('Facility name')).toHaveValue('Harbour Sports Centre')
  await expect(page.getByLabel('Timezone')).toHaveValue('Australia/Sydney')
  await expect(page.getByRole('button', { name: 'Save changes', exact: true })).toBeDisabled()
  await page.getByLabel('Facility name').fill('Duplicate')
  await page.getByRole('button', { name: 'Save changes', exact: true }).click()
  await expect(page.getByRole('alert')).toContainText('already exists')
  await expect(page.getByLabel('Facility name')).toHaveValue('Duplicate')
  await page.getByLabel('Facility name').fill('Renamed Courts')
  state.denyUpdate = true
  await page.getByRole('button', { name: 'Save changes', exact: true }).click()
  await expect(page.getByRole('alert')).toContainText('permission')
  state.denyUpdate = false
  await page.getByLabel('Timezone').fill('banana')
  await page.getByRole('button', { name: 'Save changes', exact: true }).click()
  await expect(page.getByText('must be a valid timezone', { exact: true })).toBeVisible()
  await page.getByLabel('Timezone').fill('Australia/Sydney')
  await page.getByRole('button', { name: 'Save changes', exact: true }).click()
  await expect(page.getByRole('dialog')).not.toBeVisible()
  await expect(page.getByRole('status', { name: 'Facility notification' })).toContainText('Renamed Courts has been updated')
  await expect(page.getByRole('button', { name: 'Edit Renamed Courts' })).toBeVisible()
  expect(state.patches.at(-1)).toEqual({ name: 'Renamed Courts' })
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth)).toBe(true)
})

test('mobile navigation, list retry and keyboard dismissal', async ({ page }, testInfo) => {
  await page.setViewportSize({ width: 390, height: 844 })
  const state = await backend(page)
  await signIn(page)
  await expect(page).toHaveURL('/owner')
  state.failList = true
  await page.getByRole('link', { name: 'Facilities', exact: true }).click()
  await expect(page.getByRole('alert')).toHaveText('Temporarily unavailable')
  state.failList = false
  await page.getByRole('button', { name: 'Try again', exact: true }).click()
  await expect(page.getByRole('heading', { name: 'Harbour Sports Centre', exact: true })).toBeVisible()
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth)).toBe(true)
  await page.screenshot({ path: testInfo.outputPath('facilities-mobile.png'), fullPage: true })
  await page.getByRole('button', { name: 'Add facility', exact: true }).click()
  await expect(page.getByRole('dialog')).toBeVisible()
  await page.screenshot({ path: testInfo.outputPath('create-mobile.png'), fullPage: true })
  await page.keyboard.press('Escape')
  await expect(page.getByRole('dialog')).not.toBeVisible()
})

test('inactive facility edits preserve inputs after timezone rejection and send only remaining changes', async ({ page }, testInfo) => {
  const state = await backend(page)
  state.history = true
  await signIn(page)
  await page.getByRole('link', { name: 'Facilities', exact: true }).click()
  await page.getByRole('button', { name: 'Edit Riverside Pickleball Club', exact: true }).click()
  await expect(page.getByLabel('Facility name')).toBeFocused()
  await page.getByLabel('Area / suburb').fill('Melbourne')
  await page.getByLabel('Timezone').fill('UTC')
  await page.getByRole('button', { name: 'Save changes', exact: true }).click()
  await expect(page.getByText(/timezone cannot change because/)).toBeVisible()
  await expect(page.getByLabel('Area / suburb')).toHaveValue('Melbourne')
  await expect(page.getByLabel('Timezone')).toHaveValue('UTC')
  await page.screenshot({ path: testInfo.outputPath('edit-timezone-conflict.png'), fullPage: true })
  await page.getByLabel('Timezone').fill('Australia/Sydney')
  await page.getByRole('button', { name: 'Save changes', exact: true }).click()
  await expect(page.getByRole('dialog')).not.toBeVisible()
  expect(state.patches.at(-1)).toEqual({ area: 'Melbourne' })
  await expect(page.getByRole('row', { name: /Riverside Pickleball Club.*Melbourne.*Inactive/ })).toBeVisible()
  expect(state.requests).not.toContain('GET /api/v1/facility/venue-1')
})

test('missing facility keeps edits and offers a safe list reload', async ({ page }) => {
  const state = await backend(page)
  await signIn(page)
  await page.getByRole('link', { name: 'Facilities', exact: true }).click()
  await page.getByRole('button', { name: 'Edit Harbour Sports Centre', exact: true }).click()
  await page.getByLabel('Facility name').fill('Unsaved name')
  state.missingUpdate = true
  await page.getByRole('button', { name: 'Save changes', exact: true }).click()
  await expect(page.getByRole('alert')).toContainText('no longer available')
  await expect(page.getByLabel('Facility name')).toHaveValue('Unsaved name')
  await expect(page.getByRole('button', { name: 'Save changes', exact: true })).toBeDisabled()
  state.emptyList = true
  await page.getByRole('button', { name: 'Reload facilities' }).click()
  await expect(page.getByRole('dialog')).not.toBeVisible()
  await expect(page.getByRole('heading', { name: 'Your first facility starts here.' })).toBeVisible()
  expect(state.requests.filter(request => request === 'PATCH /api/v1/facility/venue-0')).toHaveLength(1)
})

test('successful edit is not retried when list refresh fails', async ({ page }) => {
  const state = await backend(page)
  await signIn(page)
  await page.getByRole('link', { name: 'Facilities', exact: true }).click()
  await page.getByRole('button', { name: 'Edit Harbour Sports Centre', exact: true }).click()
  await page.getByLabel('Facility name').fill('Saved facility')
  state.failList = true
  await page.getByRole('button', { name: 'Save changes', exact: true }).click()
  await expect(page.getByRole('dialog')).not.toBeVisible()
  await expect(page.getByRole('status', { name: 'Facility notification' })).toContainText('Saved facility has been updated')
  await expect(page.getByRole('alert')).toContainText('Temporarily unavailable')
  state.failList = false
  await page.getByRole('button', { name: 'Try again' }).click()
  await expect(page.getByRole('button', { name: 'Edit Saved facility', exact: true })).toBeVisible()
  expect(state.requests.filter(request => request === 'PATCH /api/v1/facility/venue-0')).toHaveLength(1)
})

test('saving blocks duplicate submit and dismissal; cancel restores focus without a write', async ({ page }) => {
  const state = await backend(page)
  await signIn(page)
  await page.getByRole('link', { name: 'Facilities', exact: true }).click()
  const edit = page.getByRole('button', { name: 'Edit Harbour Sports Centre', exact: true })
  await edit.click()
  await page.keyboard.press('Escape')
  await expect(page.getByRole('dialog')).not.toBeVisible()
  await expect(edit).toBeFocused()
  expect(state.patches).toHaveLength(0)
  await edit.click()
  await page.getByLabel('Facility name').fill('Saved once')
  let release!: () => void
  const waiting = new Promise<void>(resolve => { release = resolve })
  await page.route('**/api/v1/facility/venue-0', async route => { await waiting; await route.fallback() })
  await page.getByRole('button', { name: 'Save changes', exact: true }).click()
  try {
    await expect(page.getByRole('button', { name: 'Saving…' })).toBeDisabled()
    await expect(page.getByLabel('Facility name')).toBeDisabled()
    await expect(page.getByRole('button', { name: 'Cancel', exact: true })).toBeDisabled()
    await page.keyboard.press('Escape')
    await expect(page.getByRole('dialog')).toBeVisible()
    await page.getByRole('dialog').locator('form').dispatchEvent('submit')
  } finally { release() }
  await expect(page.getByRole('dialog')).not.toBeVisible()
  await expect(page.getByRole('button', { name: 'Edit Saved once', exact: true })).toBeVisible()
  expect(state.patches).toHaveLength(1)
})

test('edit respects canEdit and whitespace validation', async ({ page }) => {
  const state = await backend(page)
  state.readOnlyId = 'venue-0'
  await signIn(page)
  await page.getByRole('link', { name: 'Facilities', exact: true }).click()
  await expect(page.getByRole('row', { name: /Harbour Sports Centre 1 Harbour/ })).toBeVisible()
  await expect(page.getByRole('button', { name: 'Edit Harbour Sports Centre', exact: true })).toHaveCount(0)
  await expect(page.getByRole('button', { name: 'Deactivate Harbour Sports Centre', exact: true })).toHaveCount(0)
  await expect(page.getByRole('button', { name: 'Add court to Harbour Sports Centre', exact: true })).toHaveCount(0)
  await page.getByRole('button', { name: 'Edit Riverside Pickleball Club', exact: true }).click()
  await page.getByLabel('Facility name').fill('   ')
  await page.getByRole('button', { name: 'Save changes', exact: true }).click()
  await expect(page.getByText('This field is required.', { exact: true })).toBeVisible()
  expect(state.patches).toHaveLength(0)
})

for (const mobile of [false, true]) {
  test(`owner deactivates and reactivates with confirmation on ${mobile ? 'mobile' : 'desktop'}`, async ({ page }, testInfo) => {
    if (mobile) await page.setViewportSize({ width: 390, height: 844 })
    const state = await backend(page)
    await signIn(page)
    await page.getByRole('link', { name: 'Facilities', exact: true }).click()
    const deactivate = page.getByRole('button', { name: 'Deactivate Harbour Sports Centre', exact: true })
    await deactivate.click()
    await expect(page.getByRole('dialog')).toContainText('Harbour Sports Centre')
    await expect(page.getByRole('dialog')).toContainText('Confirmed bookings that have not ended')
    await expect(page.getByRole('button', { name: 'Cancel', exact: true })).toBeFocused()
    expect(state.statusChanges).toHaveLength(0)
    await page.keyboard.press('Escape')
    await expect(deactivate).toBeFocused()
    await deactivate.click()
    await page.screenshot({ path: testInfo.outputPath('status-confirmation.png'), fullPage: true })
    await page.getByRole('button', { name: 'Deactivate facility', exact: true }).click()
    await expect(page.getByRole('dialog')).not.toBeVisible()
    await expect(page.getByRole('status', { name: 'Facility notification' })).toContainText('has been deactivated')
    await page.getByRole('button', { name: 'Activate Harbour Sports Centre', exact: true }).click()
    await expect(page.getByRole('dialog')).toContainText('public directory again')
    await page.getByRole('button', { name: 'Activate facility', exact: true }).click()
    await expect(page.getByRole('dialog')).not.toBeVisible()
    await expect(page.getByRole('status', { name: 'Facility notification' })).toContainText('has been activated')
    await expect(deactivate).toBeVisible()
    expect(state.statusChanges).toEqual([{ id: 'venue-0', status: 'INACTIVE' }, { id: 'venue-0', status: 'ACTIVE' }])
    expect(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth)).toBe(true)
  })
}

test('booking conflict keeps the existing status and provides a specific explanation', async ({ page }) => {
  const state = await backend(page)
  state.statusError = 409
  await signIn(page)
  await page.getByRole('link', { name: 'Facilities', exact: true }).click()
  await page.getByRole('button', { name: 'Deactivate Harbour Sports Centre', exact: true }).click()
  await page.getByRole('button', { name: 'Deactivate facility', exact: true }).click()
  await expect(page.getByRole('alert')).toContainText('confirmed bookings that have not ended')
  await expect(page.getByRole('alert')).not.toContainText('already exists')
  await expect(page.getByRole('dialog')).toBeVisible()
  await page.getByRole('button', { name: 'Cancel', exact: true }).click()
  await expect(page.getByRole('row', { name: /Harbour Sports Centre 1 Harbour Road.*Active/ })).toBeVisible()
  await expect(page.getByRole('status', { name: 'Facility notification' })).toHaveCount(0)
  expect(state.statusChanges).toHaveLength(1)
})

test('status save blocks duplicate submit and dismissal until the response arrives', async ({ page }) => {
  const state = await backend(page)
  await signIn(page)
  await page.getByRole('link', { name: 'Facilities', exact: true }).click()
  await page.getByRole('button', { name: 'Deactivate Harbour Sports Centre', exact: true }).click()
  let release!: () => void
  const waiting = new Promise<void>(resolve => { release = resolve })
  await page.route('**/api/v1/facility/venue-0/status', async route => { await waiting; await route.fallback() })
  await page.getByRole('button', { name: 'Deactivate facility', exact: true }).click()
  try {
    await expect(page.getByRole('button', { name: 'Changing status…', exact: true })).toBeDisabled()
    await expect(page.getByRole('button', { name: 'Cancel', exact: true })).toBeDisabled()
    await expect(page.getByRole('button', { name: 'Close status confirmation' })).toBeDisabled()
    await page.keyboard.press('Escape')
    await expect(page.getByRole('dialog')).toBeVisible()
    await page.getByRole('dialog').locator('form').dispatchEvent('submit')
  } finally { release() }
  await expect(page.getByRole('dialog')).not.toBeVisible()
  await expect(page.getByRole('button', { name: 'Activate Harbour Sports Centre', exact: true })).toBeVisible()
  expect(state.statusChanges).toHaveLength(1)
})

test('successful status change remains successful when refresh fails and retry only reads', async ({ page }) => {
  const state = await backend(page)
  await signIn(page)
  await page.getByRole('link', { name: 'Facilities', exact: true }).click()
  await page.getByRole('button', { name: 'Deactivate Harbour Sports Centre', exact: true }).click()
  state.failList = true
  await page.getByRole('button', { name: 'Deactivate facility', exact: true }).click()
  await expect(page.getByRole('dialog')).not.toBeVisible()
  await expect(page.getByRole('status', { name: 'Facility notification' })).toContainText('has been deactivated')
  await expect(page.getByRole('alert')).toContainText('Temporarily unavailable')
  state.failList = false
  await page.getByRole('button', { name: 'Try again', exact: true }).click()
  await expect(page.getByRole('button', { name: 'Activate Harbour Sports Centre', exact: true })).toBeVisible()
  expect(state.statusChanges).toHaveLength(1)
})

test('mobile keyboard edit and status changes preserve the current page', async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 844 })
  const state = await backend(page)
  await signIn(page)
  await page.getByRole('link', { name: 'Facilities', exact: true }).click()
  await page.getByRole('button', { name: /Next/ }).click()
  const edit = page.getByRole('button', { name: 'Edit The Green Courts 9', exact: true })
  await edit.focus()
  await page.keyboard.press('Enter')
  await expect(page.getByLabel('Facility name')).toBeFocused()
  await page.getByLabel('Facility name').fill('Keyboard edited venue')
  await page.getByRole('button', { name: 'Save changes', exact: true }).focus()
  await page.keyboard.press('Enter')
  await expect(page.getByRole('dialog')).not.toBeVisible()
  await expect(page.getByRole('heading', { name: 'My facilities', exact: true })).toBeFocused()
  await expect(page.getByText('Page 2 of 2', { exact: true })).toBeVisible()
  await page.getByRole('button', { name: 'Deactivate Keyboard edited venue', exact: true }).focus()
  await page.keyboard.press('Enter')
  await expect(page.getByRole('button', { name: 'Cancel', exact: true })).toBeFocused()
  await page.keyboard.press('Tab')
  await expect(page.getByRole('button', { name: 'Deactivate facility', exact: true })).toBeFocused()
  await page.keyboard.press('Shift+Tab')
  await expect(page.getByRole('button', { name: 'Cancel', exact: true })).toBeFocused()
  await page.keyboard.press('Shift+Tab')
  await expect(page.getByRole('button', { name: 'Close status confirmation' })).toBeFocused()
  await page.keyboard.press('Tab')
  await page.keyboard.press('Tab')
  await page.keyboard.press('Enter')
  await expect(page.getByRole('button', { name: 'Activate Keyboard edited venue', exact: true })).toBeVisible()
  await expect(page.getByText('Page 2 of 2', { exact: true })).toBeVisible()
  expect(state.patches).toEqual([{ name: 'Keyboard edited venue' }])
  expect(state.statusChanges).toEqual([{ id: 'venue-8', status: 'INACTIVE' }])
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth)).toBe(true)
})

for (const statusCode of [403, 404, 500]) {
  test(`status ${statusCode} offers reload without claiming success or repeating the write`, async ({ page }) => {
    const state = await backend(page)
    state.statusError = statusCode
    await signIn(page)
    await page.getByRole('link', { name: 'Facilities', exact: true }).click()
    await page.getByRole('button', { name: 'Deactivate Harbour Sports Centre', exact: true }).click()
    await page.getByRole('button', { name: 'Deactivate facility', exact: true }).click()
    const expected = statusCode === 403 ? 'permission' : statusCode === 404 ? 'no longer available' : 'could not confirm'
    await expect(page.getByRole('alert')).toContainText(expected)
    await expect(page.getByRole('button', { name: 'Deactivate facility', exact: true })).toBeDisabled()
    await expect(page.getByRole('status', { name: 'Facility notification' })).toHaveCount(0)
    if (statusCode === 404) state.emptyList = true
    await page.getByRole('button', { name: 'Reload facilities', exact: true }).click()
    await expect(page.getByRole('dialog')).not.toBeVisible()
    if (statusCode === 404) await expect(page.getByRole('heading', { name: 'Your first facility starts here.' })).toBeVisible()
    else await expect(page.getByRole('button', { name: 'Deactivate Harbour Sports Centre', exact: true })).toBeVisible()
    expect(state.statusChanges).toHaveLength(1)
  })
}

for (const mobile of [false, true]) {
  test(`create court selects the facility and accepts empty 201 on ${mobile ? 'mobile' : 'desktop'}`, async ({ page }, testInfo) => {
    if (mobile) await page.setViewportSize({ width: 390, height: 844 })
    const state = await backend(page)
    const writes: unknown[] = []
    await page.route('**/api/v1/court/facility/*', async route => {
      expect(route.request().url()).toContain('/court/facility/venue-1')
      expect(route.request().headers().authorization).toMatch(/^Bearer /)
      writes.push(route.request().postDataJSON())
      await route.fulfill({ status: 201, headers: { Location: '/api/v1/court/new-court' } })
    })
    await signIn(page)
    await page.getByRole('link', { name: 'Facilities', exact: true }).click()
    const add = page.getByRole('button', { name: 'Add court to Riverside Pickleball Club', exact: true })
    await add.click()
    await expect(page.getByLabel('Court name', { exact: true })).toBeFocused()
    await expect(page.getByRole('dialog')).toContainText('This facility is inactive')
    await page.keyboard.press('Escape')
    await expect(add).toBeFocused()
    expect(writes).toHaveLength(0)
    await add.click()
    await page.getByLabel('Court name', { exact: true }).fill('Garden court')
    await page.getByLabel('Court number', { exact: true }).fill('2')
    await page.getByLabel('Sport', { exact: true }).selectOption('PICKLEBALL')
    await page.getByLabel('Price per hour', { exact: true }).fill('0')
    await page.screenshot({ path: testInfo.outputPath('create-court.png'), fullPage: true })
    const readsBeforeSave = state.requests.filter(request => request === 'GET /api/v1/facility/owner/facilities').length
    await page.getByRole('button', { name: 'Create court', exact: true }).click()
    await expect(page.getByRole('dialog')).not.toBeVisible()
    await expect(page.getByRole('status', { name: 'Facility notification' })).toContainText('Garden court has been added to Riverside Pickleball Club')
    await expect(page.getByRole('heading', { name: 'My facilities', exact: true })).toBeFocused()
    expect(writes).toEqual([{ name: 'Garden court', number: 2, sportType: 'PICKLEBALL', pricePerHour: 0 }])
    expect(state.requests.filter(request => request === 'GET /api/v1/facility/owner/facilities')).toHaveLength(readsBeforeSave)
    expect(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth)).toBe(true)
  })
}

test('court validation and server errors preserve the draft and use court-specific messages', async ({ page }) => {
  await backend(page)
  let calls = 0
  await page.route('**/api/v1/court/facility/*', async route => {
    calls++
    await route.fulfill(calls === 1 ? { status: 409 } : { status: 400, json: { error: { name: 'Choose another court name' } } })
  })
  await signIn(page)
  await page.getByRole('link', { name: 'Facilities', exact: true }).click()
  await page.getByRole('button', { name: 'Add court to Harbour Sports Centre', exact: true }).click()
  await page.getByLabel('Court name', { exact: true }).fill('   ')
  await page.getByLabel('Court number', { exact: true }).fill('0')
  await page.getByLabel('Price per hour', { exact: true }).fill('1.001')
  await page.getByRole('button', { name: 'Create court', exact: true }).click()
  await expect(page.getByText('Enter a court name of 1–255 characters.')).toBeVisible()
  await expect(page.getByLabel('Court number', { exact: true })).toHaveAttribute('aria-invalid', 'true')
  await expect(page.getByLabel('Price per hour', { exact: true })).toHaveAttribute('aria-invalid', 'true')
  expect(calls).toBe(0)
  await page.getByLabel('Court name', { exact: true }).fill('Morning court')
  await page.getByLabel('Court number', { exact: true }).fill('1')
  await page.getByLabel('Price per hour', { exact: true }).fill('25.50')
  await page.getByRole('button', { name: 'Create court', exact: true }).click()
  await expect(page.getByText('This court number is already used in this facility.')).toBeVisible()
  await expect(page.getByLabel('Court name', { exact: true })).toHaveValue('Morning court')
  await expect(page.getByLabel('Price per hour', { exact: true })).toHaveValue('25.50')
  await page.getByLabel('Court number', { exact: true }).fill('2')
  await page.getByRole('button', { name: 'Create court', exact: true }).click()
  await expect(page.getByText('Choose another court name')).toBeVisible()
  await expect(page.getByLabel('Court number', { exact: true })).toHaveValue('2')
})

test('pending court creation blocks duplicate submits and dismissal', async ({ page }) => {
  await backend(page)
  let calls = 0
  let release!: () => void
  const pending = new Promise<void>(resolve => { release = resolve })
  await page.route('**/api/v1/court/facility/*', async route => {
    calls++
    await pending
    await route.fulfill({ status: 201 })
  })
  await signIn(page)
  await page.getByRole('link', { name: 'Facilities', exact: true }).click()
  await page.getByRole('button', { name: 'Add court to Harbour Sports Centre', exact: true }).click()
  await page.getByLabel('Court name', { exact: true }).fill('Court 1')
  await page.getByLabel('Court number', { exact: true }).fill('1')
  await page.getByLabel('Price per hour', { exact: true }).fill('20')
  await page.getByRole('button', { name: 'Create court', exact: true }).click()
  try {
    await expect(page.getByRole('button', { name: 'Creating…', exact: true })).toBeDisabled()
    await expect(page.getByRole('button', { name: 'Cancel', exact: true })).toBeDisabled()
    await expect(page.getByLabel('Sport', { exact: true })).toBeDisabled()
    await page.keyboard.press('Escape')
    await expect(page.getByRole('dialog')).toBeVisible()
    await page.getByRole('dialog').locator('form').dispatchEvent('submit')
  } finally { release() }
  await expect(page.getByRole('dialog')).not.toBeVisible()
  expect(calls).toBe(1)
})

for (const code of [403, 404, 500, 0]) {
  test(`court creation handles ${code} without retrying or claiming success`, async ({ page }) => {
    await backend(page)
    let calls = 0
    await page.route('**/api/v1/court/facility/*', async route => {
      calls++
      if (code === 0) await route.abort('failed')
      else await route.fulfill({ status: code })
    })
    await signIn(page)
    await page.getByRole('link', { name: 'Facilities', exact: true }).click()
    await page.getByRole('button', { name: 'Add court to Harbour Sports Centre', exact: true }).click()
    await page.getByLabel('Court name', { exact: true }).fill('Court 1')
    await page.getByLabel('Court number', { exact: true }).fill('1')
    await page.getByLabel('Price per hour', { exact: true }).fill('20')
    await page.getByRole('button', { name: 'Create court', exact: true }).click()
    await expect(page.getByRole('alert')).toContainText(code === 403 ? 'permission' : code === 404 ? 'no longer exists' : 'may have been saved')
    await expect(page.getByRole('button', { name: 'Create court', exact: true })).toBeDisabled()
    await expect(page.getByLabel('Court name', { exact: true })).toHaveValue('Court 1')
    await expect(page.getByRole('status', { name: 'Facility notification' })).toHaveCount(0)
    if (code === 403 || code === 404) await page.getByRole('button', { name: 'Reload facilities' }).click()
    else await page.getByRole('button', { name: 'Cancel', exact: true }).click()
    await expect(page.getByRole('dialog')).not.toBeVisible()
    expect(calls).toBe(1)
  })
}

async function courtEditing(page: Page) {
  await backend(page)
  const court = { id: 'court-1', name: 'Old court', number: 1, sportType: 'BADMINTON', pricePerHour: 20, status: 'INACTIVE' }
  await page.route('**/api/v1/court/owner/facility/*', route => route.fulfill({ json: [court] }))
  await signIn(page)
  await page.getByRole('link', { name: 'Facilities', exact: true }).click()
  await page.getByRole('button', { name: 'Manage courts at Riverside Pickleball Club', exact: true }).click()
  await page.getByRole('button', { name: 'Edit court Old court', exact: true }).click()
  return court
}

for (const mobile of [false, true]) {
  test(`court update prefill, validation, save and refresh ${mobile ? 'mobile' : 'desktop'}`, async ({ page }, testInfo) => {
    if (mobile) await page.setViewportSize({ width: 390, height: 844 })
    const court = await courtEditing(page)
    let calls = 0
    await page.route('**/api/v1/court/court-1', async route => {
      calls++
      expect(route.request().method()).toBe('PUT')
      expect(route.request().headers().authorization).toMatch(/^Bearer /)
      const input = route.request().postDataJSON()
      expect(input).toEqual({ name: 'New court', number: 1, sportType: 'PICKLEBALL', pricePerHour: 0 })
      Object.assign(court, input)
      await route.fulfill({ json: { id: court.id, name: court.name, number: court.number, price: 0 } })
    })
    await expect(page.getByLabel('Court name', { exact: true })).toHaveValue('Old court')
    await expect(page.getByLabel('Price per hour', { exact: true })).toHaveValue('20')
    await expect(page.getByLabel('Sport', { exact: true })).toHaveValue('BADMINTON')
    await page.getByLabel('Court name', { exact: true }).fill('New court')
    await page.getByLabel('Price per hour', { exact: true }).fill('-1')
    await page.getByRole('button', { name: 'Save changes', exact: true }).click()
    await expect(page.getByRole('alert')).toContainText('highlighted')
    expect(calls).toBe(0)
    await page.getByLabel('Price per hour', { exact: true }).fill('0')
    await page.getByLabel('Sport', { exact: true }).selectOption('PICKLEBALL')
    await page.screenshot({ path: testInfo.outputPath('court-edit.png'), fullPage: true })
    await page.getByRole('button', { name: 'Save changes', exact: true }).click()
    await expect(page.getByRole('status').filter({ hasText: 'New court has been updated' })).toBeVisible()
    await expect(page.getByRole('button', { name: 'Edit court New court', exact: true })).toBeVisible()
    expect(calls).toBe(1)
  })
}

for (const code of [400, 403, 404, 409, 500, 0]) {
  test(`court update handles ${code} and preserves the draft`, async ({ page }) => {
    await courtEditing(page)
    let calls = 0
    await page.route('**/api/v1/court/court-1', async route => {
      calls++
      if (code === 0) return route.abort('failed')
      await route.fulfill({ status: code, json: code === 400 ? { error: { pricePerHour: 'Invalid price' } } : {} })
    })
    await page.getByLabel('Court name', { exact: true }).fill('Draft court')
    await page.getByRole('button', { name: 'Save changes', exact: true }).click()
    await expect(page.getByRole('alert')).toBeVisible()
    await expect(page.getByLabel('Court name', { exact: true })).toHaveValue('Draft court')
    if ([403, 404, 500, 0].includes(code)) await expect(page.getByRole('button', { name: 'Save changes', exact: true })).toBeDisabled()
    if (code === 400) await expect(page.getByText('Invalid price', { exact: true })).toBeVisible()
    if (code === 409) await expect(page.getByText('This court number is already used in this facility.', { exact: true })).toBeVisible()
    expect(calls).toBe(1)
  })
}

test('court update blocks duplicate submissions and Escape while saving, then restores focus on cancel', async ({ page }) => {
  await courtEditing(page)
  let release!: () => void
  const pending = new Promise<void>(resolve => { release = resolve })
  let calls = 0
  await page.route('**/api/v1/court/court-1', async route => {
    calls++
    await pending
    await route.fulfill({ status: 409 })
  })
  await page.getByRole('button', { name: 'Save changes', exact: true }).click()
  try {
    await expect(page.getByRole('button', { name: /Saving/, exact: true })).toBeDisabled()
    await page.keyboard.press('Escape')
    await expect(page.getByLabel('Court name', { exact: true })).toBeVisible()
    await page.getByLabel('Court name', { exact: true }).locator('..').locator('..').dispatchEvent('submit')
  } finally { release() }
  await expect(page.getByRole('alert')).toBeVisible()
  expect(calls).toBe(1)
  await page.getByRole('button', { name: 'Cancel', exact: true }).click()
  await expect(page.getByRole('button', { name: 'Edit court Old court', exact: true })).toBeFocused()
})

async function courtStatusBackend(page: Page) {
  const facilities = await backend(page)
  const state = { court: { id: 'status-court', name: 'Garden court', number: 1, sportType: 'BADMINTON', pricePerHour: 20, status: 'ACTIVE' },
    writes: [] as unknown[], error: -1, failList: false, reads: 0 }
  await page.route('**/api/v1/court/owner/facility/*', async route => {
    state.reads++
    await route.fulfill(state.failList ? { status: 500 } : { json: [state.court] })
  })
  await page.route('**/api/v1/court/status-court/status', async route => {
    expect(route.request().method()).toBe('PATCH')
    expect(route.request().headers().authorization).toMatch(/^Bearer /)
    const input = route.request().postDataJSON()
    expect(Object.keys(input)).toEqual(['status'])
    state.writes.push(input)
    if (state.error === 0) return route.abort('failed')
    if (state.error > 0) return route.fulfill({ status: state.error })
    state.court.status = input.status
    await route.fulfill({ json: { id: state.court.id, name: state.court.name, number: 1, price: 20 } })
  })
  return { state, facilities }
}

async function openCourtManager(page: Page) {
  await signIn(page)
  await page.getByRole('link', { name: 'Facilities', exact: true }).click()
  await page.getByRole('button', { name: 'Manage courts at Riverside Pickleball Club', exact: true }).click()
}

for (const mobile of [false, true]) {
  test(`court status confirms both transitions and restores focus on ${mobile ? 'mobile' : 'desktop'}`, async ({ page }, testInfo) => {
    if (mobile) await page.setViewportSize({ width: 390, height: 844 })
    const { state } = await courtStatusBackend(page)
    await openCourtManager(page)
    const deactivate = page.getByRole('button', { name: 'Deactivate court Garden court', exact: true })
    await deactivate.click()
    const initialReads = state.reads
    const confirmation = page.getByRole('dialog', { name: 'Deactivate court?', exact: true })
    await expect(confirmation).toContainText('Confirmed bookings that have not ended')
    await expect(confirmation.getByRole('button', { name: 'Cancel', exact: true })).toBeFocused()
    await page.keyboard.press('Escape')
    await expect(deactivate).toBeFocused()
    expect(state.writes).toHaveLength(0)
    await deactivate.click()
    await page.screenshot({ path: testInfo.outputPath('court-status.png'), fullPage: true })
    await confirmation.getByRole('button', { name: 'Deactivate court', exact: true }).click()
    await expect(page.getByRole('status').filter({ hasText: 'Garden court has been deactivated' })).toBeVisible()
    await expect(page.getByRole('heading', { name: 'Courts at Riverside Pickleball Club', exact: true })).toBeFocused()
    await page.getByRole('button', { name: 'Activate court Garden court', exact: true }).click()
    const activate = page.getByRole('dialog', { name: 'Activate court?', exact: true })
    await expect(activate).toContainText('Activating this court will not activate the facility')
    await activate.getByRole('button', { name: 'Activate court', exact: true }).click()
    await expect(deactivate).toBeVisible()
    expect(state.writes).toEqual([{ status: 'INACTIVE' }, { status: 'ACTIVE' }])
    expect(state.reads).toBe(initialReads + 2)
    expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true)
  })
}

for (const code of [400, 403, 404, 409, 500, 0]) {
  test(`court status ${code} preserves state and reload only reads`, async ({ page }) => {
    const { state } = await courtStatusBackend(page)
    state.error = code
    await openCourtManager(page)
    await page.getByRole('button', { name: 'Deactivate court Garden court', exact: true }).click()
    const initialReads = state.reads
    const confirmation = page.getByRole('dialog', { name: 'Deactivate court?', exact: true })
    await confirmation.getByRole('button', { name: 'Deactivate court', exact: true }).click()
    await expect(confirmation.getByRole('alert')).toContainText(code === 409 ? 'confirmed bookings' : code === 403 ? 'permission'
      : code === 404 ? 'no longer available' : code === 400 ? 'rejected' : 'could not confirm')
    await expect(confirmation.getByRole('button', { name: 'Deactivate court', exact: true })).toBeDisabled()
    expect(state.court.status).toBe('ACTIVE')
    expect(state.writes).toHaveLength(1)
    await confirmation.getByRole('button', { name: 'Reload courts', exact: true }).click()
    await expect(page.getByRole('button', { name: 'Deactivate court Garden court', exact: true })).toBeVisible()
    await expect(page.getByRole('status').filter({ hasText: 'has been deactivated' })).toHaveCount(0)
    expect(state.writes).toHaveLength(1)
    expect(state.reads).toBe(initialReads + 1)
  })
}

test('court status pending request blocks duplicate submit and all dismissal', async ({ page }) => {
  await courtStatusBackend(page)
  let release!: () => void
  const pending = new Promise<void>(resolve => { release = resolve })
  let writes = 0
  await page.route('**/api/v1/court/status-court/status', async route => {
    writes++
    await pending
    await route.fulfill({ status: 409 })
  })
  await openCourtManager(page)
  await page.getByRole('button', { name: 'Deactivate court Garden court', exact: true }).click()
  const confirmation = page.getByRole('dialog', { name: 'Deactivate court?', exact: true })
  await confirmation.getByRole('button', { name: 'Deactivate court', exact: true }).click()
  try {
    await expect(confirmation.getByRole('button', { name: /Changing status/ })).toBeDisabled()
    await expect(confirmation.getByRole('button', { name: 'Cancel', exact: true })).toBeDisabled()
    await expect(confirmation.getByRole('button', { name: 'Close court status confirmation' })).toBeDisabled()
    await page.keyboard.press('Escape')
    await expect(confirmation).toBeVisible()
    await confirmation.locator('form').dispatchEvent('submit')
    expect(writes).toBe(1)
  } finally { release() }
  await expect(confirmation.getByRole('alert')).toBeVisible()
  expect(writes).toBe(1)
})

test('court status success survives list failure and retry does not replay PATCH', async ({ page }) => {
  const { state } = await courtStatusBackend(page)
  await openCourtManager(page)
  await page.getByRole('button', { name: 'Deactivate court Garden court', exact: true }).click()
  state.failList = true
  await page.getByRole('dialog', { name: 'Deactivate court?', exact: true }).getByRole('button', { name: 'Deactivate court', exact: true }).click()
  await expect(page.getByRole('status').filter({ hasText: 'Garden court has been deactivated' })).toBeVisible()
  await expect(page.getByRole('alert')).toContainText('Unable to load courts')
  state.failList = false
  await page.getByRole('button', { name: 'Reload courts', exact: true }).click()
  await expect(page.getByRole('button', { name: 'Activate court Garden court', exact: true })).toBeVisible()
  expect(state.writes).toHaveLength(1)
})

test('read-only facility has no court-management actions', async ({ page }) => {
  const { facilities } = await courtStatusBackend(page)
  facilities.readOnlyId = 'venue-1'
  await signIn(page)
  await page.getByRole('link', { name: 'Facilities', exact: true }).click()
  await expect(page.getByRole('button', { name: 'Manage courts at Riverside Pickleball Club', exact: true })).toHaveCount(0)
})
