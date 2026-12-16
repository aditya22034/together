package com.together.moderation;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;
import java.util.UUID;

final class ModerationApi {
    private ModerationApi() {}
    enum Reason { HARASSMENT, SPAM, AGE_CONCERN, OTHER }
    enum Action { DISMISS, SUSPEND, RESTORE }
    record Create(@NotNull UUID subjectId, UUID roomId, @NotNull Reason reason, @NotNull @Size(max = 500) String detail) {}
    record Decision(@NotNull Action action) {}
    record Entry(UUID id, UUID subjectId, String subjectName, Reason reason, String detail,
                 String state, OffsetDateTime createdAt, boolean suspended) {}
}
