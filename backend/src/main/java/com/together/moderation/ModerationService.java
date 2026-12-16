package com.together.moderation;

import com.together.shared.RequestLimits;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
class ModerationService {
    private final ModerationRepository moderation;
    private final RequestLimits limits;

    ModerationService(ModerationRepository moderation, RequestLimits limits) {
        this.moderation = moderation;
        this.limits = limits;
    }

    boolean moderator(UUID user) { return moderation.moderator(user); }

    void report(UUID reporter, ModerationApi.Create input) {
        limits.check("report:" + reporter, 12, Duration.ofHours(1));
        if (reporter.equals(input.subjectId()) || !moderation.reportable(reporter, input.subjectId(), input.roomId())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "This report target is unavailable.");
        }
        moderation.report(reporter, input);
    }

    List<ModerationApi.Entry> queue(UUID moderator) {
        requireModerator(moderator);
        return moderation.queue();
    }

    @Transactional
    UUID resolve(UUID user, UUID id, ModerationApi.Action action) {
        requireModerator(user);
        var report = moderation.lockReport(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Report unavailable."));
        boolean open = report.state().equals("OPEN");
        UUID subject = report.subjectId();
        switch (action) {
            case DISMISS -> {
                if (!open) throw conflict();
                moderation.resolve(id, user, "DISMISSED");
            }
            case SUSPEND -> {
                if (!open || moderation.suspend(subject) != 1) throw conflict();
                moderation.resolve(id, user, "SUSPENDED");
            }
            case RESTORE -> {
                if (moderation.restore(subject) != 1) throw conflict();
            }
        }
        moderation.audit(id, user, subject, action);
        return subject;
    }

    private void requireModerator(UUID user) {
        if (!moderator(user)) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Moderator access required.");
    }

    private static ResponseStatusException conflict() {
        return new ResponseStatusException(HttpStatus.CONFLICT, "This moderation action is no longer available.");
    }
}
