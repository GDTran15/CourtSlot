import { useCallback } from 'react'
import { Link, useParams } from 'react-router'
import { getPublicFacility, getPublicCourt, listPublicCourts, priceLabel } from '../api/public'
import type { PublicFacility } from '../api/public'
import { usePublicResource } from '../components/public/usePublicResource'
import { Loading, ReadError } from '../components/public/ReadState'
import PublicHours from '../components/public/PublicHours'
import CourtCard from '../components/court/CourtCard'
import Availability from '../components/availability/Availability'

function CourtDetail({ courtId }: { courtId: string }) {
  const load = useCallback((signal: AbortSignal) => getPublicCourt(courtId, signal), [courtId])
  const { data, loading, error, reload } = usePublicResource(`court-${courtId}`, load)
  if (loading) return <Loading>Loading court details…</Loading>
  if (error) return <ReadError error={error} resource="court" onRetry={reload} />
  if (!data) return null
  return <article className="public-court-detail" aria-labelledby="court-detail-title">
    <span className="public-area">Court #{data.number}</span>
    <h2 id="court-detail-title">{data.name}</h2>
    <dl className="public-rate"><dt>Hourly rate</dt><dd>{priceLabel(data.price)}<span>per hour</span></dd></dl>
    <p className="public-rate-note">Currency is not specified for this rate.</p>
    <div className="public-booking-note"><strong>Get to know your court</strong><p>Check the facility's weekly opening hours before planning your visit. Online reservations are not available yet.</p></div>
  </article>
}

function Courts({ facilityId, courtId }: { facilityId: string; courtId?: string }) {
  const load = useCallback((signal: AbortSignal) => listPublicCourts(facilityId, signal), [facilityId])
  const { data, loading, error, reload } = usePublicResource(`courts-${facilityId}`, load)
  return <section aria-labelledby="public-courts-title" aria-busy={loading}>
    <div className="public-section-heading public-courts-heading"><h2 id="public-courts-title">{courtId ? 'Court details' : 'Explore the courts'}</h2>
      {courtId ? <Link className="public-inline-link" to={`/facilities/${encodeURIComponent(facilityId)}`}>All courts at this facility</Link>
        : data && <span>{data.length} {data.length === 1 ? 'court' : 'courts'}</span>}
    </div>
    {loading && <Loading>Loading courts…</Loading>}
    {error && <ReadError error={error} resource="courts" onRetry={reload} />}
    {data && (courtId ? (data.some(court => court.id === courtId)
      ? <CourtDetail key={courtId} courtId={courtId} />
      : <div className="public-state public-empty"><h3>Court unavailable</h3><p role="alert">This court is not available at this facility.</p>
        <button className="public-button public-button-outline" onClick={reload}>Refresh courts</button></div>)
      : data.length === 0 ? <div className="public-state public-empty"><h3>No courts to show yet</h3><p>Check back for courts at this facility.</p>
        <button className="public-button public-button-outline" onClick={reload}>Refresh courts</button></div>
        : <div className="public-courts-list">{data.map(court => <CourtCard key={court.id} court={court} facilityId={facilityId} />)}
          <p className="public-rate-note">Rates are per hour. Currency is not specified.</p>
          <p className="public-booking-note">Explore court details and opening hours. Online reservations are not available yet.</p>
        </div>)}
  </section>
}

function FacilityContent({ facility, courtId }: { facility: PublicFacility; courtId?: string }) {
  return <>
    <header className="public-facility-heading"><p className="public-eyebrow">{facility.area}</p><h1>{facility.name}</h1>
      <p className="public-facility-address">{facility.address}</p>
      <p className="public-facility-zone">Facility timezone <strong>{facility.timezone}</strong></p>
    </header>
    {!courtId && <Availability facilityId={facility.id} timezone={facility.timezone} />}
    <div className="public-detail-grid"><Courts facilityId={facility.id} courtId={courtId} /><PublicHours facilityId={facility.id} timezone={facility.timezone} /></div>
  </>
}

export default function PublicFacilityPage() {
  const { facilityId = '', courtId } = useParams()
  const load = useCallback((signal: AbortSignal) => getPublicFacility(facilityId, signal), [facilityId])
  const { data, loading, error, reload } = usePublicResource(`facility-${facilityId}`, load)
  return <div className="container public-facility-page">
    <nav className="public-breadcrumb" aria-label="Breadcrumb"><Link to="/facilities">All facilities</Link><span aria-hidden="true">/</span>
      {courtId ? <><Link to={`/facilities/${encodeURIComponent(facilityId)}`}>{data?.name ?? 'Facility'}</Link><span aria-hidden="true">/</span><span aria-current="page">Court details</span></>
        : <span aria-current="page">Facility details</span>}
    </nav>
    {loading && <><h1 className="public-loading-title">Facility details</h1><Loading>Loading facility…</Loading></>}
    {error && <><h1 className="public-loading-title">Facility unavailable</h1><ReadError error={error} resource="facility" onRetry={reload} /></>}
    {data && <FacilityContent key={data.id} facility={data} courtId={courtId} />}
  </div>
}
