import { auth } from './auth.ts'

export type Facility = { id: string; name: string; address: string; area: string; createdAt: string }
export type FacilityPage = {
  content: Facility[]
  page: { number: number; size: number; totalElements: number; totalPages: number }
}
export type FacilityInput = { name: string; address: string; area: string; timezone: string }
type Request = (url: string, options?: RequestInit) => Promise<Response>

export async function listFacilities(page = 0, signal?: AbortSignal, request: Request = auth.request): Promise<FacilityPage> {
  const response = await request(`/api/v1/facility?page=${page}&size=8&sort=createdAt,desc&sort=id,desc`, { signal })
  return response.json()
}

export async function createFacility(input: FacilityInput, request: Request = auth.request): Promise<void> {
  // The create endpoint returns 201 with no response body.
  await request('/api/v1/facility', { method: 'POST', body: JSON.stringify(input) })
}
