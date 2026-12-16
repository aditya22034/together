import { useState, type FormEvent } from 'react'
import { isAxiosError } from 'axios'
import { Flag, ShieldBan } from 'lucide-react'
import { api, errorText } from '../../lib/api'

export function SafetyActions({ id, name, roomId, onBlock, onSafetyOpen }: {
  id: string; name: string; roomId?: string; onBlock?: () => void; onSafetyOpen?: () => void
}) {
  const [mode, setMode] = useState<'report' | 'block' | null>(null)
  const [feedback, setFeedback] = useState('')
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const input = Object.fromEntries(new FormData(event.currentTarget))
    setBusy(true)
    setError('')
    try {
      if (mode === 'report') {
        await api.post('/reports', { subjectId: id, roomId, ...input })
        setFeedback('Report sent for review.')
      } else {
        await api.put('/social/blocks/' + id)
        setFeedback('Account blocked.')
        onBlock?.()
      }
      setMode(null)
    } catch (err) {
      setError(isAxiosError(err) && err.response?.status === 404 ? 'This account is unavailable.' : errorText(err))
    } finally {
      setBusy(false)
    }
  }

  return <div className="safety-actions">
    <div className="actions">
      <button className="button quiet" type="button" aria-label={'Report ' + name} onClick={() => { setMode('report'); setError(''); setFeedback(''); onSafetyOpen?.() }}>
        <Flag size={14} />Report
      </button>
      <button className="button quiet" type="button" aria-label={'Block ' + name} onClick={() => { setMode('block'); setError(''); setFeedback(''); onSafetyOpen?.() }}>
        <ShieldBan size={14} />Block
      </button>
    </div>
    {mode && <form onSubmit={submit} className="stack safety-form">
      <strong>{mode === 'report' ? 'Report ' : 'Block '}{name}</strong>
      {mode === 'report' ? <>
        <label>Reason<select name="reason" required>
          <option value="HARASSMENT">Harassment</option><option value="SPAM">Spam</option>
          <option value="AGE_CONCERN">Age concern</option><option value="OTHER">Other</option>
        </select></label>
        <label>Details <small>Optional</small><textarea name="detail" maxLength={500} /></label>
      </> : <p>This ends any shared Quick Play or friends room and removes the connection.</p>}
      {error && <p className="error" role="alert">{error}</p>}
      <div className="actions"><button className="button danger" disabled={busy}>{mode === 'report' ? 'Send report' : 'Confirm block'}</button>
        <button className="button quiet" type="button" disabled={busy} onClick={() => setMode(null)}>Cancel</button></div>
    </form>}
    {feedback && <p role="status">{feedback}</p>}
  </div>
}
