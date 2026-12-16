# Architecture decisions

## Modular monolith

A Java process serves both the API and the compiled React client behind a single origin. In Java, package by capability. Controllers define the HTTP boundary, services own business rules and transaction scope, and repositories own SQL. The room socket delivers events and ephemeral call signals. In React, keep routing, shared utilities and feature-specific components and hooks separate. Dependencies between features use typed contracts.

## Supported Spring Boot release

Start the new code on Spring Boot 4.0 with Java 21. The 3.5 line listed in the brief reached its last open-source release, so using the supported 4.0 line avoids beginning public product development on that lifecycle. Review newer supported patch versions before deployment.

## Explicit PostgreSQL queries

Use Spring JDBC and Flyway. The initial flows depend on explicit PostgreSQL locking, atomic refresh rotation with `UPDATE … RETURNING`, and constrained cursor queries. Keeping these statements in small repositories gives maintainers one representation to debug while DTOs define the public contract. Revisit object mapping if richer aggregate loading becomes necessary.

## Session and origin boundary

Use short-lived signed access JWTs and opaque rotating refresh credentials. Store only the refresh digest and look up the session on protected requests so revocation applies immediately at the HTTP boundary. Use HttpOnly, SameSite cookies and enforce the exact app origin for writes and WebSocket handshakes. A live socket periodically revalidates its session and membership. Signing secrets, database credentials and TURN secrets belong in environment configuration.

## Realtime and media

Persist chat and playback through HTTP transactions and publish room events over WebSocket after commit. Clients reload durable state on reconnect. The WebRTC call exchanges signalling only within the room and issues short-lived coturn credentials when configured. One app instance owns sockets and rate-limit windows in this milestone. External state and fan-out are required before multiple instances.

## Games and personalized room views

Use the existing room transaction boundary for games. The database revision rejects double moves and stale commands. The WebSocket broadcasts only an invalidation event. Each client fetches its view over the authorized HTTP route, so private card answers never travel in a shared event.

## Discovery and trust boundaries

Connections require explicit acceptance and search visibility is opt-in. A single transaction lock orders relationship changes and Quick Play matching so blocks are checked consistently with room creation. Quick Play joins only people who explicitly request a game, with text-and-game rooms and no media credentials. Private and friend rooms retain media. Browser guards complement server-side checks.

## Account email

Use Resend over HTTPS so the same image can run on a provider that restricts SMTP. Dispatch mail after the token transaction commits. Link secrets live only in the outbound event and URL fragment, while PostgreSQL stores a digest. The provider configuration and real deliverability are release checks.
