package com.together.account;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

final class AccountLifecycleApi {
    private AccountLifecycleApi() {}
    enum Purpose { VERIFY, RESET }
    record EmailInput(@NotBlank @Email @Size(max = 254) String email) {}
    record Token(@NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{43}") String token) {}
    record Reset(@NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{43}") String token,
                 @NotBlank @Size(min = 12, max = 72) String password) {}
    record Delete(@NotBlank @Size(max = 72) String password) {}
    record Status(boolean emailEnabled, boolean emailRequired, boolean verified) {}
    record OwnMessage(String id, String roomTitle, String body, OffsetDateTime sentAt) {}
    record Export(AccountApi.Profile profile, LocalDate birthDate, List<OwnMessage> messages, String nextBefore) {}
}
