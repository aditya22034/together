import { useEffect, useState, type FormEvent } from 'react'
import { ArrowUpRight } from 'lucide-react'
import { Link, Navigate, useNavigate, useSearchParams } from 'react-router-dom'
import { api, errorText } from '../../lib/api'
import { useAuth, type Profile } from './AuthContext'

export function AuthPage({ register }: { register: boolean }) {
  const { user, setUser } = useAuth()
  const [params] = useSearchParams()
  const navigate = useNavigate()
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [codeRequired, setCodeRequired] = useState(false)
  useEffect(() => {
    if (!register) return
    const options = new AbortController()
    api.get<{ codeRequired: boolean }>('/auth/options', { signal: options.signal })
      .then(({ data }) => setCodeRequired(data.codeRequired))
      .catch(() => { if (!options.signal.aborted) setCodeRequired(true) })
    return () => options.abort()
  }, [register])
  const next = params.get('next') ?? ''
  const destination = /^\/join\/[A-Za-z0-9_-]{32}$/.test(next) ? next : '/rooms'
  if (user) return <Navigate to={destination} replace />

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const values = Object.fromEntries(new FormData(event.currentTarget))
    setBusy(true)
    setError('')
    try {
      const { data } = await api.post<Profile>(register ? '/auth/register' : '/auth/login', values)
      setUser(data)
      navigate(destination, { replace: true })
    } catch (err) {
      setError(errorText(err))
    } finally {
      setBusy(false)
    }
  }

  return <main className="page centered">
    <div className="form-card surface">
      <p className="eyebrow">{register ? 'MAKE YOURSELF AT HOME' : 'GOOD TO SEE YOU'}</p>
      <h1>{register ? 'Create an account' : 'Welcome back'}</h1>
      <form onSubmit={submit} className="stack">
        {register && <label>Display name<input name="name" required maxLength={60} autoComplete="nickname" /></label>}
        <label>Email<input name="email" type="email" required maxLength={254} autoComplete="email" /></label>
        <label>Password<input name="password" type="password" required minLength={register ? 12 : undefined}
          maxLength={72} autoComplete={register ? 'new-password' : 'current-password'} /></label>
        {register && <label>Date of birth<input name="birthDate" type="date" required autoComplete="bday" />
          <small>You must be at least 18 years old to sign up.</small></label>}
        {register && codeRequired && <label>Registration code<input name="registrationCode" type="password" required maxLength={128} /></label>}
        {error && <p className="error" role="alert">{error}</p>}
        <button className="button primary" disabled={busy}>{busy ? 'Please wait…' : register ? 'Create account' : 'Sign in'}<ArrowUpRight size={16} /></button>
      </form>
      {register ? <p className="muted">Read our <Link to="/community">community and privacy guidelines</Link>.</p>
        : <Link to="/forgot-password">Forgot your password?</Link>}
      <p className="muted">{register ? 'Already have an account? ' : 'New to Together? '}
        <Link to={(register ? '/login' : '/register') + (destination === '/rooms' ? '' : '?next=' + encodeURIComponent(destination))}>
          {register ? 'Sign in' : 'Create an account'}
        </Link>
      </p>
    </div>
  </main>
}
