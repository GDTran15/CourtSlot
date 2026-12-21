import { Link } from 'react-router'
import { priceLabel } from '../../api/public'
import type { PublicCourt } from '../../api/public'

export default function CourtCard({ court, facilityId }: { court: PublicCourt; facilityId: string }) {
  return <article className="public-court-card">
    <div className="public-court-number" aria-label={`Court number ${court.number}`}>#{court.number}</div>
    <div className="public-court-copy"><h3>{court.name}</h3><p>Hourly rate <strong>{priceLabel(court.price)}</strong></p></div>
    <Link className="public-button public-button-outline" to={`/facilities/${encodeURIComponent(facilityId)}/courts/${encodeURIComponent(court.id)}`}
      aria-label={`View ${court.name}`}>View court <span aria-hidden="true">↗</span></Link>
  </article>
}
