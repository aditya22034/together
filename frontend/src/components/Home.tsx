import { ArrowUpRight, AudioLines, Gamepad2, LockKeyhole, MessageCircle, Play, UsersRound } from 'lucide-react'
import { Link } from 'react-router-dom'
import { useAuth } from '../features/auth/AuthContext'

const features = [
  { title: 'A room of your own', description: 'Send a private link to the people you want to see.', icon: LockKeyhole },
  { title: 'Play together', description: 'Find someone for Four in a Row or pick a side in an icebreaker.', icon: Gamepad2 },
  { title: 'Talk at your pace', description: 'Drop into chat or switch on your mic and camera.', icon: AudioLines },
]

export function Home() {
  const { user } = useAuth()
  return <main className="page marketing">
    <section className="hero">
      <div className="hero-copy">
        <p className="eyebrow"><span className="status-dot" /> PRIVATE ROOMS FOR REAL LIFE</p>
        <h1>Good company.<br /><em>Anywhere.</em></h1>
        <p className="hero-description">Play a quick game with someone new or make a night of it with your friends.</p>
        <Link className="button primary" to={user ? '/rooms' : '/register'}>{user ? 'Open my rooms' : 'Create your account'} <ArrowUpRight size={18} /></Link>
      </div>
      <div className="hero-graphic" aria-hidden="true">
        <div className="room-preview">
          <div className="preview-header"><div className="preview-room-icon"><UsersRound size={18} /></div><div><strong>The living room</strong><small><span className="status-dot" /> Private room</small></div></div>
          <div className="preview-stage"><span className="preview-ring ring-one" /><span className="preview-ring ring-two" /><span className="preview-play"><Play size={24} fill="currentColor" /></span></div>
          <div className="preview-chat"><MessageCircle size={16} /><span>Ready when you are.</span><AudioLines size={20} /></div>
        </div>
      </div>
    </section>
    <section className="feature-grid" aria-label="What you can do">
      {features.map(({ title, description, icon: Icon }) => <article className="feature surface" key={title}>
        <span className="feature-icon"><Icon size={20} /></span><h2>{title}</h2><p>{description}</p>
      </article>)}
    </section>
  </main>
}
