package com.together.moderation;

import com.together.realtime.RoomSocket;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
class ModerationController {
    private final ModerationService moderation;
    private final RoomSocket socket;

    ModerationController(ModerationService moderation, RoomSocket socket) {
        this.moderation = moderation;
        this.socket = socket;
    }

    @PostMapping("/reports")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void report(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody ModerationApi.Create report) {
        moderation.report(user(jwt), report);
    }

    @GetMapping("/moderation/access")
    Map<String, Boolean> access(@AuthenticationPrincipal Jwt jwt) {
        return Map.of("moderator", moderation.moderator(user(jwt)));
    }

    @GetMapping("/moderation/reports")
    List<ModerationApi.Entry> queue(@AuthenticationPrincipal Jwt jwt) { return moderation.queue(user(jwt)); }

    @PutMapping("/moderation/reports/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void resolve(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody ModerationApi.Decision input) {
        UUID subject = moderation.resolve(user(jwt), id, input.action());
        if (input.action() == ModerationApi.Action.SUSPEND) socket.disconnectUser(subject);
    }

    private static UUID user(Jwt jwt) { return UUID.fromString(jwt.getSubject()); }
}
