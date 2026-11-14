const features = [
  { name: 'Find your court', tag: 'ALL ABOUT PICKLEBALL', description: 'Keep your search focused on pickleball courts, whether you are learning your first dink or ready for a competitive game.' },
  { name: 'Make time to play', tag: 'A SLOT THAT FITS', description: 'An early practice or an after-work match? Start with a time slot that fits your day and make space for your next game.' },
  { name: 'Bring your crew', tag: 'SHARE THE COURT', description: 'Get your doubles team together or invite a friend to try pickleball. Turn your next court session into time well spent.' },
]

export default function PickleballSection() {
  return (
    <section className="pickleball-section container" id="pickleball" aria-labelledby="pickleball-heading">
      <div className="section-heading"><div><p className="eyebrow">PICKLEBALL. YOUR WAY.</p><h2 id="pickleball-heading">The right court.<br />The right time to play.</h2></div><p>Built around pickleball court slots,<br />from your first rally to your weekly game.</p></div>
      <div className="features-grid">
        {features.map((feature, index) => (
          <article className="feature-card" key={feature.name}>
            <div className="feature-card-top"><span>0{index + 1}</span></div>
            <div className="feature-lines" aria-hidden="true" />
            <div className="feature-card-copy"><p className="eyebrow">{feature.tag}</p><h3>{feature.name}</h3><p>{feature.description}</p></div>
          </article>
        ))}
      </div>
    </section>
  )
}
