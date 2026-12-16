package com.together.draw;

import com.together.room.RoomService;
import com.together.shared.RequestLimits;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;
import static com.together.draw.DrawApi.Status.*;

@Service
class DrawService {
    private static final List<String> WORDS = List.of(
            "bicycle", "watermelon", "snowman", "hot air balloon", "umbrella", "lighthouse",
            "guitar", "dragonfly", "sandcastle", "octopus", "rocket", "kangaroo", "waterfall",
            "telescope", "skateboard", "scarecrow", "butterfly", "sailboat", "teapot", "popcorn",
            "cactus", "penguin", "rainbow", "flamingo", "pancakes", "train", "turtle", "volcano",
            "headphones", "birthday cake", "toothbrush", "shopping cart", "ice cream cone");
    private static final SecureRandom RANDOM = new SecureRandom();
    private final DrawRepository rounds;
    private final RoomService rooms;
    private final RequestLimits limits;
    private final JsonMapper json;

    DrawService(DrawRepository rounds, RoomService rooms, RequestLimits limits, JsonMapper json) {
        this.rounds = rounds;
        this.rooms = rooms;
        this.limits = limits;
        this.json = json;
    }

    @Transactional(readOnly = true, isolation = org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
    public DrawApi.View view(UUID room, UUID user) {
        rooms.checkMember(room, user);
        var round = rounds.find(room).orElse(null);
        Instant now = Instant.now();
        if (round == null) return new DrawApi.View(now, null);

        var status = round.status(now);
        boolean reveal = status != WAITING && (status != PLAYING || round.drawerId().equals(user));
        List<DrawApi.Segment> drawing = json.readValue(round.drawingJson(), new TypeReference<>() {});
        return new DrawApi.View(now, new DrawApi.State(round.roundId(), round.drawerId(), round.guesserId(), status,
                reveal ? round.word() : null, DrawRules.MAX_GUESSES - round.attempts(), round.score(),
                round.deadline() == null ? null : round.deadline().toInstant(), drawing));
    }

    @Transactional
    public void start(UUID room, UUID user) {
        lock(room, user);
        var existing = rounds.find(room);
        if (existing.isPresent()) {
            var round = existing.get();
            var status = round.status(Instant.now());
            if (status == WAITING || status == PLAYING || !participant(round, user)) {
                throw conflict("End the current round before starting a new one.");
            }
            rounds.end(room);
        }
        rounds.create(room, UUID.randomUUID(), user, WORDS.get(RANDOM.nextInt(WORDS.size())));
    }

    @Transactional
    public void command(UUID room, UUID user, DrawApi.Command input) {
        lock(room, user);
        var round = current(room, input.roundId());
        Instant now = Instant.now();
        switch (input.action()) {
            case JOIN -> {
                if (round.status(now) != WAITING || round.drawerId().equals(user)
                        || !rooms.canAccess(room, round.drawerId()) || !rooms.chatAllowed(round.drawerId(), user)) {
                    throw conflict("This round is not waiting for a guesser.");
                }
                rounds.join(room, user, now.plus(DrawRules.ROUND_LENGTH).atOffset(ZoneOffset.UTC));
            }
            case GUESS -> {
                if (!user.equals(round.guesserId())) throw forbidden("Only the guesser can submit guesses.");
                requireActivePair(room, round, now);
                if (input.answer() == null || input.answer().isBlank()) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter a guess.");
                }
                boolean correct = DrawRules.correct(input.answer(), round.word());
                rounds.guess(room, correct ? DrawRules.score(now, round.deadline().toInstant()) : 0);
            }
            case CLEAR -> {
                if (!round.drawerId().equals(user)) throw forbidden("Only the drawer can clear the board.");
                requireActivePair(room, round, now);
                rounds.clear(room);
            }
            case END -> {
                if (!participant(round, user) && rooms.canAccess(room, round.drawerId())
                        && (round.guesserId() == null || rooms.canAccess(room, round.guesserId()))) {
                    throw forbidden("Only a player can end a round while both players are in the room.");
                }
                rounds.end(room);
            }
        }
    }

    @Transactional
    public void draw(UUID room, UUID user, DrawApi.Strokes input) {
        limits.check("draw-strokes:" + user, 440, Duration.ofMinutes(1));
        rooms.lockMember(room, user);
        var round = current(room, input.roundId());
        if (!round.drawerId().equals(user)) throw forbidden("Only the drawer can draw.");
        requireActivePair(room, round, Instant.now());
        if (round.segmentCount() + input.segments().size() > DrawRules.MAX_SEGMENTS) {
            throw conflict("The board is full. Clear it to keep drawing.");
        }
        rounds.append(room, json.writeValueAsString(input.segments()));
    }

    private void lock(UUID room, UUID user) {
        limits.check("draw-command:" + user, 55, Duration.ofMinutes(1));
        rooms.lockMember(room, user);
    }

    private DrawRepository.Round current(UUID room, UUID id) {
        return rounds.find(room).filter(round -> round.roundId().equals(id))
                .orElseThrow(() -> conflict("This round has changed."));
    }

    private void requireActivePair(UUID room, DrawRepository.Round round, Instant now) {
        if (round.status(now) != PLAYING || !rooms.canAccess(room, round.drawerId())
                || !rooms.canAccess(room, round.guesserId()) || !rooms.chatAllowed(round.drawerId(), round.guesserId())) {
            throw conflict("The round is no longer active.");
        }
    }

    private static boolean participant(DrawRepository.Round round, UUID user) {
        return user.equals(round.drawerId()) || user.equals(round.guesserId());
    }

    private static ResponseStatusException conflict(String text) {
        return new ResponseStatusException(HttpStatus.CONFLICT, text);
    }

    private static ResponseStatusException forbidden(String text) {
        return new ResponseStatusException(HttpStatus.FORBIDDEN, text);
    }
}
