import { useEffect, useState } from 'react'
import { api } from '../lib/api'

export function CommunityPage() {
  const [address, setAddress] = useState('')
  useEffect(() => {
    api.get<{ supportEmail: string }>('/community').then(({ data }) => setAddress(data.supportEmail)).catch(() => {})
  }, [])

  return <main className="page community-page">
    <h1>Community and privacy</h1>
    <section className="surface activity">
      <h2>Using Together</h2>
      <p>Together is for adults age 18 and older. Treat other people with respect. Harassment, impersonation, spam, threats, and sharing someone else’s personal information without consent can result in suspension. Share media only when you have permission to share it.</p>
      <p>Quick Play uses text chat and games. Report or block someone from their profile or the room member list. Blocked accounts cannot match with you. Moderators can review reports and suspend accounts.</p>
    </section>
    <section className="surface activity">
      <h2>Your information</h2>
      <p>Together stores account details, room membership, messages, game state, connections and reports. If you enable discovery, your name, bio and interests appear in search. Your email and date of birth stay out of discovery.</p>
      <p>The app does not record calls. Embedded YouTube videos can send information to YouTube when loaded. If email delivery is enabled, the mail provider processes the recipient address to deliver verification and reset links.</p>
      <p>Use your profile to export account details and messages you wrote, or to delete your account. Report and moderation records may retain limited, de-identified references. Hosting backups can retain previous snapshots until they expire.</p>
    </section>
    <section className="surface activity">
      <h2>Help and complaints</h2>
      <p>Use the in-app report button for conduct issues.{address && <> For support, privacy requests or an appeal, email <a href={'mailto:' + address}>{address}</a>.</>}</p>
    </section>
  </main>
}
