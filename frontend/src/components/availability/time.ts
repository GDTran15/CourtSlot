import { facilityTimeZone } from '../../facilityTimeZone.ts'

export function dateWindow(zone: string, now = new Date(), days = 7) {
  const timeZone = facilityTimeZone(zone)
  const today = new Intl.DateTimeFormat('en-CA', { timeZone, year: 'numeric', month: '2-digit', day: '2-digit' }).format(now)
  // Increment calendar dates independently of 23- and 25-hour local days.
  const day = new Date(today + 'T00:00:00Z')
  return Array.from({ length: days }, () => {
    const date = day.toISOString().slice(0, 10)
    day.setUTCDate(day.getUTCDate() + 1)
    return date
  })
}

export function dateLabel(date: string, style: 'short' | 'long' = 'short') {
  return new Intl.DateTimeFormat('en-GB', { timeZone: 'UTC', day: 'numeric', month: style,
    ...(style === 'long' && { weekday: 'long', year: 'numeric' }) }).format(new Date(date))
}

export function timeLabels(zone: string, instants: string[]) {
  const timeZone = facilityTimeZone(zone)
  const options: Intl.DateTimeFormatOptions = { timeZone, hourCycle: 'h23', hour: '2-digit', minute: '2-digit' }
  if (instants.some(value => new Date(value).getUTCSeconds())) options.second = '2-digit'
  const clock = new Intl.DateTimeFormat('en-GB', options)
  const offsetClock = new Intl.DateTimeFormat('en-GB', { ...options, timeZoneName: 'shortOffset' })
  const labels = new Map<string, string>()
  const seen = new Map<string, number>()
  const repeated = new Set<string>()
  for (const value of new Set(instants)) {
    const ms = Date.parse(value), label = clock.format(ms)
    labels.set(value, label)
    if (seen.has(label) && seen.get(label) !== ms) repeated.add(label)
    seen.set(label, ms)
  }
  for (const [value, label] of labels) {
    if (repeated.has(label)) labels.set(value, offsetClock.format(Date.parse(value)))
  }
  return (value: string) => labels.get(value) ?? clock.format(Date.parse(value))
}
