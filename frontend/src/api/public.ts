import { ApiError, requireSuccess, send } from './http.ts'
import { getFacilityHours } from './facilityHours.ts'

export type PublicFacility = { id: string; name: string; address: string; area: string; timezone: string; status: 'ACTIVE' }
export type PublicCourt = { id: string; name: string; number: number; price: number }
export type PublicFacilityPage = {
  content: PublicFacility[]
  page: { number: number; size: number; totalElements: number; totalPages: number }
}
type Request = (url: string, options?: RequestInit) => Promise<Response>

// No bearer token or refresh dependency: these resources are public even when session restoration fails.
export const publicRequest: Request = async (url, options) => requireSuccess(await send(url, options))

const malformed = () => new ApiError('The information returned by the server could not be displayed. Please try again.', 502)
function object(value: unknown): Record<string, unknown> {
  if (!value || typeof value !== 'object' || Array.isArray(value)) throw malformed()
  return value as Record<string, unknown>
}
function text(value: unknown): string {
  if (typeof value !== 'string' || !value.trim()) throw malformed()
  return value
}
function integer(value: unknown, minimum: number): number {
  if (typeof value !== 'number' || !Number.isSafeInteger(value) || value < minimum) throw malformed()
  return value
}
function facility(value: unknown): PublicFacility {
  const row = object(value)
  if (row.status !== 'ACTIVE') throw new ApiError('This facility is not available.', 404)
  return { id: text(row.id), name: text(row.name), address: text(row.address), area: text(row.area), timezone: text(row.timezone), status: 'ACTIVE' }
}
function court(value: unknown): PublicCourt {
  const row = object(value)
  if (typeof row.price !== 'number' || !Number.isFinite(row.price) || row.price < 0) throw malformed()
  return { id: text(row.id), name: text(row.name), number: integer(row.number, 1), price: row.price }
}
async function json(response: Response): Promise<unknown> {
  try { return await response.json() }
  catch { throw malformed() }
}

export function directoryPage(value: string | null): number {
  if (value === null || !/^\d+$/.test(value)) return 0
  const number = Number(value)
  // Backend Pageable uses an integer page index.
  return Number.isSafeInteger(number) && number <= 2147483647 ? number : 0
}

export async function browseFacilities(page = 0, signal?: AbortSignal, request: Request = publicRequest): Promise<PublicFacilityPage> {
  const row = object(await json(await request(`/api/v1/facility?page=${page}&size=8&sort=createdAt,desc&sort=id,desc`, { signal })))
  const pagination = object(row.page)
  if (!Array.isArray(row.content)) throw malformed()
  const content = row.content.map(facility)
  if (new Set(content.map(item => item.id)).size !== content.length) throw malformed()
  const result = { content, page: { number: integer(pagination.number, 0), size: integer(pagination.size, 1),
    totalElements: integer(pagination.totalElements, 0), totalPages: integer(pagination.totalPages, 0) } }
  if (result.page.number !== page || content.length > result.page.size || result.page.totalElements < content.length) throw malformed()
  return result
}

export async function getPublicFacility(id: string, signal?: AbortSignal, request: Request = publicRequest): Promise<PublicFacility> {
  const result = facility(await json(await request(`/api/v1/facility/${encodeURIComponent(id)}`, { signal })))
  if (result.id !== id) throw malformed()
  return result
}

export async function listPublicCourts(facilityId: string, signal?: AbortSignal, request: Request = publicRequest): Promise<PublicCourt[]> {
  const rows = await json(await request(`/api/v1/court/facility/${encodeURIComponent(facilityId)}`, { signal }))
  if (!Array.isArray(rows)) throw malformed()
  const courts = rows.map(court)
  if (new Set(courts.map(item => item.id)).size !== courts.length) throw malformed()
  return courts.sort((a, b) => a.number - b.number || a.id.localeCompare(b.id))
}

export async function getPublicCourt(id: string, signal?: AbortSignal, request: Request = publicRequest): Promise<PublicCourt> {
  const result = court(await json(await request(`/api/v1/court/${encodeURIComponent(id)}`, { signal })))
  if (result.id !== id) throw malformed()
  return result
}

export function getPublicHours(id: string, signal?: AbortSignal, request: Request = publicRequest) {
  return getFacilityHours(id, signal, request)
}

export const priceLabel = (price: number) => new Intl.NumberFormat('en', { minimumFractionDigits: 2, maximumFractionDigits: 2 }).format(price)
export const localTimeLabel = (time: string) => time.replace(/^(\d{2}:\d{2}):00$/, '$1')
