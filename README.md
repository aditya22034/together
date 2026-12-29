# Together

**[Try Together live](https://together-staging.onrender.com)**

Together is a web app for adults 18 and older to hang out with a partner or friend, even when they’re in different places. Create a private room and share the invite to get started.

- **Play together** in Four in a Row, Tic-Tac-Toe, and Pick a Side, or find an opponent in Quick Play.
- **Chat or start a video call** in a private room.
- **Watch YouTube together** with synchronized playback.

The public launch scope and acceptance criteria are in [PROJECT_BLUEPRINT.md](PROJECT_BLUEPRINT.md).

## Upgrade if you already ran Together

Keep your original project directory and `.env` file, back up PostgreSQL, then replace the source and rerun `docker compose up --build`. Flyway applies V2 and V3. See [docs/DEPLOYMENT.md](docs/DEPLOYMENT.md) for volume-preserving upgrade steps.

## Run locally

Requirements are Docker with the Compose plugin and a terminal with OpenSSL. Generate the two local secrets and start PostgreSQL and the app.

```bash
cp .env.example .env
printf 'DATABASE_PASSWORD=%s\nJWT_SECRET=%s\n' "$(openssl rand -hex 24)" "$(openssl rand -base64 32)" > .env
docker compose up --build
```

Open http://localhost:8080. For camera and microphone locally, use the loopback address shown here. For mobile devices and remote users, serve the app over HTTPS with a configured and tested TURN server. To stop the app while keeping its PostgreSQL data, run `docker compose down`.

## Develop and test

- Backend builds with Java 21 and Maven 3.9 using `cd backend && mvn verify`. Integration tests start a temporary PostgreSQL instance and must run as a regular user.
- Frontend builds with Node.js 22, `cd frontend && npm ci && npm run build`.
- To develop with the Vite server, set `APP_ORIGIN=http://localhost:5173` and `SECURE_COOKIES=false` on a local Spring Boot process listening on port 8080, start the API with database settings, and run `npm run dev` in `frontend/`. Use the Vite URL for the browser.
- To run the two-browser suites, start a clean local instance, set `APP_TEST_URL` to its browser URL, then run `npx playwright install chromium` and `npm run test:e2e` from `frontend/`. The test uses fabricated camera and microphone input and creates test room records.
- [API_DOCUMENTATION.md](API_DOCUMENTATION.md) describes HTTP and WebSocket contracts. [DATABASE_DESIGN.md](DATABASE_DESIGN.md) documents storage and constraints.

## Private cloud staging

See [docs/DEPLOYMENT.md](docs/DEPLOYMENT.md) for free Render/Neon staging, a separately configured always-on production service, AWS options, environment variables, and release checks. The public rollout gates remain in the project blueprint.

## Manual verification checklist

- [ ] Register two adults in separate browser profiles. Try a recent date of birth and confirm registration is denied. Edit a profile, sign out, and sign in again.
- [ ] Create a room, copy the invite and join as the second account. Visit the room URL from a third account and confirm access is denied. Check presence when a guest disconnects.
- [ ] Exchange messages, reload and verify history. Restart the app with the same database volume and repeat. Close the room and confirm the invite expires.
- [ ] Load an embeddable YouTube video. Play, pause, and seek as the owner. Verify that the second browser and a late joiner receive the same state. Confirm the browser offers an enable-playback button when autoplay is blocked.
- [ ] Join a call from two devices. Check microphone, camera, mute, and tab sharing with audio on a browser that offers it. Test with one device on mobile data, then confirm a TURN relay path under the staging HTTPS origin.
- [ ] Review the staging registration gate, health, errors, database restart behaviour and WebSocket reconnects before inviting testers.

- [ ] Play all three games with two accounts and reload during a round. Check name or interest search, connection approval, Quick Play, report, block and moderator suspension.
