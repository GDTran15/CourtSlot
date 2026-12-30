import { expect, test } from '@playwright/test'
import type { Page } from '@playwright/test'

async function setup(page: Page) {
  const state = { mode: 'open', wait: new Map<string, Promise<void>>(), requests: [] as string[] }
  await page.clock.setFixedTime(new Date('2026-10-31T04:00:00Z'))
  const facility = { id: 'park', name: 'River Park Tennis', timezone: 'America/New_York',
    area: 'Brooklyn', address: '15 Park Lane', status: 'ACTIVE' }
  await page.route('**/api/v1/**', async route => {
    const url = new URL(route.request().url())
    if (url.pathname.includes('/auth/')) return route.fulfill({ status: 401 })
    expect(route.request().method()).toBe('GET')
    if (url.pathname.endsWith('/hours')) return route.fulfill({ json: Array.from({ length: 7 }, (_, i) =>
      ({ dayOfWeek: i + 1, open: true, opensAt: '08:00', closesAt: '18:00' })) })
    if (url.pathname.includes('/court/')) return route.fulfill({ json: [] })
    if (url.pathname === '/api/v1/facility/park') return route.fulfill({ json: facility })
    expect(url.pathname).toBe('/api/v1/facilities/park/availability')
    const date = url.searchParams.get('date')!
    state.requests.push(date)
    await state.wait.get(date)
    if (state.mode === 'error') return route.fulfill({ status: 500, json: {} })
    if (state.mode === 'closed') return route.fulfill({ status: 404, json: { detail: 'Facility hour not found' } })
    const at = (index: number) => new Date(Date.parse(date + (date === '2026-10-31' ? 'T05:00:00Z' : 'T04:00:00Z')) + index * 3600000).toISOString()
    const courts = ['North', 'South', 'Garden', 'Terrace'].map((courtName, i) => ({
      courtId: 'c' + i, courtName, courtNumber: i + 1,
      slots: Array.from({ length: 7 }, (_, j) => ({ startsAt: at(j), endsAt: at(j + 1),
        available: state.mode !== 'full' && !(i === 1 && j === 2) && !(i === 0 && j === 1 && state.mode === 'changed'),
      })).filter((_, j) => i !== 2 || j !== 1),
    }))
    return route.fulfill({ json: { facilityId: 'park', timezone: facility.timezone, date, opensAt: at(0), closesAt: at(7),
      courts: state.mode === 'empty' ? [] : courts } }).catch(() => {})
  })
  return state
}

const cell = (page: Page, col: number, row: number) => page.locator(`td[data-court="c${col}"][data-index="${row}"] button`)
const selected = (page: Page) => page.locator('.av-slot[aria-pressed=true]')

async function drag(page: Page, from: number, to: number, col = 0, endCol = col) {
  const a = (await cell(page, col, from).boundingBox())!
  const b = (await cell(page, endCol, to).boundingBox())!
  await page.mouse.move(a.x + 12, a.y + 15)
  await page.mouse.down()
  await page.mouse.move(b.x + 12, b.y + 15)
  await page.mouse.up()
}

test('drag, clamp, court isolation, refresh validation, review and clear', async ({ page }, testInfo) => {
  const state = await setup(page)
  await page.goto('/facilities/park')
  await expect(cell(page, 0, 0)).toBeVisible()
  expect(state.requests.at(-1)).toBe('2026-10-31')
  await page.locator('.av').scrollIntoViewIfNeeded()
  await expect(cell(page, 1, 2)).toBeDisabled()
  await drag(page, 0, 3, 1)
  await expect(selected(page)).toHaveCount(2)
  await drag(page, 3, 1)
  await expect(selected(page)).toHaveCount(3)
  await drag(page, 1, 3, 0, 1)
  await expect(selected(page)).toHaveCount(1)
  await drag(page, 0, 5)
  await expect(selected(page)).toHaveCount(4)
  await page.locator('.av').screenshot({ path: testInfo.outputPath('desktop.png') })
  await page.getByRole('button', { name: 'Continue' }).click()
  await expect(page.getByText(/has not been reserved/)).toBeVisible()
  await page.getByText('Clear selection').click()
  await expect(selected(page)).toHaveCount(0)
  await cell(page, 0, 1).click()
  await page.getByText('Refresh availability').click()
  await expect(selected(page)).toHaveCount(1)
  state.mode = 'changed'
  await page.getByText('Refresh availability').click()
  await expect(page.getByText(/previous selection/)).toBeVisible()
  await expect(selected(page)).toHaveCount(0)
})

test('keyboard duration, facility date, repeated hours and stale responses', async ({ page }) => {
  const state = await setup(page)
  await page.goto('/facilities/park')
  await cell(page, 0, 1).press('Enter')
  await page.getByText('+ 1 hour').press('Space')
  await expect(selected(page)).toHaveCount(2)
  const days = page.locator('.av-dates button')
  await expect(days).toHaveCount(7)
  let release!: () => void
  state.wait.set('2026-11-02', new Promise<void>(resolve => { release = resolve }))
  await days.nth(2).click()
  await expect(page.getByText('Loading availability…')).toBeVisible()
  await days.nth(1).click()
  await expect(page.getByRole('rowheader', { name: '01:00 GMT-4' })).toBeVisible()
  release()
  await expect(page.getByRole('rowheader', { name: '01:00 GMT-5' })).toBeVisible()
  await expect(selected(page)).toHaveCount(0)
  await cell(page, 0, 1).click()
  await expect(page.locator('.av-summary')).toContainText('01:00 GMT-4 – 01:00 GMT-5')
  await expect(page.locator('.av-summary')).toContainText('1 hour')
})

test('failed request retries and distinguishes closed, no courts and sold out', async ({ page }) => {
  const state = await setup(page)
  state.mode = 'error'
  await page.goto('/facilities/park')
  await expect(page.getByText(/couldn't load availability/)).toBeVisible()
  state.mode = 'closed'
  await page.getByText('Retry availability').click()
  await expect(page.getByText(/closed on this date/)).toBeVisible()
  state.mode = 'empty'
  await page.getByText('Refresh availability').click()
  await expect(page.getByText(/No active courts/)).toBeVisible()
  state.mode = 'full'
  await page.getByText('Refresh availability').click()
  await expect(page.getByText(/No available hours/)).toBeVisible()
  await expect(page.locator('.av-slot:enabled')).toHaveCount(0)
})

test.describe('touch', () => {
  test.use({ hasTouch: true, viewport: { width: 390, height: 844 } })
  test('tap to select, extend and shorten on narrow screens', async ({ page }, testInfo) => {
    await setup(page)
    await page.goto('/facilities/park')
    await cell(page, 0, 0).tap()
    await expect(selected(page)).toHaveCount(1)
    await page.getByText('+ 1 hour').tap()
    await expect(selected(page)).toHaveCount(2)
    await page.locator('.av').screenshot({ path: testInfo.outputPath('mobile.png') })
    await page.getByText('− 1 hour').tap()
    await expect(selected(page)).toHaveCount(1)
    expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true)
    expect(await page.locator('.av-scroll').evaluate(el => el.scrollWidth > el.clientWidth)).toBe(true)
  })
})
