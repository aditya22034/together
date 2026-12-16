export type Room = { id: string; ownerId: string; title: string; createdAt: string; kind: 'PRIVATE' | 'FRIENDS' | 'QUICK_PLAY' }
export type Member = { id: string; name: string; avatarUrl: string | null }
export type Watch = { videoId: string; position: number; playing: boolean; updatedAt: string }
export type RoomDetail = { room: Room; inviteCode: string | null; members: Member[]; watch: Watch | null }
export type Message = { id: string; authorId: string; authorName: string; body: string; sentAt: string }
export type History = { messages: Message[]; nextBefore: string | null }
export type Peer = { peerId: string; userId: string; ready: boolean }
export type Signal =
  | { kind: 'offer' | 'answer'; data: RTCSessionDescriptionInit }
  | { kind: 'ice'; data: RTCIceCandidateInit }
export type RoomEvent =
  | { type: 'hello'; peerId: string }
  | { type: 'presence'; peers: Peer[] }
  | { type: 'room-changed' | 'game-changed' }
  | { type: 'message'; message: Message }
  | ({ type: 'signal'; from: string } & Signal)
export type RoomCommand = { type: 'ping' } | { type: 'call-state'; ready: boolean } | ({ type: 'signal'; to: string } & Signal)
