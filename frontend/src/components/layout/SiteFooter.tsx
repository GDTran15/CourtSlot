import { Link } from 'react-router'

const currentYear = new Date().getFullYear()

export default function SiteFooter() {
  return <footer className="site-footer container"><Link className="brand" to="/">CourtSlot.</Link><p>Your next pickleball game starts here.</p><small>© {currentYear} CourtSlot</small></footer>
}


