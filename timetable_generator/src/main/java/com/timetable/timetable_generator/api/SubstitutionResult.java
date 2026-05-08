package com.timetable.timetable_generator.api;

import com.timetable.timetable_generator.model.Assignment;

import java.util.List;

public record SubstitutionResult(
        String timetableId,
        List<Assignment> updatedAssignments,
        List<String> notes
) {
}
