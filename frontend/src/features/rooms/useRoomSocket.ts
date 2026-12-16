import { useCallback, useEffect, useRef, useState } from 'react'
import { isAxiosError } from 'axios'
import { api } from '../../lib/api'
import type { Peer, RoomCommand, RoomEvent } from './types'

export function useRoomSocket(id: string, onEvent: (event: RoomEvent) => void) {
  const [peerId, setPeerId] = useState<string>()
  const [peers, setPeers] = useState<Peer[]>([])
  const latest = useRef(onEvent)
  const socket = useRef<WebSocket | null>(null)
  latest.current = onEvent

  const send = useCallback((message: RoomCommand) => {
    if (socket.current?.readyState === WebSocket.OPEN) {
      socket.current.send(JSON.stringify(message))
    }
  }, [])

  useEffect(() => {
    let live = true
    let retry: number | undefined
    let pause = 1000

    async function connect(validate: boolean) {
      if (!live) return
      try {
        if (validate) {
          await api.get('/me')
          await api.get('/rooms/' + id)
        }
      } catch (err) {
        if (live && (!isAxiosError(err) || ![401, 404].includes(err.response?.status ?? 0))) schedule()
        else if (live) latest.current({ type: 'room-changed' })
        return
      }
      if (!live) return
      const protocol = location.protocol === 'https:' ? 'wss:' : 'ws:'
      const connection = new WebSocket(protocol + '//' + location.host + '/ws/rooms/' + id)
      socket.current = connection
      connection.onmessage = (message: MessageEvent<string>) => {
        if (!live) return
        const event = JSON.parse(message.data) as RoomEvent | { type: 'pong' }
        if (event.type === 'pong') return
        if (event.type === 'hello') { pause = 1000; setPeerId(event.peerId) }
        if (event.type === 'presence') setPeers(event.peers)
        latest.current(event)
      }
      connection.onclose = () => {
        if (!live) return
        socket.current = null
        setPeerId(undefined)
        setPeers([])
        schedule()
      }
    }

    function schedule() {
      retry = window.setTimeout(() => { void connect(true) }, pause)
      pause = Math.min(20_000, pause * 2)
    }

    void connect(false)
    const heartbeat = window.setInterval(() => send({ type: 'ping' }), 20_000)
    return () => {
      live = false
      window.clearTimeout(retry)
      window.clearInterval(heartbeat)
      socket.current?.close()
      socket.current = null
    }
  }, [id, send])

  return { peerId, peers, send }
}
