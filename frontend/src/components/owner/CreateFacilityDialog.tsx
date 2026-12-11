import { useEffect, useRef, useState } from 'react'
import type { FormEvent } from 'react'
import { createFacility } from '../../api/facilities'
import type { FacilityInput } from '../../api/facilities'
import { ApiError } from '../../api/http'
import Icon from './Icon'

export default function CreateFacilityDialog({ onClose, onCreated }: { onClose: () => void; onCreated: (name: string) => void }) {
  const dialog = useRef<HTMLDialogElement>(null)
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState('')
  const [fields, setFields] = useState<Record<string, string>>({})
  const defaultTimezone = Intl.DateTimeFormat().resolvedOptions().timeZone || 'Australia/Sydney'

  useEffect(() => {
    const element = dialog.current
    element?.showModal()
    return () => element?.close()
  }, [])

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (saving) return
    const values = new FormData(event.currentTarget)
    const input = Object.fromEntries(['name', 'address', 'area', 'timezone'].map(key => [key, String(values.get(key) ?? '').trim()])) as FacilityInput
    const validation: Record<string, string> = {}
    for (const [key, value] of Object.entries(input)) if (!value) validation[key] = 'This field is required.'
    setFields(validation)
    setError('')
    if (Object.keys(validation).length) { setError('Please check the highlighted fields.'); return }
    setSaving(true)
    try { await createFacility(input); onCreated(input.name) }
    catch (error) {
      setError(error instanceof Error ? error.message : 'Unable to create your facility.')
      if (error instanceof ApiError) setFields(error.fields)
    } finally { setSaving(false) }
  }

  const field = (name: keyof FacilityInput, label: string, placeholder: string, maxLength: number, hint?: string) => <div className="owner-form-field">
    <label htmlFor={`facility-${name}`}>{label}<span aria-hidden="true"> *</span></label>
    <input id={`facility-${name}`} name={name} placeholder={placeholder} maxLength={maxLength} required disabled={saving}
      defaultValue={name === 'timezone' ? defaultTimezone : undefined}
      aria-invalid={Boolean(fields[name])} aria-describedby={fields[name] ? `${name}-error` : hint ? `${name}-hint` : undefined}
      autoComplete={name === 'address' ? 'street-address' : name === 'area' ? 'address-level2' : 'off'} />
    {fields[name] ? <span className="owner-field-error" id={`${name}-error`}>{fields[name]}</span> : hint && <small id={`${name}-hint`}>{hint}</small>}
  </div>

  return <dialog className="owner-dialog" ref={dialog} aria-labelledby="create-facility-title" onCancel={event => { event.preventDefault(); if (!saving) onClose() }}>
    <div className="owner-dialog-heading"><span className="owner-symbol"><Icon name="facility" size={25} /></span><button className="owner-icon-button" onClick={onClose} disabled={saving} aria-label="Close create facility"><Icon name="close" /></button></div>
    <h2 id="create-facility-title">A new place to play.</h2><p className="owner-dialog-intro">Add your facility to the CourtSlot directory. All fields are required.</p>
    <form onSubmit={submit} aria-busy={saving}>
      {field('name', 'Facility name', 'e.g. Harbour Sports Centre', 255)}
      {field('address', 'Street address', 'e.g. 12 Harbour Road', 255)}
      <div className="owner-form-grid">{field('area', 'Area / suburb', 'e.g. Sydney', 64)}{field('timezone', 'Timezone', 'Australia/Sydney', 64, 'Use a timezone such as Australia/Sydney or UTC.')}</div>
      {error && <div className="owner-alert" role="alert">{error}</div>}
      <div className="owner-form-note"><Icon name="globe" size={17} /><span>Your facility will appear in the shared directory.</span></div>
      <div className="owner-dialog-actions"><button type="button" className="owner-button owner-button-outline" onClick={onClose} disabled={saving}>Cancel</button><button type="submit" className="owner-button" disabled={saving}>{saving ? 'Creating facility…' : 'Create facility'}{!saving && <Icon name="arrow" size={17} />}</button></div>
    </form>
  </dialog>
}
