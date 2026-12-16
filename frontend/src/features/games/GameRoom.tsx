import { useEffect, useRef, useState } from 'react'
import { CircleDot, Gamepad2, Grid3X3, MessageCircleHeart } from 'lucide-react'
import { api, errorText } from '../../lib/api'
import { GameBoard } from './GameBoard'
import { IcebreakerCard } from './IcebreakerCard'
import type { Action, Game, GameKind } from './types'
import './games.css'

const options = [
  { kind: 'FOUR_IN_A_ROW', name: 'Four in a Row', description: 'Drop a disc. Connect four before your friend does.', icon: CircleDot, color: 'violet' },
  { kind: 'TIC_TAC_TOE', name: 'Tic-Tac-Toe', description: 'A quick round of Xs and Os.', icon: Grid3X3, color: 'peach' },
  { kind: 'ICEBREAKER', name: 'Pick a Side', description: 'Choose in secret, reveal together, and talk it out.', icon: MessageCircleHeart, color: 'mint' },
] as const

export function GameRoom({ roomId, userId, refresh, memberNames }: {
  roomId: string; userId: string; refresh: number; memberNames: Record<string, string>
}) {
  const [game, setGame] = useState<Game | null>(null)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [loaded, setLoaded] = useState(false)
  const [reload, setReload] = useState(0)
  const sequence = useRef(0)
  const base = '/rooms/' + roomId + '/game'

  useEffect(() => {
    const task = new AbortController()
    const order = ++sequence.current
    api.get<{ game: Game | null }>(base, { signal: task.signal }).then(({ data }) => {
      if (sequence.current === order) { setGame(data.game); setLoaded(true) }
    }).catch((err: unknown) => { if (!task.signal.aborted && sequence.current === order) setError(errorText(err)) })
    return () => task.abort()
  }, [base, refresh, reload])

  async function change(path: string, body: object) {
    setBusy(true)
    setError('')
    const order = ++sequence.current
    try {
      const { data } = await api.post<{ game: Game | null }>(base + path, body)
      if (sequence.current === order) { setGame(data.game); setLoaded(true) }
    } catch (err) {
      setError(errorText(err))
      setReload((value) => value + 1)
    } finally {
      setBusy(false)
    }
  }

  function start(kind: GameKind) { void change('', { kind }) }
  function command(action: Action, value?: number) {
    if (game) void change('/commands', { gameId: game.gameId, revision: game.revision, action, value })
  }

  const seat = game?.firstPlayer === userId ? 1 : game?.secondPlayer === userId ? 2 : 0
  const title = options.find((option) => option.kind === game?.kind)?.name
  const name = (id: string | null) => id === userId ? 'You' : id ? memberNames[id] ?? 'Player' : 'Open seat'
  const canEnd = game && (seat !== 0 || !memberNames[game.firstPlayer] || (game.secondPlayer && !memberNames[game.secondPlayer]))
  const turnName = game?.turn === 1 ? name(game.firstPlayer) : name(game?.secondPlayer ?? null)
  const status = game?.winner === 0 ? 'Draw' : game?.winner
    ? (game.winner === seat ? 'You won!' : name(game.winner === 1 ? game.firstPlayer : game.secondPlayer) + ' won!')
    : !game?.secondPlayer ? 'Waiting for a second player'
      : game.kind === 'ICEBREAKER' ? 'Make a choice to reveal both answers' : game.turn === seat ? 'Your turn' : turnName + ' to play'

  return <section className="surface game-room">
    <header className="game-header">
      <span className="feature-icon"><Gamepad2 size={21} /></span>
      <div><h2>{title ?? 'Game room'}</h2><p>{game ? status : 'Pick something to play together.'}</p></div>
    </header>
    {error && <p className="error" role="alert">{error}</p>}
    {!loaded && !error && <p role="status">Opening games…</p>}
    {!loaded && error && <button className="button quiet" onClick={() => { setError(''); setReload((value) => value + 1) }}>Try again</button>}
    {loaded && !game && <div className="game-options">
      {options.map(({ kind, name, description, icon: Icon, color }) => <button
        className={'game-option ' + color} key={kind} disabled={busy} onClick={() => start(kind)}>
        <span className="game-illustration"><Icon size={25} /></span>
        <span><strong>{name}</strong><small>{description}</small></span>
      </button>)}
    </div>}
    {game && <>
      <div className="game-seats"><span><i className="first-mark" />{name(game.firstPlayer)}</span>
        <span><i className="second-mark" />{name(game.secondPlayer)}</span></div>
      {game.kind === 'ICEBREAKER'
        ? <IcebreakerCard game={game} active={Boolean(seat && game.secondPlayer && !busy)} vote={(index) => command('VOTE', index)} next={() => command('NEXT')} />
        : <GameBoard game={game} active={Boolean(seat && game.secondPlayer && game.turn === seat && game.winner === null && !busy)}
                     move={(index) => command('MOVE', index)} />}
      <div className="actions">
        {!seat && !game.secondPlayer && <button className="button primary" disabled={busy} onClick={() => command('JOIN')}>Join game</button>}
        {seat > 0 && game.winner !== null && <button className="button primary" disabled={busy} onClick={() => start(game.kind)}>Play again</button>}
        {canEnd && <button className="button quiet" disabled={busy} onClick={() => command('END')}>Back to games</button>}
      </div>
    </>}
  </section>
}
