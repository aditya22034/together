import { useEffect, useState, type FormEvent } from 'react'
import { DoorOpen, Search, UserPlus, UsersRound } from 'lucide-react'
import { Link, useNavigate } from 'react-router-dom'
import { api, errorText } from '../../lib/api'
import { SafetyActions } from '../moderation/SafetyActions'
import { QuickPlay } from './QuickPlay'
import type { Connection, Person } from './types'
import './social.css'

function Avatar({ name }: { name: string }) {
  return <span className="social-avatar" aria-hidden>{Array.from(name.trim()).slice(0, 1).join('').toUpperCase()}</span>
}

export function DiscoverPage() {
  const navigate = useNavigate()
  const [query, setQuery] = useState('')
  const [term, setTerm] = useState('')
  const [people, setPeople] = useState<Person[]>([])
  const [connections, setConnections] = useState<Connection[]>([])
  const [visible, setVisible] = useState<boolean>()
  const [tab, setTab] = useState<'people' | 'connections'>('people')
  const [reload, setReload] = useState(0)
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  const [loading, setLoading] = useState(true)
  const [verification, setVerification] = useState(false)
  const inbound = connections.filter((item) => item.state === 'PENDING' && item.incoming)
  const approved = connections.filter((item) => item.state === 'ACCEPTED')
  const outbound = connections.filter((item) => item.state === 'PENDING' && !item.incoming)

  function refresh() { setReload((value) => value + 1) }

  useEffect(() => {
    const task = new AbortController()
    api.get<{ discoverable: boolean }>('/social/visibility', { signal: task.signal })
      .then(({ data }) => { setVisible(data.discoverable); setVerification(false) })
      .catch((err: unknown) => { if (!task.signal.aborted) {
        const message = errorText(err)
        setVerification(message.includes('Verify your email'))
        setError(message)
      } })
    return () => task.abort()
  }, [reload])

  useEffect(() => {
    const task = new AbortController()
    setLoading(true)
    api.get<Person[]>('/social/people', { params: { q: term }, signal: task.signal })
      .then(({ data }) => setPeople(data))
      .catch((err: unknown) => { if (!task.signal.aborted) setError(errorText(err)) })
      .finally(() => { if (!task.signal.aborted) setLoading(false) })
    return () => task.abort()
  }, [term, reload])

  useEffect(() => {
    const task = new AbortController()
    async function load() {
      try {
        const { data } = await api.get<Connection[]>('/social/connections', { signal: task.signal })
        if (!task.signal.aborted) setConnections(data)
      } catch {
        // Search and visibility display initial access or connectivity errors.
      }
    }
    void load()
    const interval = window.setInterval(() => { if (!document.hidden) void load() }, 15_000)
    return () => { task.abort(); window.clearInterval(interval) }
  }, [reload])

  async function action(request: () => Promise<unknown>) {
    setBusy(true)
    setError('')
    try { await request(); refresh() }
    catch (err) { setError(errorText(err)) }
    finally { setBusy(false) }
  }

  function search(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setError('')
    if (term === query.trim()) refresh()
    else setTerm(query.trim())
  }

  function hangout(person: string) {
    void action(async () => {
      const { data } = await api.post<{ id: string }>('/social/hangouts/' + person)
      navigate('/rooms/' + data.id)
    })
  }

  const decide = (id: string, accept: boolean) => void action(() => api.put('/social/connections/' + id, { accept }))
  if (verification) return <main className="page lobby"><h1>Meet people</h1><p>{error}</p><Link to="/profile" className="button primary">Verify email from your profile</Link></main>

  return <main className="page discovery">
    <header className="discover-header"><div><h1>Meet people</h1><p>Find someone with a shared interest or start with a game.</p></div>
      {visible !== undefined && <label className="visibility-control"><input type="checkbox" checked={visible} disabled={busy}
        onChange={(event) => {
          const next = event.target.checked
          setVisible(next)
          void action(async () => {
            try {
              const { data } = await api.put<{ discoverable: boolean }>('/social/visibility', { discoverable: next })
              setVisible(data.discoverable)
            } catch (err) {
              setVisible(visible)
              throw err
            }
          })
        }} />Show my profile in search</label>}</header>
    <QuickPlay />
    {error && <p className="error" role="alert">{error}</p>}
    <div className="discover-tabs actions">
      <button className={'button ' + (tab === 'people' ? 'primary' : 'quiet')} onClick={() => setTab('people')} aria-pressed={tab === 'people'}><Search size={17} />Find people</button>
      <button className={'button ' + (tab === 'connections' ? 'primary' : 'quiet')} onClick={() => setTab('connections')} aria-pressed={tab === 'connections'}>
        <UsersRound size={17} />Connections{inbound.length ? ' (' + inbound.length + ' new)' : ''}
      </button>
    </div>
    {tab === 'people' ? <>
      <form className="inline-form find-form" onSubmit={search}><input aria-label="Search by name or interest" maxLength={80}
        placeholder="Search by name or interest" value={query} onChange={(event) => setQuery(event.target.value)} />
        <button className="button quiet"><Search size={16} />Search</button></form>
      {loading ? <p role="status">Searching…</p> : <div className="people-grid">
        {!people.length && <p className="muted">No profiles found. Try a different name or interest, or find someone in Quick Play.</p>}
        {people.map((person) => <article key={person.id} className="surface person-card">
          <div className="person-heading"><Avatar name={person.name} /><h2>{person.name}</h2></div>
          {person.bio && <p>{person.bio}</p>}
          {person.interests && <p className="muted">{person.interests}</p>}
          <div className="actions">
            {person.state === 'ACCEPTED' ? <button className="button primary" disabled={busy} onClick={() => hangout(person.id)}><DoorOpen size={17} />Open hangout</button>
              : person.state === 'PENDING' && person.incoming && person.connectionId
                ? <button className="button primary" disabled={busy} onClick={() => decide(person.connectionId!, true)}>Accept request</button>
                : person.state === 'PENDING' ? <span className="muted">Request sent</span>
                  : person.state !== 'DECLINED' && <button className="button quiet" disabled={busy}
                    onClick={() => void action(() => api.post('/social/connections/' + person.id))}><UserPlus size={16} />Connect</button>}
          </div>
          <SafetyActions id={person.id} name={person.name} onBlock={refresh} />
        </article>)}
      </div>}
    </> : <div className="connection-list">
      {!connections.length && <p className="muted">No connections yet. Search for people or try Quick Play to meet someone.</p>}
      {inbound.map((item) => <article className="surface connection-row" key={item.id}><Avatar name={item.name} /><strong>{item.name}</strong>
        <div className="actions"><button className="button primary" disabled={busy} onClick={() => decide(item.id, true)}>Accept</button>
          <button className="button quiet" disabled={busy} onClick={() => decide(item.id, false)}>Decline</button></div></article>)}
      {approved.map((item) => <article className="surface connection-row" key={item.id}><Avatar name={item.name} /><strong>{item.name}</strong>
        <button className="button primary" disabled={busy} onClick={() => hangout(item.personId)}>Open hangout</button>
        <SafetyActions id={item.personId} name={item.name} onBlock={refresh} /></article>)}
      {outbound.map((item) => <article className="surface connection-row" key={item.id}><Avatar name={item.name} /><strong>{item.name}</strong><span className="muted">Request sent</span></article>)}
    </div>}
  </main>
}
