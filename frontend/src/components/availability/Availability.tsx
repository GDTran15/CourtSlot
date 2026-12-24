import { useCallback, useEffect, useMemo, useState } from 'react'
import { getAvailability } from '../../api/availability'
import type { Court } from '../../api/availability'
import { usePublicResource } from '../public/usePublicResource'
import { Loading, ReadError } from '../public/ReadState'
import { dateLabel, dateWindow, timeLabels } from './time'
import { duration, MAX_HOURS, selectRange, validSelection } from './selection'
import type { Selection } from './selection'
import ScheduleGrid from './ScheduleGrid'
import './availability.css'

type Facility = { facilityId: string; timezone: string }

export default function Availability({ facilityId, timezone }: Facility) {
  const [now, setNow] = useState(() => new Date())
  const [choice, setChoice] = useState('')
  useEffect(() => {
    const timer = window.setInterval(() => setNow(new Date()), 60_000)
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
    <Day key={facilityId + date} facilityId={facilityId} timezone={timezone} date={date} />
  </section>
}

function Day({ facilityId, timezone, date }: Facility & { date: string }) {
  const load = useCallback((signal: AbortSignal) => getAvailability(facilityId, date, timezone, signal),
    [facilityId, date, timezone])
  const { data, loading, error, reload } = usePublicResource(facilityId + date, load)
  const [range, setRange] = useState<Selection | 'expired' | null>(null)
  const [review, setReview] = useState(false)
  const courts = data && data !== 'closed' ? data.courts : null
  const time = useMemo(() => timeLabels(timezone, courts?.flatMap(court =>
    court.slots.flatMap(slot => [slot.startsAt, slot.endsAt])) ?? []), [courts, timezone])

  // Once invalidated by a refresh, a selection must never silently reappear.
  const selected = range === 'expired' ? null : range
  if (data && selected && !validSelection(courts ?? [], selected)) setRange('expired')

  function choose(next: Selection | null) {
    setReview(false)
    setRange(next)
  }

  if (loading) return <Loading>Loading availability…</Loading>
  if (error) return <ReadError error={error} resource="availability" onRetry={reload} />
  const court = courts?.find(item => item.courtId === selected?.courtId)
  const hasSlots = courts?.some(item => item.slots.length)
  const canSelect = courts?.some(item => item.slots.some(slot => slot.available))

  return <>
    <div className="av-tools">
      <p>{canSelect ? 'Drag to select 1–4 hours, or choose a start time and adjust the duration.' : dateLabel(date, 'long')}</p>
      <button className="public-button public-button-outline" onClick={() => { setReview(false); reload() }}>Refresh availability</button>
    </div>
    {range === 'expired' && <p className="av-notice" role="alert">Your previous selection is no longer available. Choose another time.</p>}
    {data === 'closed' ? <p className="public-state" role="status">The facility is closed on this date.</p>
      : !courts?.length ? <p className="public-state" role="status">No active courts at this facility.</p>
      : <>
        {!canSelect && <p className="public-state" role="status">No available hours on this date.</p>}
        {hasSlots && courts.length > 2 && <p className="av-hint">{courts.length} courts · Swipe sideways to see more</p>}
        {hasSlots && <ScheduleGrid courts={courts} time={time} selected={selected} onSelect={choose} />}
      </>}
    {selected && court && <Summary court={court} range={selected} date={date} time={time}
      review={review} onReview={setReview} onSelect={choose} />}
  </>
}

function Summary({ court, range, date, time, review, onReview, onSelect }: {
  court: Court; range: Selection; date: string; time: (value: string) => string
  review: boolean; onReview: (value: boolean) => void; onSelect: (value: Selection | null) => void
}) {
  const hours = duration(range)
  const first = court.slots.findIndex(slot => slot.startsAt === range.startsAt)
  const longer = selectRange(court, first, first + hours)
  return <section className="av-summary" aria-label="Selection summary">
    <div aria-live="polite">
      <p className="public-eyebrow">{review ? 'Review your time' : 'Your selection'}</p>
      <h3>{court.courtName} · {time(range.startsAt)} – {time(range.endsAt)}</h3>
      <p>{dateLabel(date, 'long')} · {hours} {hours === 1 ? 'hour' : 'hours'}</p>
      {review && <p>Online reservations are not available yet. This time has not been reserved.</p>}
    </div>
    <div className="av-actions">
      {!review && <>
        <button className="public-button public-button-outline" disabled={hours <= 1}
          onClick={() => onSelect(selectRange(court, first, first + hours - 2))}>− 1 hour</button>
        <button className="public-button public-button-outline" disabled={hours >= MAX_HOURS || longer?.endsAt === range.endsAt}
          onClick={() => onSelect(longer)}>+ 1 hour</button>
      </>}
      <button className="public-button public-button-outline" onClick={() => onSelect(null)}>Clear selection</button>
      <button className="public-button" onClick={() => onReview(!review)}>{review ? 'Edit selection' : 'Continue'}</button>
    </div>
  </section>
}
