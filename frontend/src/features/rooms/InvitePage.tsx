import { useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { api, errorText } from '../../lib/api'

export function InvitePage() {
  const { code } = useParams()
  const navigate = useNavigate()
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)

  async function join() {
    setBusy(true)
    setError('')
    try {
      const { data } = await api.post<{ id: string }>('/rooms/join', { code })
      navigate('/rooms/' + data.id, { replace: true })
    } catch (err) {
      setError(errorText(err))
      setBusy(false)
    }
  }

  return <main className="page centered"><div className="form-card surface">
    <h1>Room invitation</h1>
    <p className="muted">Join with your Together profile.</p>
    {error && <p role="alert" className="error">{error}</p>}
    <div className="actions"><button type="button" className="button primary" onClick={join} disabled={busy}>Join room</button>
      <Link className="button quiet" to="/rooms">My rooms</Link></div>
  </div></main>
}
