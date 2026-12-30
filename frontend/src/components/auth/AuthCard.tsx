import { useState } from 'react'
import { Link, Navigate, useLocation, useNavigate } from 'react-router'
import type { FormEvent } from 'react'
import { register } from '../../api/register'
import { auth } from '../../api/auth'
import { useSession } from './useSession'
import './AuthCard.css'

type AuthCardProps = { mode: 'signin' | 'signup' }

export default function AuthCard({ mode }: AuthCardProps) {
  const [notice, setNotice] = useState('')
  const [isSubmitting, setIsSubmitting] = useState(false)
  const isSignUp = mode === 'signup'
  const session = useSession()
  const navigate = useNavigate()
  const { state } = useLocation()
  const review = state?.review?.draft?.items?.length ? state.review : undefined

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (isSubmitting) return
    const form = event.currentTarget
    const data = new FormData(form)
    setNotice('')
    setIsSubmitting(true)
    try {
      const credentials = {
        email: String(data.get('email')).trim(),
        password: String(data.get('password')),
      }
      if (isSignUp) {
        await register(credentials)
        form.reset()
        setNotice('Account created successfully. Your account is ready for sign-in.')
      } else {
        const user = await auth.login(credentials)
        navigate(user?.isOwner ? '/owner' : review ? '/booking' : '/', { replace: true, state: review })
      }
    } catch (error) {
      setNotice(error instanceof Error ? error.message : 'Unable to create your account. Please try again.')
    } finally {
      setIsSubmitting(false)
    }
  }

  if (session.user) return <Navigate to={session.user.isOwner ? '/owner' : review ? '/booking' : '/'} state={review} replace />

  return (
    <main className="auth-page">
      <Link className="auth-brand" to="/" aria-label="CourtSlot home">CourtSlot<span>.</span></Link>
      <section className="auth-card" aria-labelledby="auth-title">
        <h1 id="auth-title">{isSignUp ? 'Sign Up' : 'Sign In'}</h1>
        <form onSubmit={handleSubmit} aria-busy={isSubmitting}>
          <label className="auth-field">
            <span className="auth-sr-only">Email</span>
            <input type="email" name="email" placeholder="Email" autoComplete="email" disabled={isSubmitting} required />
          </label>
          <label className="auth-field">
            <span className="auth-sr-only">Password</span>
            <input type="password" name="password" placeholder="Password" autoComplete={isSignUp ? 'new-password' : 'current-password'} minLength={isSignUp ? 6 : undefined} disabled={isSubmitting} required />
          </label>
          <button className="auth-submit" type="submit" disabled={isSubmitting}>{isSubmitting ? (isSignUp ? 'Creating account…' : 'Signing in…') : isSignUp ? 'Create Account' : 'Sign In'}</button>
        </form>
        <div className="auth-divider"><span>or</span></div>
        <button className="auth-google" type="button" disabled={isSubmitting} onClick={() => setNotice('Google sign-in is not connected yet.')}>
          <svg aria-hidden="true" viewBox="0 0 24 24" width="18" height="18">
            <path fill="#4285F4" d="M21.6 12.23c0-.71-.06-1.39-.18-2.05H12v3.88h5.38a4.6 4.6 0 0 1-2 3.02v2.51h3.24c1.89-1.74 2.98-4.3 2.98-7.36Z" />
            <path fill="#34A853" d="M12 22c2.7 0 4.96-.9 6.62-2.41l-3.24-2.51c-.9.6-2.04.96-3.38.96-2.6 0-4.81-1.76-5.6-4.12H3.06v2.59A10 10 0 0 0 12 22Z" />
            <path fill="#FBBC05" d="M6.4 13.92a6 6 0 0 1 0-3.84V7.49H3.06a10 10 0 0 0 0 9.02l3.34-2.59Z" />
            <path fill="#EA4335" d="M12 5.96c1.47 0 2.79.5 3.83 1.5l2.87-2.87A9.6 9.6 0 0 0 12 2a10 10 0 0 0-8.94 5.49l3.34 2.59C7.19 7.72 9.4 5.96 12 5.96Z" />
          </svg>
          Continue with Google
        </button>
        {(notice || session.error) && <p className="auth-notice" role="status">{notice || session.error}</p>}
      </section>
      <p className="auth-switch">
        {isSignUp ? 'Already have an account? ' : 'New to CourtSlot? '}
        <Link state={state} to={isSignUp ? '/login' : '/signup'}>{isSignUp ? 'Sign In' : 'Sign Up'}</Link>
      </p>
      <Link className="auth-back" to="/">← Back to home</Link>
    </main>
  )
}
