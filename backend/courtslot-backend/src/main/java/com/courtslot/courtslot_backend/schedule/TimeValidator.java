package com.courtslot.courtslot_backend.schedule;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import com.courtslot.courtslot_backend.exception.InvalidScheduleTimeException;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;

@Component
@RequiredArgsConstructor
public class TimeValidator {
    private final Clock clock;

    //check if the time is in hours unit
    public Instant resolveHour(LocalDateTime local, ZoneId zone) {
        if (local == null || !local.equals(local.truncatedTo(ChronoUnit.HOURS))) {
            throw new InvalidScheduleTimeException("Use a whole hour in facility local time");
        }
        return FacilityTimeResolver.resolve(local, zone).orElseThrow(
                () -> new InvalidScheduleTimeException("Local time is nonexistent or ambiguous"));
    }

    public void validateRange(Instant startsAt, Instant endsAt) {
        if (startsAt.isBefore(clock.instant()) || !endsAt.isAfter(startsAt)) {
            throw new InvalidScheduleTimeException("Start must not be in the past and end must follow start");
        }
    }
}
