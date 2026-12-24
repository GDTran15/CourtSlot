// Java ZoneId accepts prefixed offsets such as GMT+11. Intl expects +11:00.
// Keep region IDs intact so their daylight saving rules still apply.
export function facilityTimeZone(zone: string) {
  if (zone === 'Z' || zone === 'UT') return 'UTC'
  const offset = /^(?:GMT|UTC|UT)?([+-])(\d{1,2})(?::?(\d{2}))?$/.exec(zone)
  if (!offset) return zone
  const [, sign, hours, minutes = '00'] = offset
  return `${sign}${hours.padStart(2, '0')}:${minutes}`
}
