import { StrictMode, useState, type ReactNode } from 'react'
import { createRoot } from 'react-dom/client'
import { BrowserRouter, Link, Navigate, Route, Routes, useLocation } from 'react-router-dom'
import { AuthProvider, useAuth } from './features/auth/AuthContext'
import { AuthPage } from './features/auth/AuthPage'
import { AccountAccessPage } from './features/auth/AccountAccessPage'
import { CommunityPage } from './components/CommunityPage'
import { ProfilePage } from './features/auth/ProfilePage'
import { Brand } from './components/Brand'
import { Home } from './components/Home'
import { DiscoverPage } from './features/social/DiscoverPage'
import { ModerationPage } from './features/moderation/ModerationPage'
import { Lobby } from './features/rooms/Lobby'
import { InvitePage } from './features/rooms/InvitePage'
import { RoomPage } from './features/rooms/RoomPage'
import { errorText } from './lib/api'
import './styles.css'

function Protected({ children }: { children: ReactNode }) {
  const { user, busy, unavailable } = useAuth()
  const location = useLocation()
  if (busy) return <main className="page" role="status">Opening Together…</main>
  if (unavailable) return <main className="page"><p role="alert">Together is temporarily unavailable.</p><button className="button" onClick={() => window.location.reload()}>Try again</button></main>
  if (!user) return <Navigate to={'/login?next=' + encodeURIComponent(location.pathname)} replace />
  return children
}

function Header() {
  const { user, signOut } = useAuth()
  const [error, setError] = useState('')
  return <>
    <header className="site-header"><div className="header-inner">
      <Brand />
      <nav aria-label="Main navigation">
        {user ? <><Link to="/rooms">Rooms</Link><Link to="/discover">Meet people</Link><Link to="/profile">Profile</Link><button className="button quiet" onClick={() => signOut().catch((err: unknown) => setError(errorText(err)))}>Sign out</button></>
          : <><Link to="/login">Sign in</Link><Link className="button quiet" to="/register">Join Together</Link></>}
      </nav>
    </div></header>
    {error && <p className="page error" role="alert">{error}</p>}
  </>
}

createRoot(document.getElementById('root')!).render(<StrictMode><BrowserRouter><AuthProvider>
  <Header />
  <Routes>
    <Route path="/" element={<Home />} />
    <Route path="/login" element={<AuthPage key="login" register={false} />} />
    <Route path="/register" element={<AuthPage key="register" register />} />
    <Route path="/community" element={<CommunityPage />} />
    <Route path="/forgot-password" element={<AccountAccessPage key="forgot" mode="forgot" />} />
    <Route path="/reset-password" element={<AccountAccessPage key="reset" mode="reset" />} />
    <Route path="/verify-email" element={<AccountAccessPage key="verify" mode="verify" />} />
    <Route path="/discover" element={<Protected><DiscoverPage /></Protected>} />
    <Route path="/moderation" element={<Protected><ModerationPage /></Protected>} />
    <Route path="/profile" element={<Protected><ProfilePage /></Protected>} />
    <Route path="/rooms" element={<Protected><Lobby /></Protected>} />
    <Route path="/rooms/:roomId" element={<Protected><RoomPage /></Protected>} />
    <Route path="/join/:code" element={<Protected><InvitePage /></Protected>} />
    <Route path="*" element={<main className="page"><h1>Page unavailable</h1><Link to="/">Return home</Link></main>} />
  </Routes>
<footer className="site-footer"><Link to="/community">Community and privacy</Link></footer>
</AuthProvider></BrowserRouter></StrictMode>)
