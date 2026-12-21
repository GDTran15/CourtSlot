import { useEffect, useRef, useState } from 'react'
import { useSearchParams } from 'react-router'
import Icon from '../../components/owner/Icon'
import FacilityFormDialog from '../../components/owner/FacilityFormDialog'
import FacilityStatusDialog from '../../components/owner/FacilityStatusDialog'
import CreateCourtDialog from '../../components/owner/CreateCourtDialog'
import ManageCourtsDialog from '../../components/owner/ManageCourtsDialog'
import FacilityHoursDialog from '../../components/owner/FacilityHoursDialog'
import type { Facility, FacilityStatus } from '../../api/facilities'
import FacilityList from '../../components/owner/FacilityList'
import { useFacilityPage } from '../../components/owner/useFacilityPage'

export default function FacilitiesPage() {
  const [params, setParams] = useSearchParams()
  const [page, setPage] = useState(0)
  const [revision, setRevision] = useState(0)
  const [success, setSuccess] = useState('')
  const [editing, setEditing] = useState<Facility | null>(null)
  const [changingStatus, setChangingStatus] = useState<Facility | null>(null)
  const [courtFacility, setCourtFacility] = useState<Facility | null>(null)
  const [managingCourts, setManagingCourts] = useState<Facility | null>(null)
  const [hoursFacility, setHoursFacility] = useState<Facility | null>(null)
  const heading = useRef<HTMLHeadingElement>(null)
  const { data, loading, error, reload } = useFacilityPage(page, revision)
  const showCreate = params.get('create') === '1'

  // Focus after React closes the dialog; an animation frame can run before that commit.
  useEffect(() => {
    if (success) heading.current?.focus()
  }, [success])

  function openCreateDialog() {
    setCourtFacility(null)
    setEditing(null)
    setChangingStatus(null)
    setSuccess('')
    setParams({ create: '1' })
  }
  function openEditDialog(facility: Facility) {
    if (!facility.canEdit) return
    setCourtFacility(null)
    setSuccess('')
    setChangingStatus(null)
    setEditing(facility)
  }
  function openStatusDialog(facility: Facility) {
    if (!facility.canEdit) return
    setCourtFacility(null)
    setSuccess('')
    setEditing(null)
    setParams({}, { replace: true })
    setChangingStatus(facility)
  }
  function closeDialog() {
    setHoursFacility(null)
    setManagingCourts(null)
    setCourtFacility(null)
    setEditing(null)
    setChangingStatus(null)
    setParams({}, { replace: true })
  }

  function saved(name: string) {
    setSuccess(editing ? `${name} has been updated.` : `${name} has been added to your facilities.`)
    if (!editing) setPage(0)
    closeDialog()
    setRevision(value => value + 1)
    // Refresh temporarily removes the row that opened the dialog; focus a stable heading.
    requestAnimationFrame(() => heading.current?.focus())
  }

  function openCourtDialog(facility: Facility) {
    if (!facility.canEdit) return
    closeDialog()
    setSuccess('')
    setCourtFacility(facility)
  }

  function courtCreated(name: string) {
    setSuccess(`${name} has been added to ${courtFacility?.name}.`)
    closeDialog()
    // Court creation does not change this facility list; no extra request is needed.
    requestAnimationFrame(() => heading.current?.focus())
  }

  function statusChanged(name: string, status: FacilityStatus) {
    setSuccess(`${name} has been ${status === 'ACTIVE' ? 'activated' : 'deactivated'}.`)
    closeDialog()
    setRevision(value => value + 1)
    requestAnimationFrame(() => heading.current?.focus())
  }

  function reloadFacilitiesFromDialog() {
    closeDialog()
    setSuccess('')
    reload()
    requestAnimationFrame(() => heading.current?.focus())
  }

  return (
    <>
      <div className="owner-page-heading">
        <div>
          <p className="owner-eyebrow">YOUR PLACES TO PLAY</p>
          <h1 ref={heading} tabIndex={-1}>My facilities</h1>
          <p>Your venues, all in one place. Keep track of active and inactive facilities.</p>
        </div>
        <button className="owner-button" onClick={openCreateDialog}>
          <Icon name="plus" size={18} />Add facility
        </button>
      </div>

      {success && (
        <div className="owner-success" role="status" aria-label="Facility notification">
          <Icon name="check" /><span>{success}</span>
          <button className="owner-icon-button" aria-label="Dismiss notification" onClick={() => setSuccess('')}>
            <Icon name="close" size={17} />
          </button>
        </div>
      )}

      <section className="owner-panel" aria-labelledby="facilities-title" aria-busy={loading}>
        <div className="owner-panel-heading">
          <div>
            <div className="owner-directory-title">
              <h2 id="facilities-title">Your facilities</h2>
              {data && <span className="owner-count">{data.page.totalElements}</span>}
            </div>
            <p>Only facilities owned by your account appear here.</p>
          </div>
          <span className="owner-sort">Newest first</span>
        </div>

        {loading && <div className="owner-state" role="status"><span className="owner-spinner" />Loading facilities…</div>}

        {!loading && error && (
          <div className="owner-state">
            <p role="alert">{error}</p>
            <button className="owner-button owner-button-outline" onClick={reload}>Try again</button>
          </div>
        )}

        {!loading && !error && data && (data.content.length === 0 ? (
          <div className="owner-state owner-empty">
            <span className="owner-empty-court" aria-hidden="true"><Icon name="facility" size={40} /></span>
            <h3>{page > 0 ? 'No facilities on this page.' : 'Your first facility starts here.'}</h3>
            <p>{page > 0 ? 'Return to the first page to see your facilities.' : 'Add a name, location and timezone to get started.'}</p>
            {page > 0
              ? <button className="owner-button" onClick={() => setPage(0)}>Go to first page</button>
              : <button className="owner-button" onClick={openCreateDialog}><Icon name="plus" size={17} />Add your first facility</button>}
          </div>
        ) : (
          <>
            <FacilityList facilities={data.content} onEdit={openEditDialog} onChangeStatus={openStatusDialog} onAddCourt={openCourtDialog}
              onHours={facility => { if (facility.canEdit) { closeDialog(); setSuccess(''); setHoursFacility(facility) } }}
              onManageCourts={facility => { if (facility.canEdit) { closeDialog(); setSuccess(''); setManagingCourts(facility) } }} />
            <div className="owner-pagination">
              <p>Showing {data.page.number * data.page.size + 1}–{data.page.number * data.page.size + data.content.length} of {data.page.totalElements} facilities</p>
              <nav aria-label="Facility pages">
                <button className="owner-page-button" onClick={() => setPage(value => value - 1)} disabled={page === 0}>← Previous</button>
                <span>Page {data.page.number + 1} of {data.page.totalPages}</span>
                <button className="owner-page-button" onClick={() => setPage(value => value + 1)} disabled={page + 1 >= data.page.totalPages}>Next →</button>
              </nav>
            </div>
          </>
        ))}
      </section>

      {(showCreate || editing) && (
        <FacilityFormDialog key={editing?.id ?? 'create'} facility={editing ?? undefined}
          onClose={closeDialog} onSaved={saved} onReload={reloadFacilitiesFromDialog} />
      )}
      {changingStatus && <FacilityStatusDialog facility={changingStatus}
        onClose={closeDialog} onChanged={statusChanged} onReload={reloadFacilitiesFromDialog} />}
      {courtFacility && <CreateCourtDialog facility={courtFacility}
        onClose={closeDialog} onCreated={courtCreated} onReload={reloadFacilitiesFromDialog} />}
      {managingCourts && <ManageCourtsDialog facility={managingCourts} onClose={closeDialog} />}
      {hoursFacility && <FacilityHoursDialog key={hoursFacility.id} facility={hoursFacility} onClose={closeDialog} />}
    </>
  )
}
