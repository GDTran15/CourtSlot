import { useEffect, useLayoutEffect, useRef, useState } from 'react'
import type { FormEvent } from 'react'
import type { Facility } from '../../api/facilities'
import { getFacilityHours, replaceFacilityHours, hoursDraft, hoursInput, hoursChanged, validateDraft, weekdays } from '../../api/facilityHours'
import type { FacilityHours, HoursDraft } from '../../api/facilityHours'
import { ApiError } from '../../api/http'

export default function FacilityHoursDialog({ facility, onClose }: { facility: Facility; onClose: () => void }) {
  const dialog = useRef<HTMLDialogElement>(null)
  const heading = useRef<HTMLHeadingElement>(null)
  const keepEditingButton = useRef<HTMLButtonElement>(null)
  const discardOpener = useRef<HTMLElement | null>(null)
  const submitting = useRef(false)
  const mounted = useRef(false)
  const [baseline, setBaseline] = useState<FacilityHours[] | null>(null)
  const [draft, setDraft] = useState<HoursDraft[]>([])
  const [revision, setRevision] = useState(0)
  const [loading, setLoading] = useState(facility.status === 'ACTIVE')
  const [saving, setSaving] = useState(false)
  const [requireRead, setRequireRead] = useState(true)
  const [accessLost, setAccessLost] = useState(false)
  const [savedNeedsReload, setSavedNeedsReload] = useState(false)
  const [error, setError] = useState('')
  const [success, setSuccess] = useState('')
  const [fields, setFields] = useState<Record<number, string>>({})
  const [confirmClosed, setConfirmClosed] = useState(false)
  const [discardAction, setDiscardAction] = useState<'close' | 'reload' | null>(null)
  const dirty = baseline !== null && hoursChanged(draft, baseline)
  const closesAll = baseline?.some(day => day.open) && !draft.some(day => day.open)
  const disabled = loading || saving || requireRead || accessLost || !facility.canEdit

  useLayoutEffect(() => {
    const opener = document.activeElement instanceof HTMLElement ? document.activeElement : null
    const element = dialog.current
    element?.showModal()
    heading.current?.focus()
    return () => { element?.close(); if (opener?.isConnected) opener.focus() }
  }, [])

  useEffect(() => { mounted.current = true; return () => { mounted.current = false } }, [])
  useEffect(() => { if (success) heading.current?.focus() }, [success])
  useEffect(() => { if (discardAction) keepEditingButton.current?.focus() }, [discardAction])

  useEffect(() => {
    if (facility.status !== 'ACTIVE') return
    const controller = new AbortController()
    let active = true
    getFacilityHours(facility.id, controller.signal).then(week => {
      if (!active) return
      setBaseline(week); setDraft(hoursDraft(week)); setRequireRead(false); setLoading(false); setSavedNeedsReload(false)
    }).catch(failure => {
      if (!active) return
      setLoading(false)
      setRequireRead(true)
      setError(failure instanceof ApiError && failure.status === 404
        ? 'Hours are unavailable. This facility may be inactive or no longer exist. Close this window and check its status.'
        : failure instanceof ApiError && failure.status === 403 ? 'You no longer have permission to view these hours.'
          : failure instanceof ApiError && failure.status === 401 ? 'Your session has expired. Please sign in again.'
            : 'Unable to load saved hours. Reload hours to try again. Editing is disabled until saved hours are available.')
    })
    return () => { active = false; controller.abort() }
  }, [facility.id, facility.status, revision])

  function reload() {
    setDiscardAction(null); setLoading(true); setRequireRead(true); setError(''); setSuccess(''); setFields({}); setConfirmClosed(false)
    setRevision(value => value + 1)
    heading.current?.focus()
  }

  function requestAction(action: 'close' | 'reload') {
    if (submitting.current) return
    if (dirty && !savedNeedsReload) {
      discardOpener.current = document.activeElement instanceof HTMLElement ? document.activeElement : null
      setDiscardAction(action); return
    }
    if (action === 'close') onClose()
    else reload()
  }

  function change(dayOfWeek: number, values: Partial<HoursDraft>) {
    setDraft(week => week.map(day => day.dayOfWeek === dayOfWeek ? { ...day, ...values } : day))
    setConfirmClosed(false); setSuccess(''); setDiscardAction(null)
  }

  function keepEditing() {
    setDiscardAction(null)
    discardOpener.current?.focus()
  }

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (submitting.current || disabled || !dirty || (closesAll && !confirmClosed)) return
    const errors = validateDraft(draft)
    setFields(errors); setError(''); setSuccess(''); setDiscardAction(null)
    if (Object.keys(errors).length) {
      setError('Please check the highlighted days. No changes have been saved.')
      document.getElementById(`hours-open-${Object.keys(errors)[0]}`)?.focus()
      return
    }
    submitting.current = true
    setSaving(true)
    try {
      const week = await replaceFacilityHours(facility.id, hoursInput(draft))
      if (!mounted.current) return
      if (week) {
        setBaseline(week); setDraft(hoursDraft(week)); setConfirmClosed(false)
        setSuccess(`Opening hours for ${facility.name} have been saved.`)
      } else {
        setRequireRead(true)
        setSavedNeedsReload(true)
        setSuccess('Your hours were saved, but the returned schedule could not be displayed. Reload hours to view it.')
      }
    } catch (failure) {
      if (!mounted.current) return
      const status = failure instanceof ApiError ? failure.status : 0
      if (status === 400) setError('The schedule was rejected. Check each open day has valid times and closes later the same day. Your entries have been kept.')
      else if (status === 409) setError('These hours would affect an ongoing or upcoming confirmed booking. Keep its day open and its full time within opening hours. Changes to opening time can also affect booking alignment or daylight saving time. Your entries have been kept.')
      else if (status === 401 || status === 403 || status === 404) {
        setRequireRead(true)
        setAccessLost(true)
        setError(status === 401 ? 'Your session has expired. Please sign in again.' : status === 403
          ? 'You no longer have permission to change these hours. Close this window and reload your facilities.'
          : 'This facility is no longer available. Close this window and reload your facilities.')
      } else {
        setRequireRead(true)
        setError('We could not confirm whether your hours were saved. Reload hours to check the saved schedule before trying again.')
      }
    } finally {
      submitting.current = false
      if (mounted.current) setSaving(false)
    }
  }

  return <dialog ref={dialog} className="owner-dialog owner-hours-dialog" aria-labelledby="hours-title" aria-describedby="hours-intro"
    onCancel={event => { event.preventDefault(); if (!submitting.current) { if (discardAction) keepEditing(); else requestAction('close') } }}>
    <div className="owner-hours-heading">
      <h2 id="hours-title" ref={heading} tabIndex={-1}>Opening hours</h2>
      <button type="button" className="owner-icon-button" aria-label="Close opening hours" disabled={saving}
        onClick={() => requestAction('close')}><span aria-hidden="true">×</span></button>
    </div>
    <p id="hours-intro" className="owner-dialog-intro"><strong>{facility.name}</strong><br />All times are local to {facility.timezone}.</p>
    {facility.status === 'INACTIVE' ? <p className="owner-alert">This facility is inactive, so its saved hours cannot currently be loaded. Activate it from My facilities before editing opening hours.</p> : <>
      <p className="owner-hours-note">Set your regular weekly schedule. Saving replaces the whole week. Closed days cannot be booked, and changes that affect confirmed bookings will be rejected.</p>
      {loading && <p role="status">Loading opening hours…</p>}
      {success && <p className="owner-success" role="status">{success}</p>}
      {error && <p className="owner-alert" role="alert">{error}</p>}
      {accessLost && !error && <p className="owner-alert" role="alert">Editing is disabled. Close this window and reload your facilities to check your access.</p>}
      {baseline && <form id="hours-form" onSubmit={submit} noValidate aria-busy={saving || loading}>
        <p className="owner-hours-summary">{draft.filter(day => day.open).length} of 7 days open <span>24-hour time · No overnight hours</span></p>
        {draft.map(day => {
          const name = weekdays[day.dayOfWeek - 1]
          return <div className="owner-hours-day" role="group" aria-labelledby={`hours-day-${day.dayOfWeek}`} key={day.dayOfWeek}>
            <div className="owner-hours-day-name">
              <strong id={`hours-day-${day.dayOfWeek}`}>{name}</strong>
              <label><input type="checkbox" aria-label={`${name} open`} checked={day.open} disabled={disabled}
                onChange={event => change(day.dayOfWeek, { open: event.target.checked })} />{day.open ? 'Open' : 'Closed'}</label>
            </div>
            {day.open ? <>
              <div className="owner-form-field">
                <label htmlFor={`hours-open-${day.dayOfWeek}`}>Opens <span className="tw:sr-only">{name}</span></label>
                <input id={`hours-open-${day.dayOfWeek}`} type="text" placeholder="08:00" value={day.opensAt} disabled={disabled} required
                  autoComplete="off" spellCheck={false} aria-invalid={Boolean(fields[day.dayOfWeek])} aria-describedby={fields[day.dayOfWeek] ? `hours-error-${day.dayOfWeek}` : undefined}
                  onChange={event => change(day.dayOfWeek, { opensAt: event.target.value })} />
              </div>
              <div className="owner-form-field">
                <label htmlFor={`hours-close-${day.dayOfWeek}`}>Closes <span className="tw:sr-only">{name}</span></label>
                <input id={`hours-close-${day.dayOfWeek}`} type="text" placeholder="20:00" value={day.closesAt} disabled={disabled} required
                  autoComplete="off" spellCheck={false} aria-invalid={Boolean(fields[day.dayOfWeek])} aria-describedby={fields[day.dayOfWeek] ? `hours-error-${day.dayOfWeek}` : undefined}
                  onChange={event => change(day.dayOfWeek, { closesAt: event.target.value })} />
              </div>
            </> : <span className="owner-hours-closed">Closed all day</span>}
            {day.open && fields[day.dayOfWeek] && <p className="owner-field-error owner-hours-day-error" id={`hours-error-${day.dayOfWeek}`}>{fields[day.dayOfWeek]}</p>}
          </div>
        })}
        {closesAll && <label className="owner-hours-confirm"><input type="checkbox" checked={confirmClosed} disabled={disabled}
          onChange={event => setConfirmClosed(event.target.checked)} />I confirm this facility will be closed every day.</label>}
      </form>}
    </>}
    {discardAction && <div className="owner-alert" role="alert">
      <p>{discardAction === 'close' ? 'Discard your unsaved changes and close?' : 'Reload the saved schedule and discard your draft?'}</p>
      <div className="owner-hours-discard-actions">
        <button ref={keepEditingButton} type="button" className="owner-button owner-button-outline"
          onClick={keepEditing}>Keep editing</button>
        <button type="button" className="owner-button" onClick={() => { if (discardAction === 'close') onClose(); else reload() }}>
          {discardAction === 'close' ? 'Discard and close' : 'Discard and reload'}</button>
      </div>
    </div>}
    <div className="owner-dialog-actions owner-hours-actions">
      {facility.status === 'ACTIVE' && <button type="button" className="owner-button owner-button-outline" disabled={saving || loading}
        onClick={() => requestAction('reload')}>Reload hours</button>}
      <button type="button" className="owner-button owner-button-outline" disabled={saving} onClick={() => requestAction('close')}>Close</button>
      {baseline && <button type="submit" form="hours-form" className="owner-button" disabled={disabled || !dirty || Boolean(closesAll && !confirmClosed) || discardAction !== null}>
        {saving ? 'Saving…' : 'Save weekly hours'}</button>}
    </div>
  </dialog>
}
