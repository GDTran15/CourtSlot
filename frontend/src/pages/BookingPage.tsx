import { useCallback, useEffect, useRef, useState } from 'react'
import { Link, Navigate, useLocation, useNavigate } from 'react-router'
import { createBooking } from '../api/booking'
import type { BookingDraft, Receipt } from '../api/booking'
import { ApiError } from '../api/http'
import { listPublicCourts, priceLabel } from '../api/public'
import { useSession } from '../components/auth/useSession'
import { canStartBooking, duration } from '../components/availability/selection'
import { dateLabel } from '../components/availability/time'
import { usePublicResource } from '../components/public/usePublicResource'
import './BookingPage.css'

type Review = { draft: BookingDraft; account?: string; receipt?: Receipt }

export default function BookingPage() {
  const { state } = useLocation()
  if (!state?.draft?.items?.length) return <Navigate to="/facilities" replace />
  return <BookingReview key={state.draft.key} review={state} />
}

function BookingReview({ review }: { review: Review }) {
  const { draft, account, receipt } = review
  const { user, status } = useSession()
  const navigate = useNavigate()
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [now, setNow] = useState(Date.now)
  const submitting = useRef(false)
  const active = useRef(true)
  useEffect(() => {
    active.current = true
    const timer = window.setInterval(() => setNow(Date.now()), 30_000)
    return () => { active.current = false; window.clearInterval(timer) }
  }, [])

  const facility = '/facilities/' + encodeURIComponent(draft.facilityId)
  const load = useCallback((signal: AbortSignal) => receipt ? Promise.resolve([]) :
    listPublicCourts(draft.facilityId, signal), [draft.facilityId, receipt])
  const rates = usePublicResource(draft.key, load)
  const lines = draft.items.map(item => {
    const rate = rates.data?.find(court => court.id === item.courtId)?.price
    const hours = duration(item)
    return { item, hours, cost: rate === undefined ? null : Math.round(rate * 100) * hours }
  })
  const total = lines.every(line => line.cost !== null)
    ? lines.reduce((sum, line) => sum + (line.cost ?? 0), 0) / 100 : null
  const hours = lines.reduce((sum, line) => sum + line.hours, 0)
  const outsideWindow = draft.items.some(item => !canStartBooking(item.startsAt, now))
  const wrongAccount = user && account && user.email !== account
  const confirmed = receipt && user?.email === account
  const canSubmit = user && !user.isOwner && !wrongAccount && !receipt
    && (!!account || (!outsideWindow && total !== null))

  async function confirm() {
    if (!user || !canSubmit || submitting.current) return
    submitting.current = true
    setBusy(true)
    setError('')
    // Save the attempt in this history entry before sending. Reloading never submits automatically.
    const attempt = { draft, account: user.email }
    navigate('/booking', { replace: true, state: attempt })
    try {
      const result = await createBooking(draft)
      if (active.current) navigate('/booking', { replace: true, state: { ...attempt, receipt: result } })
    } catch (failure) {
      if (!active.current) return
      const code = failure instanceof ApiError ? failure.status : 0
      if (code === 400 || code === 403 || code === 404 || code === 409) {
        const message = failure instanceof Error ? failure.message : ''
        const pending = code === 409 && /still being processed/i.test(message)
        if (!pending) navigate('/booking', { replace: true, state: { draft } })
        setError(code === 409 && !/Idempotency-Key/i.test(message) && !pending ? 'This time is no longer available. Edit your selection to check the latest schedule.'
          : code === 404 ? 'A selected court is no longer available. Choose another court.' : message)
      } else if (code === 401) {
        setError('Please sign in again to check this booking.')
      } else {
        setError('We could not verify your booking. Retry here with the same details to avoid booking twice.')
      }
    } finally {
      submitting.current = false
      if (active.current) setBusy(false)
    }
  }

  return <div className="container booking-page">
    <p className="public-eyebrow">{confirmed ? 'Reservation receipt' : 'Your reservation'}</p>
    <h1>{confirmed ? 'Booking confirmed' : 'Review your booking'}</h1>
    <div className="booking-layout">
      <section className="booking-times" aria-label="Booking times">
        <h2>{draft.name}</h2>
        <p>Local times in {draft.timezone}</p>
        {lines.map(({ item, hours, cost }) => <div className="booking-line" key={item.courtId + item.startsAt}>
          <div><h3>{item.name}</h3><p>{dateLabel(item.date, 'long')}</p>
            <strong>{item.label}</strong> · {hours} {hours === 1 ? 'hour' : 'hours'}</div>
          {!receipt && cost !== null && <strong>{priceLabel(cost / 100)}</strong>}
        </div>)}
        {!busy && !account && !receipt && <div className="booking-links">
          <Link className="public-inline-link" to={facility} state={{ draft }} replace>Edit selection</Link>
          <Link className="public-inline-link" to={facility} replace>Clear selection</Link>
        </div>}
      </section>
      <section className="booking-total" aria-label="Booking summary" aria-busy={busy}>
        <p>{lines.length} {lines.length === 1 ? 'interval' : 'intervals'} · {hours} {hours === 1 ? 'hour' : 'hours'}</p>
        {confirmed && receipt ? <>
          <h2>Total price</h2><strong className="booking-price">{priceLabel(receipt.totalPrice)}</strong>
          <p role="status">Booking reference<br /><strong>{receipt.bookingId}</strong></p>
          <Link className="public-button" to={facility} replace>View updated schedule</Link>
        </> : <>
          {!receipt && <>
            <h2>Estimated total</h2>
            <strong className="booking-price">{total === null ? '—' : priceLabel(total)}</strong>
            {rates.loading ? <p>Loading rates…</p> : total === null ?
              <p>Rates unavailable. <button className="public-inline-link" onClick={rates.reload}>Retry rates</button></p>
              : <p>Final price is calculated when you confirm. Currency is unspecified.</p>}
          </>}
          {error && <p className="booking-warning" role="alert">{error}</p>}
          {!account && outsideWindow && <p className="booking-warning">Choose a start time at least 60 minutes and at most 7 days ahead.</p>}
          {status === 'loading' ? <p>Checking your session…</p>
            : !user ? <>
              <p>{account ? 'Sign in with the same account to continue.' : 'This time has not been reserved. Sign in to confirm.'}</p>
              <Link className="public-button" to="/login" state={{ review }} replace>Sign in to continue</Link>
            </> : user.isOwner || wrongAccount ?
              <p role="alert">{wrongAccount ? 'Sign in with the original account to continue.' : 'Sign in with a customer account to book.'}</p>
              : <>
                {account && !busy && !error && <p role="status">Your last request may have succeeded. Retry to retrieve its result.</p>}
                <button className="public-button" disabled={!canSubmit || busy} onClick={confirm}>
                  {busy ? 'Confirming…' : account ? 'Retry booking' : 'Confirm booking'}
                </button>
              </>}
        </>}
      </section>
    </div>
  </div>
}
