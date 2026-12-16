# API contracts

All routes use JSON. Authenticated requests use the `together_access` cookie. The refresh cookie is scoped to `/api/auth`. Browser writes require the exact configured Origin. The application uses standard problem details on application and validation errors. Security filters can return a status-only response.

| Method and path | Request | Success |
| --- | --- | --- |
| GET /actuator/health | None | 200 status object when healthy |
| GET /api/auth/options | None | 200 `{codeRequired}` |
| POST /api/auth/register | `{email,password,name,birthDate,registrationCode?}`, ISO date, 18+, password 12 characters and at most 72 UTF-8 bytes | 201 Profile and cookies |
| POST /api/auth/login | `{email,password}` | 200 Profile and cookies |
| POST /api/auth/refresh | Refresh cookie | 204, rotated cookies |
| POST /api/auth/logout | Refresh cookie | 204, deletes session and expires both browser cookies |
| GET /api/me | None | 200 Profile |
| PUT /api/me | `{name,bio,avatarUrl,interests}`, HTTPS avatar URL or null | 200 Profile |
| GET /api/rooms | None | 200 list of Room summaries |
| POST /api/rooms | `{title}` (1–80 characters) | 201 Room detail |
| POST /api/rooms/join | `{code}` (32-character invite code) | 200 `{id}` |
| GET /api/rooms/{id} | None | 200 Room detail |
| POST /api/rooms/{id}/leave | None, non-owner member | 204 |
| POST /api/rooms/{id}/close | None, owner | 204 |
| GET /api/rooms/{id}/messages | Optional positive decimal `before` cursor | 200 `{messages,nextBefore}`, at most 50 ascending messages |
| POST /api/rooms/{id}/messages | `{body}` (1–1000 characters) | 201 Message |
| PUT /api/rooms/{id}/watch | `{videoId,position,playing}`, YouTube video ID and seconds from 0 to 86400, owner | 200 Watch |
| GET /api/rooms/{id}/ice | None | 200 STUN/TURN entries `{urls,username,credential}` |

- Profile: `{id,email,name,bio,avatarUrl,interests}`. Only the account owner receives the email.
- Room summary: `{id,title,ownerId,createdAt}`. Room detail: `{room,inviteCode,members,watch}`. Invite code is null for guests. Members contain `id,name,avatarUrl`.
- Watch: `{videoId,position,playing,updatedAt}`. Position is recorded at `updatedAt`. Room detail returns null before a video is selected.
- Message: `{id,authorId,authorName,body,sentAt}`. Message IDs and pagination cursors are decimal strings.
- A 401 means an expired session or invalid credentials. A 403 means a disallowed origin, missing registration code or forbidden owner operation. A 404 conceals rooms a user cannot access. A 409 covers duplicate email, a full room or an incompatible owner operation. Rate limits return 429.

## WebSocket

Connect to `/ws/rooms/{id}` on the same origin using the access cookie. A successfully authorized member receives `{type:"hello",peerId}` and `{type:"presence",peers:[{peerId,userId,ready}]}`. Server chat events contain `{type:"message",message}`. After `{type:"room-changed"}`, fetch the room detail again. On reconnect, also reload history.

Client commands are `{type:"ping"}`, answered with `{type:"pong"}`, and `{type:"call-state",ready}`. An active caller can send `{type:"signal",to,kind,data}` to another active account in the room. The recipient gets `{type:"signal",from,kind,data}`. Supported kinds are `offer`, `answer` and `ice`. The server limits frame size and revalidates active sessions and room membership. Closing a room or leaving it removes the relevant transports.

## Games and social discovery

The room summary includes `kind` with values `PRIVATE`, `FRIENDS` and `QUICK_PLAY`. Only a private-room owner receives an invite code. Either participant can close a friends or Quick Play room by leaving. Quick Play rooms use chat and games. The ICE route is now `GET /api/rooms/{id}/ice` for members of media-enabled rooms.

| Method and path | Request | Success |
| --- | --- | --- |
| GET /api/rooms/{id}/game | None | 200 `{game}`; null when the room has no active game |
| POST /api/rooms/{id}/game | `{kind}` with `TIC_TAC_TOE`, `FOUR_IN_A_ROW` or `ICEBREAKER` | 200 `{game}` |
| POST /api/rooms/{id}/game/commands | `{gameId,revision,action,value?}` | 200 `{game}` |
| GET /api/social/visibility | None | 200 `{discoverable}` |
| PUT /api/social/visibility | `{discoverable}` | 200 `{discoverable}` |
| GET /api/social/people | Optional `q`, max 80 chars, name/interest substring | 200 list of `{id,name,bio,interests,connectionId,state,incoming}` |
| GET /api/social/connections | None | 200 list of `{id,personId,name,state,incoming,updatedAt}` |
| POST /api/social/connections/{personId} | None | 204 creates pending request for a public profile or an active Quick Play peer |
| PUT /api/social/connections/{requestId} | `{accept}`, as recipient | 204 updates request |
| POST /api/social/hangouts/{personId} | None; accepted connection required | 200 `{id}` with existing or new room |
| GET /api/social/blocks | None | 200 list of `{id,name}` |
| PUT /api/social/blocks/{personId} | None | 204 adds block and closes the pair's social rooms |
| DELETE /api/social/blocks/{personId} | None | 204 removes block |
| POST /api/social/quick-play | None | 200 `{status,roomId}`; wait with `WAITING` or enter the room with `MATCHED` |
| DELETE /api/social/quick-play | None | 204 cancels active queue or abandons a race with a completed match |

Game state includes `gameId,kind,firstPlayer,secondPlayer,board,turn,winner,card,yourVote,otherVote,otherVoted,revision`. A board is a row-major string of `.`, `1` and `2`. Commands are `JOIN`, `MOVE`, `VOTE`, `NEXT` and `END`. Moves take a zero-based square for Tic-Tac-Toe or column for Four in a Row. Votes take 0 or 1. Stale revisions return 409. A winner is player 1 or 2, 0 for draw, and null before the result. The socket sends `{type:"game-changed"}` after commit. Clients re-fetch their personalized game view, which reveals the other vote only after both answer.

Search only exposes opted-in accounts and hides mutually blocked pairs. When `EMAIL_REQUIRED=true`, email verification is required for discovery, friend requests and Quick Play. Quick Play clients send a heartbeat through the same POST endpoint every few seconds while waiting. A vacant queue entry expires in 45 seconds.

## Accounts and community

| Method and path | Request | Success |
| --- | --- | --- |
| GET /api/community | None | 200 `{supportEmail}` |
| GET /api/account/status | None | 200 `{emailEnabled,emailRequired,verified}` |
| POST /api/account/verification | None | 204 requests a verification link |
| POST /api/auth/verify-email | `{token}` | 204 consumes verification link |
| POST /api/auth/password/forgot | `{email}` | 204 general acknowledgement |
| POST /api/auth/password/reset | `{token,password}` | 204 updates password and revokes sessions |
| GET /api/account/export | Optional decimal `before` | 200 `{profile,birthDate,messages,nextBefore}`, up to 250 authored messages per page |
| POST /api/account/delete | `{password}` | 204 removes profile data, revokes sessions, closes rooms and erases authored chat |
| POST /api/reports | `{subjectId,roomId?,reason,detail}` | 204 opens report |
| GET /api/moderation/access | None | 200 `{moderator}` |
| GET /api/moderation/reports | Moderator only | 200 review queue |
| PUT /api/moderation/reports/{id} | `{action}`, one of `DISMISS`, `SUSPEND`, `RESTORE` | 204 records decision |

Report reasons are `HARASSMENT`, `SPAM`, `AGE_CONCERN` or `OTHER`; detail is a string of at most 500 characters. The moderator queue exposes `id,subjectId,subjectName,reason,detail,state,createdAt,suspended`. A suspension removes sessions and disconnects sockets; restoring the user requires them to sign in again.
