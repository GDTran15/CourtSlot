import { auth } from './auth.ts'

export type SportType = 'BADMINTON' | 'PICKLEBALL'
export type CourtInput = {
  name: string
  number: number
  sportType: SportType
  pricePerHour: number
}

type Request = (url: string, options?: RequestInit) => Promise<Response>

export type OwnerCourt = CourtInput & { id: string; status: 'ACTIVE' | 'INACTIVE' }

export async function changeCourtStatus(id: string, status: OwnerCourt['status'], request: Request = auth.request): Promise<void> {
  await request(`/api/v1/court/${encodeURIComponent(id)}/status`, {
    method: 'PATCH', body: JSON.stringify({ status }),
  })
  // CourtResponse does not contain status; the owner list is refreshed after success.
}

export async function listOwnerCourts(facilityId: string, request: Request = auth.request): Promise<OwnerCourt[]> {
  const response = await request(`/api/v1/court/owner/facility/${encodeURIComponent(facilityId)}`)
  return response.json()
}

export async function updateCourt(id: string, input: CourtInput, request: Request = auth.request): Promise<void> {
  const { name, number, sportType, pricePerHour } = input
  await request(`/api/v1/court/${encodeURIComponent(id)}`, {
    method: 'PUT', body: JSON.stringify({ name, number, sportType, pricePerHour }),
  })
}

export async function createCourt(facilityId: string, input: CourtInput, request: Request = auth.request): Promise<void> {
  // Only request fields belong in the body; facility comes from the selected row.
  const { name, number, sportType, pricePerHour } = input
  await request(`/api/v1/court/facility/${encodeURIComponent(facilityId)}`, {
    method: 'POST', body: JSON.stringify({ name, number, sportType, pricePerHour }),
  })
  // Creation returns 201 with no body, so there is no response.json() here.
}
