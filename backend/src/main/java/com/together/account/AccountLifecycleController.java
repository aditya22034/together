package com.together.account;

import com.together.config.EmailSettings;
import com.together.realtime.RoomSocket;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
class AccountLifecycleController {
    private final AccountLifecycle accounts;
    private final RoomSocket socket;
    private final EmailSettings email;

    AccountLifecycleController(AccountLifecycle accounts, RoomSocket socket, EmailSettings email) {
        this.accounts = accounts;
        this.socket = socket;
        this.email = email;
    }

    @GetMapping("/community")
    Map<String, String> community() { return Map.of("supportEmail", email.supportAddress()); }

    @GetMapping("/account/status")
    AccountLifecycleApi.Status status(@AuthenticationPrincipal Jwt jwt) { return accounts.status(user(jwt)); }

    @PostMapping("/account/verification")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void send(@AuthenticationPrincipal Jwt jwt) { accounts.sendVerification(user(jwt)); }

    @PostMapping("/auth/verify-email")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void verify(@Valid @RequestBody AccountLifecycleApi.Token input) { accounts.verify(input.token()); }

    @PostMapping("/auth/password/forgot")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void forgot(@Valid @RequestBody AccountLifecycleApi.EmailInput input, HttpServletRequest request) {
        accounts.forgot(input.email(), request.getRemoteAddr());
    }

    @PostMapping("/auth/password/reset")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void reset(@Valid @RequestBody AccountLifecycleApi.Reset input) {
        socket.disconnectUser(accounts.reset(input.token(), input.password()));
    }

    @GetMapping("/account/export")
    AccountLifecycleApi.Export export(@AuthenticationPrincipal Jwt jwt,
            @RequestParam(defaultValue = "9223372036854775807") long before) {
        return accounts.export(user(jwt), before);
    }

    @PostMapping("/account/delete")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody AccountLifecycleApi.Delete input) {
        UUID user = user(jwt);
        accounts.delete(user, input.password());
        socket.disconnectUser(user);
    }

    private static UUID user(Jwt jwt) { return UUID.fromString(jwt.getSubject()); }
}
