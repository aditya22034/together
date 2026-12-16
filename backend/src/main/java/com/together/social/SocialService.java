package com.together.social;

import com.together.account.AccountLifecycle;
import com.together.config.EmailSettings;
import com.together.room.RoomApi;
import com.together.room.RoomService;
import com.together.shared.RequestLimits;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
class SocialService {
    private final SocialRepository social;
    private final RoomService rooms;
    private final RequestLimits limits;
    private final AccountLifecycle accounts;
    private final EmailSettings email;

    SocialService(SocialRepository social, RoomService rooms, RequestLimits limits, AccountLifecycle accounts, EmailSettings email) {
        this.social = social;
        this.rooms = rooms;
        this.limits = limits;
        this.accounts = accounts;
        this.email = email;
    }

    List<SocialApi.Person> search(UUID user, String term) {
        accounts.requireSocialAccess(user);
        limits.check("discover:" + user, 80, Duration.ofMinutes(1));
        return social.search(user, term.strip(), email.required());
    }

    SocialApi.Visibility visibility(UUID user) {
        accounts.requireSocialAccess(user);
        return new SocialApi.Visibility(social.discoverable(user));
    }

    SocialApi.Visibility visibility(UUID user, boolean value) {
        accounts.requireSocialAccess(user);
        social.visibility(user, value);
        return new SocialApi.Visibility(value);
    }

    List<SocialApi.Connection> connections(UUID user) { return social.connections(user); }

    @Transactional
    void request(UUID user, UUID other) {
        accounts.requireSocialAccess(user);
        limits.check("connect:" + user, 15, Duration.ofHours(1));
        social.serialise();
        otherUser(user, other);
        if ((!social.visible(other) && !social.metInQuickPlay(user, other)) || social.blocked(user, other)) throw unavailable();
        var existing = social.relation(user, other);
        if (existing.isPresent()) {
            if (existing.get().state() == SocialApi.State.DECLINED) throw unavailable();
            return;
        }
        social.request(user, other);
    }

    @Transactional
    void decide(UUID user, UUID request, boolean accepted) {
        accounts.requireSocialAccess(user);
        social.serialise();
        if (social.decide(user, request, accepted) == 0) throw unavailable();
    }

    @Transactional
    SocialApi.RoomLink hangout(UUID user, UUID other) {
        accounts.requireSocialAccess(user);
        social.serialise();
        otherUser(user, other);
        var relation = social.relation(user, other);
        if (social.blocked(user, other) || relation.isEmpty() || relation.get().state() != SocialApi.State.ACCEPTED) {
            throw unavailable();
        }
        UUID id = social.friendsRoom(user, other).orElseGet(() -> rooms.createSocial(user, other, RoomApi.Kind.FRIENDS));
        return new SocialApi.RoomLink(id);
    }

    @Transactional
    void block(UUID user, UUID other) {
        limits.check("block:" + user, 50, Duration.ofMinutes(10));
        social.serialise();
        otherUser(user, other);
        social.block(user, other);
        social.closePairedRooms(user, other);
    }

    @Transactional
    void unblock(UUID user, UUID other) {
        social.serialise();
        social.unblock(user, other);
    }

    List<SocialApi.Blocked> blocked(UUID user) { return social.blockedList(user); }

    @Transactional
    SocialApi.Match quickPlay(UUID user) {
        accounts.requireSocialAccess(user);
        limits.check("quick-play:" + user, 40, Duration.ofMinutes(1));
        social.serialise();
        if (!social.available(user)) throw unavailable();
        var existing = social.matchedRoom(user);
        if (existing.isPresent()) return new SocialApi.Match("MATCHED", existing.get());
        social.queue(user);
        var candidate = social.waitingPeer(user, email.required());
        if (candidate.isEmpty()) return new SocialApi.Match("WAITING", null);
        UUID other = candidate.get();
        UUID room = rooms.createSocial(other, user, RoomApi.Kind.QUICK_PLAY);
        social.match(user, other, room);
        return new SocialApi.Match("MATCHED", room);
    }

    @Transactional
    UUID cancel(UUID user) {
        social.serialise();
        var room = social.matchedRoom(user);
        room.filter(id -> rooms.canAccess(id, user)).ifPresent(id -> rooms.leaveQuickPlay(user, id));
        social.cancelQueue(user);
        return room.orElse(null);
    }

    @Scheduled(fixedDelay = 60_000)
    void pruneQueue() { social.pruneQueue(); }

    private void otherUser(UUID user, UUID other) {
        if (user.equals(other) || !social.available(other)) throw unavailable();
    }

    private static ResponseStatusException unavailable() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "This profile or connection is unavailable.");
    }
}
