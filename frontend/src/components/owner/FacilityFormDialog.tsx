import { useLayoutEffect, useRef, useState } from 'react'
import type { FormEvent } from 'react'
import { createFacility, getFacilityChanges, updateFacility } from '../../api/facilities'
import type { Facility, FacilityInput } from '../../api/facilities'
import { ApiError } from '../../api/http'
import Icon from './Icon'

type FacilityFormDialogProps = {
  facility?: Facility
  onClose: () => void
  onSaved: (name: string) => void
  onReload: () => void
}

const formFields: { name: keyof FacilityInput; label: string; placeholder: string; maxLength: number }[] = [
  { name: 'name', label: 'Facility name', placeholder: 'e.g. Harbour Sports Centre', maxLength: 255 },
  { name: 'address', label: 'Street address', placeholder: 'e.g. 12 Harbour Road', maxLength: 255 },
  { name: 'area', label: 'Area / suburb', placeholder: 'e.g. Sydney', maxLength: 64 },
  { name: 'timezone', label: 'Timezone', placeholder: 'Australia/Sydney', maxLength: 64 },
]

export default function FacilityFormDialog({ facility, onClose, onSaved, onReload }: FacilityFormDialogProps) {
  const dialog = useRef<HTMLDialogElement>(null)
  const nameInput = useRef<HTMLInputElement>(null)
  const submitting = useRef(false)
  const [values, setValues] = useState<FacilityInput>(() => ({
    name: facility?.name ?? '',
    address: facility?.address ?? '',
    area: facility?.area ?? '',
    timezone: facility?.timezone ?? (Intl.DateTimeFormat().resolvedOptions().timeZone || 'Australia/Sydney'),
  }))
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState('')
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({})
  const [missing, setMissing] = useState(false)
  const editing = Boolean(facility)
  const changes = facility ? getFacilityChanges(facility, values) : null
  const unchanged = changes !== null && Object.keys(changes).length === 0

  // Close/restore focus during unmount, before the page focuses its heading after a save.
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
    if (submitting.current || unchanged || missing || (facility && !facility.canEdit)) return

    const validation: Record<string, string> = {}
    for (const field of formFields) {
      if (!values[field.name].trim()) validation[field.name] = 'This field is required.'
      else if (values[field.name].length > field.maxLength) {
        validation[field.name] = `Use ${field.maxLength} characters or fewer.`
      }
    }
    setFieldErrors(validation)
    setError('')
    if (Object.keys(validation).length) {
      setError('Please check the highlighted fields.')
      return
    }

    submitting.current = true
    setSaving(true)
    let savedName = values.name.trim()
    try {
      if (facility && changes) {
        const updated = await updateFacility(facility.id, changes)
        savedName = updated.name
      } else {
        await createFacility({
          name: values.name.trim(), address: values.address.trim(),
          area: values.area.trim(), timezone: values.timezone.trim(),
        })
      }
    } catch (failure) {
      if (failure instanceof ApiError) {
        setFieldErrors(failure.fields)
        if (failure.status === 404 && editing) {
          setMissing(true)
          setError('This facility is no longer available. Your entries are still here. Close this form and reload your facilities to continue.')
        } else if (failure.status === 422 && editing) {
          const message = 'The timezone cannot change because this facility has booking or blackout history. Restore the original timezone to save other changes.'
          setFieldErrors({ ...failure.fields, timezone: message })
          setError('Your changes were not saved. Check the timezone field.')
        } else if (failure.status === 403) {
          setError('You no longer have permission to save this facility. Your entries have been kept.')
        } else if (failure.status === 409) {
          setError('A facility with this name and address already exists. Choose a different name or address.')
        } else {
          setError(failure.message)
        }
      } else {
        setError('Unable to save your facility. Please try again.')
      }
      return
    } finally {
      submitting.current = false
      setSaving(false)
    }
    // The write succeeded. Refresh is a separate operation owned by the page.
    onSaved(savedName)
  }

  return (
    <dialog className="owner-dialog" ref={dialog} aria-labelledby="facility-form-title"
      onCancel={event => { event.preventDefault(); if (!submitting.current) onClose() }}>
      <div className="owner-dialog-heading">
        <span className="owner-symbol"><Icon name="facility" size={25} /></span>
        <button type="button" className="owner-icon-button" onClick={onClose} disabled={saving} aria-label="Close facility form">
          <Icon name="close" />
        </button>
      </div>
      <h2 id="facility-form-title">{editing ? 'Edit facility' : 'A new place to play.'}</h2>
      <p className="owner-dialog-intro">{editing ? 'Update the details of your facility. All fields are required.' : 'Add a facility to your owner workspace. All fields are required.'}</p>

      <form onSubmit={submit} aria-busy={saving}>
        {formFields.map(field => (
          <div className="owner-form-field" key={field.name}>
            <label htmlFor={`facility-${field.name}`}>{field.label}<span aria-hidden="true"> *</span></label>
            <input id={`facility-${field.name}`} name={field.name}
              ref={field.name === 'name' ? nameInput : undefined}
              value={values[field.name]} placeholder={field.placeholder}
              maxLength={field.maxLength} required disabled={saving}
              onChange={event => {
                setValues(previous => ({ ...previous, [field.name]: event.target.value }))
                setFieldErrors(previous => ({ ...previous, [field.name]: '' }))
              }}
              autoComplete={field.name === 'address' ? 'street-address' : field.name === 'area' ? 'address-level2' : 'off'}
              aria-invalid={Boolean(fieldErrors[field.name])}
              aria-describedby={fieldErrors[field.name] ? `${field.name}-error` : field.name === 'timezone' ? 'timezone-hint' : undefined} />
            {fieldErrors[field.name] && <span className="owner-field-error" id={`${field.name}-error`}>{fieldErrors[field.name]}</span>}
            {field.name === 'timezone' && !fieldErrors.timezone && (
              <small id="timezone-hint">{editing
                ? 'Timezone changes are allowed only before any booking or blackout history exists.'
                : 'Use a timezone such as Australia/Sydney or UTC.'}</small>
            )}
          </div>
        ))}

        {error && <div className="owner-alert" role="alert">{error}</div>}
        {!editing && <div className="owner-form-note"><Icon name="globe" size={17} /><span>Your new facility starts as active.</span></div>}
        {missing && <button type="button" className="owner-button owner-button-outline" onClick={onReload}>Reload facilities</button>}
        <div className="owner-dialog-actions">
          <button type="button" className="owner-button owner-button-outline" onClick={onClose} disabled={saving}>Cancel</button>
          <button type="submit" className="owner-button" disabled={saving || unchanged || missing || (editing && !facility?.canEdit)}>
            {saving ? 'Saving…' : editing ? 'Save changes' : 'Create facility'}
          </button>
        </div>
      </form>
    </dialog>
  )
}
