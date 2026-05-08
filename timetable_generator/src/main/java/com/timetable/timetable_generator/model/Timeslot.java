package com.timetable.timetable_generator.model;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

public record Timeslot(
        @NotBlank String id,
        @Min(1) @Max(7) int dayOfWeek,
        @Min(1) int indexInDay
) {
}
