import { useState } from 'react'
import { useSearchParams } from 'react-router'
import Icon from '../../components/owner/Icon'
import CreateFacilityDialog from '../../components/owner/CreateFacilityDialog'
import { useFacilityPage } from '../../components/owner/useFacilityPage'

export default function FacilitiesPage() {
  const [params, setParams] = useSearchParams()
  const [page, setPage] = useState(0)
  const [revision, setRevision] = useState(0)
  const [success, setSuccess] = useState('')
  const { data, loading, error, reload } = useFacilityPage(page, revision)
  const showCreate = params.get('create') === '1'

  function closeDialog() { setParams({}, { replace: true }) }
  function created(name: string) {
    closeDialog()
    setSuccess(`${name} has been added to the directory.`)
    setPage(0)
    setRevision(value => value + 1)
  }

  return <>
    <div className="owner-page-heading"><div><p className="owner-eyebrow">PLACES THAT BRING PEOPLE TOGETHER</p><h1>Facility management</h1><p>Add your venue and explore the CourtSlot community.</p></div><button className="owner-button" onClick={() => setParams({ create: '1' })}><Icon name="plus" size={18} />Add facility</button></div>
    {success && <div className="owner-success" role="status"><Icon name="check" /><span>{success}</span><button className="owner-icon-button" aria-label="Dismiss notification" onClick={() => setSuccess('')}><Icon name="close" size={17} /></button></div>}
    <section className="owner-panel" aria-labelledby="directory-title">
      <div className="owner-panel-heading"><div><div className="owner-directory-title"><h2 id="directory-title">Facility directory</h2>{data && !loading && !error && <span className="owner-count">{data.page.totalElements}</span>}</div><p>All facilities on CourtSlot, including those added by other owners.</p></div><span className="owner-sort">Newest first</span></div>
      {loading ? <div className="owner-state" role="status"><span className="owner-spinner" />Loading facilities…</div>
        : error ? <div className="owner-state"><p role="alert">{error}</p><button className="owner-button owner-button-outline" onClick={reload}>Try again</button></div>
        : !data?.content.length ? <div className="owner-state owner-empty"><span className="owner-empty-court" aria-hidden="true"><Icon name="facility" size={40} /></span><h3>{page > 0 ? 'No facilities on this page.' : 'The next great venue could be yours.'}</h3><p>{page > 0 ? 'Return to the first page to see the latest facilities.' : 'Add a facility to give your community a new place to play.'}</p>{page > 0 ? <button className="owner-button" onClick={() => setPage(0)}>Go to first page</button> : <button className="owner-button" onClick={() => setParams({ create: '1' })}><Icon name="plus" size={17} />Add your first facility</button>}</div>
        : <>
          <div className="owner-table-wrap"><table className="owner-table"><thead><tr><th scope="col">Facility</th><th scope="col">Area</th><th scope="col">Date added</th></tr></thead><tbody>{data.content.map((facility, index) => <tr key={facility.id}><td><div className="owner-facility-cell"><span className={`owner-venue-mark owner-venue-mark-${index % 3}`}><Icon name="facility" size={23} /></span><div><strong>{facility.name}</strong><span>{facility.address}</span></div></div></td><td><span className="owner-area"><Icon name="pin" size={15} />{facility.area}</span></td><td><time dateTime={facility.createdAt}>{new Date(facility.createdAt).toLocaleDateString('en-AU', { day: 'numeric', month: 'short', year: 'numeric' })}</time></td></tr>)}</tbody></table></div>
          <div className="owner-pagination"><p>Showing {data.page.number * data.page.size + 1}–{data.page.number * data.page.size + data.content.length} of {data.page.totalElements} facilities</p><nav aria-label="Facility pages"><button className="owner-page-button" onClick={() => setPage(value => value - 1)} disabled={page === 0}>← Previous</button><span>Page {data.page.number + 1} of {data.page.totalPages}</span><button className="owner-page-button" onClick={() => setPage(value => value + 1)} disabled={page + 1 >= data.page.totalPages}>Next →</button></nav></div>
        </>}
    </section>
    <p className="owner-directory-note"><Icon name="globe" size={16} />A growing directory. A connected community.</p>
    {showCreate && <CreateFacilityDialog onClose={closeDialog} onCreated={created} />}
  </>
}
