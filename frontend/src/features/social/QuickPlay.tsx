import { useEffect, useRef, useState } from 'react'
import { Gamepad2, Shuffle } from 'lucide-react'
import { useNavigate } from 'react-router-dom'
import { api, errorText } from '../../lib/api'

export function QuickPlay() {
  const [waiting, setWaiting] = useState(false)
  const [error, setError] = useState('')
  const navigate = useNavigate()
  const matched = useRef(false)
  const cleanup = useRef<Promise<unknown>>(Promise.resolve())

  useEffect(() => {
    if (!waiting) return
    let active = true
    let timeout: number | undefined
    let inFlight: Promise<unknown> = Promise.resolve()
    async function find() {
      try {
        const request = api.post<{ status: string; roomId: string | null }>('/social/quick-play')
        inFlight = request
        const { data } = await request
        if (!active) return
        if (data.roomId) {
          matched.current = true
          navigate('/rooms/' + data.roomId)
          return
        }
        timeout = window.setTimeout(() => { void find() }, 3000)
      } catch (err) {
        if (active) { setError(errorText(err)); setWaiting(false) }
      }
    }
    void cleanup.current.then(() => { if (active) void find() })
    return () => {
      active = false
      window.clearTimeout(timeout)
      if (!matched.current) cleanup.current = inFlight.catch(() => {}).then(() => api.delete('/social/quick-play')).catch(() => {})
    }
  }, [waiting, navigate])

  return <section className="quick-play">
    <div className="quick-copy"><span className="feature-icon"><Gamepad2 size={21} /></span>
      <h2>Quick Play</h2><p>Meet someone over a game. Chat by text while you play.</p>
      {error && <p className="error" role="alert">{error}</p>}
      {waiting ? <div className="actions"><p role="status"><span className="status-dot" /> Looking for a player…</p>
        <button className="button quiet" onClick={() => setWaiting(false)}>Cancel</button></div>
        : <button className="button primary" onClick={() => { setError(''); setWaiting(true) }}><Shuffle size={17} />Find a player</button>}
    </div>
    <div className="quick-art" aria-hidden="true"><span>×</span><span>○</span><span>●</span><span>×</span></div>
  </section>
}
