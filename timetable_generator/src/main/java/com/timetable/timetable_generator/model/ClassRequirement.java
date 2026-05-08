package com.timetable.timetable_generator.model;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

public record ClassRequirement(
        @NotBlank String subjectId,
        @Min(1) int classesPerWeek,
        boolean lab,
        @Min(1) int continuousSlots,
        @Min(0) int maxPerDay
) {
}
