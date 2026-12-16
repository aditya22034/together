# Together project status

Date: 15 December 2026 (IST)
Release: 0.2.0 — Games, discovery and private beta deployment

## Implemented

- Added synchronized Four in a Row, Tic-Tac-Toe and Pick a Side. PostgreSQL persists rounds, server rules enforce turns and valid moves, and reconnecting clients reload their round.
- Added opt-in name and interest search, friend requests, a connection inbox, friends hangouts and Quick Play matchmaking. New Quick Play partners share a text-and-games room. They can request a connection from that room.
- Added in-room and profile reporting, blocking, moderator review, an action audit log, suspension with session revocation, and restoration.
- Added email verification, password reset, JSON export and password-confirmed account deletion. Live email delivery is configurable through Resend.
- Kept the Spring Boot/Java and React/TypeScript architecture. Games, social discovery, moderation and account lifecycle have separate modules. Payments and paid hosting features are deferred.
- Prepared Docker and GitHub Actions, free Render/Neon staging, and a separate always-on production blueprint. PostgreSQL is included in local Compose and separate in cloud deployments.

## Key paths and contracts

| Path | Purpose |
| --- | --- |
| `backend/src/main/java/com/together/game/`, `frontend/src/features/games/` | Shared games and round interface |
| `backend/src/main/java/com/together/social/`, `frontend/src/features/social/` | Search, connections, blocks and Quick Play |
| `backend/src/main/java/com/together/moderation/`, `frontend/src/features/moderation/` | Reports, reviews and suspension |
| `backend/src/main/java/com/together/account/`, `frontend/src/features/auth/` | Account lifecycle and recovery |
| `backend/src/main/resources/db/migration/V2__games_and_social.sql`, `V3__account_lifecycle.sql` | Forward migrations over the existing V1 schema |
| `API_DOCUMENTATION.md`, `DATABASE_DESIGN.md`, `ARCHITECTURE_DECISIONS.md` | API, WebSocket, storage and architecture reference |
| `render.yaml`, `infra/render-production.yaml`, `docs/DEPLOYMENT.md` | Staging, production and upgrade instructions |

## Verified locally

- Nine backend tests passed, including seven API integration tests against PostgreSQL and two game-rule unit tests.
- The TypeScript production build and three two-browser Chromium tests passed. They exercised private rooms, all games, discovery, connections, blocking, Quick Play, mocked YouTube playback, chat and rendered WebRTC video with fake media.
- Upgraded a running v1 installation against the same PostgreSQL database. Its existing login session, room and saved message remained usable after V2 and V3 applied.
- Fixed immediate socket closure for both participants when a social room ends and stabilized optimistic discovery preference updates.

## Cloud launch status

Cloud resources were not provisioned. No authenticated deployment account or GitHub remote was available. GitHub-hosted CI, live email delivery, live YouTube, screen sharing, TURN across mobile networks and cloud backup restoration still need a run in the operator's environment. Public promotion also needs reviewed operator terms and privacy notices, a monitored support inbox and moderation ownership. No payments were added.

## Exact next step

Connect an operator-owned private GitHub repository and Render workspace. Deploy the registration-gated staging blueprint with a dedicated PostgreSQL database, then run the release smoke checklist in `docs/DEPLOYMENT.md` before changing registration visibility.
