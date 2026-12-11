import { useState } from 'react'
import { Link, NavLink, Navigate, Outlet, useNavigate } from 'react-router'
import { auth } from '../../api/auth'
import { useSession } from '../auth/useSession'
import Icon from './Icon'
import './owner.css'

export default function OwnerLayout() {
  const session = useSession()
  const navigate = useNavigate()
  const [signingOut, setSigningOut] = useState(false)
  const [error, setError] = useState('')

  async function signOut() {
    setSigningOut(true)
    setError('')
    try { await auth.logout(); navigate('/login', { replace: true }) }
    catch (error) { setError(error instanceof Error ? error.message : 'Unable to sign out. Please try again.') }
    finally { setSigningOut(false) }
  }

  if (session.status === 'loading') return <main className="owner-loading" role="status"><span className="owner-spinner" />Opening your workspace…</main>
  if (!session.user) {
    if (session.error && !session.error.includes('expired')) return <main className="owner-loading"><p role="alert">{session.error}</p><button className="owner-button" onClick={() => void auth.initialize()}>Try again</button><Link to="/login">Go to sign in</Link></main>
    return <Navigate to="/login" replace />
  }
  if (!session.user.isOwner) return <main className="owner-loading"><span className="owner-symbol"><Icon name="facility" size={30} /></span><h1>Owner access required</h1><p>This workspace is for facility owners.</p><Link className="owner-button" to="/">Back to CourtSlot</Link><button className="owner-text-button" onClick={signOut} disabled={signingOut}>Sign in with another account</button>{error && <p role="alert">{error}</p>}</main>

  return <div className="owner-app">
    <a className="owner-skip" href="#owner-content">Skip to content</a>
    <header className="owner-header">
      <div className="owner-header-inner">
        <Link className="owner-brand" to="/owner" aria-label="CourtSlot owner home"><span className="owner-brand-mark">C.</span>CourtSlot<span className="owner-brand-divider" /><span className="owner-workspace-label">WORKSPACE</span></Link>
        <nav className="owner-nav" aria-label="Owner navigation">
          <NavLink to="/owner" end><Icon name="home" size={18} />Overview</NavLink>
          <NavLink to="/owner/facilities"><Icon name="facility" size={18} />Facilities</NavLink>
        </nav>
        <div className="owner-account"><span className="owner-avatar" aria-hidden="true">{session.user.email[0].toUpperCase()}</span><span className="owner-account-copy"><strong title={session.user.email}>{session.user.email}</strong><span>Facility owner</span></span><button className="owner-icon-button" onClick={signOut} disabled={signingOut} aria-label={signingOut ? 'Signing out' : 'Sign out'} title="Sign out"><Icon name="logout" /></button></div>
      </div>
    </header>
    <main className="owner-main" id="owner-content">
      {error && <div className="owner-alert" role="alert">{error}</div>}
      <Outlet />
    </main>
    <footer className="owner-footer"><Link to="/">CourtSlot <span>↗</span></Link><span>More places. More play.</span></footer>
  </div>
}
