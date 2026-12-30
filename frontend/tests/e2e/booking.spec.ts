import { expect, test } from '@playwright/test'
import type { Page } from '@playwright/test'

async function setup(page: Page, role = 'CUSTOMER') {
  const state = { role, mode: 'success', posts: [] as { key: string; body: unknown }[] }
  await page.clock.setFixedTime(new Date('2027-01-02T02:00:00Z'))
  const courts = [{ id: 'north', name: 'North Court', number: 1, price: 20.50 },
    { id: 'south', name: 'South Court', number: 2, price: 10 }]
  await page.route('**/api/v1/**', async route => {
    const req = route.request(), url = new URL(req.url()), path = url.pathname
    if (path.endsWith('/sign-in')) state.role = 'CUSTOMER'
    if (path.endsWith('/refresh') || path.endsWith('/sign-in')) {
      if (!state.role) return route.fulfill({ status: 401 })
      return route.fulfill({ json: { token: 'h.' + Buffer.from(JSON.stringify({ roles: ['ROLE_' + state.role] })).toString('base64url') + '.s' } })
    }
    if (path.endsWith('/me')) return route.fulfill({ json: { email: 'player@example.com', createdAt: '2026-01-01' } })
    if (path.endsWith('/booking')) {
      expect(req.method()).toBe('POST')
      expect(req.headers().authorization).toMatch(/^Bearer /)
      state.posts.push({ key: req.headers()['idempotency-key'], body: req.postDataJSON() })
      if (state.mode === 'processing') return route.fulfill({ status: 409,
        json: { detail: 'This booking is still being processed. Retry with the same Idempotency-Key.' } })
      if (state.mode === 'lost') return route.abort()
      if (state.mode === 'conflict') return route.fulfill({ status: 409, json: { detail: 'Unavailable' } })
      if (state.mode === 'slow') await new Promise(resolve => setTimeout(resolve, 400))
      return route.fulfill({ status: 201, json: { bookingId: '5d0a26b3-7efa-43d2-8ca0-71b67dceac33', totalPrice: 90.75 } })
    }
    if (path.endsWith('/hours')) return route.fulfill({ json: Array.from({ length: 7 }, (_, i) =>
      ({ dayOfWeek: i + 1, open: true, opensAt: '08:00', closesAt: '19:00' })) })
    if (path.includes('/court/')) return route.fulfill({ json: courts })
    if (path.endsWith('/availability')) {
      const date = url.searchParams.get('date')!
      const at = (i: number) => new Date(Date.parse(date + 'T02:00:00Z') + i * 3600000).toISOString()
      return route.fulfill({ json: { facilityId: 'park', timezone: 'Asia/Bangkok', date,
        opensAt: at(0), closesAt: at(10), courts: courts.map(c => ({
          courtId: c.id, courtName: c.name, courtNumber: c.number,
          slots: Array.from({ length: 10 }, (_, i) => ({ startsAt: at(i), endsAt: at(i + 1), available: state.mode !== 'changed' || i !== 4 })),
        })) } })
    }
    return route.fulfill({ json: { id: 'park', name: 'River Park Tennis', timezone: 'Asia/Bangkok',
      area: 'Bangkok', address: '15 Park Lane', status: 'ACTIVE' } })
  })
  await page.goto('/facilities/park')
  return state
}

const cell = (page: Page, index: number, court = 'north') =>
  page.locator(`td[data-court="${court}"][data-index="${index}"] button`)
const click = (page: Page, name: string) => page.getByRole('button', { name, exact: true }).click()
async function review(page: Page, index = 4) {
  await cell(page, index).click()
  await click(page, 'Continue')
  await expect(page.getByRole('heading', { name: 'Review your booking' })).toBeVisible()
}

test('separate ranges, multiple courts, one explicit submission and server receipt', async ({ page }, info) => {
  const state = await setup(page)
  for (const index of [4, 8]) {
    await cell(page, index).click()
    await click(page, '+ 1 hour')
    await click(page, 'Add another time')
    await expect(cell(page, index)).toBeDisabled()
  }
  await cell(page, 4, 'south').click()
  await click(page, 'Continue')
  await expect(page.locator('.booking-price')).toHaveText('92.00')
  await expect(page.getByText('13:00 – 15:00')).toBeVisible()
  await expect(page.getByText('17:00 – 19:00')).toBeVisible()
  expect(state.posts).toHaveLength(0)
  await page.screenshot({ path: info.outputPath('review.png') })
  state.mode = 'slow'
  await page.getByRole('button', { name: 'Confirm booking' }).dblclick()
  await expect(page.getByText('Booking confirmed')).toBeVisible()
  await expect(page.locator('.booking-price')).toHaveText('90.75')
  await expect(page.getByText(/5d0a26b3/)).toBeVisible()
  expect(state.posts[0].key).toMatch(/^[a-f0-9-]{36}$/)
  expect(state.posts[0].body).toEqual({ bookingItemRequestList: [
    { courtId: 'north', startsAt: '2027-01-02T06:00:00.000Z', endsAt: '2027-01-02T08:00:00.000Z' },
    { courtId: 'north', startsAt: '2027-01-02T10:00:00.000Z', endsAt: '2027-01-02T12:00:00.000Z' },
    { courtId: 'south', startsAt: '2027-01-02T06:00:00.000Z', endsAt: '2027-01-02T07:00:00.000Z' },
  ] })
  await page.reload()
  await expect(page.getByText('Booking confirmed')).toBeVisible()
  expect(state.posts).toHaveLength(1)
})

test('network failure and reload preserve the request key', async ({ page }) => {
  const state = await setup(page)
  state.mode = 'lost'
  await review(page)
  await click(page, 'Confirm booking')
  await expect(page.getByRole('alert')).toContainText('could not verify')
  await page.reload()
  await expect(page.getByText('Retry booking')).toBeVisible()
  expect(state.posts).toHaveLength(1)
  state.mode = 'success'
  await click(page, 'Retry booking')
  await expect(page.getByText('Booking confirmed')).toBeVisible()
  expect(state.posts[1]).toEqual(state.posts[0])
})

test('mobile guest returns from login and confirms explicitly', async ({ page }, info) => {
  await page.setViewportSize({ width: 390, height: 844 })
  const state = await setup(page, '')
  await review(page)
  await page.getByText('Sign in to continue').click()
  await page.getByPlaceholder('Email').fill('player@example.com')
  await page.getByPlaceholder('Password').fill('example-password')
  await click(page, 'Sign In')
  await expect(page.getByText('Confirm booking')).toBeEnabled()
  expect(state.posts).toHaveLength(0)
  await page.screenshot({ path: info.outputPath('mobile.png') })
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true)
  await click(page, 'Confirm booking')
  await expect(page.getByText('Booking confirmed')).toBeVisible()
})

test('conflict supports editing and a fresh key for the changed interval', async ({ page }) => {
  const state = await setup(page)
  state.mode = 'conflict'
  await review(page)
  await click(page, 'Confirm booking')
  await expect(page.getByRole('alert')).toContainText('no longer available')
  await page.getByText('Edit selection').click()
  await page.getByRole('button', { name: /Remove North/ }).click()
  await review(page, 6)
  state.mode = 'success'
  await click(page, 'Confirm booking')
  await expect(page.getByText('Booking confirmed')).toBeVisible()
  expect(state.posts[1].key).not.toBe(state.posts[0].key)
})

test('owners cannot confirm and customers cannot submit past or too-soon starts', async ({ page }) => {
  const state = await setup(page, 'OWNER')
  await review(page)
  await expect(page.getByText(/customer account/)).toBeVisible()
  await expect(page.getByText('Confirm booking')).toHaveCount(0)
  state.role = 'CUSTOMER'
  await page.goto('/facilities/park')
  await expect(cell(page, 0)).toBeDisabled()
  await expect(cell(page, 1)).toBeEnabled()
  await review(page, 1)
  await expect(page.getByText('Confirm booking')).toBeEnabled()
  await page.clock.setFixedTime(new Date('2027-01-02T02:00:01Z'))
  await page.reload()
  await expect(page.getByText(/Choose a start time/)).toBeVisible()
  await expect(page.getByText('Confirm booking')).toBeDisabled()
  expect(state.posts).toHaveLength(0)
})

test('refresh flags unavailable added times and review includes the active selection', async ({ page }) => {
  const state = await setup(page)
  await cell(page, 4).click()
  await click(page, 'Add another time')
  await cell(page, 6).click()
  await expect(page.getByText('Review added times')).toHaveCount(0)
  await click(page, 'Clear selection')
  state.mode = 'changed'
  await click(page, 'Refresh availability')
  await expect(page.getByText(/No longer available/)).toBeVisible()
  await expect(page.getByText('Review added times')).toBeDisabled()
  await page.getByRole('button', { name: /Remove North/ }).click()
  await review(page, 6)
  expect(state.posts).toHaveLength(0)
})

test('times on two dates stay together when a pending booking is retried', async ({ page }) => {
  const state = await setup(page)
  await cell(page, 4).click()
  await click(page, 'Add another time')
  await page.getByRole('group', { name: 'Choose a date' }).getByRole('button').nth(1).click()
  await review(page)
  state.mode = 'processing'
  await click(page, 'Confirm booking')
  await expect(page.getByRole('alert')).toContainText('still being processed')
  await expect(page.getByText('Edit selection')).toHaveCount(0)
  expect(state.posts[0].body).toEqual({ bookingItemRequestList: [
    { courtId: 'north', startsAt: '2027-01-02T06:00:00.000Z', endsAt: '2027-01-02T07:00:00.000Z' },
    { courtId: 'north', startsAt: '2027-01-03T06:00:00.000Z', endsAt: '2027-01-03T07:00:00.000Z' },
  ] })
  state.mode = 'success'
  await click(page, 'Retry booking')
  await expect(page.getByText('Booking confirmed')).toBeVisible()
  expect(state.posts[1]).toEqual(state.posts[0])
})

test('saved times expire across dates and the grid shows the first eligible local hour', async ({ page }) => {
  await setup(page)
  await expect(page.getByText(/First available start/)).toBeVisible()
  await expect(page.getByText(/First available start/)).toContainText('10:00 (Asia/Bangkok)')
  await cell(page, 1).click()
  await click(page, 'Add another time')
  await page.clock.setFixedTime(new Date('2027-01-02T02:00:01Z'))
  await click(page, 'Review added times')
  await page.getByText('Edit selection').click()
  await expect(page.getByText(/No longer available/)).toBeVisible()
  await expect(page.getByText('Review added times')).toBeDisabled()
  await expect(page.getByText(/First available start/)).toContainText('11:00 (Asia/Bangkok)')
  await page.locator('.av-dates button').nth(1).click()
  await expect(page.getByText('Review added times')).toBeDisabled()
})
