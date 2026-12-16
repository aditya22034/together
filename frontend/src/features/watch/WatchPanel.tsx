import { useEffect, useRef, useState, type FormEvent } from 'react'
import { Clapperboard, Pause, Play } from 'lucide-react'
import { errorText } from '../../lib/api'
import type { Watch } from '../rooms/types'
import { loadYouTube, videoId, type Player } from './youtube'

function position(state: Watch) {
  const elapsed = state.playing ? Math.max(0, (Date.now() - Date.parse(state.updatedAt)) / 1000) : 0
  return Math.min(86400, state.position + elapsed)
}

function align(player: Player, state: Watch, loaded: string | undefined) {
  const target = position(state)
  if (loaded !== state.videoId) {
    if (state.playing) player.loadVideoById(state.videoId, target)
    else player.cueVideoById(state.videoId, target)
    return
  }
  if (Math.abs(player.getCurrentTime() - target) > 2) player.seekTo(target, true)
  if (state.playing && player.getPlayerState() === 2) player.playVideo()
  if (!state.playing && player.getPlayerState() === 1) player.pauseVideo()
}

export function WatchPanel({ watch, owner, onUpdate }: {
  watch: Watch | null
  owner: boolean
  onUpdate: (state: Pick<Watch, 'videoId' | 'position' | 'playing'>) => Promise<void>
}) {
  const mount = useRef<HTMLDivElement>(null)
  const player = useRef<Player | undefined>(undefined)
  const loaded = useRef<string | undefined>(undefined)
  const latest = useRef(watch)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [blocked, setBlocked] = useState(false)
  const [attempt, setAttempt] = useState(0)
  latest.current = watch
  const hasVideo = Boolean(watch)

  useEffect(() => {
    const container = mount.current
    if (!hasVideo || !container) return
    const element = document.createElement('div')
    container.append(element)
    let live = true
    loadYouTube().then((yt) => {
      if (!live) return
      player.current = new yt.Player(element, {
        playerVars: { controls: 0, disablekb: 1, playsinline: 1, origin: location.origin },
        events: {
          onReady: ({ target }) => {
            if (!live || !latest.current) return
            target === player.current && align(target, latest.current, loaded.current)
            loaded.current = latest.current.videoId
          },
          onError: () => { if (live) setError('YouTube could not play this video here. Try an embeddable video.') },
          onAutoplayBlocked: () => { if (live) setBlocked(true) },
        },
      })
    }).catch((err: unknown) => { if (live) setError(errorText(err)) })
    return () => {
      live = false
      player.current?.destroy()
      player.current = undefined
      loaded.current = undefined
      container.replaceChildren()
    }
  }, [hasVideo, attempt])

  useEffect(() => {
    if (watch && player.current && loaded.current) {
      align(player.current, watch, loaded.current)
      loaded.current = watch.videoId
    }
    const timer = window.setInterval(() => {
      if (latest.current && player.current && loaded.current) align(player.current, latest.current, loaded.current)
    }, 3500)
    return () => window.clearInterval(timer)
  }, [watch])

  async function update(state: Pick<Watch, 'videoId' | 'position' | 'playing'>) {
    setBusy(true)
    setError('')
    try {
      await onUpdate(state)
    } catch (err) {
      setError(errorText(err))
    } finally {
      setBusy(false)
    }
  }

  function load(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const id = videoId(String(new FormData(event.currentTarget).get('video') ?? ''))
    if (!id) { setError('Enter a YouTube link or an 11-character video ID.'); return }
    void update({ videoId: id, position: 0, playing: false })
  }

  return <section className="surface activity">
    <h2>Watch together</h2>
    {watch ? <div className="video-frame" ref={mount} /> : <div className="watch-empty"><Clapperboard size={30} /><p>{owner ? 'Add a YouTube video to watch in sync.' : 'The room owner can add a YouTube video.'}</p></div>}
    {owner && <form onSubmit={load} className="inline-form">
      <input aria-label="YouTube link" name="video" maxLength={500} placeholder="Paste a YouTube link" required />
      <button className="button quiet" disabled={busy}>Load video</button>
    </form>}
    {owner && watch && <div className="actions">
      <button className="button quiet" disabled={busy} onClick={() => void update({
        videoId: watch.videoId, position: position(watch), playing: !watch.playing,
      })}>{watch.playing ? <Pause size={17} /> : <Play size={17} />}{watch.playing ? 'Pause for everyone' : 'Play for everyone'}</button>
      <form className="inline-form seek" onSubmit={(event) => {
        event.preventDefault()
        const seconds = Number(new FormData(event.currentTarget).get('seconds'))
        void update({ videoId: watch.videoId, position: seconds, playing: watch.playing })
      }}>
        <input name="seconds" aria-label="Playback time in seconds" type="number" min={0} max={86400} required placeholder="Seconds" />
        <button className="button quiet" disabled={busy}>Seek</button>
      </form>
    </div>}
    {blocked && watch?.playing && <button className="button primary" onClick={() => {
      player.current?.seekTo(position(watch), true)
      player.current?.playVideo()
      setBlocked(false)
    }}>Enable playback</button>}
    {error && <p className="error" role="alert">{error}</p>}
    {error && hasVideo && <button className="button quiet" onClick={() => { setError(''); setAttempt(attempt + 1) }}>Reload player</button>}
  </section>
}
