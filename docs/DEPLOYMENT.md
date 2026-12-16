# Deploy Together

The Docker image serves React, Spring Boot and room WebSockets from one HTTPS origin. PostgreSQL persists accounts, social connections, game state, chat, moderation and room data. The application stays on one instance until realtime fan-out, distributed rate limiting and presence are externalized.

## Upgrade an existing local installation

Back up the v1 PostgreSQL volume first. In the project you originally ran, replace the tracked source files with this release and keep your existing `.env` file. Run `docker compose up --build` in that same directory. Compose identifies volumes by project name. If you move directories, use your original project name with `docker compose -p ORIGINAL_NAME up --build` so the existing named volume is reused. Flyway applies V2 and V3 automatically. Retain the snapshot for rollback, since the old application only knows the V1 migration.

## Free private staging on Render and Neon

1. Push the source to a private GitHub repository. Connect that repository in Render and use the root `render.yaml` blueprint. Reserve the generated HTTPS hostname.
2. Create a dedicated staging PostgreSQL database in Neon. Choose a region near the app and obtain the direct database endpoint. Use unrelated credentials for production.
3. Fill the variables below in Render. Set `REGISTRATION_CODE` to a random value and share it only with your testers.
4. Deploy, open the HTTPS site and confirm `/actuator/health/readiness` reports `UP`. Subsequent automatic deploys wait for GitHub Actions checks.
5. Create two real staging accounts, run the smoke checklist below, and review database activity and logs in the provider consoles.

Render's free web service sleeps after idle time and is intended for preview and testing. Neon has separate compute, storage, and recovery limits. Confirm both providers' current quotas. Keep test and production data in separate databases.

## Production on Render

Use `infra/render-production.yaml` as the Blueprint path in a separate deployment. It selects a paid, always-on web service. Approve that spend and the costs of managed PostgreSQL, email, TURN and monitoring before provisioning. The stack stays the same if you run the image in AWS ECS/EC2 with RDS, HTTPS and CloudWatch instead.

1. Provision PostgreSQL with a backup and recovery policy, and rehearse restoring a snapshot into a disposable instance. Set a recovery objective you can support.
2. Configure a verified sender domain in Resend, a support inbox that someone monitors, and `EMAIL_REQUIRED=true`. Test outbound delivery to real test inboxes. Accounts must verify before discovery or Quick Play opens.
3. Configure your app domain, TLS, readiness check and an external uptime alert. Keep registration gated during the rollout. Review the provider's ingress and client-IP forwarding configuration before changing rate limits. The app deliberately ignores untrusted forwarding headers by default.
4. Create a dedicated moderator account and verify its email. Grant the role from the private PostgreSQL console using a known account ID. Do not grant the role by email address supplied at signup.
   ```sql
   UPDATE accounts SET is_moderator = true
   WHERE id = 'REPLACE_WITH_ACCOUNT_UUID' AND email_verified_at IS NOT NULL AND deleted_at IS NULL;
   ```
5. Publish your operator identity, contact and reviewed terms/privacy notices at `/community`. Define report response ownership, retention, appeals, backups and deletion handling. Get a qualified local review of the policy and operations before promoting the service.
6. Run the smoke checklist with invited users. Open registration only after checking moderation coverage, live delivery and media, restore, and operating costs. Roll out the audience in batches and review error rates and usage.

| Variable | Value |
| --- | --- |
| `APP_ORIGIN` | Exact HTTPS origin without a trailing slash |
| `SECURE_COOKIES` | `true` for any cloud deployment |
| `DATABASE_URL` | Direct JDBC PostgreSQL URL. For Neon, begin with `jdbc:postgresql://HOST/DB?sslmode=verify-full&sslfactory=org.postgresql.ssl.DefaultJavaSSLFactory&channelBinding=require` and confirm the provider's certificate configuration. |
| `DATABASE_USER`, `DATABASE_PASSWORD` | Dedicated database role and password |
| `DATABASE_POOL_SIZE` | Default 5 connections |
| `JWT_SECRET` | Output of `openssl rand -base64 32` |
| `REGISTRATION_CODE` | Invite-only registration when set. Generate a random value. Remove it only for approved public signup. |
| `EMAIL_REQUIRED` | Set `true` to require verified email for discovery and Quick Play |
| `RESEND_API_KEY`, `EMAIL_SENDER` | Resend key and a verified sender, such as `Together <accounts@yourdomain.example>` |
| `SUPPORT_EMAIL` | Public, monitored support address |
| `ICE_URLS` | Comma-delimited STUN/TURN URIs |
| `TURN_SECRET` | Shared coturn REST secret. Use at least 32 characters. |
| `PORT` | Defaults to 8080 |

Host TURN on a reachable relay endpoint with public UDP and TCP, restrictive peer policies, quotas, and monitoring. Test a relayed call from mobile data. The application serves short-lived TURN credentials only to members of media-enabled rooms.

## Release smoke checklist

- Register two adults and verify email delivery, reset links, logout, export and deletion of a disposable account.
- Enable discovery for one account, search by name and interest with the other, accept a request, and open a friend room. Confirm a blocked account cannot find or match the blocker.
- Start all three games. Verify turn order, hidden votes, reconnect and rematch. Match two unconnected accounts via Quick Play and leave the room from either side.
- File a report, review it with a moderator, suspend the reported account, then restore it. Confirm suspension revokes both HTTP and live access.
- Check private-room video, screen sharing with tab audio and live YouTube playback over HTTPS. Test mobile and browser permissions.
- Restart the service, confirm persistence, and restore a snapshot into a separate database. Record recovery timings and the exact rollback steps.

## Provider references

- [Render free-tier limits](https://render.com/docs/free)
- [Render Blueprint specification](https://render.com/docs/blueprint-spec)
- [Neon connection guide](https://neon.com/docs/connect/connect-from-any-app)
- [Resend email API](https://resend.com/docs/api-reference/emails/send-email)
- [AWS Free Tier](https://aws.amazon.com/free/)
