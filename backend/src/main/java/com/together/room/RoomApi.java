package com.together.room;

import jakarta.validation.constraints.*;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public final class RoomApi {
    private RoomApi() {}

    public record Create(@NotBlank @Size(max = 80) String title) {}
    public record Join(@NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{32}") String code) {}
    public record SendMessage(@NotBlank @Size(max = 1000) String body) {}

    public record UpdateWatch(@NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{11}") String videoId,
                              @NotNull @DecimalMin("0.0") @DecimalMax("86400.0") Double position,
                              @NotNull Boolean playing) {}

    public enum Kind { PRIVATE, FRIENDS, QUICK_PLAY }

    public record Summary(UUID id, String title, UUID ownerId, OffsetDateTime createdAt, Kind kind) {}
    public record Member(UUID id, String name, String avatarUrl) {}
    public record Watch(String videoId, double position, boolean playing, OffsetDateTime updatedAt) {}
    public record Detail(Summary room, String inviteCode, List<Member> members, Watch watch) {}
    public record Message(String id, UUID authorId, String authorName, String body, OffsetDateTime sentAt) {}
    public record History(List<Message> messages, String nextBefore) {}
}
