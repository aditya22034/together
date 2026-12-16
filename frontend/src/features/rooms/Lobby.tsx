import { useEffect, useState, type FormEvent } from 'react'
import { ArrowUpRight, DoorOpen, Plus, UsersRound } from 'lucide-react'
import { Link, useNavigate } from 'react-router-dom'
import { api, errorText } from '../../lib/api'
import { useAuth } from '../auth/AuthContext'
import type { Room, RoomDetail } from './types'

export function Lobby() {
  const { user } = useAuth()
  const [rooms, setRooms] = useState<Room[]>([])
  const [error, setError] = useState('')
  const [loading, setLoading] = useState(true)
  const [busy, setBusy] = useState(false)
  const navigate = useNavigate()

  useEffect(() => {
    const task = new AbortController()
    api.get<Room[]>('/rooms', { signal: task.signal }).then(({ data }) => setRooms(data))
      .catch((err: unknown) => { if (!task.signal.aborted) setError(errorText(err)) })
      .finally(() => { if (!task.signal.aborted) setLoading(false) })
    return () => task.abort()
  }, [])

  async function create(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const title = new FormData(event.currentTarget).get('title')
    setBusy(true)
    setError('')
    try {
      const { data } = await api.post<RoomDetail>('/rooms', { title })
      navigate('/rooms/' + data.room.id)
    } catch (err) {
      setError(errorText(err))
    } finally {
      setBusy(false)
    }
  }

  return <main className="page lobby">
    <div className="lobby-banner">
      <div><p className="eyebrow">YOUR SPACE</p><h1>My rooms</h1><p>Welcome, {user?.name}. Who are you spending time with today?</p><Link className="button quiet" to="/discover">Find someone to play with</Link></div>
      <span className="lobby-symbol" aria-hidden><DoorOpen size={58} strokeWidth={1.1} /></span>
    </div>
    <div className="lobby-layout">
      <section aria-label="Rooms">
        <h2>Open rooms</h2>
        {loading ? <p role="status">Loading rooms…</p> : rooms.length ? <ul className="room-list">
          {rooms.map((room) => <li key={room.id}><Link className="surface room-link" to={'/rooms/' + room.id}>
            <span className="feature-icon"><UsersRound size={19} /></span><span><strong>{room.title}</strong><small>{room.kind === 'QUICK_PLAY' ? 'Quick Play' : room.kind === 'FRIENDS' ? 'Friends hangout' : room.ownerId === user?.id ? 'Owned by you' : 'Member'}</small></span><ArrowUpRight size={18} />
          </Link></li>)}
        </ul> : <div className="surface empty"><DoorOpen size={28} /><p>No rooms yet</p><small>Create a room or open an invite link someone shared with you.</small></div>}
      </section>
      <section className="surface create-card"><h2>Create a room</h2>
        <form className="stack" onSubmit={create}>
          <label>Room name<input name="title" required maxLength={80} placeholder="Friday night" /></label>
          <button className="button primary" disabled={busy}><Plus size={17} />{busy ? 'Creating…' : 'Create room'}</button>
        </form>
      </section>
    </div>
    {error && <p role="alert" className="error">{error}</p>}
  </main>
}
