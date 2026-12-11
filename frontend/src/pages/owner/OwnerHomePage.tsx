import { Link } from 'react-router'
import Icon from '../../components/owner/Icon'
import { useFacilityPage } from '../../components/owner/useFacilityPage'

export default function OwnerHomePage() {
  const { data, loading, error, reload } = useFacilityPage(0)
  return <>
    <div className="owner-page-heading"><div><p className="owner-eyebrow">YOUR OWNER WORKSPACE</p><h1>Welcome back.</h1><p>A little less admin. A lot more room to play.</p></div><span className="owner-role-badge"><span />Owner account</span></div>
    <section className="owner-hero" aria-labelledby="owner-hero-title">
      <div className="owner-hero-copy"><p className="owner-eyebrow">GREAT GAMES START WITH A PLACE</p><h2 id="owner-hero-title">Your next great venue<br />starts here.</h2><p>Add your facility to CourtSlot and give your community another place to come together.</p><Link className="owner-button owner-button-lime" to="/owner/facilities?create=1"><Icon name="plus" size={18} />Add a facility<Icon name="arrow" size={18} /></Link></div>
      <div className="owner-court-art" aria-hidden="true"><div className="owner-court-outline"><div /><span /></div><i className="owner-court-ball" /><span className="owner-art-label">BUILT FOR MORE PLAY</span></div>
    </section>
    <div className="owner-quick-grid">
      <Link className="owner-quick-card" to="/owner/facilities?create=1"><span className="owner-symbol"><Icon name="plus" size={24} /></span><div><h3>Add a new facility</h3><p>Start with the name, location and timezone.</p></div><Icon name="arrow" /></Link>
      <Link className="owner-quick-card" to="/owner/facilities"><span className="owner-symbol owner-symbol-sand"><Icon name="facility" size={24} /></span><div><h3>Explore the directory</h3><p>See the latest facilities across CourtSlot.</p></div><Icon name="arrow" /></Link>
    </div>
    <section className="owner-panel" aria-labelledby="recent-facilities-title">
      <div className="owner-panel-heading"><div><p className="owner-eyebrow">THE COURTSLOT COMMUNITY</p><h2 id="recent-facilities-title">Recently added facilities</h2><p>New places in the shared directory, from all owners.</p></div><Link className="owner-text-link" to="/owner/facilities">View directory <Icon name="arrow" size={17} /></Link></div>
      {loading ? <div className="owner-state" role="status"><span className="owner-spinner" />Loading facilities…</div>
        : error ? <div className="owner-state"><p role="alert">{error}</p><button className="owner-button owner-button-outline" onClick={reload}>Try again</button></div>
        : !data?.content.length ? <div className="owner-state"><span className="owner-symbol"><Icon name="facility" size={28} /></span><h3>Room for the first facility.</h3><p>Add a place and help get the community playing.</p><Link className="owner-text-link" to="/owner/facilities?create=1">Add a facility <Icon name="arrow" size={17} /></Link></div>
        : <div className="owner-recent-list">{data.content.slice(0, 3).map((facility, index) => <div className="owner-recent-row" key={facility.id}><span className={`owner-venue-mark owner-venue-mark-${index % 3}`}><Icon name="facility" size={23} /></span><div className="owner-recent-name"><h3>{facility.name}</h3><p>{facility.address}</p></div><span className="owner-area"><Icon name="pin" size={15} />{facility.area}</span><time dateTime={facility.createdAt}>{new Date(facility.createdAt).toLocaleDateString('en-AU', { day: 'numeric', month: 'short', year: 'numeric' })}</time></div>)}</div>}
    </section>
  </>
}
