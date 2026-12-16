export type Segment = { x1: number; y1: number; x2: number; y2: number }
export type Status = 'WAITING' | 'PLAYING' | 'SOLVED' | 'OUT_OF_GUESSES' | 'TIME_UP'
export type Action = 'JOIN' | 'GUESS' | 'CLEAR' | 'END'
export type Round = {
  roundId: string
  drawerId: string
  guesserId: string | null
  status: Status
  word: string | null
  guessesLeft: number
  score: number
  deadline: string | null
  drawing: Segment[]
}
export type DrawView = { serverTime: string; round: Round | null }
