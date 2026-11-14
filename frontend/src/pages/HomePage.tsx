import SiteHeader from '../components/layout/SiteHeader'
import SiteFooter from '../components/layout/SiteFooter'
import HeroSection from '../components/home/HeroSection'
import PickleballSection from '../components/home/PickleballSection'
import JoinSection from '../components/home/JoinSection'
import './HomePage.css'

export default function HomePage() {
  return (
    <>
      <SiteHeader />
      <main id="main-content">
        <HeroSection />
        <PickleballSection />
        <JoinSection />
      </main>
      <SiteFooter />
    </>
  )
}

