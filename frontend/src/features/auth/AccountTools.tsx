import { useEffect, useState, type FormEvent } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { api, errorText } from '../../lib/api'
import type { Blocked } from '../social/types'
import { useAuth } from './AuthContext'

type Status = { verified: boolean; emailEnabled: boolean; emailRequired: boolean }
type ExportPage = { profile: object; birthDate: string; messages: object[]; nextBefore: string | null }

export function AccountTools() {
  const [status, setStatus] = useState<Status>()
  const [moderator, setModerator] = useState(false)
  const [blocked, setBlocked] = useState<Blocked[]>([])
  const [notice, setNotice] = useState('')
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  const [deleting, setDeleting] = useState(false)
  const navigate = useNavigate()
  const { setUser } = useAuth()

  useEffect(() => {
    const request = new AbortController()
    api.get<Status>('/account/status', { signal: request.signal }).then(({ data }) => setStatus(data))
      .catch((err: unknown) => { if (!request.signal.aborted) setError(errorText(err)) })
    api.get<{ moderator: boolean }>('/moderation/access', { signal: request.signal })
      .then(({ data }) => setModerator(data.moderator)).catch(() => {})
    api.get<Blocked[]>('/social/blocks', { signal: request.signal }).then(({ data }) => setBlocked(data)).catch(() => {})
    return () => request.abort()
  }, [])

  async function action(run: () => Promise<void>) {
    setError('')
    setNotice('')
    setBusy(true)
    try { await run() }
    catch (err) { setError(errorText(err)) }
    finally { setBusy(false) }
  }

  function exportData() {
    return action(async () => {
      let page = (await api.get<ExportPage>('/account/export')).data
      const result = { profile: page.profile, birthDate: page.birthDate, messages: [...page.messages] }
      while (page.nextBefore) {
        page = (await api.get<ExportPage>('/account/export', { params: { before: page.nextBefore } })).data
        result.messages.push(...page.messages)
      }
      const object = URL.createObjectURL(new Blob([JSON.stringify(result, null, 2)], { type: 'application/json' }))
      const link = document.createElement('a')
      link.href = object
      link.download = 'together-account.json'
      link.click()
      window.setTimeout(() => URL.revokeObjectURL(object), 1000)
      setNotice('Your account export is ready.')
    })
  }

  function erase(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const password = new FormData(event.currentTarget).get('password')
    void action(async () => {
      await api.post('/account/delete', { password })
      await api.post('/auth/logout').catch(() => {})
      setUser(null)
      navigate('/')
    })
  }

  return <section className="account-tools stack" aria-label="Account and safety">
    <h2>Account and safety</h2>
    {status?.emailEnabled && (status.verified ? <p>Email verified</p> : <div className="stack">
      <p>{status.emailRequired ? 'Verify your email to use discovery and Quick Play.' : 'Verify that this email belongs to you.'}</p>
      <button className="button quiet" disabled={busy} onClick={() => void action(async () => {
        await api.post('/account/verification'); setNotice('Check your inbox for a verification link.')
      })}>Send verification email</button>
    </div>)}
    {blocked.length > 0 && <div className="stack"><h3>Blocked profiles</h3>
      {blocked.map((person) => <div className="actions" key={person.id}><span>{person.name}</span>
        <button className="button quiet" disabled={busy} onClick={() => void action(async () => {
          await api.delete('/social/blocks/' + person.id)
          setBlocked((list) => list.filter((item) => item.id !== person.id))
        })}>Unblock</button></div>)}</div>}
    <div className="actions">
      <button className="button quiet" disabled={busy} onClick={() => void exportData()}>Export my data</button>
      <button className="button quiet" disabled={busy} onClick={() => setDeleting(!deleting)}>Delete account…</button>
    </div>
    {deleting && <form className="stack safety-form" onSubmit={erase}>
      <p>Deleting your account closes rooms you own, removes your profile and messages, and revokes your sessions.</p>
      <label>Confirm your password<input name="password" type="password" autoComplete="current-password" required maxLength={72} /></label>
      <button className="button danger" disabled={busy}>Permanently delete account</button>
    </form>}
    {notice && <p role="status">{notice}</p>}{error && <p role="alert" className="error">{error}</p>}
    {moderator && <Link to="/moderation">Open moderation dashboard</Link>}
  </section>
}
