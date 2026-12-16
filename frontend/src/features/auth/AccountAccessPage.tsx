import { useState, type FormEvent } from 'react'
import { Link } from 'react-router-dom'
import { api, errorText } from '../../lib/api'
import { useAuth } from './AuthContext'

type Mode = 'forgot' | 'reset' | 'verify'

export function AccountAccessPage({ mode }: { mode: Mode }) {
  const { setUser } = useAuth()
  const [token] = useState(() => window.location.hash.slice(1))
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [done, setDone] = useState(false)
  const needsToken = mode !== 'forgot'
  const title = mode === 'forgot' ? 'Reset your password' : mode === 'reset' ? 'Choose a new password' : 'Verify your email'
  const invalid = needsToken && !/^[A-Za-z0-9_-]{43}$/.test(token)

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (invalid) return
    const data = Object.fromEntries(new FormData(event.currentTarget))
    setBusy(true)
    setError('')
    try {
      if (mode === 'forgot') await api.post('/auth/password/forgot', data)
      if (mode === 'verify') await api.post('/auth/verify-email', { token })
      if (mode === 'reset') {
        await api.post('/auth/password/reset', { token, password: data.password })
        await api.post('/auth/logout').catch(() => {})
        setUser(null)
      }
      if (needsToken) window.history.replaceState(null, '', location.pathname)
      setDone(true)
    } catch (err) {
      setError(errorText(err))
    } finally {
      setBusy(false)
    }
  }

  return <main className="page centered"><div className="form-card surface">
    <h1>{title}</h1>
    {done ? <p role="status">{mode === 'forgot' ? 'If an account exists for that email, a reset link will be sent.'
      : mode === 'reset' ? 'Password updated. Sign in with your new password.' : 'Email verified. You can now use discovery and Quick Play.'}</p>
      : invalid ? <p role="alert" className="error">This link is missing or invalid. Request a new link.</p>
        : <form className="stack" onSubmit={submit}>
          {mode === 'forgot' && <label>Email<input name="email" type="email" autoComplete="email" required maxLength={254} /></label>}
          {mode === 'reset' && <label>New password<input name="password" type="password" autoComplete="new-password" minLength={12} maxLength={72} required /></label>}
          {error && <p role="alert" className="error">{error}</p>}
          <button className="button primary" disabled={busy}>{mode === 'verify' ? 'Verify email' : mode === 'forgot' ? 'Send reset link' : 'Save new password'}</button>
        </form>}
    <Link to={mode === 'verify' ? '/profile' : '/login'}>{mode === 'verify' ? 'Go to profile' : 'Back to sign in'}</Link>
  </div></main>
}
