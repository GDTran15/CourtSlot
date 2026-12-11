export class ApiError extends Error {
  status: number
  fields: Record<string, string>

  constructor(message: string, status: number, fields: Record<string, string> = {}) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.fields = fields
  }
}

export async function send(url: string, options: RequestInit = {}, fetcher: typeof fetch = fetch): Promise<Response> {
  const headers = new Headers(options.headers)
  headers.set('Accept', 'application/json')
  if (options.body) headers.set('Content-Type', 'application/json')
  try {
    return await fetcher(url, { ...options, headers, credentials: 'include' })
  } catch (error) {
    if (options.signal?.aborted) throw error
    throw new ApiError('Cannot reach CourtSlot. Check your connection and try again.', 0)
  }
}

export async function requireSuccess(response: Response): Promise<Response> {
  if (response.ok) return response
  const problem = await response.json().catch(() => null)
  const fields: Record<string, string> = {}
  if (problem?.error && typeof problem.error === 'object') {
    for (const [key, value] of Object.entries(problem.error)) {
      if (typeof value === 'string') fields[key] = value
    }
  }
  const fallback = response.status === 401 ? 'Your session has expired. Please sign in again.'
    : response.status === 403 ? 'Your account does not have permission to do this.'
    : response.status === 409 ? 'A facility with this name and address already exists.'
    : 'Something went wrong. Please try again.'
  throw new ApiError(Object.keys(fields).length ? 'Please check the highlighted fields.'
    : typeof problem?.detail === 'string' ? problem.detail : fallback, response.status, fields)
}
