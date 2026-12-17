import { useLayoutEffect, useRef, useState } from 'react'
import type { FormEvent } from 'react'
import { changeFacilityStatus } from '../../api/facilities'
import type { Facility, FacilityStatus } from '../../api/facilities'
import { ApiError } from '../../api/http'
import Icon from './Icon'

type FacilityStatusDialogProps = {
  facility: Facility
  onClose: () => void
  onChanged: (name: string, status: FacilityStatus) => void
  onReload: () => void
}

export default function FacilityStatusDialog({ facility, onClose, onChanged, onReload }: FacilityStatusDialogProps) {
  const dialog = useRef<HTMLDialogElement>(null)
  const cancelButton = useRef<HTMLButtonElement>(null)
  const submitting = useRef(false)
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState('')
  const [reloadRequired, setReloadRequired] = useState(false)
  const targetStatus: FacilityStatus = facility.status === 'ACTIVE' ? 'INACTIVE' : 'ACTIVE'
  const action = targetStatus === 'INACTIVE' ? 'Deactivate' : 'Activate'

  // Keep dialog cleanup ahead of the page's post-save focus update.
  useLayoutEffect(() => {
    const opener = document.activeElement instanceof HTMLElement ? document.activeElement : null
    const element = dialog.current
    element?.showModal()
    // Opening a confirmation should not focus the mutating action by default.
    cancelButton.current?.focus()
    return () => {
      element?.close()
      if (opener?.isConnected) opener.focus()
    }
  }, [])

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (submitting.current || reloadRequired || !facility.canEdit) return
    submitting.current = true
    setSaving(true)
    setError('')
    try {
      await changeFacilityStatus(facility.id, targetStatus)
    } catch (failure) {
      if (failure instanceof ApiError && failure.status === 409) {
        setError(targetStatus === 'INACTIVE'
          ? 'This facility cannot be deactivated while it has confirmed bookings that have not ended. Try again after those bookings end or are cancelled.'
          : 'The status could not be changed because the facility has a conflicting state. Reload your facilities to check its current status.')
      } else if (failure instanceof ApiError && failure.status === 403) {
        setError('You no longer have permission to change this facility. Reload your facilities to check your access.')
        setReloadRequired(true)
      } else if (failure instanceof ApiError && failure.status === 404) {
        setError('This facility is no longer available. Reload your facilities to continue.')
        setReloadRequired(true)
      } else {
        // A lost response does not prove the write failed. Require a read before another attempt.
        setError('We could not confirm the status change. Reload your facilities to check the current status before trying again.')
        setReloadRequired(true)
      }
      return
    } finally {
      submitting.current = false
      setSaving(false)
    }
    // No optimistic badge update: success triggers a separate GET on the page.
    onChanged(facility.name, targetStatus)
  }

  return (
    <dialog className="owner-dialog" ref={dialog} aria-labelledby="facility-status-title"
      aria-describedby="facility-status-description"
      onCancel={event => { event.preventDefault(); if (!submitting.current) onClose() }}>
      <div className="owner-dialog-heading">
        <span className="owner-symbol"><Icon name="facility" size={25} /></span>
        <button type="button" className="owner-icon-button" disabled={saving} onClick={onClose} aria-label="Close status confirmation">
          <Icon name="close" />
        </button>
      </div>
      <h2 id="facility-status-title">{action} facility?</h2>
      <p className="owner-dialog-intro tw:break-words" id="facility-status-description">
        {targetStatus === 'INACTIVE'
          ? <>Deactivate <strong>{facility.name}</strong>? It will no longer appear in the public directory. Its history will be kept. Confirmed bookings that have not ended prevent deactivation.</>
          : <>Activate <strong>{facility.name}</strong>? It will appear in the public directory again.</>}
      </p>
      <form onSubmit={submit} aria-busy={saving}>
        {error && <div className="owner-alert" role="alert">{error}</div>}
        {reloadRequired && <button type="button" className="owner-button owner-button-outline" onClick={onReload} disabled={saving}>Reload facilities</button>}
        <div className="owner-dialog-actions">
          <button ref={cancelButton} type="button" className="owner-button owner-button-outline" onClick={onClose} disabled={saving}>Cancel</button>
          <button type="submit" className="owner-button" disabled={saving || reloadRequired || !facility.canEdit}>
            {saving ? 'Changing status…' : `${action} facility`}
          </button>
        </div>
      </form>
    </dialog>
  )
}
