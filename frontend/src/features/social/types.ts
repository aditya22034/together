export type Person = {
  id: string; name: string; bio: string; interests: string
  connectionId: string | null; state: 'PENDING' | 'ACCEPTED' | 'DECLINED' | null; incoming: boolean
}
export type Connection = {
  id: string; personId: string; name: string; state: 'PENDING' | 'ACCEPTED'; incoming: boolean; updatedAt: string
}
export type Blocked = { id: string; name: string }
