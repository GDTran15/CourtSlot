import { useMemo, useRef } from 'react'
import type { PointerEvent } from 'react'
import type { Court } from '../../api/availability'
import { selectRange } from './selection'
import type { Selection } from './selection'

type Props = {
  courts: Court[]
  time: (instant: string) => string
  selected: Selection | null
  onSelect: (selection: Selection | null) => void
}

export default function ScheduleGrid({ courts, time, selected, onSelect }: Props) {
  const drag = useRef<{ pointer: number; court: Court; anchor: number; last: number } | null>(null)
  const tap = useRef(false)
  const { columns, rows } = useMemo(() => {
    const starts = new Map<number, string>()
    const columns = courts.map(court => {
      const indices = new Map<number, number>()
      court.slots.forEach((slot, index) => {
        const ms = Date.parse(slot.startsAt)
        starts.set(ms, slot.startsAt)
        indices.set(ms, index)
      })
      return { court, indices }
    })
    return { columns, rows: [...starts].sort(([a], [b]) => a - b) }
  }, [courts])

  function begin(event: PointerEvent<HTMLButtonElement>, court: Court, index: number) {
    if (!event.isPrimary || event.button !== 0) return
    tap.current = event.pointerType === 'touch'
    if (tap.current) return
    event.currentTarget.setPointerCapture(event.pointerId)
    drag.current = { pointer: event.pointerId, court, anchor: index, last: index }
    onSelect(selectRange(court, index))
  }

  function extend(event: PointerEvent<HTMLButtonElement>) {
    const current = drag.current
    if (!current || current.pointer !== event.pointerId) return
    const cell = document.elementFromPoint(event.clientX, event.clientY)?.closest<HTMLTableCellElement>('td[data-court]')
    if (!cell || cell.dataset.court !== current.court.courtId || !cell.dataset.index) return
    const index = Number(cell.dataset.index)
    if (index === current.last) return
    current.last = index
    onSelect(selectRange(current.court, current.anchor, index))
  }

  return <div className="av-scroll" tabIndex={0} role="region" aria-label="Scrollable court schedule">
    <table aria-label="Hourly court availability">
      <thead><tr><th scope="col">Time</th>{courts.map(court =>
        <th key={court.courtId} scope="col"><span>#{court.courtNumber}</span> {court.courtName}</th>)}</tr></thead>
      <tbody>{rows.map(([ms, instant]) => <tr key={ms}>
        <th scope="row">{time(instant)}</th>
        {columns.map(({ court, indices }) => {
          const index = indices.get(ms)
          if (index === undefined) return <td key={court.courtId} className="av-gap" aria-label="No slot">—</td>
          const slot = court.slots[index]
          const active = selected?.courtId === court.courtId && ms >= Date.parse(selected.startsAt) && ms < Date.parse(selected.endsAt)
          const label = slot.added ? 'Added' : !slot.available ? 'Unavailable' : active ? 'Selected' : 'Available'
          return <td key={court.courtId} data-court={court.courtId} data-index={index}>
            <button className="av-slot" data-added={slot.added} disabled={!slot.available} aria-pressed={active}
              aria-label={`#${court.courtNumber} ${court.courtName}, ${time(slot.startsAt)} to ${time(slot.endsAt)}, ${label}`}
              onPointerDown={event => begin(event, court, index)}
              onPointerMove={extend}
              onPointerUp={event => { extend(event); drag.current = null }}
              onLostPointerCapture={() => { drag.current = null }}
              onClick={event => {
                // Mouse/pen selection already finished on pointer up. Taps and keyboard use click.
                if (!event.detail || tap.current) {
                  onSelect(selectRange(court, index))
                }
              }}>
              <span aria-hidden="true">{active || slot.added ? '✓' : slot.available ? '+' : '–'}</span> {label}
            </button>
          </td>
        })}
      </tr>)}</tbody>
    </table>
  </div>
}
