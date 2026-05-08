package com.timetable.timetable_generator.api;

import com.timetable.timetable_generator.model.Teacher;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;

import java.util.List;

public record AbsentSubstitutionRequest(
        @NotBlank String timetableId,
        String absentTeacherId,
        List<String> absentTeacherIds,
        @NotEmpty List<@Valid Teacher> teachers
) {
}
