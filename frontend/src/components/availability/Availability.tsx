import { useCallback, useEffect, useMemo, useState } from 'react'
import { useLocation, useNavigate } from 'react-router'
import type { BookingTime } from '../../api/booking'
import { getAvailability } from '../../api/availability'
import type { Court } from '../../api/availability'
import { usePublicResource } from '../public/usePublicResource'
import { Loading, ReadError } from '../public/ReadState'
import { dateLabel, dateWindow, timeLabels } from './time'
import { canStartBooking, duration, MAX_HOURS, selectRange, validSelection } from './selection'
import type { Selection } from './selection'
import ScheduleGrid from './ScheduleGrid'
import './availability.css'

type Facility = { facilityId: string; timezone: string; name: string }

export default function Availability({ facilityId, timezone, name }: Facility) {
  const navigate = useNavigate()
  const { state } = useLocation()
  const initial = state?.draft?.facilityId === facilityId ? state.draft.items : []
  const [saved, setSaved] = useState<BookingTime[]>(initial)
  function review(items: BookingTime[]) {
    const draft = { facilityId, name, timezone, items, key: crypto.randomUUID() }
    navigate('/booking', { state: { draft } })
  }
  const [now, setNow] = useState(() => new Date())
  const [choice, setChoice] = useState<string>(initial[0]?.date ?? '')
  useEffect(() => {
    const timer = window.setInterval(() => setNow(new Date()), 15_000)
    return () => window.clearInterval(timer)
  }, [])
  let dates: string[]
  try { dates = dateWindow(timezone, now) }
  catch { return <p role="alert" className="public-state">The facility timezone is unavailable.</p> }
  const date = dates.includes(choice) ? choice : dates[0]

  return <section className="av" aria-labelledby="av-title">
    <div className="public-section-heading"><h2 id="av-title">Court availability</h2>
      <span>Times in {timezone}</span></div>
    <div role="group" aria-label="Choose a date" className="av-dates">
      {dates.map((day, index) => <button key={day} aria-pressed={day === date} onClick={() => setChoice(day)}>
        <span>{index ? new Date(day).toLocaleDateString('en-GB', { weekday: 'short', timeZone: 'UTC' }) : 'Today'}</span>
        <strong>{dateLabel(day)}</strong>
      </button>)}
    </div>
    <Day key={facilityId + date} facilityId={facilityId} timezone={timezone} date={date}
      now={now.getTime()} saved={saved} onAdd={item => setSaved([...saved, item])} onReview={review}
      onRemove={item => setSaved(saved.filter(entry => entry !== item))} />
  </section>
}

function Day({ facilityId, timezone, date, now, saved, onAdd, onRemove, onReview }: Omit<Facility, 'name'> & {
  date: string; now: number; saved: BookingTime[]; onRemove: (item: BookingTime) => void
  onAdd: (item: BookingTime) => void; onReview: (items: BookingTime[]) => void
}) {
  const load = useCallback((signal: AbortSignal) => getAvailability(facilityId, date, timezone, signal),
    [facilityId, date, timezone])
  const { data, loading, error, reload } = usePublicResource(facilityId + date, load)
  const [range, setRange] = useState<Selection | 'expired' | null>(null)
  const courts = useMemo(() => data && data !== 'closed' ? data.courts.map(court => ({
    ...court, slots: court.slots.map(slot => {
      const eligible = slot.available && canStartBooking(slot.startsAt, now)
      const added = saved.some(item => item.courtId === court.courtId
        && Date.parse(item.startsAt) < Date.parse(slot.endsAt) && Date.parse(item.endsAt) > Date.parse(slot.startsAt))
      return { ...slot, added: added && eligible, available: eligible && !added }
    }),
  })) : null, [data, saved, now])
  const time = useMemo(() => timeLabels(timezone, courts?.flatMap(court =>
    court.slots.flatMap(slot => [slot.startsAt, slot.endsAt])) ?? []), [courts, timezone])

  // Once invalidated by a refresh, a selection must never silently reappear.
  const selected = range === 'expired' ? null : range
  if (data && selected && !validSelection(courts ?? [], selected)) setRange('expired')

  function choose(next: Selection | null) {
    setRange(next)
  }

  if (loading) return <Loading>Loading availability…</Loading>
  if (error) return <ReadError error={error} resource="availability" onRetry={reload} />
  const court = courts?.find(item => item.courtId === selected?.courtId)
  const hasSlots = courts?.some(item => item.slots.length)

  const stale = saved.filter(item => !canStartBooking(item.startsAt, now)
    || (item.date === date && !validSelection(data && data !== 'closed' ? data.courts : [], item)))
  const first = courts?.flatMap(court => court.slots.filter(slot => slot.available))
    .sort((a, b) => Date.parse(a.startsAt) - Date.parse(b.startsAt))[0]

  return <>
    <div className="av-tools">
      <p>{first ? 'Drag to select 1–4 hours, or choose a start time and adjust the duration.' : dateLabel(date, 'long')}</p>
      <button className="public-button public-button-outline" onClick={reload}>Refresh availability</button>
    </div>
    {hasSlots && <p className="av-cutoff">Book at least 60 minutes ahead. {first && <>First available start on {dateLabel(date)} is {time(first.startsAt)} ({timezone}).</>}</p>}
    {range === 'expired' && <p className="av-notice" role="alert">Your previous selection is no longer available. Choose another time.</p>}
    {data === 'closed' ? <p className="public-state" role="status">The facility is closed on this date.</p>
      : !courts?.length ? <p className="public-state" role="status">No active courts at this facility.</p>
      : <>
        {!first && !saved.length && <p className="public-state" role="status">No available hours on this date.</p>}
        {hasSlots && courts.length > 2 && <p className="av-hint">{courts.length} courts · Swipe sideways to see more</p>}
        {hasSlots && <ScheduleGrid courts={courts} time={time} selected={selected} onSelect={choose} />}
      </>}
    {selected && court && <Summary blocked={stale.length > 0} court={court} range={selected} date={date} time={time}
      onReview={item => onReview([...saved, item])} onAdd={item => { onAdd(item); choose(null) }} onSelect={choose} />}
    {saved.length > 0 && <section className="av-basket" aria-label="Added times">
      <h3>Added times ({saved.length})</h3>
      {saved.map(item => <div key={item.courtId + item.startsAt}>
        <span><strong>{item.name}</strong> · {dateLabel(item.date)} · {item.label}
          {stale.includes(item) && <strong> · No longer available</strong>}</span>
        <button className="public-inline-link" aria-label={`Remove ${item.name} ${item.label}`}
          onClick={() => onRemove(item)}>Remove</button>
      </div>)}
      {!selected && <button className="public-button" disabled={stale.length > 0} onClick={() => onReview(saved)}>Review added times</button>}
    </section>}
  </>
}

function Summary({ blocked, court, range, date, time, onAdd, onReview, onSelect }: {
  blocked: boolean; court: Court; range: Selection; date: string; time: (value: string) => string
  onAdd: (item: BookingTime) => void; onReview: (item: BookingTime) => void; onSelect: (value: Selection | null) => void
}) {
  const item = { ...range, date, name: court.courtName, label: time(range.startsAt) + ' – ' + time(range.endsAt) }
  const hours = duration(range)
  const first = court.slots.findIndex(slot => slot.startsAt === range.startsAt)
  const longer = selectRange(court, first, first + hours)
  return <section className="av-summary" aria-label="Selection summary">
    <div aria-live="polite">
      <p className="public-eyebrow">Your selection</p>
      <h3>{court.courtName} · {time(range.startsAt)} – {time(range.endsAt)}</h3>
      <p>{dateLabel(date, 'long')} · {hours} {hours === 1 ? 'hour' : 'hours'}</p>
    </div>
    <div className="av-actions">
      <button className="public-button public-button-outline" disabled={hours <= 1}
        onClick={() => onSelect(selectRange(court, first, first + hours - 2))}>− 1 hour</button>
      <button className="public-button public-button-outline" disabled={hours >= MAX_HOURS || longer?.endsAt === range.endsAt}
        onClick={() => onSelect(longer)}>+ 1 hour</button>
      <button className="public-button public-button-outline" onClick={() => onSelect(null)}>Clear selection</button>
      <button className="public-button public-button-outline" onClick={() => onAdd(item)}>Add another time</button>
      <button className="public-button" disabled={blocked} onClick={() => onReview(item)}>Continue</button>
    </div>
  </section>
}
