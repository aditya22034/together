package com.together.account;

import jakarta.validation.constraints.*;
import java.time.LocalDate;
import java.util.UUID;

public final class AccountApi {
    private AccountApi() {}

    public record Register(
            @NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Size(min = 12, max = 72) String password,
            @NotBlank @Size(max = 60) String name,
            @NotNull @Past LocalDate birthDate,
            @Size(max = 128) String registrationCode) {}

    public record Login(
            @NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Size(max = 72) String password) {}

    public record ProfileUpdate(
            @NotBlank @Size(max = 60) String name,
            @NotNull @Size(max = 300) String bio,
            @Size(max = 500) String avatarUrl,
            @NotNull @Size(max = 160) String interests) {}

    public record Profile(UUID id, String email, String name, String bio, String avatarUrl, String interests) {}
}
