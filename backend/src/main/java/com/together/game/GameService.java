package com.together.game;

import com.together.room.RoomService;
import com.together.shared.RequestLimits;
import java.time.Duration;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
class GameService {
    private final GameRepository games;
    private final RoomService rooms;
    private final RequestLimits limits;

    GameService(GameRepository games, RoomService rooms, RequestLimits limits) {
        this.games = games;
        this.rooms = rooms;
        this.limits = limits;
    }

    @Transactional(readOnly = true, isolation = org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
    GameApi.State get(UUID user, UUID room) {
        rooms.checkMember(room, user);
        return state(user, room);
    }

    @Transactional
    GameApi.State start(UUID user, UUID room, GameApi.Kind kind) {
        lock(user, room);
        var existing = games.find(room);
        if (existing.isPresent()) {
            var round = existing.get();
            if (round.winner() == null || round.seat(user) == 0) throw conflict("Finish or end the current game first.");
            games.delete(room);
        }
        games.insert(room, UUID.randomUUID(), user, kind);
        return state(user, room);
    }

    @Transactional
    GameApi.State command(UUID user, UUID room, GameApi.Command command) {
        lock(user, room);
        var round = games.find(room).orElseThrow(() -> conflict("There is no active game."));
        if (!round.gameId().equals(command.gameId()) || round.revision() != command.revision()) {
            throw conflict("The game changed. Try again with the latest board.");
        }
        int seat = round.seat(user);
        switch (command.action()) {
            case JOIN -> {
                if (seat != 0 || round.secondPlayer() != null) throw conflict("Both seats are taken.");
                games.join(room, user);
            }
            case MOVE -> {
                if (round.secondPlayer() == null || round.winner() != null || seat != round.turn()) {
                    throw conflict("Wait until it is your turn.");
                }
                games.move(room, BoardRules.play(round.kind(), round.board(), seat, value(command)), 3 - seat);
            }
            case VOTE -> {
                if (round.kind() != GameApi.Kind.ICEBREAKER || round.secondPlayer() == null || seat == 0
                        || (seat == 1 ? round.firstVote() : round.secondVote()) != null) {
                    throw conflict("You cannot vote on this card.");
                }
                int value = value(command);
                if (value < 0 || value > 1) throw conflict("Choose one of the two options.");
                games.vote(room, seat, value);
            }
            case NEXT -> {
                if (seat == 0 || !round.revealed()) throw conflict("Both players need to vote first.");
                games.next(room);
            }
            case END -> {
                if (seat == 0 && rooms.canAccess(room, round.firstPlayer())
                        && (round.secondPlayer() == null || rooms.canAccess(room, round.secondPlayer()))) {
                    throw conflict("Only a player can end the game.");
                }
                games.delete(room);
            }
        }
        return state(user, room);
    }

    private void lock(UUID user, UUID room) {
        limits.check("game:" + user, 100, Duration.ofMinutes(1));
        rooms.lockMember(room, user);
    }

    private GameApi.State state(UUID user, UUID room) {
        return games.find(room).map(round -> round.view(user)).orElse(null);
    }

    private static int value(GameApi.Command command) {
        if (command.value() == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a value.");
        return command.value();
    }

    private static ResponseStatusException conflict(String detail) {
        return new ResponseStatusException(HttpStatus.CONFLICT, detail);
    }
}
