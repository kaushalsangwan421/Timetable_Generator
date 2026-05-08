package com.timetable.timetable_generator.model;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;

import java.util.List;

public record ClassGroup(
        @NotBlank String id,
        @NotBlank String name,
        @NotEmpty List<@Valid ClassRequirement> requirements,
        @Min(0) int freeLecturesPerWeek
) {
}
