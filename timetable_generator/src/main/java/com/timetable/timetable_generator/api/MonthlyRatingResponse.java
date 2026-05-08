package com.timetable.timetable_generator.api;

import java.util.Map;

public record MonthlyRatingResponse(
        String monthKey,
        Map<String, Double> teacherOverall,
        Map<String, Map<String, Double>> teacherSubject
) {
}
