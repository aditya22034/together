import { useEffect, useRef, useState, type FormEvent } from 'react'
import { Pencil } from 'lucide-react'
import { api, errorText } from '../../lib/api'
import { DrawingCanvas } from './DrawingCanvas'
import type { Action, DrawView, Round, Segment } from './types'
import './draw.css'

function result(round: Round) {
  switch (round.status) {
    case 'SOLVED': return 'Correct guess! ' + round.score + ' points.'
    case 'OUT_OF_GUESSES': return 'No guesses left. 0 points.'
    case 'TIME_UP': return 'Time is up. 0 points.'
    default: return ''
  }
}

export function DrawGuess({ roomId, userId, refresh, memberNames }: {
  roomId: string
  userId: string
  refresh: number
  memberNames: Record<string, string>
}) {
  const [view, setView] = useState<DrawView>()
  const [clock, setClock] = useState(Date.now)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [guess, setGuess] = useState('')
  const [reload, setReload] = useState(0)
  const offset = useRef(0)
  const base = '/rooms/' + roomId + '/draw'

  useEffect(() => {
    const controller = new AbortController()
    let scheduled: number | undefined
    async function sync() {
      let pause = 4000
      try {
        const started = Date.now()
        const { data } = await api.get<DrawView>(base, { signal: controller.signal })
        if (controller.signal.aborted) return
        const received = Date.now()
        offset.current = Date.parse(data.serverTime) - (started + received) / 2
        setClock(received)
        setView(data)
        if (data.round?.status === 'PLAYING') pause = 500
        if (data.round?.status === 'WAITING') pause = 1500
      } catch (err) {
        if (!controller.signal.aborted) setError(errorText(err))
      }
      if (!controller.signal.aborted) scheduled = window.setTimeout(() => { void sync() }, pause)
    }
    void sync()
    return () => { controller.abort(); window.clearTimeout(scheduled) }
  }, [base, refresh, reload])

  const round = view?.round
  const active = round?.status === 'PLAYING'
  const drawer = round?.drawerId === userId
  const guesser = round?.guesserId === userId
  const deadline = round?.deadline ? Date.parse(round.deadline) : null
  const seconds = deadline === null ? 90 : Math.max(0, Math.ceil((deadline - clock - offset.current) / 1000))
  const finished = round ? result(round) : ''
  const outOfTime = active && seconds === 0
  const drawerPresent = !!round && Boolean(memberNames[round.drawerId])
  const guesserPresent = !round?.guesserId || Boolean(memberNames[round.guesserId])
  const canEnd = drawer || guesser || !drawerPresent || !guesserPresent

  useEffect(() => {
    if (!active) return
    const interval = window.setInterval(() => setClock(Date.now()), 150)
    return () => window.clearInterval(interval)
  }, [active])

  async function change(path: string, body?: object) {
    setBusy(true)
    setError('')
    try {
      await api.post(base + path, body)
      setReload((value) => value + 1)
    } finally {
      setBusy(false)
    }
  }

  async function command(action: Action, answer?: string) {
    if (!round) return
    await change('/commands', { roundId: round.roundId, action, answer })
  }

  async function submitGuess(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!guess.trim() || busy || outOfTime) return
    try {
      await command('GUESS', guess.trim())
      setGuess('')
    } catch (err) { setError(errorText(err)) }
  }

  function sendDrawing(segments: Segment[]) {
    return api.post(base + '/strokes', { roundId: round?.roundId, segments }).then(() => undefined)
  }

  function report(err: unknown) {
    setError(errorText(err))
    setReload((value) => value + 1)
  }

  return <section className="surface game-room draw-game">
    <header className="game-header">
      <span className="feature-icon"><Pencil size={20} /></span>
      <div><h2>Draw &amp; Guess</h2><p>Draw a secret word. The guesser has 90 seconds and five guesses.</p></div>
    </header>
    {error && <p className="error" role="alert">{error}</p>}
    {!view && !error && <p role="status">Loading drawing game…</p>}
    {view && !round && <button className="button primary draw-start" type="button" disabled={busy}
      onClick={() => void change('').catch(report)}>Start as drawer</button>}
    {round && <>
      <div className="draw-details">
        <span>{drawer ? 'You draw' : (memberNames[round.drawerId] ?? 'Drawer') + ' draws'}</span>
        {(active || round.status === 'WAITING') && <><span role="timer" aria-label="Time left">{seconds}s</span>
          <span>{round.guessesLeft} guesses left</span></>}
      </div>
      {round.status === 'WAITING' && <p role="status">{drawer ? 'Waiting for someone to guess.' : 'Join when you are ready. The clock starts immediately.'}</p>}
      {round.status === 'WAITING' && !drawer && drawerPresent &&
        <button className="button primary draw-start" type="button" disabled={busy}
          onClick={() => void command('JOIN').catch(report)}>Join as guesser</button>}
      {round.word && <p className="draw-word">{finished ? 'The word was ' : 'Your word is '}<strong>{round.word}</strong></p>}
      {finished && <p role="status">{finished}</p>}
      {round.status !== 'WAITING' && <DrawingCanvas key={round.roundId}
        drawing={round.drawing} enabled={Boolean(active && drawer && !outOfTime && guesserPresent)}
        send={sendDrawing} clear={() => command('CLEAR')} onError={report} />}
      {active && guesser && <form className="inline-form" onSubmit={(event) => void submitGuess(event)}>
        <input aria-label="Your guess" autoComplete="off" placeholder="Type your guess" value={guess} maxLength={80}
          disabled={busy || outOfTime} onChange={(event) => setGuess(event.target.value)} />
        <button className="button primary" disabled={busy || outOfTime || !guess.trim()}>Guess</button>
      </form>}
      {canEnd && <div className="actions">
        {finished && (drawer || guesser) && <button className="button primary" type="button" disabled={busy}
          onClick={() => void change('').catch(report)}>Draw next round</button>}
        <button className="button quiet" type="button" disabled={busy}
          onClick={() => void command('END').catch(report)}>{finished ? 'Close result' : 'End round'}</button>
      </div>}
    </>}
  </section>
}
