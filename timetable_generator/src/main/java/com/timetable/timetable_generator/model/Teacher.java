package com.timetable.timetable_generator.model;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;

import java.util.Map;

public record Teacher(
        @NotBlank String id,
        @NotBlank String name,
        @NotEmpty Map<String, Integer> subjectSkill,
        @Min(1) int maxWeeklyLoad
) {
}
