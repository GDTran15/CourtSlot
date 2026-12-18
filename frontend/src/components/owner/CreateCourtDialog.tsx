import { useLayoutEffect, useRef, useState } from 'react'
import type { FormEvent } from 'react'
import { createCourt, updateCourt } from '../../api/court'
import type { SportType, OwnerCourt } from '../../api/court'
import type { Facility } from '../../api/facilities'
import { ApiError } from '../../api/http'
import Icon from './Icon'

type Props = {
  facility: Facility
  court?: OwnerCourt
  onClose: () => void
  onCreated: (name: string) => void
  onReload: () => void
}

export default function CreateCourtDialog({ facility, court, onClose, onCreated, onReload }: Props) {
  const dialog = useRef<HTMLDialogElement>(null)
  const nameInput = useRef<HTMLInputElement>(null)
  const submitting = useRef(false)
  // Input values stay strings so clearing a numeric input does not turn it into zero.
  const [name, setName] = useState(court?.name ?? '')
  const [number, setNumber] = useState(court ? String(court.number) : '')
  const [sportType, setSportType] = useState<SportType>(court?.sportType ?? 'BADMINTON')
  const [price, setPrice] = useState(court ? String(court.pricePerHour) : '')
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState('')
  const [fields, setFields] = useState<Record<string, string>>({})
  const [reloadRequired, setReloadRequired] = useState(false)
  const [uncertain, setUncertain] = useState(false)

  useLayoutEffect(() => {
    const opener = document.activeElement instanceof HTMLElement ? document.activeElement : null
    const element = dialog.current
    element?.showModal()
    nameInput.current?.focus()
    return () => {
      element?.close()
      if (opener?.isConnected) opener.focus()
    }
  }, [])

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (submitting.current || reloadRequired || uncertain || !facility.canEdit) return
    const validation: Record<string, string> = {}
    if (!name.trim() || name.trim().length > 255) validation.name = 'Enter a court name of 1–255 characters.'
    if (!/^\d+$/.test(number) || Number(number) < 1 || Number(number) > 2147483647) {
      validation.number = 'Enter a whole court number between 1 and 2147483647.'
    }
    if (!/^\d+(\.\d{1,2})?$/.test(price) || Number(price) > 9999999999.99) {
      validation.pricePerHour = 'Enter a price from 0 to 9999999999.99, with at most 2 decimal places.'
    }
    setFields(validation)
    setError('')
    if (Object.keys(validation).length) {
      setError('Please check the highlighted fields.')
      return
    }

    submitting.current = true
    setSaving(true)
    try {
      const input = { name: name.trim(), number: Number(number), sportType, pricePerHour: Number(price) }
      if (court) await updateCourt(court.id, input)
      else await createCourt(facility.id, input)
    } catch (failure) {
      if (failure instanceof ApiError) {
        setFields(failure.fields)
        if (failure.status === 409) {
          setFields({ ...failure.fields, number: 'This court number is already used in this facility.' })
          setError('Choose a different court number. Your entries have been kept.')
        } else if (failure.status === 403 || failure.status === 404) {
          setReloadRequired(true)
          setError(failure.status === 403 ? 'You no longer have permission to manage courts here. Reload your facilities.'
            : 'This court or facility no longer exists. Reload your facilities.')
        } else if (failure.status !== 0 && failure.status < 500) {
          setError(failure.message)
        } else {
          setUncertain(true)
          setError(court ? 'We could not confirm the update. Close this form and reload courts to check the saved values.' : 'We could not confirm creation. The court may have been saved. Check existing courts before creating it again.')
        }
      } else {
        setUncertain(true)
        setError(court ? 'We could not confirm the update. Close this form and reload courts to check the saved values.' : 'We could not confirm creation. The court may have been saved. Check existing courts before creating it again.')
      }
      return
    } finally {
      submitting.current = false
      setSaving(false)
    }
    onCreated(name.trim())
  }

  return (
    <dialog ref={dialog} className="owner-dialog" aria-labelledby="create-court-title" aria-describedby="create-court-description"
      onCancel={event => { event.preventDefault(); if (!submitting.current) onClose() }}>
      <div className="owner-dialog-heading">
        <span className="owner-symbol"><Icon name="facility" size={25} /></span>
        <button type="button" className="owner-icon-button" onClick={onClose} disabled={saving} aria-label="Close court form"><Icon name="close" /></button>
      </div>
      <h2 id="create-court-title">{court ? 'Edit court' : 'Add a court'}</h2>
      <p id="create-court-description" className="owner-dialog-intro tw:break-words">{court ? 'Update court details at' : 'Create a court at'} <strong>{facility.name}</strong>. All fields are required.</p>
      {facility.status === 'INACTIVE' && <p className="owner-form-note">This facility is inactive. Its courts will not appear publicly until it is activated.</p>}
      <form onSubmit={submit} noValidate aria-busy={saving}>
        <div className="owner-form-field">
          <label htmlFor="court-name">Court name</label>
          <input ref={nameInput} id="court-name" value={name} onChange={event => setName(event.target.value)} maxLength={255} required disabled={saving}
            placeholder="e.g. Badminton Court 1" aria-invalid={Boolean(fields.name)} aria-describedby={fields.name ? 'court-name-error' : undefined} />
          {fields.name && <span className="owner-field-error" id="court-name-error">{fields.name}</span>}
        </div>
        <div className="tw:grid tw:items-start tw:gap-x-4 tw:sm:grid-cols-2">
          <div className="owner-form-field">
            <label htmlFor="court-number">Court number</label>
            <input id="court-number" inputMode="numeric" value={number} onChange={event => setNumber(event.target.value)} required disabled={saving}
              placeholder="e.g. 1" aria-invalid={Boolean(fields.number)} aria-describedby="court-number-hint court-number-error" />
            <small id="court-number-hint">Must be unique within this facility.</small>
            <span className="owner-field-error" id="court-number-error">{fields.number}</span>
          </div>
          <div className="owner-form-field">
            <label htmlFor="court-sport">Sport</label>
            <select id="court-sport" value={sportType} onChange={event => setSportType(event.target.value as SportType)} required disabled={saving}
              aria-invalid={Boolean(fields.sportType)} aria-describedby={fields.sportType ? 'court-sport-error' : undefined}>
              <option value="BADMINTON">Badminton</option>
              <option value="PICKLEBALL">Pickleball</option>
            </select>
            {fields.sportType && <span className="owner-field-error" id="court-sport-error">{fields.sportType}</span>}
          </div>
        </div>
        <div className="owner-form-field">
          <label htmlFor="court-price">Price per hour</label>
          <input id="court-price" inputMode="decimal" value={price} onChange={event => setPrice(event.target.value)} required disabled={saving}
            placeholder="e.g. 20.00" aria-invalid={Boolean(fields.pricePerHour)} aria-describedby="court-price-hint court-price-error" />
          <small id="court-price-hint">Zero is allowed. Use up to two decimal places.</small>
          <span className="owner-field-error" id="court-price-error">{fields.pricePerHour}</span>
        </div>
        {error && <div className="owner-alert" role="alert">{error}</div>}
        {reloadRequired && <button type="button" className="owner-button owner-button-outline" onClick={onReload}>Reload facilities</button>}
        <div className="owner-dialog-actions">
          <button type="button" className="owner-button owner-button-outline" onClick={onClose} disabled={saving}>Cancel</button>
          <button type="submit" className="owner-button" disabled={saving || reloadRequired || uncertain || !facility.canEdit}>{saving ? (court ? 'Saving…' : 'Creating…') : (court ? 'Save changes' : 'Create court')}</button>
        </div>
      </form>
    </dialog>
  )
}
