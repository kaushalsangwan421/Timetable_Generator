package com.timetable.timetable_generator.api;

import com.timetable.timetable_generator.model.CandidateTimetable;

import java.util.List;

public record GenerateResponse(List<CandidateTimetable> candidates) {
}
