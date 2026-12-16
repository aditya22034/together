
import { useEffect, useRef, useState } from 'react'
import { isAxiosError } from 'axios'
import { ArrowLeft, Link2 } from 'lucide-react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { api, errorText } from '../../lib/api'
import { useAuth } from '../auth/AuthContext'
import { CallPanel } from '../call/CallPanel'
import { useCall } from '../call/useCall'
import { SafetyActions } from '../moderation/SafetyActions'
import { GameRoom } from '../games/GameRoom'
import { DrawGuess } from '../draw/DrawGuess'
import { WatchPanel } from '../watch/WatchPanel'
import { ChatPanel } from './ChatPanel'
import type { History, Message, RoomDetail, RoomEvent, Watch } from './types'
import { useRoomSocket } from './useRoomSocket'

export function RoomPage() {
  const { roomId } = useParams()

  if (!roomId || !/^[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12}$/i.test(roomId)) {
    return <main className="page"><h1>Room unavailable</h1><Link to="/rooms">My rooms</Link></main>
  }

  return <ActiveRoom key={roomId} id={roomId} />
}

function merge(previous: Message[], incoming: Message[]) {
  const messages = new Map(previous.map((item) => [item.id, item]))
  for (const item of incoming) messages.set(item.id, item)
  return [...messages.values()].sort((a, b) => BigInt(a.id) < BigInt(b.id) ? -1 : 1)
}

function ActiveRoom({ id }: { id: string }) {
  const { user } = useAuth()
  const navigate = useNavigate()
  const [detail, setDetail] = useState<RoomDetail>()
  const [messages, setMessages] = useState<Message[]>([])
  const [before, setBefore] = useState<string | null>(null)
  const [error, setError] = useState('')
  const [gameSignal, setGameSignal] = useState(0)
  const [notice, setNotice] = useState('')
  const [closed, setClosed] = useState(false)
  const [requested, setRequested] = useState<string[]>([])
  const [confirmClose, setConfirmClose] = useState(false)
  const revision = useRef(0)
  const callListener = useRef<(event: RoomEvent) => void>(() => {})
  const base = '/rooms/' + id

  const { peerId, peers, send } = useRoomSocket(id, (event) => {
    if (event.type === 'signal') callListener.current(event)
    if (event.type === 'room-changed') void loadDetail()
    if (event.type === 'message') setMessages((current) => merge(current, [event.message]))
    if (event.type === 'game-changed' || event.type === 'hello') setGameSignal((value) => value + 1)
    if (event.type === 'hello') {
      void loadDetail()
      void loadHistory(null)
    }
  })

  const call = useCall(id, peerId, peers, send)
  callListener.current = call.receive

  async function loadDetail(signal?: AbortSignal) {
    const order = ++revision.current
    try {
      const { data } = await api.get<RoomDetail>(base, { signal })
      if (revision.current === order) {
        setDetail(data)
        setClosed(false)
      }
    } catch (err) {
      if (signal?.aborted || revision.current !== order) return
      if (isAxiosError(err) && err.response?.status === 404) {
        setClosed(true)
        call.leave()
      }
      setError(errorText(err))
    }
  }

  async function loadHistory(cursor: string | null, signal?: AbortSignal) {
    try {
      const { data } = await api.get<History>(base + '/messages', {
        params: { before: cursor ?? undefined },
        signal
      })
      setMessages((current) => merge(current, data.messages))
      setBefore(data.nextBefore)
    } catch (err) {
      if (!signal?.aborted) setError(errorText(err))
    }
  }

  useEffect(() => {
    const task = new AbortController()
    void loadDetail(task.signal)
    void loadHistory(null, task.signal)
    return () => task.abort()
    // The route keys ActiveRoom by room ID.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [id])

  async function copyInvite() {
    if (!detail?.inviteCode) return
    const invite = location.origin + '/join/' + detail.inviteCode
    try {
      await navigator.clipboard.writeText(invite)
      setNotice('Invite link copied.')
    } catch {
      setNotice(invite)
    }
  }

  async function connect(person: string) {
    try {
      await api.post('/social/connections/' + person)
      setRequested((accounts) => [...accounts, person])
    } catch (err) {
      setError(errorText(err))
    }
  }

  async function leave(close: boolean) {
    setError('')
    try {
      await api.post(base + (close ? '/close' : '/leave'))
      navigate('/rooms')
    } catch (err) {
      setError(errorText(err))
    }
  }

  async function post(body: string) {
    setError('')
    try {
      const { data } = await api.post<Message>(base + '/messages', { body })
      setMessages((current) => merge(current, [data]))
    } catch (err) {
      setError(errorText(err))
      throw err
    }
  }

  async function updateWatch(input: Pick<Watch, 'videoId' | 'position' | 'playing'>) {
    const { data } = await api.put<Watch>(base + '/watch', input)
    setDetail((current) => current ? { ...current, watch: data } : current)
  }

  if (closed || !detail || !user) {
    return (
      <main className="page">
        <Link to="/rooms">My rooms</Link>
        <p role={error ? 'alert' : 'status'}>{error || 'Opening room…'}</p>
      </main>
    )
  }

  const owner = detail.room.ownerId === user.id
  const privateRoom = detail.room.kind === 'PRIVATE'
  const quickPlay = detail.room.kind === 'QUICK_PLAY'
  const online = new Set(peers.map((peer) => peer.userId))

  return (
    <main className="page room-page">
      <Link className="back-link" to="/rooms">
        <ArrowLeft size={16} />My rooms
      </Link>

      <header className="room-heading">
        <div>
          <p className="eyebrow">
            <span className={'status-dot' + (peerId ? '' : ' offline')} />
            {peerId ? quickPlay ? 'QUICK PLAY' : privateRoom ? 'PRIVATE ROOM' : 'FRIENDS ROOM' : 'RECONNECTING'}
          </p>
          <h1>{detail.room.title}</h1>
        </div>

        <div className="actions">
          {detail.inviteCode && (
            <button className="button primary" onClick={() => void copyInvite()}>
              <Link2 size={17} />Copy invite
            </button>
          )}
          <button className="button quiet" onClick={() => owner && privateRoom ? setConfirmClose(true) : void leave(false)}>
            {owner && privateRoom ? 'Close room' : 'Leave room'}
          </button>
        </div>
      </header>

      {confirmClose && (
        <div className="surface confirmation">
          <p>Close this room for everyone?</p>
          <div className="actions">
            <button className="button danger" onClick={() => void leave(true)}>Yes, close room</button>
            <button className="button quiet" onClick={() => setConfirmClose(false)}>Cancel</button>
          </div>
        </div>
      )}

      {error && <p role="alert" className="error">{error}</p>}
      {notice && <p role="status">{notice}</p>}

      <div className="room-layout">
        <div className="activity-column">
          <GameRoom
            roomId={id}
            userId={user.id}
            refresh={gameSignal}
            memberNames={Object.fromEntries(detail.members.map((member) => [member.id, member.name]))}
          />

          <DrawGuess
            roomId={id}
            userId={user.id}
            refresh={gameSignal}
            memberNames={Object.fromEntries(detail.members.map((member) => [member.id, member.name]))}
          />

          {!quickPlay && (
            <>
              <WatchPanel watch={detail.watch} owner={owner} onUpdate={updateWatch} />
              <CallPanel call={call} online={Boolean(peerId)} />
            </>
          )}
        </div>

        <aside className="activity-column">
          <ChatPanel
            messages={messages}
            userId={user.id}
            older={before ? () => loadHistory(before) : null}
            onSend={post}
          />

          <section className="surface activity">
            <h2>Members</h2>
            <ul className="member-list">
              {detail.members.map((member) => (
                <li key={member.id}>
                  {member.avatarUrl && (
                    <img src={member.avatarUrl} alt="" referrerPolicy="no-referrer" />
                  )}
                  <span>{member.name}{member.id === user.id ? ' (you)' : ''}</span>
                  <small>
                    <span className={'status-dot' + (online.has(member.id) ? '' : ' offline')} />
                    {online.has(member.id) ? 'Online' : 'Offline'}
                  </small>

                  {member.id !== user.id && quickPlay && (
                    <button
                      type="button"
                      className="button quiet"
                      disabled={requested.includes(member.id)}
                      onClick={() => void connect(member.id)}
                    >
                      {requested.includes(member.id) ? 'Request sent' : 'Connect'}
                    </button>
                  )}

                  {member.id !== user.id && (
                    <SafetyActions
                      id={member.id}
                      name={member.name}
                      roomId={id}
                      onSafetyOpen={call.leave}
                      onBlock={() => navigate('/rooms')}
                    />
                  )}
                </li>
              ))}
            </ul>
          </section>
        </aside>
      </div>
    </main>
  )
}
