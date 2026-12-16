import type { Game } from './types'

export function IcebreakerCard({ game, active, vote, next }: {
  game: Game; active: boolean; vote: (index: number) => void; next: () => void
}) {
  if (!game.card) return null
  return <div className="icebreaker">
    <h3>{game.card.question}</h3>
    <div className="choice-grid">
      {[game.card.first, game.card.second].map((label, index) => <button className="game-choice" type="button" key={label}
        disabled={!active || game.yourVote !== null} aria-pressed={game.yourVote === index} onClick={() => vote(index)}>
        <strong>{label}</strong>
        <small>{[game.yourVote === index ? 'You' : '', game.otherVote === index ? 'Other player' : ''].filter(Boolean).join(' and ')}</small>
      </button>)}
    </div>
    {game.yourVote !== null && game.otherVote === null && <p role="status">Your answer is locked in. Waiting for the other player.</p>}
    {game.yourVote === null && game.otherVoted && <p role="status">The other player has chosen. Your turn.</p>}
    {game.otherVote !== null && <div className="actions"><p>{game.yourVote === game.otherVote ? 'You picked the same side.' : 'Different picks. Tell each other why.'}</p>
      <button className="button quiet" disabled={!active} onClick={next}>Next card</button></div>}
  </div>
}
