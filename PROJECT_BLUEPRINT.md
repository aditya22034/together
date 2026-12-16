# Together product blueprint

Together is an 18+ place to play games, find people with shared interests, and spend time with friends. Games run in the browser and room state lives in PostgreSQL. The backend is a modular Spring Boot monolith and the frontend is organized by feature. Hosting starts with a single container serving both the UI and API.

| Release area | Included |
| --- | --- |
| Accounts | Adult signup, profiles, revocable sessions, optional mail-backed verification, password reset, account export and deletion |
| Friends and discovery | Opt-in name and interest search, connection inbox, accept/decline, private friend rooms |
| Quick Play | Match two available adults into a private text-and-games room, abandon the queue or leave a room, connect after meeting |
| Games | Four in a Row, Tic-Tac-Toe and Pick a Side with server-checked moves, hidden votes, rematch and reconnect |
| Rooms and media | Invite-only rooms, persistent chat and presence, synchronized YouTube, one-to-one audio/video/screen sharing for private and friend rooms |
| Community safety | Block and report, report queue, moderator audit log, suspension, disconnect and restore |
| Operations | Versioned PostgreSQL migrations, image build and CI checks, local Compose, private staging and production deployment configuration |

Public signup requires an operator-controlled cloud instance, a tested database recovery plan, real email delivery, working HTTPS and TURN, monitored support, reviewed terms and privacy notices, and someone responsible for moderation. Quick Play uses text and games. Group calls, push notifications, identity-document verification and multi-instance support are later work. Paid hosts and payments are deferred.
