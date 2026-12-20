import { useLayoutEffect, useRef, useState } from 'react'
import type { FormEvent } from 'react'
import { changeCourtStatus } from '../../api/court'
import type { OwnerCourt } from '../../api/court'
import type { Facility } from '../../api/facilities'
import { ApiError } from '../../api/http'
import Icon from './Icon'

type Props = {
  court: OwnerCourt
  facility: Facility
  onClose: () => void
  onChanged: (name: string, status: OwnerCourt['status']) => void
  onReload: () => void
}

export default function CourtStatusDialog({ court, facility, onClose, onChanged, onReload }: Props) {
  const dialog = useRef<HTMLDialogElement>(null)
  const cancelButton = useRef<HTMLButtonElement>(null)
  const submitting = useRef(false)
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState('')
  const [reloadRequired, setReloadRequired] = useState(false)
  const targetStatus = court.status === 'ACTIVE' ? 'INACTIVE' : 'ACTIVE'
  const action = targetStatus === 'INACTIVE' ? 'Deactivate' : 'Activate'

  useLayoutEffect(() => {
    const opener = document.activeElement instanceof HTMLElement ? document.activeElement : null
    const element = dialog.current
    element?.showModal()
    cancelButton.current?.focus()
    return () => { element?.close(); if (opener?.isConnected) opener.focus() }
  }, [])

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (submitting.current || reloadRequired || !facility.canEdit) return
    submitting.current = true
    setSaving(true)
    setError('')
    try {
      await changeCourtStatus(court.id, targetStatus)
    } catch (failure) {
      if (failure instanceof ApiError && failure.status === 409) {
        setError(targetStatus === 'INACTIVE'
          ? 'This court cannot be deactivated while it has confirmed bookings that have not ended. Try again after those bookings end or are cancelled.'
          : 'This court has a conflicting state. Reload courts to check its current status.')
        setReloadRequired(true)
      } else {
        setReloadRequired(true)
        if (failure instanceof ApiError && failure.status === 403) {
          setError('You no longer have permission to change this court. Reload courts to check your access.')
        } else if (failure instanceof ApiError && failure.status === 404) {
          setError('This court is no longer available. Reload courts to continue.')
        } else if (failure instanceof ApiError && failure.status === 400) {
          setError('The court status request was rejected. Reload courts before trying again.')
        } else {
          setError('We could not confirm the status change. Reload courts to check the current status before trying again.')
        }
      }
      return
    } finally {
      submitting.current = false
      setSaving(false)
    }
    onChanged(court.name, targetStatus)
  }

  return <dialog ref={dialog} className="owner-dialog" aria-labelledby="court-status-title" aria-describedby="court-status-description"
    onCancel={event => { event.preventDefault(); if (!submitting.current) onClose() }}>
    <div className="owner-dialog-heading">
      <span className="owner-symbol"><Icon name="facility" size={25} /></span>
      <button type="button" className="owner-icon-button" disabled={saving} onClick={onClose} aria-label="Close court status confirmation">
        <Icon name="close" />
      </button>
    </div>
    <h2 id="court-status-title">{action} court?</h2>
    <p id="court-status-description" className="owner-dialog-intro tw:break-words">
      {targetStatus === 'INACTIVE'
        ? <>Deactivate <strong>{court.name}</strong> at {facility.name}? It will no longer appear publicly. Its history will be kept. Confirmed bookings that have not ended prevent deactivation.</>
        : <>Activate <strong>{court.name}</strong> at {facility.name}? It will appear publicly when its facility is also active.</>}
    </p>
    {targetStatus === 'ACTIVE' && facility.status === 'INACTIVE' &&
      <p className="owner-form-note">This facility is inactive. Activating this court will not activate the facility.</p>}
    <form onSubmit={submit} aria-busy={saving}>
      {error && <div className="owner-alert" role="alert">{error}</div>}
      {reloadRequired && <button type="button" className="owner-button owner-button-outline" onClick={onReload} disabled={saving}>Reload courts</button>}
      <div className="owner-dialog-actions">
        <button ref={cancelButton} type="button" className="owner-button owner-button-outline" onClick={onClose} disabled={saving}>Cancel</button>
        <button type="submit" className="owner-button" disabled={saving || reloadRequired || !facility.canEdit}>
          {saving ? 'Changing status…' : `${action} court`}
        </button>
      </div>
    </form>
  </dialog>
}
