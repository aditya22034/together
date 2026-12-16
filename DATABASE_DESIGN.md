# Database design

PostgreSQL manages all durable state through Flyway. Each application database has its own migration history. Apply schema changes through a new numbered migration after the initial baseline.

| Table | Purpose and constraints |
| --- | --- |
| `accounts` | UUID identity, normalized unique email, adaptive password hash, 18+ date of birth and profile data. An optional suspension timestamp gates authentication. |
| `account_sessions` | Revocable session ID linked to the account. A unique SHA-256 digest of the high-entropy refresh credential supports atomic rotation. Session expiry is fixed at issuance. An index supports scheduled cleanup. |
| `rooms` | Owner, unguessable invite credential, soft-close timestamp and current YouTube video ID, position, playback state and update time. |
| `room_members` | Room/account join table with a composite key, join timestamps and an account lookup index. |
| `messages` | Durable room chat with identity ID, author and timestamp. The room-and-ID index supports cursor pagination. |

Room mutations lock the owning room row so joins, departures, closure, watch updates and new messages have a deterministic ordering per room. Membership and message history reads use a consistent PostgreSQL snapshot. Live presence and signalling occupy process memory. Data retention, account export and deletion are tracked in the next account milestone.

## V2 — Games, social and moderation

Games use one current record per room. It holds a round UUID and a monotonic revision, plus seats, board, turns, result and private card votes. Room-row locks serialize game commands with room closure. Connection pairs have a canonical unique index so reciprocal requests cannot create two relationships. Blocks are directed and checked in both directions. Quick Play serializes queue and pair mutations with a PostgreSQL advisory transaction lock, with expiring waiting entries. Reports and moderator actions are persistent. An account suspension revokes session rows.

## V3 — Account lifecycle

Account links store a SHA-256 token digest, action purpose and expiry. The account row lock serializes token consumption, password reset and deletion. Expired links are cleaned up. Export pages include the caller's own profile, date of birth and authored chat. Account deletion scrubs profile fields and authored chat, removes sessions and social edges, and keeps an anonymized ID where referential integrity requires it. Moderation records and previous backups can retain limited history. The operator defines and enforces backup and moderation retention separately.
