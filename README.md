# Together

**[Try Together live](https://together-staging.onrender.com)**

Together is a real-time hangout app for adults. Invite a partner or friend to a private room, watch YouTube in sync, jump on a video call, or play Four in a Row, Tic-Tac-Toe, and Pick a Side. Quick Play pairs people who want to play a game.

## How it works

The React and TypeScript client is served by a Java 21 and Spring Boot application. A Docker image runs the app on Render, and Neon PostgreSQL stores accounts, rooms, chat, and game state. Flyway manages schema changes.

```mermaid
flowchart LR
    A["Browser"] <-->|"HTTP and WebSocket"| B["Spring Boot on Render"]
    C["Other browser"] <-->|"HTTP and WebSocket"| B
    B <-->|"SQL"| D[("Neon PostgreSQL")]
    A <-->|"WebRTC media"| C
```

## Engineering decisions

| Challenge | Implementation |
| --- | --- |
| Keep a room consistent across browsers and reconnects | Commit chat, playback, and game changes to PostgreSQL before publishing WebSocket updates. A reconnecting client fetches the current state from the server. |
| Reject conflicting game moves | Validate turns on the server and use a game revision to reject commands based on stale state. |
| Keep private rooms and calls scoped to members | Check membership in the backend for room access, chat, and call signaling. Quick Play rooms allow text and games. |
| Support revocable login sessions | Hash passwords with BCrypt, use HttpOnly cookies, and rotate refresh tokens. The server checks the stored session when validating access. |

Read the [architecture decisions](ARCHITECTURE_DECISIONS.md), [database design](DATABASE_DESIGN.md), and [API contracts](API_DOCUMENTATION.md).

## Release verification

The 0.2 release passed **nine backend tests**, including seven API integration tests against PostgreSQL, and **three two-browser Playwright tests**. They covered private-room access, saved chat, games, discovery, blocking, and matchmaking. The browser suite used simulated camera and microphone input and mocked YouTube playback.

The database upgrade test preserved an existing login session, room, and saved message when Flyway applied migrations V2 and V3. [Release notes](PROJECT_STATUS.md) · [CI workflow](.github/workflows/ci.yml)

## Run locally

For a fresh setup, install Docker with Compose and run this in a shell with OpenSSL.

```bash
printf 'DATABASE_PASSWORD=%s\nJWT_SECRET=%s\n' "$(openssl rand -hex 24)" "$(openssl rand -base64 32)" > .env
docker compose up --build
```

Open [localhost:8080](http://localhost:8080). For upgrade instructions, cloud configuration, and release checks, see the [deployment guide](docs/DEPLOYMENT.md).
