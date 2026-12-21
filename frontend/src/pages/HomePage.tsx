import SiteHeader from '../components/layout/SiteHeader'
import SiteFooter from '../components/layout/SiteFooter'
import HeroSection from '../components/home/HeroSection'
import PickleballSection from '../components/home/PickleballSection'
import JoinSection from '../components/home/JoinSection'
import './HomePage.css'
import { useEffect } from 'react'
import { useLocation } from 'react-router'

export default function HomePage() {
  const { hash } = useLocation()
  useEffect(() => {
    if (hash === '#pickleball' || hash === '#join') document.getElementById(hash.slice(1))?.scrollIntoView()
  }, [hash])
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

