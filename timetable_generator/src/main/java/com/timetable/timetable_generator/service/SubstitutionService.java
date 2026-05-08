package com.timetable.timetable_generator.service;

import com.timetable.timetable_generator.api.SubstitutionResult;
import com.timetable.timetable_generator.model.Assignment;
import com.timetable.timetable_generator.model.CandidateTimetable;
import com.timetable.timetable_generator.model.Teacher;
import com.timetable.timetable_generator.store.InMemoryStore;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class SubstitutionService {
    private final TimetableService timetableService;
    private final InMemoryStore store;

    public SubstitutionService(TimetableService timetableService, InMemoryStore store) {
        this.timetableService = timetableService;
        this.store = store;
    }

    public SubstitutionResult substitute(String timetableId, String absentTeacherId, List<Teacher> teachers) {
        return substitute(timetableId, absentTeacherId, List.of(), teachers);
    }

    public SubstitutionResult substitute(String timetableId, String absentTeacherId, List<String> absentTeacherIds, List<Teacher> teachers) {
        CandidateTimetable timetable = timetableService.get(timetableId);
        if (timetable == null) {
            return new SubstitutionResult(timetableId, List.of(), List.of("Timetable not found"));
        }

        Set<String> absentSet = new LinkedHashSet<>();
        if (absentTeacherId != null && !absentTeacherId.isBlank()) {
            absentSet.add(absentTeacherId);
        }
        if (absentTeacherIds != null) {
            absentTeacherIds.stream().filter(id -> id != null && !id.isBlank()).forEach(absentSet::add);
        }
        if (absentSet.isEmpty()) {
            return new SubstitutionResult(timetableId, timetable.assignments(), List.of("No absent teachers selected"));
        }

        Map<String, Teacher> teacherMap = teachers.stream().collect(Collectors.toMap(Teacher::id, t -> t, (a, b) -> a));
        Set<String> allTeacherIds = teacherMap.keySet();
        Map<String, Set<String>> teachersBySlot = new HashMap<>();
        for (Assignment assignment : timetable.assignments()) {
            if (!absentSet.contains(assignment.teacherId())) {
                teachersBySlot.computeIfAbsent(assignment.timeslotId(), ignored -> new HashSet<>()).add(assignment.teacherId());
            }
        }

        List<Assignment> updated = new ArrayList<>();
        List<String> notes = new ArrayList<>();
        String monthKey = LocalDate.now().toString().substring(0, 7);

        for (Assignment assignment : timetable.assignments()) {
            if (!absentSet.contains(assignment.teacherId())) {
                updated.add(assignment);
                continue;
            }

            Teacher replacement = findDirectReplacement(assignment, absentSet, allTeacherIds, teacherMap, teachersBySlot);
            if (replacement != null) {
                updated.add(replaceTeacher(assignment, replacement.id(), "SUBSTITUTION"));
                teachersBySlot.computeIfAbsent(assignment.timeslotId(), ignored -> new HashSet<>()).add(replacement.id());
                notes.add("Replacement: " + assignment.teacherId() + " -> " + replacement.id() + " for " + assignment.timeslotId());
                store.incrementExtraLecture(replacement.id(), monthKey);
                continue;
            }

            updated.add(replaceTeacher(assignment, "UNASSIGNED", "VACANT"));
            notes.add("Vacant: no non-absent free teacher can teach " + assignment.subjectId() + " at " + assignment.timeslotId());
        }

        CandidateTimetable rewritten = new CandidateTimetable(
                timetable.id(),
                timetable.generatedAt(),
                timetable.score(),
                updated,
                updated.size(),
                timetable.unscheduledLectures()
        );
        store.timetables().put(timetable.id(), rewritten);
        return new SubstitutionResult(timetable.id(), updated, notes);
    }

    private Teacher findDirectReplacement(
            Assignment assignment,
            Set<String> absentTeacherIds,
            Set<String> allTeacherIds,
            Map<String, Teacher> teacherMap,
            Map<String, Set<String>> teachersBySlot
    ) {
        return allTeacherIds.stream()
                .filter(tid -> !absentTeacherIds.contains(tid))
                .filter(tid -> !teachersBySlot.getOrDefault(assignment.timeslotId(), Set.of()).contains(tid))
                .map(teacherMap::get)
                .filter(t -> t.subjectSkill().containsKey(assignment.subjectId()))
                .max(Comparator.comparingInt(t -> t.subjectSkill().get(assignment.subjectId())))
                .orElse(null);
    }

    private Assignment replaceTeacher(Assignment assignment, String teacherId, String type) {
        return new Assignment(
                assignment.classId(),
                assignment.subjectId(),
                teacherId,
                assignment.timeslotId(),
                assignment.lab(),
                assignment.blockId(),
                type
        );
    }
}
