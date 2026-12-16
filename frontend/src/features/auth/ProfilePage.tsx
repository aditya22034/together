import { useState, type FormEvent } from 'react'
import { api, errorText } from '../../lib/api'
import { AccountTools } from './AccountTools'
import { useAuth, type Profile } from './AuthContext'

export function ProfilePage() {
  const { user, setUser } = useAuth()
  const [status, setStatus] = useState('')
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  if (!user) return null

  async function save(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setStatus('')
    setError('')
    setBusy(true)
    try {
      const { data } = await api.put<Profile>('/me', Object.fromEntries(new FormData(event.currentTarget)))
      setUser(data)
      setStatus('Profile updated.')
    } catch (err) {
      setError(errorText(err))
    } finally {
      setBusy(false)
    }
  }

  return <main className="page centered"><div className="form-card surface">
    <h1>Your profile</h1><p className="muted">{user.email}</p>
    <form className="stack" onSubmit={save}>
      <label>Display name<input name="name" required maxLength={60} defaultValue={user.name} /></label>
      <label>Bio<textarea name="bio" maxLength={300} defaultValue={user.bio} /></label>
      <label>Avatar URL<input name="avatarUrl" type="url" maxLength={500} defaultValue={user.avatarUrl ?? ''} placeholder="https://" /></label>
      <label>Interests<input name="interests" maxLength={160} defaultValue={user.interests} placeholder="Music, walking, board games" /></label>
      {error && <p role="alert" className="error">{error}</p>}{status && <p role="status">{status}</p>}
      <button className="button primary" disabled={busy}>{busy ? 'Saving…' : 'Save profile'}</button>
    </form>
    <AccountTools />
  </div></main>
}
