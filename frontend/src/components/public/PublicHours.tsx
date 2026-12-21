import { useCallback } from 'react'
import { getPublicHours, localTimeLabel } from '../../api/public'
import { weekdays } from '../../api/facilityHours'
import { usePublicResource } from './usePublicResource'
import { Loading, ReadError } from './ReadState'

export default function PublicHours({ facilityId, timezone }: { facilityId: string; timezone: string }) {
  const load = useCallback((signal: AbortSignal) => getPublicHours(facilityId, signal), [facilityId])
  const { data, error, loading, reload } = usePublicResource(`hours-${facilityId}`, load)
  return <section className="public-hours" aria-labelledby="public-hours-title" aria-busy={loading}>
    <p className="public-eyebrow">PLAN YOUR VISIT</p>
    <h2 id="public-hours-title">Opening hours</h2>
    <p className="public-hours-zone">Local time in <strong>{timezone}</strong></p>
    {loading && <Loading>Loading opening hours…</Loading>}
    {error && <ReadError error={error} resource="opening hours" onRetry={reload} />}
    {data && <>
      {data.every(day => !day.open) && <p className="public-closed-week">Closed all week</p>}
      <table className="public-hours-table">
        <caption className="tw:sr-only">Weekly operating hours in {timezone}</caption>
        <thead className="tw:sr-only"><tr><th scope="col">Day</th><th scope="col">Hours</th></tr></thead>
        <tbody>{data.map(day => <tr key={day.dayOfWeek}>
          <th scope="row">{weekdays[day.dayOfWeek - 1]}</th>
          <td>{day.open ? <><time>{localTimeLabel(day.opensAt!)}</time><span aria-hidden="true"> – </span><span className="tw:sr-only"> to </span><time>{localTimeLabel(day.closesAt!)}</time></> : <span className="public-closed">Closed</span>}</td>
        </tr>)}</tbody>
      </table>
    </>}
    <p className="public-hours-note">These are regular operating hours, not available booking times.</p>
  </section>
}
