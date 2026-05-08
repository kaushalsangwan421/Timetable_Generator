package com.timetable.timetable_generator.api;

import com.timetable.timetable_generator.model.ClassGroup;
import com.timetable.timetable_generator.model.Teacher;
import com.timetable.timetable_generator.model.Timeslot;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;

import java.util.List;

public record GenerateRequest(
        @NotEmpty List<@Valid Teacher> teachers,
        @NotEmpty List<@Valid ClassGroup> classes,
        @NotEmpty List<@Valid Timeslot> timeslots
) {
}
