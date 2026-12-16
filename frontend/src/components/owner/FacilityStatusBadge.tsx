import type { FacilityStatus } from '../../api/facilities'

export default function FacilityStatusBadge({ status }: { status: FacilityStatus }) {
  const active = status === 'ACTIVE'
  const colors = active
    ? 'tw:bg-emerald-50 tw:text-emerald-800'
    : 'tw:bg-stone-100 tw:text-stone-600'

  return (
    <span className={`tw:inline-flex tw:items-center tw:gap-2 tw:rounded-full tw:px-3 tw:py-1 tw:text-xs tw:font-semibold ${colors}`}>
      <span aria-hidden="true" className="tw:size-1.5 tw:rounded-full tw:bg-current" />
      {active ? 'Active' : 'Inactive'}
    </span>
  )
}
