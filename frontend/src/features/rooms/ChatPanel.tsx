import { useEffect, useRef, useState, type FormEvent } from 'react'
import { Send } from 'lucide-react'
import type { Message } from './types'

const time = new Intl.DateTimeFormat(undefined, { hour: 'numeric', minute: '2-digit' })

export function ChatPanel({ messages, userId, older, onSend }: {
  messages: Message[]
  userId: string
  older: (() => Promise<void>) | null
  onSend: (body: string) => Promise<void>
}) {
  const [draft, setDraft] = useState('')
  const [pending, setPending] = useState(false)
  const [loading, setLoading] = useState(false)
  const pane = useRef<HTMLDivElement>(null)
  const latest = messages.at(-1)?.id
  useEffect(() => {
    if (pane.current) pane.current.scrollTop = pane.current.scrollHeight
  }, [latest])

  async function submit(event: FormEvent) {
    event.preventDefault()
    if (!draft.trim() || pending) return
    setPending(true)
    try {
      await onSend(draft.trim())
      setDraft('')
    } catch {
      // The room displays the error and the draft stays available.
    } finally {
      setPending(false)
    }
  }

  return <section className="surface chat">
    <h2>Room chat</h2>
    <div className="message-pane" ref={pane} role="log" aria-label="Room messages">
      {older && <button className="button quiet" disabled={loading} onClick={async () => {
        setLoading(true)
        const height = pane.current?.scrollHeight ?? 0
        try {
          await older()
          requestAnimationFrame(() => { if (pane.current) pane.current.scrollTop += pane.current.scrollHeight - height })
        } finally {
          setLoading(false)
        }
      }}>Earlier messages</button>}
      {!messages.length && <p className="muted">Say hello to get the conversation started.</p>}
      {messages.map((item) => <article key={item.id} className={'message' + (item.authorId === userId ? ' own' : '')}>
        <div><strong>{item.authorName}</strong><time dateTime={item.sentAt}>{time.format(new Date(item.sentAt))}</time></div>
        <p>{item.body}</p>
      </article>)}
    </div>
    <form onSubmit={submit} className="composer">
      <input aria-label="Message" value={draft} disabled={pending} maxLength={1000} onChange={(event) => setDraft(event.target.value)} placeholder="Write a message…" />
      <button className="button primary icon-button" aria-label="Send message" disabled={!draft.trim() || pending}><Send size={17} /></button>
    </form>
  </section>
}
