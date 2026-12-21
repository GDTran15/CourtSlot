import { expect, test } from '@playwright/test'
import type { Page } from '@playwright/test'

type Hours = { dayOfWeek: number; open: boolean; opensAt: string | null; closesAt: string | null }
const closedWeek = (): Hours[] => Array.from({ length: 7 }, (_, i) => ({ dayOfWeek: i + 1, open: false, opensAt: null, closesAt: null }))
const partialWeek = () => closedWeek().map(day => day.dayOfWeek === 1 ? { ...day, open: true, opensAt: '08:00:00.123456', closesAt: '20:00:00' } : day)

async function backend(page: Page) {
  const state = {
    readError: 0, putError: 0, network: false, malformedRead: false, malformedSave: false, canEdit: true,
    requests: [] as string[], writes: [] as { id: string; body: unknown }[],
    weeks: { active: partialWeek(), other: closedWeek(), inactive: partialWeek() } as Record<string, Hours[]>,
    readGate: null as Promise<void> | null, writeGate: null as Promise<void> | null,
  }
  const token = `header.${Buffer.from(JSON.stringify({ roles: ['ROLE_OWNER'], user_id: 'owner', exp: 4102444800 })).toString('base64url')}.signature`
  await page.route('**/api/v1/**', async route => {
    const request = route.request(), url = new URL(request.url())
    state.requests.push(`${request.method()} ${url.pathname}`)
    if (url.pathname.endsWith('/refresh')) return route.fulfill({ json: { token } })
    if (url.pathname.endsWith('/me')) return route.fulfill({ json: { email: 'owner@example.com', createdAt: '2026-12-01T00:00:00Z' } })
    if (url.pathname === '/api/v1/facility/owner/facilities') return route.fulfill({ json: {
      content: ['active', 'other', 'inactive'].map(id => ({ id, name: `${id} facility`, address: '1 Test Road', area: 'Bangkok', timezone: 'Asia/Bangkok', createdAt: '2026-12-01T00:00:00Z', canEdit: state.canEdit, status: id === 'inactive' ? 'INACTIVE' : 'ACTIVE' })),
      page: { number: 0, size: 8, totalElements: 3, totalPages: 1 },
    } })
    const match = url.pathname.match(/^\/api\/v1\/facility\/([^/]+)\/hours$/)
    if (match) {
      const id = match[1]
      if (request.method() === 'GET') {
        if (state.readGate) await state.readGate
        if (state.readError) return route.fulfill({ status: state.readError, json: {} })
        return route.fulfill({ json: state.malformedRead ? [] : state.weeks[id] }).catch(() => {})
      }
      expect(request.method()).toBe('PUT')
      expect(request.headers().authorization).toBe(`Bearer ${token}`)
      const body = request.postDataJSON() as { dayOfWeek: number; opensAt: string; closesAt: string }[]
      state.writes.push({ id, body })
      if (state.writeGate) await state.writeGate
      if (state.putError) return route.fulfill({ status: state.putError, json: {} })
      state.weeks[id] = closedWeek().map(day => {
        const saved = body.find(input => input.dayOfWeek === day.dayOfWeek)
        return saved ? { ...saved, open: true } : day
      })
      if (state.network) return route.abort('failed')
      return route.fulfill({ json: state.malformedSave ? [] : state.weeks[id] })
    }
    return route.fulfill({ status: 404, json: {} })
  })
  return state
}

async function open(page: Page, id = 'active') {
  await page.goto('/owner/facilities')
  await page.getByRole('button', { name: `Opening hours at ${id} facility`, exact: true }).click()
  await expect(page.getByRole('dialog', { name: 'Opening hours' })).toBeVisible()
}
const opens = (page: Page, day = 'Monday') => page.getByRole('textbox', { name: `Opens ${day}`, exact: true })
const closes = (page: Page, day = 'Monday') => page.getByRole('textbox', { name: `Closes ${day}`, exact: true })
const save = (page: Page) => page.getByRole('button', { name: 'Save weekly hours', exact: true })

for (const mobile of [false, true]) test(`read and replace precise local hours ${mobile ? 'mobile' : 'desktop'}`, async ({ page }, testInfo) => {
  if (mobile) await page.setViewportSize({ width: 390, height: 844 })
  const state = await backend(page)
  await open(page)
  await expect(opens(page)).toHaveValue('08:00:00.123456')
  await expect(page.getByText('All times are local to Asia/Bangkok.')).toBeVisible()
  await expect(save(page)).toBeDisabled()
  await page.getByRole('checkbox', { name: 'Tuesday open', exact: true }).check()
  await opens(page, 'Tuesday').fill('09:00')
  await closes(page, 'Tuesday').fill('18:00')
  const reads = state.requests.filter(item => item.startsWith('GET')).length
  await save(page).click()
  await expect(page.getByRole('status')).toContainText('have been saved')
  expect(state.writes).toEqual([{ id: 'active', body: [
    { dayOfWeek: 1, opensAt: '08:00:00.123456', closesAt: '20:00' },
    { dayOfWeek: 2, opensAt: '09:00', closesAt: '18:00' },
  ] }])
  expect(state.requests.filter(item => item.startsWith('GET')).length).toBe(reads)
  await expect(save(page)).toBeDisabled()
  const dialog = page.getByRole('dialog')
  expect(await dialog.evaluate(node => node.scrollWidth <= node.clientWidth)).toBe(true)
  await page.screenshot({ path: testInfo.outputPath('weekly-hours.png'), fullPage: true })
  await page.getByRole('button', { name: 'Close', exact: true }).click()
  await expect(page.getByRole('button', { name: 'Opening hours at active facility', exact: true })).toBeFocused()
})

test('new all-closed facility can receive its initial schedule', async ({ page }) => {
  const state = await backend(page)
  await open(page, 'other')
  await expect(page.getByText('0 of 7 days open')).toBeVisible()
  await page.getByRole('checkbox', { name: 'Sunday open' }).check()
  await opens(page, 'Sunday').fill('10:00')
  await closes(page, 'Sunday').fill('16:00')
  await save(page).click()
  await expect(page.getByRole('status')).toContainText('have been saved')
  expect(state.writes[0]).toEqual({ id: 'other', body: [{ dayOfWeek: 7, opensAt: '10:00', closesAt: '16:00' }] })
})

test('closing every day requires confirmation and sends an empty replacement', async ({ page }) => {
  const state = await backend(page)
  await open(page)
  await expect(opens(page)).toBeVisible()
  await page.getByRole('checkbox', { name: 'Monday open' }).uncheck()
  await expect(save(page)).toBeDisabled()
  await page.getByRole('checkbox', { name: 'I confirm this facility will be closed every day.' }).check()
  await save(page).click()
  await expect(page.getByRole('status')).toContainText('have been saved')
  expect(state.writes[0].body).toEqual([])
})

test('validation blocks missing, overnight and overly precise times without losing drafts', async ({ page }) => {
  const state = await backend(page)
  await open(page)
  for (const value of ['', '21:00', '08:00:00.1234567', '24:00', '08:00Z']) {
    await opens(page).fill(value)
    await save(page).click()
    await expect(page.getByRole('alert')).toContainText('highlighted days')
    await expect(opens(page)).toHaveValue(value)
  }
  expect(state.writes).toHaveLength(0)
})

test('dirty close and reload require confirmation; keeping edits preserves focusable form', async ({ page }) => {
  const state = await backend(page)
  await open(page)
  await opens(page).fill('09:00')
  await page.keyboard.press('Escape')
  await expect(page.getByText('Discard your unsaved changes and close?')).toBeVisible()
  await expect(page.getByRole('button', { name: 'Keep editing' })).toBeFocused()
  await page.getByRole('button', { name: 'Keep editing' }).click()
  await expect(opens(page)).toHaveValue('09:00')
  await page.getByRole('button', { name: 'Reload hours', exact: true }).click()
  await page.getByRole('button', { name: 'Discard and reload' }).click()
  await expect(opens(page)).toHaveValue('08:00:00.123456')
  expect(state.writes).toHaveLength(0)
  await opens(page).fill('09:00')
  await page.getByRole('button', { name: 'Close', exact: true }).click()
  await page.getByRole('button', { name: 'Discard and close' }).click()
  await expect(page.getByRole('dialog')).toHaveCount(0)
})

for (const status of [400, 409]) test(`save ${status} keeps draft for correction`, async ({ page }) => {
  const state = await backend(page)
  state.putError = status
  await open(page)
  await opens(page).fill('09:00')
  await save(page).click()
  await expect(page.getByRole('alert')).toContainText(status === 409 ? 'confirmed booking' : 'schedule was rejected')
  await expect(opens(page)).toHaveValue('09:00')
  await expect(save(page)).toBeEnabled()
  expect(state.writes).toHaveLength(1)
})

for (const status of [403, 404]) test(`save ${status} blocks further writes`, async ({ page }) => {
  const state = await backend(page)
  state.putError = status
  await open(page)
  await opens(page).fill('09:00')
  await save(page).click()
  await expect(page.getByRole('alert')).toContainText(status === 403 ? 'permission' : 'no longer available')
  await expect(save(page)).toBeDisabled()
  await expect(opens(page)).toHaveValue('09:00')
  expect(state.writes).toHaveLength(1)
  await page.getByRole('button', { name: 'Reload hours', exact: true }).click()
  await page.getByRole('button', { name: 'Discard and reload' }).click()
  await expect(opens(page)).toHaveValue('08:00:00.123456')
  // A public read cannot restore ownership after a rejected mutation.
  await expect(opens(page)).toBeDisabled()
})

for (const failure of ['network', 'server']) test(`uncertain ${failure} write requires read and never automatically replays`, async ({ page }) => {
  const state = await backend(page)
  if (failure === 'network') state.network = true
  else state.putError = 500
  await open(page)
  await opens(page).fill('09:00')
  await save(page).click()
  await expect(page.getByRole('alert')).toContainText('could not confirm')
  await expect(save(page)).toBeDisabled()
  state.network = false; state.putError = 0
  await page.getByRole('button', { name: 'Reload hours', exact: true }).click()
  await page.getByRole('button', { name: 'Discard and reload' }).click()
  await expect(opens(page)).toHaveValue(failure === 'network' ? '09:00' : '08:00:00.123456')
  expect(state.writes).toHaveLength(1)
  await expect(save(page)).toBeDisabled()
})

test('successful save with malformed response reports saved and requires reload', async ({ page }) => {
  const state = await backend(page)
  state.malformedSave = true
  await open(page)
  await opens(page).fill('09:00')
  await save(page).click()
  await expect(page.getByRole('status')).toContainText('Your hours were saved')
  await expect(save(page)).toBeDisabled()
  await expect(page.getByRole('alert')).toHaveCount(0)
  expect(state.writes).toHaveLength(1)
  await page.getByRole('button', { name: 'Reload hours', exact: true }).click()
  await expect(opens(page)).toHaveValue('09:00')
  await expect(save(page)).toBeDisabled()
  expect(state.writes).toHaveLength(1)
})

for (const failure of ['server', 'malformed', 'missing']) test(`read ${failure} never becomes a blank editable week`, async ({ page }) => {
  const state = await backend(page)
  if (failure === 'malformed') state.malformedRead = true
  else state.readError = failure === 'missing' ? 404 : 500
  await open(page)
  await expect(page.getByRole('alert')).toContainText(failure === 'missing' ? 'unavailable' : 'Unable to load')
  await expect(save(page)).toHaveCount(0)
  state.malformedRead = false; state.readError = 0
  await page.getByRole('button', { name: 'Reload hours', exact: true }).click()
  await expect(opens(page)).toHaveValue('08:00:00.123456')
  expect(state.writes).toHaveLength(0)
})

test('pending save blocks duplicate submission, edits, reload and Escape', async ({ page }) => {
  const state = await backend(page)
  let release!: () => void
  state.writeGate = new Promise<void>(resolve => { release = resolve })
  await open(page)
  await opens(page).fill('09:00')
  await save(page).click()
  await expect(page.getByRole('button', { name: 'Saving…' })).toBeDisabled()
  await expect(opens(page)).toBeDisabled()
  await expect(page.getByRole('button', { name: 'Reload hours', exact: true })).toBeDisabled()
  await expect(page.getByRole('button', { name: 'Close', exact: true })).toBeDisabled()
  await page.keyboard.press('Escape')
  await expect(page.getByRole('dialog')).toBeVisible()
  await page.locator('#hours-form').evaluate(form => (form as HTMLFormElement).requestSubmit())
  expect(state.writes).toHaveLength(1)
  release()
  await expect(page.getByRole('status')).toContainText('have been saved')
})

test('inactive facilities explain the read limitation without reading or writing', async ({ page }) => {
  const state = await backend(page)
  await open(page, 'inactive')
  await expect(page.getByText(/saved hours cannot currently be loaded/)).toBeVisible()
  await expect(page.getByRole('checkbox')).toHaveCount(0)
  expect(state.requests.filter(item => item.endsWith('/hours'))).toHaveLength(0)
  expect(state.writes).toHaveLength(0)
})

test('canEdit hides hours actions', async ({ page }) => {
  const state = await backend(page)
  state.canEdit = false
  await page.goto('/owner/facilities')
  await expect(page.getByRole('heading', { name: 'My facilities' })).toBeVisible()
  await expect(page.getByRole('button', { name: /Opening hours at/ })).toHaveCount(0)
})

test('closing during loading ignores the old request when another facility is opened', async ({ page }) => {
  const state = await backend(page)
  let release!: () => void
  state.readGate = new Promise<void>(resolve => { release = resolve })
  await open(page)
  await expect(page.getByRole('status')).toContainText('Loading')
  await page.getByRole('button', { name: 'Close', exact: true }).click()
  state.readGate = null
  await page.getByRole('button', { name: 'Opening hours at other facility', exact: true }).click()
  await expect(page.getByText('0 of 7 days open')).toBeVisible()
  release()
  await expect(page.getByRole('checkbox', { name: 'Monday open' })).not.toBeChecked()
})
