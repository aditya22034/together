import type { Signal } from '../rooms/types'

export class PeerConnection {
  private readonly connection: RTCPeerConnection
  private candidates: RTCIceCandidateInit[] = []
  private queue = Promise.resolve()
  private senders = new Map<string, RTCRtpSender>()
  private readonly incoming = new MediaStream()

  constructor(
    configuration: RTCConfiguration,
    private readonly signal: (message: Signal) => void,
    remote: (stream: MediaStream) => void,
    state: (state: RTCPeerConnectionState) => void,
  ) {
    const connection = this.connection = new RTCPeerConnection(configuration)
    connection.onicecandidate = ({ candidate }) => {
      if (candidate) signal({ kind: 'ice', data: candidate.toJSON() })
    }
    connection.ontrack = ({ track }) => {
      const previous = this.incoming.getTracks().find((item) => item.kind === track.kind)
      if (previous) this.incoming.removeTrack(previous)
      this.incoming.addTrack(track)
      remote(this.incoming)
    }
    connection.onconnectionstatechange = () => state(connection.connectionState)
  }

  async start(tracks: MediaStreamTrack[]) {
    for (const kind of ['audio', 'video'] as const) {
      const transceiver = this.connection.addTransceiver(kind, { direction: 'sendrecv' })
      this.senders.set(kind, transceiver.sender)
    }
    await this.replace(tracks)
    const offer = await this.connection.createOffer()
    await this.connection.setLocalDescription(offer)
    this.signal({ kind: 'offer', data: offer })
  }

  receive(message: Signal, tracks: () => MediaStreamTrack[], onError: (error: unknown) => void) {
    this.queue = this.queue.then(async () => {
      if (this.connection.signalingState === 'closed') return
      if (message.kind === 'ice') {
        if (this.connection.remoteDescription) await this.connection.addIceCandidate(message.data)
        else this.candidates.push(message.data)
        return
      }
      await this.connection.setRemoteDescription(message.data)
      const candidates = this.candidates
      this.candidates = []
      for (const candidate of candidates) await this.connection.addIceCandidate(candidate)
      if (message.kind === 'offer') {
        for (const transceiver of this.connection.getTransceivers()) {
          transceiver.direction = 'sendrecv'
          this.senders.set(transceiver.receiver.track.kind, transceiver.sender)
        }
        await this.replace(tracks())
        const answer = await this.connection.createAnswer()
        await this.connection.setLocalDescription(answer)
        this.signal({ kind: 'answer', data: answer })
      }
    }).catch((error: unknown) => {
      if (this.connection.signalingState !== 'closed') onError(error)
    })
  }

  async replace(tracks: MediaStreamTrack[]) {
    await Promise.all([...this.senders].map(([kind, sender]) =>
      sender.replaceTrack(tracks.find((track) => track.kind === kind) ?? null),
    ))
  }

  close() {
    this.connection.onicecandidate = null
    this.connection.ontrack = null
    this.connection.onconnectionstatechange = null
    this.connection.close()
    this.candidates = []
  }
}
