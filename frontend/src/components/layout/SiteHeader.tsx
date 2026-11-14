import { Link } from 'react-router'

export default function SiteHeader() {
  return (
    <header className="site-header">
      <a className="skip-link" href="#main-content">Skip to main content</a>
      <div className="container header-inner">
        <Link className="brand" to="/" aria-label="CourtSlot — Home"><span className="brand-mark" aria-hidden="true">C.</span>CourtSlot</Link>
        <nav className="main-nav" aria-label="Main navigation"><a href="#pickleball">Why CourtSlot</a><a href="#join">Get started</a></nav>
        <nav className="auth-nav" aria-label="Account"><Link to="/login">Sign in</Link><Link className="button" to="/signup">Sign up <span aria-hidden="true">↗</span></Link></nav>
      </div>
    </header>
  )
}

