package com.together.room;

import com.together.shared.RequestLimits;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class RoomService {
    private static final int HISTORY_LIMIT = 50;
    private static final int MEMBER_LIMIT = 16;
    private static final SecureRandom RANDOM = new SecureRandom();
    private final RoomRepository rooms;
    private final MessageRepository messages;
    private final RequestLimits limits;

    RoomService(RoomRepository rooms, MessageRepository messages, RequestLimits limits) {
        this.rooms = rooms;
        this.messages = messages;
        this.limits = limits;
    }

    @Transactional
    RoomApi.Detail create(UUID user, String title) {
        limits.check("rooms:create:" + user, 15, Duration.ofHours(1));
        byte[] entropy = new byte[24];
        RANDOM.nextBytes(entropy);
        UUID room = UUID.randomUUID();
        rooms.insert(room, user, title.strip(), Base64.getUrlEncoder().withoutPadding().encodeToString(entropy), RoomApi.Kind.PRIVATE);
        rooms.addMember(room, user);
        return detail(user, room);
    }

    @Transactional
    UUID join(UUID user, String code) {
        limits.check("rooms:join:" + user, 30, Duration.ofMinutes(10));
        var room = rooms.lockByInvite(code).orElseThrow(RoomService::notFound);
        if (!canAccess(room.id(), user)) {
            if (rooms.blockedPair(room.ownerId(), user)) throw notFound();
            if (rooms.members(room.id()).size() >= MEMBER_LIMIT) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "This room is full.");
            }
            rooms.addMember(room.id(), user);
        }
        return room.id();
    }

    List<RoomApi.Summary> list(UUID user) {
        return rooms.list(user);
    }

    @Transactional(readOnly = true, isolation = org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
    RoomApi.Detail detail(UUID user, UUID roomId) {
        requireMember(roomId, user);
        var room = rooms.find(roomId).orElseThrow(RoomService::notFound);
        return new RoomApi.Detail(room.summary(), room.kind() == RoomApi.Kind.PRIVATE && room.ownerId().equals(user) ? room.inviteCode() : null,
                rooms.members(roomId), room.watch());
    }

    @Transactional
    public void leaveQuickPlay(UUID user, UUID id) {
        var room = rooms.lock(id);
        if (room.isPresent() && room.get().kind() == RoomApi.Kind.QUICK_PLAY) {
            requireMember(id, user);
            rooms.close(id);
        }
    }

    @Transactional
    boolean leave(UUID user, UUID id) {
        var room = rooms.lock(id).orElseThrow(RoomService::notFound);
        requireMember(id, user);
        if (room.kind() != RoomApi.Kind.PRIVATE) {
            rooms.close(id);
            return true;
        }
        if (room.ownerId().equals(user)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The owner can close the room.");
        }
        if (rooms.removeMember(id, user) == 0) {
            throw notFound();
        }
        return false;
    }

    @Transactional
    void close(UUID owner, UUID id) {
        var room = rooms.lock(id).orElseThrow(RoomService::notFound);
        requireOwner(room, owner);
        rooms.close(id);
    }

    @Transactional(readOnly = true, isolation = org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
    RoomApi.History history(UUID user, UUID id, long before) {
        requireMember(id, user);
        if (before < 1) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The history cursor is invalid.");
        }
        var entries = messages.list(id, user, before, HISTORY_LIMIT + 1);
        var page = entries.subList(0, Math.min(entries.size(), HISTORY_LIMIT));
        String next = entries.size() > HISTORY_LIMIT ? page.getLast().id() : null;
        return new RoomApi.History(page.reversed(), next);
    }

    @Transactional
    RoomApi.Message send(UUID user, UUID id, String body) {
        limits.check("rooms:chat:" + user, 30, Duration.ofMinutes(1));
        rooms.lock(id).orElseThrow(RoomService::notFound);
        requireMember(id, user);
        return messages.insert(id, user, body.strip());
    }

    @Transactional
    RoomApi.Watch watch(UUID owner, UUID id, RoomApi.UpdateWatch input) {
        limits.check("rooms:watch:" + owner, 30, Duration.ofMinutes(1));
        var room = rooms.lock(id).orElseThrow(RoomService::notFound);
        requireOwner(room, owner);
        return rooms.updateWatch(id, input);
    }

    @Transactional
    public UUID createSocial(UUID host, UUID guest, RoomApi.Kind kind) {
        byte[] entropy = new byte[24];
        RANDOM.nextBytes(entropy);
        UUID room = UUID.randomUUID();
        rooms.insert(room, host, kind == RoomApi.Kind.QUICK_PLAY ? "Quick play" : "Friends hangout",
                Base64.getUrlEncoder().withoutPadding().encodeToString(entropy), kind);
        rooms.addMember(room, host);
        rooms.addMember(room, guest);
        return room;
    }

    public void lockMember(UUID room, UUID user) {
        rooms.lock(room).orElseThrow(RoomService::notFound);
        requireMember(room, user);
    }

    public void checkMember(UUID room, UUID user) {
        requireMember(room, user);
    }

    public void requireMedia(UUID room, UUID account) {
        requireMember(room, account);
        if (rooms.find(room).orElseThrow(RoomService::notFound).kind() == RoomApi.Kind.QUICK_PLAY) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Quick Play rooms use text and games.");
        }
    }

    public boolean chatAllowed(UUID from, UUID to) { return !rooms.blockedPair(from, to); }

    public boolean mediaAllowed(UUID room, UUID from, UUID to) {
        return rooms.find(room).map(value -> value.kind() != RoomApi.Kind.QUICK_PLAY).orElse(false)
                && !rooms.blockedPair(from, to);
    }

    public boolean canAccess(UUID room, UUID user) {
        return rooms.canAccess(room, user);
    }

    private void requireMember(UUID room, UUID user) {
        if (!canAccess(room, user)) {
            throw notFound();
        }
    }

    private void requireOwner(RoomRepository.Room room, UUID user) {
        requireMember(room.id(), user);
        if (!room.ownerId().equals(user)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only the room owner can do this.");
        }
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Room unavailable.");
    }
}
