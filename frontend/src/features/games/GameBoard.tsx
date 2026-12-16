import type { Game } from './types'

export function GameBoard({ game, active, move }: { game: Game; active: boolean; move: (index: number) => void }) {
  const four = game.kind === 'FOUR_IN_A_ROW'
  const columns = four ? 7 : 3
  return <div className={'game-board ' + (four ? 'four-board' : 'tic-board')} aria-label={four ? 'Four in a Row board' : 'Tic-Tac-Toe board'}>
    {four && <div className="drop-targets">{Array.from({ length: columns }, (_, column) =>
      <button key={column} className="drop-target" aria-label={'Drop in column ' + (column + 1)} disabled={!active || game.board[column] !== '.'}
              onClick={() => move(column)}>↓</button>)}</div>}
    <div className="game-grid">
      {[...game.board].map((mark, index) => {
        const position = 'Row ' + (Math.floor(index / columns) + 1) + ', column ' + (index % columns + 1)
        const label = position + ': ' + (mark === '.' ? 'empty' : mark === '1' ? (four ? 'peach' : 'X') : (four ? 'purple' : 'O'))
        const content = four || mark === '.' ? null : mark === '1' ? '×' : '○'
        const className = 'game-cell mark-' + (mark === '.' ? 'empty' : mark)
        return four
          ? <span className={className} key={index} aria-label={label} role="img" />
          : <button className={className} key={index} aria-label={label} disabled={!active || mark !== '.'} onClick={() => move(index)}>{content}</button>
      })}
    </div>
  </div>
}
