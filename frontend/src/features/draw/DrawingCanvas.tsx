import { useEffect, useRef, type PointerEvent } from 'react'
import type { Segment } from './types'

const WIDTH = 720
const HEIGHT = 450
const MAX_BATCH = 48
const MAX_PENDING = 240
type Point = { x: number; y: number }

function render(canvas: HTMLCanvasElement | null, segments: Segment[]) {
  const context = canvas?.getContext('2d')
  if (!context) return
  context.clearRect(0, 0, WIDTH, HEIGHT)
  context.strokeStyle = '#31233b'
  context.lineWidth = 4
  context.lineCap = 'round'
  context.beginPath()
  for (const line of segments) {
    context.moveTo(line.x1 * WIDTH / 1000, line.y1 * HEIGHT / 1000)
    context.lineTo(line.x2 * WIDTH / 1000 + 0.05, line.y2 * HEIGHT / 1000)
  }
  context.stroke()
}

function position(event: PointerEvent<HTMLCanvasElement>): Point {
  const rect = event.currentTarget.getBoundingClientRect()
  function coordinate(value: number, start: number, size: number) {
    return Math.round(Math.max(0, Math.min(1000, (value - start) / size * 1000)))
  }
  return { x: coordinate(event.clientX, rect.left, rect.width), y: coordinate(event.clientY, rect.top, rect.height) }
}

export function DrawingCanvas({ drawing, enabled, send, clear, onError }: {
  drawing: Segment[]
  enabled: boolean
  send: (segments: Segment[]) => Promise<void>
  clear: () => Promise<void>
  onError: (error: unknown) => void
}) {
  const canvas = useRef<HTMLCanvasElement>(null)
  const pointer = useRef<{ id: number; previous: Point } | null>(null)
  const pending = useRef<Segment[]>([])
  const sending = useRef<Promise<void> | null>(null)
  const preview = useRef<Segment[]>([])
  const blocked = useRef(false)
  const state = useRef({ drawing, enabled, send, onError })
  state.current = { drawing, enabled, send, onError }

  function paint() {
    render(canvas.current, [...state.current.drawing, ...preview.current, ...pending.current])
  }

  function flush() {
    if (sending.current) return sending.current
    if (!state.current.enabled || !pending.current.length) return Promise.resolve()
    const batch = pending.current.splice(0, MAX_BATCH)
    preview.current.push(...batch)
    const request = state.current.send(batch).catch((error: unknown) => {
      pending.current = []
      preview.current = []
      paint()
      state.current.onError(error)
    }).finally(() => { sending.current = null })
    sending.current = request
    return request
  }

  useEffect(() => {
    if (!sending.current) preview.current = []
    paint()
  }, [drawing])

  useEffect(() => {
    const interval = window.setInterval(() => { if (!blocked.current) void flush() }, 150)
    return () => window.clearInterval(interval)
  }, [])

  async function clearBoard() {
    if (blocked.current) return
    blocked.current = true
    pointer.current = null
    pending.current = []
    try {
      await sending.current
      await clear()
      preview.current = []
    } catch (error) {
      onError(error)
    } finally {
      blocked.current = false
      paint()
    }
  }

  function add(from: Point, to: Point) {
    if (pending.current.length >= MAX_PENDING) return
    pending.current.push({ x1: from.x, y1: from.y, x2: to.x, y2: to.y })
    paint()
  }

  return <div className="drawing-tools">
    <canvas ref={canvas} className={enabled ? 'drawing-canvas drawing-enabled' : 'drawing-canvas'}
      width={WIDTH} height={HEIGHT} aria-label={enabled ? 'Drawing canvas. Draw with a mouse, pen or finger.' : 'Live drawing'}
      onPointerDown={(event) => {
        if (!enabled || blocked.current || pointer.current || event.button !== 0) return
        event.currentTarget.setPointerCapture(event.pointerId)
        const point = position(event)
        pointer.current = { id: event.pointerId, previous: point }
        add(point, point)
      }}
      onPointerMove={(event) => {
        const current = pointer.current
        if (!enabled || !current || current.id !== event.pointerId) return
        const next = position(event)
        if (Math.hypot(current.previous.x - next.x, current.previous.y - next.y) < 3) return
        add(current.previous, next)
        current.previous = next
      }}
      onPointerUp={(event) => {
        if (pointer.current?.id !== event.pointerId) return
        if (enabled) add(pointer.current.previous, position(event))
        pointer.current = null
      }}
      onPointerCancel={() => { pointer.current = null }}
      onLostPointerCapture={() => { pointer.current = null }}
    />
    {enabled && <button className="button quiet" type="button" onClick={() => void clearBoard()}>Clear drawing</button>}
  </div>
}
