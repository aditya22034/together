package com.together.game;

import com.together.realtime.RoomSocket;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/rooms/{room}/game")
class GameController {
    private final GameService games;
    private final RoomSocket socket;

    GameController(GameService games, RoomSocket socket) {
        this.games = games;
        this.socket = socket;
    }

    record View(GameApi.State game) {}

    @GetMapping
    View get(@AuthenticationPrincipal Jwt auth, @PathVariable UUID room) {
        return new View(games.get(user(auth), room));
    }

    @PostMapping
    View start(@AuthenticationPrincipal Jwt auth, @PathVariable UUID room, @Valid @RequestBody GameApi.Start input) {
        var state = games.start(user(auth), room, input.kind());
        socket.gameChanged(room);
        return new View(state);
    }

    @PostMapping("/commands")
    View command(@AuthenticationPrincipal Jwt auth, @PathVariable UUID room, @Valid @RequestBody GameApi.Command input) {
        var state = games.command(user(auth), room, input);
        socket.gameChanged(room);
        return new View(state);
    }

    private static UUID user(Jwt jwt) { return UUID.fromString(jwt.getSubject()); }
}
