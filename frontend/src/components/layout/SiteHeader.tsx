import { Link } from 'react-router'

import { useState } from 'react'
import { auth } from '../../api/auth'
import { useSession } from '../auth/useSession'

export default function SiteHeader() {
  const { user } = useSession()
  const [error, setError] = useState('')
  const [signingOut, setSigningOut] = useState(false)
  async function signOut() {
    setSigningOut(true)
    setError('')
    try { await auth.logout() }
    catch (error) { setError(error instanceof Error ? error.message : 'Unable to sign out.') }
    finally { setSigningOut(false) }
  }
  return (
    <header className="site-header">
      <a className="skip-link" href="#main-content">Skip to main content</a>
      <div className="container header-inner">
        <Link className="brand" to="/" aria-label="CourtSlot — Home"><span className="brand-mark" aria-hidden="true">C.</span>CourtSlot</Link>
        <nav className="main-nav" aria-label="Main navigation"><Link to="/facilities">Browse facilities</Link><Link to="/#pickleball">Why CourtSlot</Link><Link to="/#join">Get started</Link></nav>
        <nav className="auth-nav" aria-label="Account">{user ? <>{user.isOwner && <Link className="button" to="/owner">Owner workspace <span aria-hidden="true">↗</span></Link>}<button className="site-signout" onClick={signOut} disabled={signingOut}>{signingOut ? 'Signing out…' : 'Sign out'}</button></> : <><Link to="/login">Sign in</Link><Link className="button" to="/signup">Sign up <span aria-hidden="true">↗</span></Link></>}</nav>
      </div>
      {error && <p className="container" role="alert">{error}</p>}
    </header>
  )
}

