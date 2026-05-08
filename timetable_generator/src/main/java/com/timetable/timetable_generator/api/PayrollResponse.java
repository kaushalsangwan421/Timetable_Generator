package com.timetable.timetable_generator.api;

import java.util.Map;

public record PayrollResponse(
        String monthKey,
        Map<String, Double> baseIncrements,
        Map<String, Integer> extraLectures,
        Map<String, Double> extraLectureIncrements,
        Map<String, Double> increments
) {
}
