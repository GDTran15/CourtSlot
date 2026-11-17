export async function register(credentials: { email: string; password: string }): Promise<void> {
  let response: Response
  try {
    response = await fetch('/api/v1/auth/sign-up', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(credentials),
    })
  } catch {
    throw new Error('Cannot reach the server. Please try again later.')
  }

  // Successful registration returns 204 with no body.
  if (response.ok) return

  const problem = await response.json().catch(() => null)
  const errors = problem?.error && typeof problem.error === 'object'
    ? Object.values(problem.error).filter((value): value is string => typeof value === 'string').join(' ')
    : ''
  const fallback = response.status === 403
    ? 'Registration was rejected (403). Please check the backend security configuration.'
    : `Unable to create your account (${response.status}). Please try again.`
  throw new Error(errors || (typeof problem?.detail === 'string' && problem.detail) || fallback)
}
