import { useEffect, useState } from 'react'
import { api, errorText } from '../../lib/api'

type Action = 'DISMISS' | 'SUSPEND' | 'RESTORE'
type Report = { id: string; subjectName: string; reason: string; detail: string; state: string; createdAt: string; suspended: boolean }

export function ModerationPage() {
  const [reports, setReports] = useState<Report[]>([])
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  const [loading, setLoading] = useState(true)

  async function load() {
    try { setReports((await api.get<Report[]>('/moderation/reports')).data) }
    catch (err) { setError(errorText(err)) }
    finally { setLoading(false) }
  }
  useEffect(() => { void load() }, [])

  async function review(report: Report, action: Action) {
    if (action === 'SUSPEND' && !window.confirm('Suspend ' + report.subjectName + ' and revoke their sessions?')) return
    setError('')
    setBusy(true)
    try { await api.put('/moderation/reports/' + report.id, { action }); await load() }
    catch (err) { setError(errorText(err)) }
    finally { setBusy(false) }
  }

  return <main className="page discovery"><h1>Moderation</h1>
    {error && <p className="error" role="alert">{error}</p>}
    {loading && <p role="status">Loading reports…</p>}
    {!loading && !reports.length && !error && <p>No reports require review.</p>}
    <div className="connection-list">{reports.map((item) => <article key={item.id} className="surface activity">
      <h2>{item.subjectName}</h2><p>{item.reason.replaceAll('_', ' ').toLowerCase()} · {item.state.toLowerCase()} · {new Date(item.createdAt).toLocaleString()}</p>
      {item.detail && <p>{item.detail}</p>}
      <div className="actions">
        {item.state === 'OPEN' && <button className="button quiet" disabled={busy} onClick={() => void review(item, 'DISMISS')}>Dismiss</button>}
        {item.state === 'OPEN' && !item.suspended && <button className="button danger" disabled={busy} onClick={() => void review(item, 'SUSPEND')}>Suspend account</button>}
        {item.suspended && <button className="button quiet" disabled={busy} onClick={() => void review(item, 'RESTORE')}>Restore account</button>}
      </div>
    </article>)}</div>
  </main>
}
