import type { Facility } from '../../api/facilities'
import FacilityStatusBadge from './FacilityStatusBadge'
import Icon from './Icon'

type FacilityListProps = {
  facilities: Facility[]
  onEdit: (facility: Facility) => void
  onChangeStatus: (facility: Facility) => void
  onAddCourt: (facility: Facility) => void
  onManageCourts: (facility: Facility) => void
  onHours: (facility: Facility) => void
}

// Presentation only: the page/hook own fetching, pagination and errors.
export default function FacilityList({ facilities, onEdit, onChangeStatus, onAddCourt, onManageCourts, onHours }: FacilityListProps) {
  return (
    <>
      <div className="tw:hidden tw:md:block">
        <table className="tw:w-full tw:table-fixed tw:border-collapse tw:text-left tw:text-sm">
          <caption className="tw:sr-only">Your facilities, locations, timezones and status</caption>
          <thead className="tw:bg-[#fafbf7] tw:text-xs tw:text-[#66735f]">
            <tr>
              <th scope="col" className="tw:w-[36%] tw:px-6 tw:py-4">Facility</th>
              <th scope="col" className="tw:w-[28%] tw:px-6 tw:py-4">Area &amp; timezone</th>
              <th scope="col" className="tw:w-[16%] tw:px-3 tw:py-4">Status</th>
              <th scope="col" className="tw:px-3 tw:py-4">Actions</th>
            </tr>
          </thead>
          <tbody>
            {facilities.map(facility => (
              <tr key={facility.id} className="tw:border-0 tw:border-t tw:border-solid tw:border-[#e7ebdf]">
                <td className="tw:px-6 tw:py-5">
                  <div className="tw:flex tw:items-center tw:gap-4">
                    <span className="owner-venue-mark" aria-hidden="true"><Icon name="facility" size={23} /></span>
                    <div className="tw:min-w-0 tw:break-words">
                      <strong className="tw:block tw:font-semibold">{facility.name}</strong>
                      <span className="tw:mt-1 tw:block tw:text-xs tw:text-[#66735f]">{facility.address}</span>
                    </div>
                  </div>
                </td>
                <td className="tw:break-words tw:px-6 tw:py-5">
                  <span className="tw:block">{facility.area}</span>
                  <span className="tw:mt-1 tw:block tw:text-xs tw:text-[#66735f]">{facility.timezone}</span>
                </td>
                <td className="tw:px-3 tw:py-5"><FacilityStatusBadge status={facility.status} /></td>
                <td className="tw:px-3 tw:py-5">
                  {facility.canEdit && <div className="tw:flex tw:flex-wrap tw:gap-2">
                    <button type="button" className="owner-page-button tw:min-h-11"
                      aria-label={`Opening hours at ${facility.name}`} onClick={() => onHours(facility)}>Opening hours</button>
                    <button type="button" className="owner-page-button tw:min-h-11"
                      aria-label={`Manage courts at ${facility.name}`} onClick={() => onManageCourts(facility)}>Manage courts</button>
                    <button type="button" className="owner-page-button tw:min-h-11"
                      aria-label={`Add court to ${facility.name}`} onClick={() => onAddCourt(facility)}>Add court</button>
                    <button type="button" className="owner-page-button tw:min-h-11"
                      aria-label={`Edit ${facility.name}`} onClick={() => onEdit(facility)}>Edit</button>
                    <button type="button" className="owner-page-button tw:min-h-11"
                      aria-label={`${facility.status === 'ACTIVE' ? 'Deactivate' : 'Activate'} ${facility.name}`}
                      onClick={() => onChangeStatus(facility)}>{facility.status === 'ACTIVE' ? 'Deactivate' : 'Activate'}</button>
                  </div>}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
      <ul className="tw:m-0 tw:list-none tw:p-0 tw:md:hidden" aria-label="Your facilities">
        {facilities.map(facility => (
          <li key={facility.id} className="tw:border-0 tw:border-b tw:border-solid tw:border-[#e7ebdf] tw:p-5 tw:last:border-b-0">
            <div className="tw:mb-3 tw:flex tw:flex-wrap tw:items-start tw:justify-between tw:gap-3">
              <h3 className="tw:min-w-0 tw:break-words tw:text-base tw:font-semibold">{facility.name}</h3>
              <FacilityStatusBadge status={facility.status} />
            </div>
            <p className="tw:break-words tw:text-sm tw:text-[#66735f]">{facility.address}</p>
            <dl className="tw:mb-0 tw:mt-4 tw:grid tw:grid-cols-[auto_minmax(0,1fr)] tw:gap-x-4 tw:gap-y-2 tw:text-xs">
              <dt className="tw:text-[#66735f]">Area</dt>
              <dd className="tw:m-0 tw:break-words tw:text-right">{facility.area}</dd>
              <dt className="tw:text-[#66735f]">Timezone</dt>
              <dd className="tw:m-0 tw:break-words tw:text-right">{facility.timezone}</dd>
            </dl>
            {facility.canEdit && <div className="tw:mt-4 tw:flex tw:flex-wrap tw:gap-2">
              <button type="button" className="owner-button owner-button-outline tw:flex-1"
                aria-label={`Opening hours at ${facility.name}`} onClick={() => onHours(facility)}>Opening hours</button>
              <button type="button" className="owner-button owner-button-outline tw:flex-1"
                aria-label={`Manage courts at ${facility.name}`} onClick={() => onManageCourts(facility)}>Manage courts</button>
              <button type="button" className="owner-button owner-button-outline tw:flex-1"
                aria-label={`Add court to ${facility.name}`} onClick={() => onAddCourt(facility)}>Add court</button>
              <button type="button" className="owner-button owner-button-outline tw:flex-1"
                aria-label={`Edit ${facility.name}`} onClick={() => onEdit(facility)}>Edit facility</button>
              <button type="button" className="owner-button owner-button-outline tw:flex-1"
                aria-label={`${facility.status === 'ACTIVE' ? 'Deactivate' : 'Activate'} ${facility.name}`}
                onClick={() => onChangeStatus(facility)}>{facility.status === 'ACTIVE' ? 'Deactivate' : 'Activate'}</button>
            </div>}
          </li>
        ))}
      </ul>
    </>
  )
}
