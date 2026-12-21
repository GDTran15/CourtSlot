import { useCallback, useEffect } from 'react'
import { Link, useSearchParams } from 'react-router'
import { browseFacilities, directoryPage } from '../api/public'
import { usePublicResource } from '../components/public/usePublicResource'
import { Loading, ReadError } from '../components/public/ReadState'

export default function PublicFacilitiesPage() {
  const [params, setParams] = useSearchParams()
  const rawPage = params.get('page')
  const page = directoryPage(rawPage)
  const load = useCallback((signal: AbortSignal) => browseFacilities(page, signal), [page])
  const { data, loading, error, reload } = usePublicResource(`facilities-${page}`, load)
  useEffect(() => {
    if (rawPage !== null && rawPage !== String(page)) setParams(page ? { page: String(page) } : {}, { replace: true })
  }, [rawPage, page, setParams])

  return <div className="container public-directory">
    <section className="public-hero" aria-labelledby="browse-title">
      <div><p className="public-eyebrow">PLACES TO PLAY</p><h1 id="browse-title">Find your<br /><span>next court.</span></h1>
        <p>Explore facilities, see their courts, and plan your visit around their opening hours.</p>
        <span className="public-guest-note">Everyone is welcome to browse. No account needed.</span>
      </div>
      <div className="public-court-art" aria-hidden="true"><div className="public-court-lines" /><span className="public-ball" /><span className="public-art-caption">MORE PLACES. MORE PLAY.</span></div>
    </section>
    <section aria-labelledby="directory-title" aria-busy={loading}>
      <div className="public-section-heading"><div><p className="public-eyebrow">EXPLORE COURTSLOT</p><h2 id="directory-title">Facilities to discover</h2></div>
        {data && <p>{data.page.totalElements} {data.page.totalElements === 1 ? 'facility' : 'facilities'} · Newest first</p>}
      </div>
      {loading && <Loading>Loading facilities…</Loading>}
      {error && <ReadError error={error} resource="facilities" onRetry={reload} />}
      {data && (data.content.length === 0 ? <div className="public-state public-empty">
        <h3>{page > 0 ? 'No facilities on this page' : 'More places to play, soon'}</h3>
        <p>{page > 0 ? 'Return to the first page to browse the current facilities.' : 'There are no public facilities to show right now. Please check again later.'}</p>
        {page > 0 ? <Link className="public-button" to="/facilities">Back to first page</Link>
          : <button className="public-button public-button-outline" onClick={reload}>Refresh facilities</button>}
      </div> : <>
        <div className="public-facility-grid">
          {data.content.map(facility => <article className="public-facility-card" key={facility.id}>
            <div className="public-card-top"><span className="public-area">{facility.area}</span><span aria-hidden="true">↗</span></div>
            <h3><Link to={`/facilities/${encodeURIComponent(facility.id)}`}>{facility.name}</Link></h3>
            <p className="public-address">{facility.address}</p>
            <p className="public-timezone"><span>Local timezone</span>{facility.timezone}</p>
            <Link className="public-card-link" to={`/facilities/${encodeURIComponent(facility.id)}`} aria-label={`View courts and hours at ${facility.name}`}>
              View courts &amp; hours <span aria-hidden="true">→</span></Link>
          </article>)}
        </div>
        <div className="public-pagination">
          <p>Showing {data.page.number * data.page.size + 1}–{data.page.number * data.page.size + data.content.length} of {data.page.totalElements}</p>
          <nav aria-label="Browse facility pages">
            <button className="public-button public-button-outline" disabled={page === 0} onClick={() => setParams(page === 1 ? {} : { page: String(page - 1) })}>Previous</button>
            <span>Page {page + 1} of {data.page.totalPages}</span>
            <button className="public-button public-button-outline" disabled={page + 1 >= data.page.totalPages} onClick={() => setParams({ page: String(page + 1) })}>Next</button>
          </nav>
        </div>
      </>)}
    </section>
  </div>
}
