package com.timetable.timetable_generator.model;

import java.time.Instant;
import java.util.List;

public record CandidateTimetable(
        String id,
        Instant generatedAt,
        double score,
        List<Assignment> assignments,
        int scheduledLectures,
        int unscheduledLectures
) {
}
