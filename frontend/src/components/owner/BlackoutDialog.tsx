import { useEffect, useLayoutEffect, useRef, useState } from 'react'
import type { FormEvent } from 'react'
import { createBlackout, deleteBlackout, listBlackouts } from '../../api/blackouts'
import type { Blackout } from '../../api/blackouts'
import type { OwnerCourt } from '../../api/court'
import type { Facility } from '../../api/facilities'
import { ApiError } from '../../api/http'
import { facilityTimeZone } from '../../facilityTimeZone'

type Props = { facility: Facility; court: OwnerCourt; onClose: () => void }
type View = 'list' | 'create' | Blackout
const hours = Array.from({ length: 24 }, (_, hour) => String(hour).padStart(2, '0') + ':00')

function LocalHour({ label }: { label: 'Start' | 'End' }) {
  return <div className="blackout-time">
    <div className="owner-form-field">
      <label htmlFor={label + 'Date'}>{label} date</label>
      <input id={label + 'Date'} name={label + 'Date'} type="date" required />
    </div>
    <div className="owner-form-field">
      <label htmlFor={label + 'Hour'}>{label} hour</label>
      <select id={label + 'Hour'} name={label + 'Hour'} required defaultValue="">
        <option value="" disabled>Hour</option>
        {hours.map(hour => <option key={hour}>{hour}</option>)}
      </select>
    </div>
  </div>
}

function Interval({ item, timezone }: { item: Blackout; timezone: string }) {
  const format = new Intl.DateTimeFormat('en-GB', {
    timeZone: facilityTimeZone(timezone), day: 'numeric', month: 'short', year: 'numeric',
    hour: '2-digit', minute: '2-digit', timeZoneName: 'shortOffset',
  })
  return <div className="blackout-interval">
    <time dateTime={item.startsAt}>{format.format(Date.parse(item.startsAt))}</time>
    <time dateTime={item.endsAt}>to {format.format(Date.parse(item.endsAt))}</time>
  </div>
}

function errorMessage(error: unknown, writing: boolean) {
  if (error instanceof ApiError) {
    switch (error.status) {
      case 401: return 'Your session has expired. Please sign in again.'
      case 403: return 'You no longer have permission to manage this court.'
      case 404: return 'The court or blackout no longer exists.'
      case 409: return 'This time overlaps a confirmed booking or another blackout. Choose a different time.'
      case 400:
        if (error.message === 'Local time is nonexistent or ambiguous') {
          return 'A selected hour is skipped or repeated by daylight saving time. Choose a different hour.'
        }
        if (error.message === 'Court is inactive' || error.message === 'Facility is inactive') {
          return 'The facility and court must both be active to add a blackout.'
        }
        return 'Check that the start is in the future and the end follows the start in facility time.'
    }
  }
  return writing ? 'The change could not be confirmed. Reload the list before trying again.'
    : 'Unable to load blackouts. Please try again.'
}

export default function BlackoutDialog({ facility, court, onClose }: Props) {
  const dialog = useRef<HTMLDialogElement>(null)
  const title = useRef<HTMLHeadingElement>(null)
  const pending = useRef(false)
  const [view, setView] = useState<View>('list')
  const [rows, setRows] = useState<Blackout[] | null>(null)
  const [revision, setRevision] = useState(0)
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState('')
  const [success, setSuccess] = useState('')
  const [mustReload, setMustReload] = useState(false)
  const active = facility.status === 'ACTIVE' && court.status === 'ACTIVE'

  useLayoutEffect(() => {
    const element = dialog.current
    const opener = document.activeElement
    element?.showModal()
    return () => {
      element?.close()
      if (opener instanceof HTMLElement && opener.isConnected) opener.focus()
    }
  }, [])

  useLayoutEffect(() => { title.current?.focus() }, [view])

  useEffect(() => {
    const controller = new AbortController()
    listBlackouts(court.id, controller.signal).then(data => {
      if (!controller.signal.aborted) setRows(data)
    }).catch(failure => {
      if (!controller.signal.aborted) setError(errorMessage(failure, false))
    })
    return () => controller.abort()
  }, [court.id, revision])

  function show(next: View) {
    setView(next)
    setError('')
    setSuccess('')
    setMustReload(false)
  }

  function reload(message = '') {
    show('list')
    setRows(null)
    setSuccess(message)
    setRevision(value => value + 1)
  }

  function cancel() {
    if (pending.current) return
    if (view === 'list') onClose()
    else if (mustReload) reload()
    else show('list')
  }

  async function save(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (view === 'list' || pending.current || mustReload || !facility.canEdit) return
    const fields = new FormData(event.currentTarget)
    pending.current = true
    setSaving(true)
    setError('')
    try {
      if (view === 'create') {
        if (!active) return
        const startsAt = `${fields.get('StartDate')}T${fields.get('StartHour')}`
        const endsAt = `${fields.get('EndDate')}T${fields.get('EndHour')}`
        const reason = String(fields.get('reason') ?? '').trim()
        if (endsAt <= startsAt) return setError('The end must be after the start.')
        if (!reason || reason.length > 255) return setError('Enter a reason between 1 and 255 characters.')
        await createBlackout(court.id, { startsAt, endsAt, reason })
        reload('Blackout added.')
      } else {
        await deleteBlackout(court.id, view.blackoutId)
        reload('Blackout removed.')
      }
    } catch (failure) {
      setError(errorMessage(failure, true))
      setMustReload(!(failure instanceof ApiError && [400, 409].includes(failure.status)))
    } finally {
      pending.current = false
      setSaving(false)
    }
  }

  return <dialog ref={dialog} className="owner-dialog blackout-dialog" aria-labelledby="blackout-title"
    onCancel={event => { event.preventDefault(); cancel() }}>
    <h2 id="blackout-title" ref={title} tabIndex={-1}>
      {view === 'list' ? 'Blackouts' : view === 'create' ? 'Add blackout' : 'Remove blackout?'}
    </h2>
    <p className="owner-dialog-intro"><strong>#{court.number} {court.name}</strong> · {facility.name}<br />
      Local time in {facility.timezone}</p>
    {success && <p className="owner-success" role="status">{success}</p>}
    {error && <p className="owner-alert" role="alert">{error}</p>}
    {view === 'list' ? <>
      {!rows && !error && <p role="status">Loading blackouts…</p>}
      {rows && <>
        {!active && <p className="blackout-note">You can remove blackouts here. Activate both the facility and court to add one.</p>}
        {active && <button className="owner-button" onClick={() => show('create')}>Add blackout</button>}
        {rows.length === 0 ? <p className="blackout-note">No blackouts for this court.</p> :
          <ul className="blackout-list" aria-label="Court blackouts">
            {rows.map(item => <li key={item.blackoutId}>
              <Interval item={item} timezone={facility.timezone} />
              <button className="owner-button owner-button-outline" onClick={() => show(item)}>Remove</button>
            </li>)}
          </ul>}
      </>}
      <div className="owner-dialog-actions">
        <button className="owner-button owner-button-outline" disabled={!rows && !error} onClick={() => reload()}>Reload blackouts</button>
        <button className="owner-button" onClick={onClose}>Close</button>
      </div>
    </> : <form onSubmit={save}>
      {view === 'create' ? <fieldset disabled={saving || mustReload}>
        <p className="blackout-note">Choose whole hours in facility time. A blackout can span multiple days.</p>
        <LocalHour label="Start" />
        <LocalHour label="End" />
        <div className="owner-form-field">
          <label htmlFor="blackout-reason">Reason</label>
          <input id="blackout-reason" name="reason" required maxLength={255} placeholder="Court maintenance" />
        </div>
      </fieldset> : <>
        <Interval item={view} timezone={facility.timezone} />
        <p className="blackout-note">Removing this blackout releases the time for eligible bookings. Existing bookings stay unchanged.</p>
      </>}
      <div className="owner-dialog-actions">
        <button type="button" className="owner-button owner-button-outline" disabled={saving} onClick={cancel}>
          {mustReload ? 'Reload blackouts' : 'Cancel'}
        </button>
        {!mustReload && <button className="owner-button" disabled={saving} type="submit">
          {saving ? 'Saving…' : view === 'create' ? 'Create blackout' : 'Confirm removal'}
        </button>}
      </div>
    </form>}
  </dialog>
}
