export type Player = {
  cueVideoById: (videoId: string, seconds: number) => void
  loadVideoById: (videoId: string, seconds: number) => void
  getCurrentTime: () => number
  getPlayerState: () => number
  playVideo: () => void
  pauseVideo: () => void
  seekTo: (seconds: number, allowSeekAhead: boolean) => void
  destroy: () => void
}

type YouTube = {
  Player: new (container: HTMLElement, settings: {
    playerVars: Record<string, string | number>
    events: {
      onReady: (event: { target: Player }) => void
      onError: () => void
      onAutoplayBlocked: () => void
    }
  }) => Player
}

declare global {
  interface Window {
    YT?: YouTube
    onYouTubeIframeAPIReady?: () => void
  }
}

let loading: Promise<YouTube> | undefined
export function loadYouTube() {
  if (window.YT?.Player) return Promise.resolve(window.YT)
  loading ??= new Promise<YouTube>((resolve, reject) => {
    const script = document.createElement('script')
    script.src = 'https://www.youtube.com/iframe_api'
    const timer = window.setTimeout(() => fail(), 15000)
    function fail() {
      window.clearTimeout(timer)
      script.remove()
      delete window.onYouTubeIframeAPIReady
      reject(new Error('YouTube could not be loaded.'))
    }
    window.onYouTubeIframeAPIReady = () => {
      window.clearTimeout(timer)
      if (window.YT?.Player) resolve(window.YT)
      else fail()
    }
    script.onerror = fail
    document.head.append(script)
  }).catch((error: unknown) => {
    loading = undefined
    throw error
  })
  return loading
}

export function videoId(input: string) {
  const id = /^[\w-]{11}$/
  if (id.test(input.trim())) return input.trim()
  try {
    const url = new URL(input.trim())
    if (!['https:', 'http:'].includes(url.protocol)) return null
    const host = url.hostname.toLowerCase()
    if (host === 'youtu.be') return url.pathname.slice(1).match(id)?.[0] ?? null
    if (!['www.youtube.com', 'm.youtube.com', 'youtube.com'].includes(host)) return null
    if (url.pathname === '/watch') return url.searchParams.get('v')?.match(id)?.[0] ?? null
    return url.pathname.match(/^\/(?:shorts|embed)\/([\w-]{11})\/?$/)?.[1] ?? null
  } catch {
    return null
  }
}
