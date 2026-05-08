package com.timetable.timetable_generator.model;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;

public record RatingEvent(
        @NotBlank String teacherId,
        @NotBlank String subjectId,
        @NotBlank String classId,
        @NotNull LocalDate lectureDate,
        @Min(1) @Max(10) double rating
) {
}
