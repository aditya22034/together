package com.together.realtime;

import com.together.account.SessionRepository;
import com.together.room.RoomApi;
import com.together.room.RoomService;
import com.together.shared.RequestLimits;
import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.socket.*;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import static org.springframework.web.socket.CloseStatus.*;

@Component
public class RoomSocket extends TextWebSocketHandler {
    private static final int MAX_FRAME = 48 * 1024;
    private static final int MAX_CONNECTIONS = 300;
    private static final int CONNECTIONS_PER_USER = 4;
    private static final Set<String> SIGNAL_KINDS = Set.of("offer", "answer", "ice");
    private final Map<String, Peer> connections = new ConcurrentHashMap<>();
    private final RoomService rooms;
    private final SessionRepository sessions;
    private final RequestLimits limits;
    private final JsonMapper json;

    RoomSocket(RoomService rooms, SessionRepository sessions, RequestLimits limits, JsonMapper json) {
        this.rooms = rooms;
        this.sessions = sessions;
        this.limits = limits;
        this.json = json;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession transport) throws IOException {
        if (!(transport.getPrincipal() instanceof JwtAuthenticationToken authentication) || transport.getUri() == null) {
            transport.close(POLICY_VIOLATION);
            return;
        }
        var jwt = authentication.getToken();
        UUID user = UUID.fromString(jwt.getSubject());
        UUID room;
        try {
            room = UUID.fromString(transport.getUri().getPath().substring("/ws/rooms/".length()));
        } catch (IllegalArgumentException ex) {
            transport.close(POLICY_VIOLATION);
            return;
        }
        if (!rooms.canAccess(room, user)) {
            transport.close(POLICY_VIOLATION);
            return;
        }
        transport.setTextMessageSizeLimit(MAX_FRAME);
        var wrapped = new ConcurrentWebSocketSessionDecorator(transport, 5000, MAX_FRAME * 4);
        var peer = new Peer(wrapped, room, user, UUID.fromString(jwt.getId()), jwt.getExpiresAt());
        if (!register(peer)) {
            transport.close(POLICY_VIOLATION);
            return;
        }
        send(peer, Map.of("type", "hello", "peerId", wrapped.getId()));
        presence(room);
    }

    private synchronized boolean register(Peer peer) {
        if (connections.size() >= MAX_CONNECTIONS
                || connections.values().stream().filter(other -> other.user.equals(peer.user)).count() >= CONNECTIONS_PER_USER) {
            return false;
        }
        connections.put(peer.socket.getId(), peer);
        return true;
    }

    @Override
    protected void handleTextMessage(WebSocketSession socket, TextMessage message) {
        Peer from = connections.get(socket.getId());
        if (from == null || !authorized(from)) {
            if (from != null) {
                disconnect(from, POLICY_VIOLATION);
            }
            return;
        }
        try {
            limits.check("socket:" + from.user, 180, Duration.ofMinutes(1));
            JsonNode input = json.readTree(message.getPayload());
            switch (input.path("type").asText()) {
                case "ping" -> send(from, Map.of("type", "pong"));
                case "call-state" -> callState(from, input);
                case "signal" -> signal(from, input);
                default -> disconnect(from, BAD_DATA);
            }
        } catch (ResponseStatusException | tools.jackson.core.JacksonException ex) {
            disconnect(from, POLICY_VIOLATION);
        }
    }

    private void callState(Peer peer, JsonNode input) {
        if (!input.path("ready").isBoolean()) {
            disconnect(peer, BAD_DATA);
            return;
        }
        peer.ready = input.path("ready").asBoolean();
        presence(peer.room);
    }

    private void signal(Peer from, JsonNode input) {
        String kind = input.path("kind").asText();
        Peer target = connections.get(input.path("to").asText());
        JsonNode data = input.path("data");
        if (target == null || !target.room.equals(from.room) || target.user.equals(from.user)
                || !SIGNAL_KINDS.contains(kind) || !data.isObject() || !from.ready || !target.ready
                || !authorized(target) || !rooms.mediaAllowed(from.room, from.user, target.user)) {
            return;
        }
        send(target, Map.of("type", "signal", "from", from.socket.getId(), "kind", kind, "data", data));
    }

    @Override
    public void afterConnectionClosed(WebSocketSession socket, CloseStatus status) {
        Peer peer = connections.remove(socket.getId());
        if (peer != null) {
            presence(peer.room);
        }
    }

    @Override
    public void handleTransportError(WebSocketSession socket, Throwable exception) {
        Peer peer = connections.get(socket.getId());
        if (peer != null) {
            disconnect(peer, SERVER_ERROR);
        }
    }

    public void gameChanged(UUID room) {
        broadcast(room, Map.of("type", "game-changed"));
    }

    public void disconnectUser(UUID account) {
        connections.values().stream().filter(peer -> peer.user.equals(account))
                .forEach(peer -> disconnect(peer, POLICY_VIOLATION));
    }

    public void changed(UUID room) {
        broadcast(room, Map.of("type", "room-changed"));
    }

    public void message(UUID room, RoomApi.Message message) {
        var value = Map.of("type", "message", "message", message);
        peers(room).stream().filter(this::authorized)
                .filter(peer -> rooms.chatAllowed(message.authorId(), peer.user)).forEach(peer -> send(peer, value));
    }

    public void removeMember(UUID room, UUID user) {
        peers(room).stream().filter(peer -> peer.user.equals(user)).forEach(peer -> disconnect(peer, POLICY_VIOLATION));
        changed(room);
    }

    public void closeRoom(UUID room) {
        peers(room).forEach(peer -> disconnect(peer, POLICY_VIOLATION));
    }

    @Scheduled(fixedDelay = 10_000)
    void prune() {
        connections.values().stream().filter(peer -> !authorized(peer))
                .forEach(peer -> disconnect(peer, POLICY_VIOLATION));
    }

    private boolean authorized(Peer peer) {
        return peer.expiresAt.isAfter(Instant.now()) && sessions.active(peer.session, peer.user)
                && rooms.canAccess(peer.room, peer.user);
    }

    private synchronized void presence(UUID room) {
        var participants = peers(room).stream()
                .map(peer -> Map.of("peerId", peer.socket.getId(), "userId", peer.user, "ready", peer.ready)).toList();
        broadcast(room, Map.of("type", "presence", "peers", participants));
    }

    private List<Peer> peers(UUID room) {
        return connections.values().stream().filter(peer -> peer.room.equals(room)).toList();
    }

    private void broadcast(UUID room, Object event) {
        peers(room).stream().filter(this::authorized).forEach(peer -> send(peer, event));
    }

    private void send(Peer peer, Object value) {
        try {
            peer.socket.sendMessage(new TextMessage(json.writeValueAsString(value)));
        } catch (IOException | IllegalStateException ex) {
            disconnect(peer, SERVER_ERROR);
        }
    }

    private void disconnect(Peer peer, CloseStatus code) {
        if (connections.remove(peer.socket.getId(), peer)) {
            try {
                peer.socket.close(code);
            } catch (IOException ignored) {
                // The transport may already be gone.
            }
            presence(peer.room);
        }
    }

    private static class Peer {
        final WebSocketSession socket;
        final UUID room;
        final UUID user;
        final UUID session;
        final Instant expiresAt;
        volatile boolean ready;

        Peer(WebSocketSession socket, UUID room, UUID user, UUID session, Instant expiresAt) {
            this.socket = socket;
            this.room = room;
            this.user = user;
            this.session = session;
            this.expiresAt = expiresAt;
        }
    }
}
