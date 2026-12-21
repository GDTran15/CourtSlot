import { useEffect, useRef } from 'react'
import { Outlet, useLocation } from 'react-router'
import SiteHeader from '../layout/SiteHeader'
import SiteFooter from '../layout/SiteFooter'
import '../../pages/HomePage.css'
import './public.css'

export default function PublicLayout() {
  const { pathname, search } = useLocation()
  const main = useRef<HTMLElement>(null)
  useEffect(() => { window.scrollTo(0, 0); main.current?.focus() }, [pathname, search])
  return <div className="public-app"><SiteHeader /><main id="main-content" ref={main} tabIndex={-1}><Outlet /></main><SiteFooter /></div>
}
