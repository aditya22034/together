import { useEffect, useRef } from 'react'
import { AudioLines, Mic, MicOff, MonitorUp, PhoneOff, Video, VideoOff } from 'lucide-react'
import type { useCall } from './useCall'

function Media({ stream, muted, label }: { stream: MediaStream; muted?: boolean; label: string }) {
  const video = useRef<HTMLVideoElement>(null)
  useEffect(() => {
    const element = video.current
    if (!element) return
    element.srcObject = stream
    return () => { element.srcObject = null }
  }, [stream])
  return <video ref={video} autoPlay playsInline muted={muted} controls={!muted} aria-label={label} />
}

export function CallPanel({ call, online }: { call: ReturnType<typeof useCall>; online: boolean }) {
  return <section className="surface activity">
    <h2>Call</h2>
    {!call.local ? <div className="call-preview"><AudioLines size={28} /><p>Invite someone in this room to join the call.</p></div> :
      <div className="media-grid">
        {call.shared || call.camera
          ? <Media stream={(call.shared ?? call.local)} muted label="Your preview" />
          : <div className="call-preview"><Mic size={24} /><p>Your audio</p></div>}
        {call.remote
          ? <Media stream={call.remote} label="Guest media" />
          : <div className="call-preview"><AudioLines size={24} /><p>{call.connectionState === 'failed' ? 'Connection failed. Rejoin to retry.' : call.connectionState === 'connecting' ? 'Connecting…' : 'Waiting for another caller'}</p></div>}
      </div>}
    <div className="actions">
      {!call.local ? <>
        <button type="button" className="button quiet" disabled={!online || call.busy} onClick={() => void call.start(false)}><Mic size={17} />Join audio</button>
        <button type="button" className="button primary" disabled={!online || call.busy} onClick={() => void call.start(true)}><Video size={17} />Join video</button>
      </> : <>
        <button type="button" className="button quiet" onClick={call.toggleMute}>{call.muted ? <MicOff size={17} /> : <Mic size={17} />}{call.muted ? 'Unmute' : 'Mute'}</button>
        <button type="button" className="button quiet" disabled={call.busy} onClick={() => void call.toggleCamera()}>{call.camera ? <VideoOff size={17} /> : <Video size={17} />}{call.camera ? 'Camera off' : 'Camera on'}</button>
        <button type="button" className="button quiet" disabled={call.busy} onClick={() => void call.toggleShare()}><MonitorUp size={17} />{call.shared ? 'Stop sharing' : 'Share screen'}</button>
        <button type="button" className="button danger" onClick={call.leave}><PhoneOff size={17} />Leave call</button>
      </>}
    </div>
    {call.shared && <p className="muted">If you shared tab audio, the other caller hears that audio while you share.</p>}
    {call.error && <p className="error" role="alert">{call.error}</p>}
  </section>
}
