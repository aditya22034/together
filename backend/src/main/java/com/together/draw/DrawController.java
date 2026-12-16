package com.together.draw;

import com.together.realtime.RoomSocket;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/rooms/{room}/draw")
class DrawController {
    private final DrawService rounds;
    private final RoomSocket socket;

    DrawController(DrawService rounds, RoomSocket socket) {
        this.rounds = rounds;
        this.socket = socket;
    }

    @GetMapping
    DrawApi.View view(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID room) {
        return rounds.view(room, user(jwt));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void start(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID room) {
        rounds.start(room, user(jwt));
        socket.gameChanged(room);
    }

    @PostMapping("/commands")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void command(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID room, @Valid @RequestBody DrawApi.Command input) {
        rounds.command(room, user(jwt), input);
        socket.gameChanged(room);
    }

    @PostMapping("/strokes")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void draw(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID room, @Valid @RequestBody DrawApi.Strokes input) {
        rounds.draw(room, user(jwt), input);
    }

    private static UUID user(Jwt jwt) { return UUID.fromString(jwt.getSubject()); }
}
