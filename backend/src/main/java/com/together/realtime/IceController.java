package com.together.realtime;

import com.together.config.AppSettings;
import com.together.room.RoomService;
import java.util.UUID;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
class IceController {
    private final AppSettings settings;

    private final RoomService rooms;

    IceController(AppSettings settings, RoomService rooms) { this.settings = settings; this.rooms = rooms; }

    @GetMapping("/api/rooms/{room}/ice")
    List<IceServer> servers(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID room) {
        rooms.requireMedia(room, UUID.fromString(jwt.getSubject()));
        return Arrays.stream(settings.iceUrls().split(",")).map(String::strip).filter(url -> !url.isEmpty())
                .map(url -> server(url, jwt.getSubject())).toList();
    }

    private IceServer server(String url, String account) {
        if (url.startsWith("stun:") || url.startsWith("stuns:")) {
            return new IceServer(url, null, null);
        }
        String username = Instant.now().plusSeconds(7200).getEpochSecond() + ":" + account;
        try {
            var mac = Mac.getInstance("HmacSHA1");
            mac.init(new SecretKeySpec(settings.turnSecret().getBytes(StandardCharsets.UTF_8), "HmacSHA1"));
            String credential = Base64.getEncoder().encodeToString(mac.doFinal(username.getBytes(StandardCharsets.UTF_8)));
            return new IceServer(url, username, credential);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException(ex);
        }
    }

    record IceServer(String urls, String username, String credential) {}
}
