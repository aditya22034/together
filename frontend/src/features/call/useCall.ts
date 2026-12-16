import { useEffect, useRef, useState } from 'react'
import { api, errorText } from '../../lib/api'
import { PeerConnection } from './PeerConnection'
import type { Peer, RoomCommand, RoomEvent, Signal } from '../rooms/types'

export function useCall(roomId: string, peerId: string | undefined, peers: Peer[], send: (command: RoomCommand) => void) {
  const [local, setLocal] = useState<MediaStream>()
  const [remote, setRemote] = useState<MediaStream>()
  const [shared, setShared] = useState<MediaStream>()
  const [muted, setMuted] = useState(false)
  const [camera, setCamera] = useState(false)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [connectionState, setConnectionState] = useState<RTCPeerConnectionState>('new')
  const media = useRef<MediaStream | undefined>(undefined)
  const share = useRef<MediaStream | undefined>(undefined)
  const ice = useRef<RTCIceServer[]>([])
  const connection = useRef<{ to: string; rtc: PeerConnection } | undefined>(undefined)
  const pending = useRef<({ from: string } & Signal)[]>([])
  const operation = useRef(0)
  const unique = new Map<string, Peer>()
  for (const peer of [...peers].sort((a, b) => a.peerId.localeCompare(b.peerId))) {
    if (peer.ready && !unique.has(peer.userId)) unique.set(peer.userId, peer)
  }
  const pair = [...unique.values()].slice(0, 2)
  const to = pair.some((peer) => peer.peerId === peerId) ? pair.find((peer) => peer.peerId !== peerId)?.peerId : undefined

  function tracks() {
    const audio = share.current?.getAudioTracks()[0] ?? media.current?.getAudioTracks()[0]
    const video = share.current?.getVideoTracks()[0] ?? media.current?.getVideoTracks()[0]
    return [audio, video].filter((track): track is MediaStreamTrack => Boolean(track))
  }

  useEffect(() => {
    if (!local || !peerId) return
    send({ type: 'call-state', ready: true })
    return () => send({ type: 'call-state', ready: false })
  }, [local, peerId, send])

  useEffect(() => {
    if (!local || !peerId || !to) return
    let live = true
    const report = (err: unknown) => { if (live) setError(errorText(err)) }
    const rtc = new PeerConnection({ iceServers: ice.current }, (message) => send({ type: 'signal', to, ...message }),
      (stream) => setRemote(stream), setConnectionState)
    connection.current = { to, rtc }
    setConnectionState('connecting')
    if (peerId.localeCompare(to) < 0) void rtc.start(tracks()).catch(report)
    for (const message of pending.current.filter((item) => item.from === to)) rtc.receive(message, tracks, report)
    pending.current = []
    return () => {
      live = false
      connection.current = undefined
      rtc.close()
      setRemote(undefined)
      setConnectionState('new')
    }
  }, [local, peerId, send, to])

  useEffect(() => () => {
    operation.current++
    media.current?.getTracks().forEach((track) => track.stop())
    share.current?.getTracks().forEach((track) => track.stop())
  }, [])

  function receive(event: RoomEvent) {
    if (event.type !== 'signal' || !media.current) return
    if (connection.current?.to === event.from) {
      connection.current.rtc.receive(event, tracks, (err) => setError(errorText(err)))
    } else if (pending.current.length < 80) {
      pending.current.push(event)
    }
  }

  async function start(video: boolean) {
    if (busy || media.current) return
    const id = ++operation.current
    setError('')
    setBusy(true)
    try {
      if (!navigator.mediaDevices) throw new Error('Calls require a secure connection.')
      const { data } = await api.get<{ urls: string; username: string | null; credential: string | null }[]>('/rooms/' + roomId + '/ice')
      if (id !== operation.current) return
      ice.current = data.map((server) => ({
        urls: server.urls,
        ...(server.username && server.credential ? { username: server.username, credential: server.credential } : {}),
      }))
      const stream = await navigator.mediaDevices.getUserMedia({ audio: true, video })
      if (id !== operation.current) {
        stream.getTracks().forEach((track) => track.stop())
        return
      }
      media.current = stream
      setCamera(video)
      setMuted(false)
      setLocal(stream)
    } catch (err) {
      if (id === operation.current) setError(errorText(err))
    } finally {
      if (id === operation.current) setBusy(false)
    }
  }

  function leave() {
    operation.current++
    media.current?.getTracks().forEach((track) => track.stop())
    share.current?.getTracks().forEach((track) => track.stop())
    media.current = undefined
    share.current = undefined
    pending.current = []
    setShared(undefined)
    setLocal(undefined)
    setBusy(false)
  }

  function toggleMute() {
    for (const track of [...(media.current?.getAudioTracks() ?? []), ...(share.current?.getAudioTracks() ?? [])]) {
      track.enabled = muted
    }
    setMuted(!muted)
  }

  async function toggleCamera() {
    const stream = media.current
    if (!stream || busy) return
    setBusy(true)
    try {
      const track = stream.getVideoTracks()[0]
      if (track) {
        track.enabled = !track.enabled
        setCamera(track.enabled)
      } else {
        const capture = await navigator.mediaDevices.getUserMedia({ video: true })
        if (media.current !== stream) {
          capture.getTracks().forEach((track) => track.stop())
          return
        }
        capture.getVideoTracks().forEach((item) => stream.addTrack(item))
        setCamera(true)
        await connection.current?.rtc.replace(tracks())
      }
    } catch (err) {
      setError(errorText(err))
    } finally {
      if (media.current === stream) setBusy(false)
    }
  }

  async function stopShare() {
    const capture = share.current
    share.current = undefined
    capture?.getTracks().forEach((track) => track.stop())
    setShared(undefined)
    try {
      await connection.current?.rtc.replace(tracks())
    } catch (err) {
      setError(errorText(err))
    }
  }

  async function toggleShare() {
    const stream = media.current
    if (!stream || busy) return
    if (share.current) { await stopShare(); return }
    setBusy(true)
    try {
      if (!navigator.mediaDevices?.getDisplayMedia) throw new Error('Screen sharing is unavailable in this browser.')
      const capture = await navigator.mediaDevices.getDisplayMedia({ video: true, audio: true })
      if (media.current !== stream) {
        capture.getTracks().forEach((track) => track.stop())
        return
      }
      share.current = capture
      capture.getAudioTracks().forEach((track) => { track.enabled = stream.getAudioTracks().some((mic) => mic.enabled) })
      capture.getVideoTracks()[0]?.addEventListener('ended', () => { void stopShare() }, { once: true })
      setShared(capture)
      await connection.current?.rtc.replace(tracks())
    } catch (err) {
      if (share.current) await stopShare()
      setError(errorText(err))
    } finally {
      if (media.current === stream) setBusy(false)
    }
  }

  return { local, remote, shared, camera, muted, busy, error, connectionState, receive, start, leave, toggleMute, toggleCamera, toggleShare }
}
