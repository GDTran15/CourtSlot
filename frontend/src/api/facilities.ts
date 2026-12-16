import { auth } from './auth.ts'

// Matches the backend FacilityResponse DTO: these types describe JSON, not UI state.
export type FacilityStatus = 'ACTIVE' | 'INACTIVE'
export type Facility = {
  id: string
  name: string
  address: string
  area: string
  timezone: string
  createdAt: string
  canEdit: boolean
  status: FacilityStatus
}
export type FacilityPage = {
  content: Facility[]
  page: { number: number; size: number; totalElements: number; totalPages: number }
}
export type FacilityInput = { name: string; address: string; area: string; timezone: string }
export type FacilityPatch = Partial<FacilityInput>
const editableFields = ['name', 'address', 'area', 'timezone'] as const
type Request = (url: string, options?: RequestInit) => Promise<Response>

export async function listFacilities(page = 0, signal?: AbortSignal, request: Request = auth.request): Promise<FacilityPage> {
  const response = await request(`/api/v1/facility?page=${page}&size=8&sort=createdAt,desc&sort=id,desc`, { signal })
  return response.json()
}

export async function createFacility(input: FacilityInput, request: Request = auth.request): Promise<void> {
  // The create endpoint returns 201 with no response body.
  await request('/api/v1/facility', { method: 'POST', body: JSON.stringify(input) })
}

export async function listOwnerFacilities(page = 0, signal?: AbortSignal, request: Request = auth.request): Promise<FacilityPage> {
  const response = await request(`/api/v1/facility/owner/facilities?page=${page}&size=8&sort=createdAt,desc&sort=id,desc`, { signal })
  return response.json()
}

export function getFacilityChanges(original: FacilityInput, values: FacilityInput): FacilityPatch {
  const changes: FacilityPatch = {}
  for (const field of editableFields) {
    // Do not normalize an untouched server value as a side effect of editing another field.
    if (values[field] !== original[field] && values[field].trim() !== original[field]) {
      changes[field] = values[field].trim()
    }
  }
  return changes
}

export async function updateFacility(id: string, changes: FacilityPatch, request: Request = auth.request): Promise<Facility> {
  // Explicitly allowlist the payload, even if a caller passes a larger response object.
  const body: FacilityPatch = {}
  for (const field of editableFields) {
    if (changes[field] !== undefined) body[field] = changes[field]
  }
  const response = await request(`/api/v1/facility/${encodeURIComponent(id)}`, {
    method: 'PATCH', body: JSON.stringify(body),
  })
  return response.json()
}

export async function changeFacilityStatus(id: string, status: FacilityStatus, request: Request = auth.request): Promise<void> {
  // The backend returns 204 with no JSON body. The page reloads the authoritative list.
  await request(`/api/v1/facility/${encodeURIComponent(id)}/status`, {
    method: 'PATCH', body: JSON.stringify({ status }),
  })
}
