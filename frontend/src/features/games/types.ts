export type GameKind = 'TIC_TAC_TOE' | 'FOUR_IN_A_ROW' | 'ICEBREAKER'
export type Action = 'JOIN' | 'MOVE' | 'VOTE' | 'NEXT' | 'END'
export type Game = {
  gameId: string
  kind: GameKind
  firstPlayer: string
  secondPlayer: string | null
  board: string
  turn: number
  winner: number | null
  card: { question: string; first: string; second: string } | null
  yourVote: number | null
  otherVote: number | null
  otherVoted: boolean
  revision: number
}
