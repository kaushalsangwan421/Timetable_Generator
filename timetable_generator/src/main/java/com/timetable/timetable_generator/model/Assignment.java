package com.timetable.timetable_generator.model;

public record Assignment(
        String classId,
        String subjectId,
        String teacherId,
        String timeslotId,
        boolean lab,
        String blockId,
        String assignmentType
) {
    public Assignment(String classId, String subjectId, String teacherId, String timeslotId, boolean lab, String blockId) {
        this(classId, subjectId, teacherId, timeslotId, lab, blockId, "REGULAR");
    }
}
