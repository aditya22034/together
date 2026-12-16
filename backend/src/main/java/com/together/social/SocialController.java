package com.together.social;

import com.together.realtime.RoomSocket;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/social")
class SocialController {
    private final SocialService social;
    private final RoomSocket socket;

    SocialController(SocialService social, RoomSocket socket) {
        this.social = social;
        this.socket = socket;
    }

    @GetMapping("/people")
    List<SocialApi.Person> people(@AuthenticationPrincipal Jwt jwt, @RequestParam(defaultValue = "") @Size(max = 80) String q) {
        return social.search(user(jwt), q);
    }

    @GetMapping("/visibility")
    SocialApi.Visibility visibility(@AuthenticationPrincipal Jwt jwt) {
        return social.visibility(user(jwt));
    }

    @PutMapping("/visibility")
    SocialApi.Visibility visibility(@AuthenticationPrincipal Jwt jwt, @RequestBody @Valid SocialApi.Visibility input) {
        return social.visibility(user(jwt), input.discoverable());
    }

    @GetMapping("/connections")
    List<SocialApi.Connection> connections(@AuthenticationPrincipal Jwt jwt) {
        return social.connections(user(jwt));
    }

    @PostMapping("/connections/{person}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void request(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID person) { social.request(user(jwt), person); }

    @PutMapping("/connections/{request}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void decide(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID request, @RequestBody @Valid SocialApi.Decision input) {
        social.decide(user(jwt), request, input.accept());
    }

    @PostMapping("/hangouts/{person}")
    SocialApi.RoomLink hangout(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID person) { return social.hangout(user(jwt), person); }

    @GetMapping("/blocks")
    List<SocialApi.Blocked> blocks(@AuthenticationPrincipal Jwt jwt) { return social.blocked(user(jwt)); }

    @PutMapping("/blocks/{person}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void block(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID person) {
        UUID user = user(jwt);
        social.block(user, person);
        socket.disconnectUser(user);
        socket.disconnectUser(person);
    }

    @DeleteMapping("/blocks/{person}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void unblock(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID person) { social.unblock(user(jwt), person); }

    @PostMapping("/quick-play")
    SocialApi.Match queue(@AuthenticationPrincipal Jwt jwt) { return social.quickPlay(user(jwt)); }

    @DeleteMapping("/quick-play")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void cancel(@AuthenticationPrincipal Jwt jwt) {
        UUID room = social.cancel(user(jwt));
        if (room != null) socket.closeRoom(room);
    }

    private static UUID user(Jwt jwt) { return UUID.fromString(jwt.getSubject()); }
}
