package com.together.social;

import jakarta.validation.constraints.NotNull;
import java.time.OffsetDateTime;
import java.util.UUID;

final class SocialApi {
    private SocialApi() {}
    enum State { PENDING, ACCEPTED, DECLINED }
    record Visibility(@NotNull Boolean discoverable) {}
    record Decision(@NotNull Boolean accept) {}
    record Person(UUID id, String name, String bio, String interests,
                  UUID connectionId, State state, boolean incoming) {}
    record Connection(UUID id, UUID personId, String name, State state, boolean incoming, OffsetDateTime updatedAt) {}
    record Blocked(UUID id, String name) {}
    record Match(String status, UUID roomId) {}
    record RoomLink(UUID id) {}
}
