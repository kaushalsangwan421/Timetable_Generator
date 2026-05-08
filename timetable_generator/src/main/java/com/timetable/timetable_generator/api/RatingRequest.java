package com.timetable.timetable_generator.api;

import com.timetable.timetable_generator.model.RatingEvent;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;

import java.util.List;

public record RatingRequest(@NotEmpty List<@Valid RatingEvent> ratings) {
}
