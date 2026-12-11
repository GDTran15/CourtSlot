import { expect, test } from '@playwright/test'
import type { Page } from '@playwright/test'

async function backend(page: Page, role = 'OWNER') {
  const state = { signedIn: false, failList: false, denyUpdate: false, patches: [] as unknown[], requests: [] as string[] }
  const token = `header.${Buffer.from(JSON.stringify({ sub: 'owner@example.com', roles: [`ROLE_${role}`], user_id: 'owner-id', exp: 4102444800 })).toString('base64url')}.signature`
  const venues = Array.from({ length: 9 }, (_, index) => ({ id: `venue-${index}`, name: ['Harbour Sports Centre', 'Riverside Pickleball Club', 'The Green Courts'][index % 3] + (index > 2 ? ` ${index + 1}` : ''), address: `${index + 1} Harbour Road`, area: ['Sydney', 'Parramatta', 'Surry Hills'][index % 3], createdAt: '2026-12-01T00:00:00Z', timezone: 'Australia/Sydney', canEdit: index === 0 }))
  await page.route('**/api/v1/**', async route => {
    const request = route.request()
    const url = new URL(request.url())
    state.requests.push(`${request.method()} ${url.pathname}`)
    if (url.pathname.endsWith('/sign-in')) { state.signedIn = true; return route.fulfill({ json: { token } }) }
    if (url.pathname.endsWith('/refresh')) return route.fulfill(state.signedIn ? { json: { token } } : { status: 401 })
    if (url.pathname.endsWith('/me')) return route.fulfill({ json: { email: 'owner@example.com', createdAt: '2026-12-01T00:00:00Z' } })
    if (url.pathname.endsWith('/logout')) { state.signedIn = false; return route.fulfill({ status: 204 }) }
    if (request.method() === 'PATCH' && url.pathname.startsWith('/api/v1/facility/')) {
      const venue = venues.find(item => url.pathname.endsWith(`/${item.id}`))
      if (!venue) return route.fulfill({ status: 404 })
      if (!venue.canEdit || state.denyUpdate) return route.fulfill({ status: 403 })
      const input = request.postDataJSON()
      state.patches.push(input)
      if (input.name === 'Duplicate') return route.fulfill({ status: 409 })
      if (input.timezone === 'banana') return route.fulfill({ status: 400, json: { error: { timezone: 'must be a valid timezone' } } })
      Object.assign(venue, input)
      return route.fulfill({ json: venue })
    }
    if (url.pathname === '/api/v1/facility') {
      if (request.method() === 'POST') {
        expect(request.headers().authorization).toBe(`Bearer ${token}`)
        const input = request.postDataJSON()
        if (input.name === 'Duplicate') return route.fulfill({ status: 409, json: { detail: 'A facility with this name and address already exists' } })
        if (input.timezone === 'banana') return route.fulfill({ status: 400, json: { error: { timezone: 'must be a valid timezone' } } })
        venues.unshift({ ...input, id: 'created', createdAt: '2026-12-11T00:00:00Z' })
        return route.fulfill({ status: 201, headers: { Location: '/api/v1/facility/created' } })
      }
      if (state.failList) return route.fulfill({ status: 503, json: { detail: 'Temporarily unavailable' } })
      const number = Number(url.searchParams.get('page') ?? 0)
      return route.fulfill({ json: { content: venues.slice(number * 8, number * 8 + 8), page: { number, size: 8, totalElements: venues.length, totalPages: Math.ceil(venues.length / 8) } } })
    }
    throw new Error(`Unexpected backend endpoint: ${request.method()} ${url.pathname}`)
  })
  return state
}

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
  await expect(page.getByRole('heading', { name: 'Facility management' })).toBeVisible()
  await expect(page.getByText('All facilities on CourtSlot, including those added by other owners.')).toBeVisible()
  await page.getByRole('button', { name: 'Next →' }).click()
  await expect(page.getByText('Page 2 of 2')).toBeVisible()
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
  await expect(page.getByRole('status')).toContainText('Sunrise Courts has been added')
  await expect(page.getByRole('cell', { name: /Sunrise Courts/ })).toBeVisible()
  await page.reload()
  await expect(page.getByRole('heading', { name: 'Facility management' })).toBeVisible()
  await page.getByRole('button', { name: 'Sign out', exact: true }).click()
  await expect(page).toHaveURL('/login')
  await page.goto('/owner')
  await expect(page).toHaveURL('/login')
  expect(state.requests).toContain('POST /api/v1/auth/logout')
})

test('customer cannot enter the owner workspace', async ({ page }) => {
  await backend(page, 'CUSTOMER')
  await signIn(page)
  await expect(page).toHaveURL('/')
  await page.goto('/owner/facilities')
  await expect(page.getByRole('heading', { name: 'Owner access required' })).toBeVisible()
  await expect(page.getByRole('button', { name: 'Add facility' })).toHaveCount(0)
})

test('owner edits only their facilities and preserves values after errors', async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 844 })
  const state = await backend(page)
  await signIn(page)
  await page.getByRole('link', { name: 'Facilities', exact: true }).click()
  await expect(page.getByRole('button', { name: /^Edit / })).toHaveCount(1)
  await page.getByRole('button', { name: 'Edit Harbour Sports Centre', exact: true }).click()
  await expect(page.getByLabel('Facility name')).toHaveValue('Harbour Sports Centre')
  await expect(page.getByLabel('Timezone')).toHaveValue('Australia/Sydney')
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
  await expect(page.getByRole('status')).toContainText('Renamed Courts has been updated')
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
  await expect(page.getByRole('cell', { name: /Harbour Sports Centre/, exact: false }).first()).toBeVisible()
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth)).toBe(true)
  await page.screenshot({ path: testInfo.outputPath('facilities-mobile.png'), fullPage: true })
  await page.getByRole('button', { name: 'Add facility', exact: true }).click()
  await expect(page.getByRole('dialog')).toBeVisible()
  await page.screenshot({ path: testInfo.outputPath('create-mobile.png'), fullPage: true })
  await page.keyboard.press('Escape')
  await expect(page.getByRole('dialog')).not.toBeVisible()
})
