import { Link } from 'react-router'

export default function JoinSection() {
  return (
    <section className="join-section container" id="join" aria-labelledby="join-heading">
      <div><p className="eyebrow">MEET YOU AT COURTSLOT</p><h2 id="join-heading">Busy schedule?<br />Make a slot for pickleball.</h2><p>Your next pickleball game starts here. Join CourtSlot today.</p></div>
      <Link className="button" to="/signup">Create account <span aria-hidden="true">↗</span></Link>
    </section>
  )
}
