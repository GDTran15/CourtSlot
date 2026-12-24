import { useEffect, useLayoutEffect, useRef, useState } from 'react'
import { listOwnerCourts } from '../../api/court'
import type { OwnerCourt } from '../../api/court'
import type { Facility } from '../../api/facilities'
import { ApiError } from '../../api/http'
import CreateCourtDialog from './CreateCourtDialog'
import CourtStatusDialog from './CourtStatusDialog'
import BlackoutDialog from './BlackoutDialog'

export default function ManageCourtsDialog({ facility, onClose }: { facility: Facility; onClose: () => void }) {
  const dialog = useRef<HTMLDialogElement>(null)
  const heading = useRef<HTMLHeadingElement>(null)
  const focusAfterReload = useRef(false)
  const [courts, setCourts] = useState<OwnerCourt[]>([])
  const [editing, setEditing] = useState<OwnerCourt | null>(null)
  const [blackouts, setBlackouts] = useState<OwnerCourt | null>(null)
  const [changingStatus, setChangingStatus] = useState<OwnerCourt | null>(null)
  const [revision, setRevision] = useState(0)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [success, setSuccess] = useState('')

  useLayoutEffect(() => {
    const opener = document.activeElement instanceof HTMLElement ? document.activeElement : null
    const element = dialog.current
    element?.showModal()
    return () => { element?.close(); if (opener?.isConnected) opener.focus() }
  }, [])

  useEffect(() => {
    if (focusAfterReload.current) {
      heading.current?.focus()
      focusAfterReload.current = false
    }
  }, [revision])

  useEffect(() => {
    let active = true
    listOwnerCourts(facility.id).then(data => {
      if (active) { setCourts(data); setLoading(false) }
    }).catch(failure => {
      if (!active) return
      setLoading(false)
      setError(failure instanceof ApiError && failure.status === 403 ? 'You do not have permission to manage these courts.'
        : failure instanceof ApiError && failure.status === 404 ? 'This facility no longer exists.'
          : 'Unable to load courts. Please try again.')
    })
    return () => { active = false }
  }, [facility.id, revision])

  function reload() {
    focusAfterReload.current = true
    setChangingStatus(null)
    setEditing(null)
    setLoading(true)
    setError('')
    setRevision(value => value + 1)
  }

  return <>
    <dialog ref={dialog} className="owner-dialog" aria-labelledby="manage-courts-title"
      onCancel={event => { event.preventDefault(); onClose() }}>
      <h2 ref={heading} tabIndex={-1} id="manage-courts-title">Courts at {facility.name}</h2>
      <p className="owner-dialog-intro">Manage your active and inactive courts.</p>
      {success && <p role="status" className="owner-success">{success}</p>}
      {loading && <p role="status">Loading courts…</p>}
      {error && <p role="alert" className="owner-alert">{error}</p>}
      {!loading && !error && (courts.length === 0 ? <p>No courts yet. Use Add court to create one.</p> :
        <ul className="tw:list-none tw:p-0">
          {courts.map(court => <li key={court.id} className="tw:flex tw:flex-wrap tw:items-center tw:justify-between tw:gap-3 tw:border-b tw:border-[#e7ebdf] tw:py-4">
            <div className="tw:min-w-0 tw:break-words"><strong>{court.name}</strong>
              <p>#{court.number} · {court.sportType === 'BADMINTON' ? 'Badminton' : 'Pickleball'} · {court.status === 'ACTIVE' ? 'Active' : 'Inactive'}</p>
              <p>Price per hour: {court.pricePerHour}</p>
            </div>
            {facility.canEdit && <div className="tw:flex tw:flex-wrap tw:gap-2">
              <button type="button" className="owner-button owner-button-outline" aria-label={`Edit court ${court.name}`}
                onClick={() => { setSuccess(''); setEditing(court) }}>Edit court</button>
              <button type="button" className="owner-button owner-button-outline" aria-label={`Blackouts for ${court.name}`}
                onClick={() => { setSuccess(''); setBlackouts(court) }}>Blackouts</button>
              <button type="button" className="owner-button owner-button-outline"
                aria-label={`${court.status === 'ACTIVE' ? 'Deactivate' : 'Activate'} court ${court.name}`}
                onClick={() => { setSuccess(''); setChangingStatus(court) }}>
                {court.status === 'ACTIVE' ? 'Deactivate' : 'Activate'}
              </button>
            </div>}
          </li>)}
        </ul>)}
      <div className="owner-dialog-actions">
        <button className="owner-button owner-button-outline" onClick={reload} disabled={loading}>Reload courts</button>
        <button className="owner-button" onClick={onClose}>Close</button>
      </div>
    </dialog>
    {blackouts && facility.canEdit && <BlackoutDialog key={blackouts.id} facility={facility} court={blackouts}
      onClose={() => setBlackouts(null)} />}
    {editing && <CreateCourtDialog key={editing.id} facility={facility} court={editing}
      onClose={() => setEditing(null)} onReload={reload}
      onCreated={name => { setSuccess(`${name} has been updated.`); reload() }} />}
    {changingStatus && <CourtStatusDialog court={changingStatus} facility={facility}
      onClose={() => setChangingStatus(null)} onReload={reload}
      onChanged={(name, status) => {
        setSuccess(`${name} has been ${status === 'ACTIVE' ? 'activated' : 'deactivated'}.`)
        reload()
      }} />}
  </>
}
