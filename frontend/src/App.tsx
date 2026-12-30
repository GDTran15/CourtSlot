import { Link, Route, Routes } from 'react-router'
import HomePage from './pages/HomePage'
import { useEffect } from 'react'
import { auth } from './api/auth'
import OwnerLayout from './components/owner/OwnerLayout'
import OwnerHomePage from './pages/owner/OwnerHomePage'
import FacilitiesPage from './pages/owner/FacilitiesPage'
import LoginPage from './pages/LoginPage'
import SignUpPage from './pages/SignUpPage'
import BookingPage from './pages/BookingPage'
import PublicLayout from './components/public/PublicLayout'
import PublicFacilitiesPage from './pages/PublicFacilitiesPage'
import PublicFacilityPage from './pages/PublicFacilityPage'

export default function App() {
  useEffect(() => { void auth.initialize() }, [])
  return (
    <Routes>
      <Route path="/" element={<HomePage />} />
      <Route path="/login" element={<LoginPage />} />
      <Route path="/signup" element={<SignUpPage />} />
      <Route element={<PublicLayout />}>
        <Route path="/booking" element={<BookingPage />} />
        <Route path="/facilities" element={<PublicFacilitiesPage />} />
        <Route path="/facilities/:facilityId" element={<PublicFacilityPage />} />
        <Route path="/facilities/:facilityId/courts/:courtId" element={<PublicFacilityPage />} />
      </Route>
      <Route path="/owner" element={<OwnerLayout />}>
        <Route index element={<OwnerHomePage />} />
        <Route path="facilities" element={<FacilitiesPage />} />
      </Route>
      <Route path="*" element={<main className="container not-found"><h1>Page not found.</h1><Link to="/">Back to home</Link></main>} />
    </Routes>
  )
}


