import { Link } from 'react-router'

export default function HeroSection() {
  return (
    <section className="hero-section container" aria-labelledby="hero-heading">
      <div className="hero-copy">
        <p className="eyebrow">● YOUR NEXT PICKLEBALL GAME STARTS HERE</p>
        <h1 id="hero-heading">Your court.<br />Your slot.<br /><span>Your game.</span></h1>
        <p className="hero-description">Make room for more pickleball. CourtSlot is your starting point for finding a court slot that fits your schedule and getting your crew together.</p>
        <div className="hero-actions"><Link className="button" to="/facilities">Browse facilities <span aria-hidden="true">↗</span></Link><a className="text-link" href="#pickleball">Explore CourtSlot ↓</a></div>
        <p className="hero-note">◎ One sport. Your time. More time on court.</p>
      </div>
      <div className="court-scene" role="img" aria-label="Illustration of a green pickleball court and a perforated pickleball">
        <div className="scene-label">THE PICKLEBALL COURT IS CALLING <span>↗</span></div>
        <div className="court"><div className="court-inner" /><div className="court-net" /></div>
        <div className="pickleball-ball" />
        <div className="scene-caption"><span>Make time to play.<br /><strong>Meet you on the pickleball court.</strong></span></div>
      </div>
    </section>
  )
}
