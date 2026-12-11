import { ApiError, requireSuccess, send } from './http.ts'

export type User = { email: string; createdAt: string; isOwner: boolean }
export type Session = { status: 'loading' | 'authenticated' | 'anonymous'; user: User | null; error: string | null }
export type Credentials = { email: string; password: string }

// JWT claims are used for navigation only. The backend authorizes every protected request.
function ownerClaim(token: string): boolean {
  try {
    const payload = token.split('.')[1].replace(/-/g, '+').replace(/_/g, '/')
    const claims = JSON.parse(atob(payload))
    return Array.isArray(claims.roles) && claims.roles.includes('ROLE_OWNER')
  } catch {
    throw new ApiError('The server returned an invalid session. Please sign in again.', 401)
  }
}

export function createAuthClient(fetcher: typeof fetch = (...args) => fetch(...args)) {
  let snapshot: Session = { status: 'loading', user: null, error: null }
  let accessToken: string | null = null
  let version = 0
  let loggingOut = false
  let refreshing: Promise<string | null> | null = null
  let initializing: Promise<void> | null = null
  const listeners = new Set<() => void>()

  function publish(next: Session) {
    snapshot = next
    listeners.forEach(listener => listener())
  }

  function clear(error: string | null = null) {
    accessToken = null
    publish({ status: 'anonymous', user: null, error })
  }

  async function acceptToken(token: string, requestVersion: number, expectedEmail?: string): Promise<string | null> {
    if (version !== requestVersion) return null
    const isOwner = ownerClaim(token)
    const response = await requireSuccess(await send('/api/v1/auth/me', {
      headers: { Authorization: `Bearer ${token}` },
    }, fetcher))
    const profile = await response.json() as { email: string; createdAt: string }
    if (version !== requestVersion) return null
    if (expectedEmail && profile.email !== expectedEmail) {
      throw new ApiError('Your account has changed. Please sign in again.', 401)
    }
    accessToken = token
    publish({ status: 'authenticated', user: { ...profile, isOwner }, error: null })
    return token
  }

  function refresh(): Promise<string | null> {
    if (loggingOut) return Promise.resolve(null)
    if (refreshing) return refreshing
    const requestVersion = version
    const expectedEmail = snapshot.user?.email
    const job = (async () => {
      try {
        const response = await requireSuccess(await send('/api/v1/auth/refresh', { method: 'POST' }, fetcher))
        const body = await response.json() as { token: string }
        return await acceptToken(body.token, requestVersion, expectedEmail)
      } catch (error) {
        if (version === requestVersion && error instanceof ApiError && error.status === 401) {
          clear('Your session has expired. Please sign in again.')
          return null
        }
        throw error
      }
    })()
    refreshing = job
    void job.finally(() => { if (refreshing === job) refreshing = null }).catch(() => {})
    return job
  }

  async function initialize() {
    if (loggingOut) return
    if (initializing) return initializing
    if (snapshot.status === 'authenticated') return
    publish({ status: 'loading', user: null, error: null })
    const requestVersion = version
    const job = (async () => {
      try {
        const token = await refresh()
        if (!token && requestVersion === version) clear()
      } catch (error) {
        if (requestVersion === version) clear(error instanceof Error ? error.message : 'Unable to restore your session.')
      }
    })()
    initializing = job
    try { await job } finally { if (initializing === job) initializing = null }
  }

  async function login(credentials: Credentials) {
    if (loggingOut) throw new ApiError('Please wait for sign out to finish.', 409)
    const requestVersion = ++version
    refreshing = null
    try {
      const response = await requireSuccess(await send('/api/v1/auth/sign-in', {
        method: 'POST', body: JSON.stringify(credentials),
      }, fetcher))
      const body = await response.json() as { token: string }
      await acceptToken(body.token, requestVersion)
      return snapshot.user
    } catch (error) {
      if (version === requestVersion) clear()
      throw error
    }
  }

  async function logout() {
    if (loggingOut) return
    loggingOut = true
    ++version
    refreshing = null
    // Do not send an expired access token: the refresh cookie identifies this session.
    try {
      await requireSuccess(await send('/api/v1/auth/logout', { method: 'POST' }, fetcher))
      ++version
      clear()
    } finally {
      loggingOut = false
    }
  }

  async function request(url: string, options: RequestInit = {}): Promise<Response> {
    if (loggingOut) throw new ApiError('Sign out is in progress.', 401)
    const requestVersion = version
    const usedToken = accessToken
    const withToken = (token: string | null) => {
      const headers = new Headers(options.headers)
      if (token) headers.set('Authorization', `Bearer ${token}`)
      return send(url, { ...options, headers }, fetcher)
    }
    let response = await withToken(usedToken)
    if (response.status === 401) {
      if (version !== requestVersion) throw new ApiError('Please sign in again.', 401)
      const token = accessToken && accessToken !== usedToken ? accessToken : await refresh()
      if (!token || version !== requestVersion) throw new ApiError('Your session has expired. Please sign in again.', 401)
      response = await withToken(token)
      if (response.status === 401 && version === requestVersion) clear('Your session has expired. Please sign in again.')
    }
    return requireSuccess(response)
  }

  return {
    getSnapshot: () => snapshot,
    subscribe: (listener: () => void) => { listeners.add(listener); return () => { listeners.delete(listener) } },
    initialize, login, logout, request,
  }
}

export const auth = createAuthClient()
