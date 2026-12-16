package com.together;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDate;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class PrivateRoomsIntegrationTest {
    private static final String ORIGIN = "http://localhost:5173";
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final byte[] TEST_KEY = new byte[32];
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private static EmbeddedPostgres pg;

    @Autowired
    private JdbcClient jdbc;

    @LocalServerPort
    private int port;

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) throws IOException {
        pg = EmbeddedPostgres.builder().setServerConfig("unix_socket_directories", "").start();
        registry.add("spring.datasource.url", () -> pg.getJdbcUrl("postgres", "postgres"));
        registry.add("spring.datasource.username", () -> "postgres");
        registry.add("spring.datasource.password", () -> "");
        registry.add("app.origin", () -> ORIGIN);
        registry.add("app.secure-cookies", () -> "false");
        registry.add("app.jwt-secret", () -> Base64.getEncoder().encodeToString(TEST_KEY));
    }

    @AfterAll
    static void stopDatabase() throws IOException {
        if (pg != null) pg.close();
    }

    @Test
    void originIsRequiredAndAgeIsEnforced() throws Exception {
        var payload = registration(LocalDate.now().minusYears(17).toString());
        assertThat(request("POST", "/api/auth/register", payload, "", null).statusCode()).isEqualTo(403);
        assertThat(request("POST", "/api/auth/register", payload, "", "https://unknown.example").statusCode()).isEqualTo(403);
        assertThat(request("POST", "/api/auth/register", payload, "", ORIGIN).statusCode()).isEqualTo(400);
    }

    @Test
    void credentialsRotateAndLogoutRevokesIssuedAccessTokens() throws Exception {
        var payload = registration("1987-01-12");
        var registration = request("POST", "/api/auth/register", payload, "", ORIGIN);
        assertThat(registration.statusCode()).isEqualTo(201);
        assertThat(registration.headers().allValues("Set-Cookie"))
                .allMatch(value -> value.contains("HttpOnly") && value.contains("SameSite=Strict"));
        assertThat(request("POST", "/api/auth/register", payload, "", ORIGIN).statusCode()).isEqualTo(409);
        var login = request("POST", "/api/auth/login",
                Map.of("email", payload.get("email"), "password", payload.get("password")), "", ORIGIN);
        assertThat(login.statusCode()).isEqualTo(200);
        String refresh = cookie(login, "together_refresh");
        var renewed = request("POST", "/api/auth/refresh", null, refresh, ORIGIN);
        assertThat(renewed.statusCode()).isEqualTo(204);
        assertThat(cookie(renewed, "together_refresh")).isNotEqualTo(refresh);
        assertThat(request("POST", "/api/auth/refresh", null, refresh, ORIGIN).statusCode()).isEqualTo(401);
        assertThat(request("POST", "/api/auth/logout", null, cookie(renewed, "together_refresh"), ORIGIN).statusCode())
                .isEqualTo(204);
        assertThat(request("GET", "/api/me", null, cookie(renewed, "together_access"), null).statusCode())
                .isEqualTo(401);
    }

    @Test
    void roomsPersistChatAndRestrictAccessAndPlaybackControl() throws Exception {
        String host = createUser();
        String guest = createUser();
        String stranger = createUser();
        var created = request("POST", "/api/rooms", Map.of("title", "Tea room"), host, ORIGIN);
        assertThat(created.statusCode()).isEqualTo(201);
        String id = json(created).path("room").path("id").asText();
        String invite = json(created).path("inviteCode").asText();
        String room = "/api/rooms/" + id;
        assertThat(request("GET", room, null, guest, null).statusCode()).isEqualTo(404);
        assertThat(request("POST", "/api/rooms/join", Map.of("code", invite), guest, ORIGIN).statusCode()).isEqualTo(200);
        assertThat(request("POST", "/api/rooms/join", Map.of("code", invite), guest, ORIGIN).statusCode()).isEqualTo(200);
        assertThat(json(request("GET", room, null, guest, null)).path("inviteCode").isNull()).isTrue();
        var message = request("POST", room + "/messages", Map.of("body", "Hello from PostgreSQL"), guest, ORIGIN);
        assertThat(message.statusCode()).isEqualTo(201);
        assertThat(json(request("GET", room + "/messages", null, host, null))
                .path("messages").get(0).path("body").asText()).isEqualTo("Hello from PostgreSQL");
        assertThat(request("GET", room + "/messages", null, stranger, null).statusCode()).isEqualTo(404);
        var state = Map.of("videoId", "M7lc1UVf-VE", "position", 20, "playing", false);
        assertThat(request("PUT", room + "/watch", state, guest, ORIGIN).statusCode()).isEqualTo(403);
        assertThat(request("PUT", room + "/watch", state, host, ORIGIN).statusCode()).isEqualTo(200);
        assertThat(json(request("GET", room, null, guest, null)).path("watch").path("position").asInt()).isEqualTo(20);
        assertThat(request("POST", room + "/leave", null, guest, ORIGIN).statusCode()).isEqualTo(204);
        assertThat(request("GET", room + "/messages", null, guest, null).statusCode()).isEqualTo(404);
        assertThat(request("POST", room + "/close", null, host, ORIGIN).statusCode()).isEqualTo(204);
        assertThat(request("POST", "/api/rooms/join", Map.of("code", invite), guest, ORIGIN).statusCode()).isEqualTo(404);
    }

    @Test
    void gameRoundsPersistRejectStaleMovesAndKeepIcebreakerVotesSecret() throws Exception {
        var host = newUser();
        var guest = newUser();
        var outsider = newUser();
        var room = json(request("POST", "/api/rooms", Map.of("title", "Game tests"), host.cookie(), ORIGIN));
        String id = room.path("room").path("id").asText();
        assertThat(request("POST", "/api/rooms/join", Map.of("code", room.path("inviteCode").asText()),
                guest.cookie(), ORIGIN).statusCode()).isEqualTo(200);
        String game = "/api/rooms/" + id + "/game";
        assertThat(request("GET", game, null, outsider.cookie(), null).statusCode()).isEqualTo(404);
        var started = request("POST", game, Map.of("kind", "TIC_TAC_TOE"), host.cookie(), ORIGIN);
        assertThat(started.statusCode()).isEqualTo(200);
        var state = json(started).path("game");
        String gameId = state.path("gameId").asText();
        assertThat(command(game, guest, gameId, 0, "JOIN", 0).statusCode()).isEqualTo(200);
        assertThat(command(game, guest, gameId, 1, "MOVE", 2).statusCode()).isEqualTo(409);
        assertThat(command(game, host, gameId, 0, "MOVE", 2).statusCode()).isEqualTo(409);
        int[] moves = {0, 3, 1, 4, 2};
        for (int i = 0; i < moves.length; i++) {
            var result = command(game, i % 2 == 0 ? host : guest, gameId, i + 1, "MOVE", moves[i]);
            assertThat(result.statusCode()).isEqualTo(200);
        }
        var ended = json(request("GET", game, null, guest.cookie(), null)).path("game");
        assertThat(ended.path("board").asText()).isEqualTo("11122....");
        assertThat(ended.path("winner").asInt()).isEqualTo(1);
        var card = json(request("POST", game, Map.of("kind", "ICEBREAKER"), host.cookie(), ORIGIN)).path("game");
        String cardId = card.path("gameId").asText();
        assertThat(command(game, guest, cardId, 0, "JOIN", 0).statusCode()).isEqualTo(200);
        assertThat(command(game, host, cardId, 1, "VOTE", 1).statusCode()).isEqualTo(200);
        var hidden = json(request("GET", game, null, guest.cookie(), null)).path("game");
        assertThat(hidden.path("otherVoted").asBoolean()).isTrue();
        assertThat(hidden.path("otherVote").isNull()).isTrue();
        var revealed = json(command(game, guest, cardId, 2, "VOTE", 0)).path("game");
        assertThat(revealed.path("otherVote").asInt()).isEqualTo(1);
        assertThat(command(game, guest, cardId, 3, "NEXT", 0).statusCode()).isEqualTo(200);
        assertThat(command(game, guest, cardId, 4, "END", 0).statusCode()).isEqualTo(200);
        assertThat(json(request("GET", game, null, guest.cookie(), null)).path("game").isNull()).isTrue();
    }

    @Test
    void discoveryConnectionsBlocksAndModerationEnforceUserBoundaries() throws Exception {
        var host = newUser();
        var guest = newUser();
        var mod = newUser();
        assertThat(request("GET", "/api/moderation/reports", null, host.cookie(), null).statusCode()).isEqualTo(403);
        String people = "/api/social/people?q=Integration";
        assertThat(json(request("GET", people, null, guest.cookie(), null)).isEmpty()).isTrue();
        assertThat(request("PUT", "/api/social/visibility", Map.of("discoverable", true), host.cookie(), ORIGIN).statusCode()).isEqualTo(200);
        var listed = json(request("GET", people, null, guest.cookie(), null)).get(0);
        assertThat(listed.path("id").asText()).isEqualTo(host.id().toString());
        assertThat(listed.has("email")).isFalse();
        String connections = "/api/social/connections";
        assertThat(request("POST", connections + "/" + host.id(), null, guest.cookie(), ORIGIN).statusCode()).isEqualTo(204);
        String connection = json(request("GET", connections, null, host.cookie(), null)).get(0).path("id").asText();
        assertThat(request("PUT", connections + "/" + connection, Map.of("accept", true), guest.cookie(), ORIGIN).statusCode()).isEqualTo(404);
        assertThat(request("PUT", connections + "/" + connection, Map.of("accept", true), host.cookie(), ORIGIN).statusCode()).isEqualTo(204);
        var hangout = request("POST", "/api/social/hangouts/" + host.id(), null, guest.cookie(), ORIGIN);
        assertThat(hangout.statusCode()).isEqualTo(200);
        String room = json(hangout).path("id").asText();
        assertThat(json(request("GET", "/api/rooms/" + room, null, guest.cookie(), null)).path("inviteCode").isNull()).isTrue();

        assertThat(request("POST", "/api/reports", Map.of("subjectId", host.id(), "roomId", room, "reason", "HARASSMENT",
                "detail", "Integration report"), guest.cookie(), ORIGIN).statusCode()).isEqualTo(204);
        assertThat(request("PUT", "/api/social/blocks/" + host.id(), null, guest.cookie(), ORIGIN).statusCode()).isEqualTo(204);
        assertThat(request("GET", "/api/rooms/" + room, null, host.cookie(), null).statusCode()).isEqualTo(404);
        var filtered = json(request("GET", people, null, guest.cookie(), null));
        for (JsonNode profile : filtered) assertThat(profile.path("id").asText()).isNotEqualTo(host.id().toString());
        assertThat(request("POST", "/api/social/quick-play", null, host.cookie(), ORIGIN).statusCode()).isEqualTo(200);
        var result = json(request("POST", "/api/social/quick-play", null, guest.cookie(), ORIGIN));
        assertThat(result.path("status").asText()).isEqualTo("WAITING");
        assertThat(request("DELETE", "/api/social/quick-play", null, guest.cookie(), ORIGIN).statusCode()).isEqualTo(204);

        jdbc.sql("UPDATE accounts SET is_moderator = true WHERE id = ?").param(mod.id()).update();
        var report = json(request("GET", "/api/moderation/reports", null, mod.cookie(), null)).get(0);
        assertThat(report.path("subjectId").asText()).isEqualTo(host.id().toString());
        String moderation = "/api/moderation/reports/" + report.path("id").asText();
        assertThat(request("PUT", moderation, Map.of("action", "SUSPEND"), mod.cookie(), ORIGIN).statusCode()).isEqualTo(204);
        assertThat(request("GET", "/api/me", null, host.cookie(), null).statusCode()).isEqualTo(401);
        assertThat(request("PUT", moderation, Map.of("action", "RESTORE"), mod.cookie(), ORIGIN).statusCode()).isEqualTo(204);
        assertThat(request("GET", "/api/me", null, host.cookie(), null).statusCode()).isEqualTo(401);
        jdbc.sql("DELETE FROM quick_play WHERE account_id IN (?, ?)").params(host.id(), guest.id()).update();
    }

    @Test
    void quickPlayPairsOnceKeepsTheRoomTextOnlyAndClosesForBothPlayers() throws Exception {
        var first = newUser();
        var second = newUser();
        assertThat(json(request("POST", "/api/social/quick-play", null, first.cookie(), ORIGIN)).path("status").asText())
                .isEqualTo("WAITING");
        var paired = json(request("POST", "/api/social/quick-play", null, second.cookie(), ORIGIN));
        assertThat(paired.path("status").asText()).isEqualTo("MATCHED");
        String room = paired.path("roomId").asText();
        assertThat(json(request("POST", "/api/social/quick-play", null, first.cookie(), ORIGIN)).path("roomId").asText())
                .isEqualTo(room);
        assertThat(request("GET", "/api/rooms/" + room + "/ice", null, first.cookie(), null).statusCode()).isEqualTo(403);
        assertThat(request("POST", "/api/social/connections/" + second.id(), null, first.cookie(), ORIGIN).statusCode())
                .isEqualTo(204);
        assertThat(request("POST", "/api/rooms/" + room + "/leave", null, first.cookie(), ORIGIN).statusCode()).isEqualTo(204);
        assertThat(request("GET", "/api/rooms/" + room, null, second.cookie(), null).statusCode()).isEqualTo(404);
    }

    @Test
    void accountLinksAreSingleUseAndDeletionRequiresPassword() throws Exception {
        var user = newUser();
        String verify = issueTestToken(user.id(), "VERIFY");
        assertThat(request("POST", "/api/auth/verify-email", Map.of("token", verify), "", ORIGIN).statusCode()).isEqualTo(204);
        assertThat(request("POST", "/api/auth/verify-email", Map.of("token", verify), "", ORIGIN).statusCode()).isEqualTo(400);
        var account = json(request("GET", "/api/account/status", null, user.cookie(), null));
        assertThat(account.path("verified").asBoolean()).isTrue();
        var export = json(request("GET", "/api/account/export", null, user.cookie(), null));
        assertThat(export.path("profile").path("id").asText()).isEqualTo(user.id().toString());
        assertThat(export.toString()).doesNotContain("passwordHash");
        String reset = issueTestToken(user.id(), "RESET");
        assertThat(request("POST", "/api/auth/password/reset", Map.of("token", reset, "password", "A new test password"), "", ORIGIN)
                .statusCode()).isEqualTo(204);
        assertThat(request("GET", "/api/me", null, user.cookie(), null).statusCode()).isEqualTo(401);
        var login = request("POST", "/api/auth/login", Map.of("email", user.email(), "password", "A new test password"), "", ORIGIN);
        assertThat(login.statusCode()).isEqualTo(200);
        String session = cookie(login, "together_access");
        assertThat(request("POST", "/api/account/delete", Map.of("password", "wrong"), session, ORIGIN).statusCode()).isEqualTo(403);
        assertThat(request("POST", "/api/account/delete", Map.of("password", "A new test password"), session, ORIGIN).statusCode()).isEqualTo(204);
        assertThat(request("GET", "/api/me", null, session, null).statusCode()).isEqualTo(401);
    }

    private String issueTestToken(UUID user, String purpose) throws Exception {
        byte[] random = new byte[32];
        new java.security.SecureRandom().nextBytes(random);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(random);
        String digest = java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256")
                .digest(token.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        jdbc.sql("INSERT INTO account_links(digest, account_id, purpose, expires_at) VALUES (?, ?, ?, now() + interval '1 hour')")
                .params(digest, user, purpose).update();
        return token;
    }

    private HttpResponse<String> command(String game, TestUser user, String id, int revision, String action, int value) throws Exception {
        return request("POST", game + "/commands", Map.of("gameId", id, "revision", revision, "action", action,
                "value", value), user.cookie(), ORIGIN);
    }

    private TestUser newUser() throws Exception {
        var payload = registration("1980-10-22");
        var response = request("POST", "/api/auth/register", payload, "", ORIGIN);
        assertThat(response.statusCode()).isEqualTo(201);
        return new TestUser(UUID.fromString(json(response).path("id").asText()), payload.get("email"), cookie(response, "together_access"));
    }

    private record TestUser(UUID id, String email, String cookie) {}

    private String createUser() throws Exception {
        var result = request("POST", "/api/auth/register", registration("1980-10-22"), "", ORIGIN);
        assertThat(result.statusCode()).isEqualTo(201);
        return cookie(result, "together_access");
    }

    private Map<String, String> registration(String birthDate) {
        return Map.of("name", "Integration user", "birthDate", birthDate,
                "email", UUID.randomUUID() + "@example.test", "password", "Integration only password");
    }

    private HttpResponse<String> request(String method, String path, Object body, String cookie, String origin) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).timeout(Duration.ofSeconds(10));
        if (!cookie.isEmpty()) request.header("Cookie", cookie);
        if (origin != null) request.header("Origin", origin);
        if (body != null) request.header("Content-Type", "application/json");
        request.method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body)));
        return HTTP.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private JsonNode json(HttpResponse<String> response) {
        return JSON.readTree(response.body());
    }

    private String cookie(HttpResponse<String> response, String name) {
        return response.headers().allValues("Set-Cookie").stream().filter(value -> value.startsWith(name + "="))
                .findFirst().orElseThrow().split(";", 2)[0];
    }
}
