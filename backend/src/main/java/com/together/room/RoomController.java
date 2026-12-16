package com.together.room;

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
@RequestMapping("/api/rooms")
class RoomController {
    private final RoomService rooms;
    private final RoomSocket socket;

    RoomController(RoomService rooms, RoomSocket socket) {
        this.rooms = rooms;
        this.socket = socket;
    }

    @GetMapping
    List<RoomApi.Summary> list(@AuthenticationPrincipal Jwt jwt) {
        return rooms.list(user(jwt));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    RoomApi.Detail create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody RoomApi.Create input) {
        return rooms.create(user(jwt), input.title());
    }

    @PostMapping("/join")
    Map<String, UUID> join(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody RoomApi.Join input) {
        var id = rooms.join(user(jwt), input.code());
        socket.changed(id);
        return Map.of("id", id);
    }

    @GetMapping("/{id}")
    RoomApi.Detail detail(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return rooms.detail(user(jwt), id);
    }

    @PostMapping("/{id}/leave")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void leave(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        if (rooms.leave(user(jwt), id)) socket.closeRoom(id);
        else socket.removeMember(id, user(jwt));
    }

    @PostMapping("/{id}/close")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void close(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        rooms.close(user(jwt), id);
        socket.closeRoom(id);
    }

    @GetMapping("/{id}/messages")
    RoomApi.History history(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
            @RequestParam(defaultValue = "9223372036854775807") long before) {
        return rooms.history(user(jwt), id, before);
    }

    @PostMapping("/{id}/messages")
    @ResponseStatus(HttpStatus.CREATED)
    RoomApi.Message send(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
            @Valid @RequestBody RoomApi.SendMessage input) {
        var message = rooms.send(user(jwt), id, input.body());
        socket.message(id, message);
        return message;
    }

    @PutMapping("/{id}/watch")
    RoomApi.Watch watch(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
            @Valid @RequestBody RoomApi.UpdateWatch input) {
        var watch = rooms.watch(user(jwt), id, input);
        socket.changed(id);
        return watch;
    }

    private static UUID user(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
