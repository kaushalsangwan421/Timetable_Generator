package com.timetable.timetable_generator.service;

import com.timetable.timetable_generator.api.GenerateRequest;
import com.timetable.timetable_generator.model.Assignment;
import com.timetable.timetable_generator.model.CandidateTimetable;
import com.timetable.timetable_generator.model.ClassGroup;
import com.timetable.timetable_generator.model.ClassRequirement;
import com.timetable.timetable_generator.model.Teacher;
import com.timetable.timetable_generator.model.Timeslot;
import com.timetable.timetable_generator.store.InMemoryStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

@Service
public class TimetableService {
    private final InMemoryStore store;
    private final int candidateCount;
    private final int timeoutMs;
    private final int parallelThreads;

    public TimetableService(
            InMemoryStore store,
            @Value("${app.generation.candidate-count:3}") int candidateCount,
            @Value("${app.generation.timeout-ms:5000}") int timeoutMs,
            @Value("${app.generation.parallel-threads:3}") int parallelThreads
    ) {
        this.store = store;
        this.candidateCount = candidateCount;
        this.timeoutMs = timeoutMs;
        this.parallelThreads = parallelThreads;
    }

    public List<CandidateTimetable> generateCandidates(GenerateRequest request) {
        ExecutorService executor = Executors.newFixedThreadPool(Math.max(1, parallelThreads));
        try {
            List<CompletableFuture<CandidateTimetable>> futures = new ArrayList<>();
            for (int i = 0; i < Math.max(1, candidateCount); i++) {
                int seed = 1000 + i * 97;
                futures.add(CompletableFuture.supplyAsync(() -> buildOne(request, seed), executor));
            }

            List<CandidateTimetable> candidates = futures.stream()
                    .map(f -> f.orTimeout(timeoutMs, TimeUnit.MILLISECONDS))
                    .map(this::joinOrEmpty)
                    .sorted(Comparator.comparingDouble(CandidateTimetable::score).reversed())
                    .toList();

            candidates.forEach(t -> store.timetables().put(t.id(), t));
            return candidates;
        } finally {
            executor.shutdown();
        }
    }

    public CandidateTimetable get(String timetableId) {
        return store.timetables().get(timetableId);
    }

    private CandidateTimetable joinOrEmpty(CompletableFuture<CandidateTimetable> future) {
        try {
            return future.join();
        } catch (CompletionException ex) {
            return new CandidateTimetable(UUID.randomUUID().toString(), Instant.now(), -1_000_000, List.of(), 0, 1);
        }
    }

    private CandidateTimetable buildOne(GenerateRequest request, int seed) {
        Random random = new Random(seed);
        List<Teacher> teachers = new ArrayList<>(request.teachers());
        Map<String, Teacher> teacherMap = teachers.stream().collect(Collectors.toMap(Teacher::id, t -> t, (a, b) -> a));
        List<Timeslot> timeslots = new ArrayList<>(request.timeslots());
        timeslots.sort(Comparator.comparingInt(Timeslot::dayOfWeek).thenComparingInt(Timeslot::indexInDay));

        Map<String, Integer> slotToIndex = new HashMap<>();
        for (int i = 0; i < timeslots.size(); i++) {
            slotToIndex.put(timeslots.get(i).id(), i);
        }

        List<LectureDemand> demands = buildDemands(request.classes());
        Map<Integer, Integer> degree = buildConflictDegree(demands);
        demands.sort(Comparator.comparingInt((LectureDemand d) -> degree.getOrDefault(d.nodeId, 0)).reversed());

        Map<String, BitSet> teacherBusy = new HashMap<>();
        Map<String, BitSet> classBusy = new HashMap<>();
        teachers.forEach(t -> teacherBusy.put(t.id(), new BitSet(timeslots.size())));
        request.classes().forEach(cg -> classBusy.put(cg.id(), new BitSet(timeslots.size())));
        reserveFreeLectures(request.classes(), timeslots, classBusy, random);

        Map<String, Integer> teacherLoad = new HashMap<>();
        Map<String, Integer> subjectDailyCount = new HashMap<>();
        List<Assignment> assignments = new ArrayList<>();
        int unscheduled = 0;

        for (LectureDemand demand : demands) {
            boolean placed = demand.lab
                    ? placeLabBlock(demand, teachers, timeslots, teacherBusy, classBusy, teacherLoad, subjectDailyCount, assignments, random)
                    : placeSingleDemand(demand, teachers, timeslots, teacherBusy, classBusy, teacherLoad, subjectDailyCount, assignments, random);
            if (!placed) {
                unscheduled++;
            }
        }

        optimizeBySwapping(assignments, teacherMap, slotToIndex, teacherBusy, random);
        double score = score(assignments, teacherMap, teacherLoad, unscheduled);
        return new CandidateTimetable(UUID.randomUUID().toString(), Instant.now(), score, assignments, assignments.size(), unscheduled);
    }

    private List<LectureDemand> buildDemands(List<ClassGroup> classGroups) {
        List<LectureDemand> out = new ArrayList<>();
        int nodeId = 1;
        for (ClassGroup cg : classGroups) {
            for (ClassRequirement req : cg.requirements()) {
                int continuousSlots = Math.max(1, req.continuousSlots());
                int maxPerDay = req.maxPerDay() > 0 ? req.maxPerDay() : (req.lab() ? continuousSlots : 1);
                for (int k = 0; k < req.classesPerWeek(); k++) {
                    out.add(new LectureDemand(nodeId++, cg.id(), req.subjectId(), req.lab(), continuousSlots, maxPerDay));
                }
            }
        }
        return out;
    }

    private Map<Integer, Integer> buildConflictDegree(List<LectureDemand> demands) {
        Map<Integer, Integer> degree = new HashMap<>();
        for (int i = 0; i < demands.size(); i++) {
            LectureDemand left = demands.get(i);
            int d = 0;
            for (int j = 0; j < demands.size(); j++) {
                LectureDemand right = demands.get(j);
                if (i != j && (left.classId.equals(right.classId) || left.subjectId.equals(right.subjectId))) {
                    d++;
                }
            }
            degree.put(left.nodeId, d);
        }
        return degree;
    }

    private void reserveFreeLectures(List<ClassGroup> classes, List<Timeslot> timeslots, Map<String, BitSet> classBusy, Random random) {
        for (ClassGroup classGroup : classes) {
            List<Integer> slotOrder = new ArrayList<>();
            for (int i = 0; i < timeslots.size(); i++) {
                slotOrder.add(i);
            }
            java.util.Collections.shuffle(slotOrder, random);
            int freeCount = Math.min(classGroup.freeLecturesPerWeek(), timeslots.size());
            for (int i = 0; i < freeCount; i++) {
                classBusy.get(classGroup.id()).set(slotOrder.get(i));
            }
        }
    }

    private boolean placeSingleDemand(
            LectureDemand demand,
            List<Teacher> teachers,
            List<Timeslot> timeslots,
            Map<String, BitSet> teacherBusy,
            Map<String, BitSet> classBusy,
            Map<String, Integer> teacherLoad,
            Map<String, Integer> subjectDailyCount,
            List<Assignment> assignments,
            Random random
    ) {
        List<Integer> slotOrder = new ArrayList<>();
        for (int i = 0; i < timeslots.size(); i++) {
            slotOrder.add(i);
        }
        java.util.Collections.shuffle(slotOrder, random);

        for (Integer slotIndex : slotOrder) {
            Timeslot ts = timeslots.get(slotIndex);
            if (classBusy.get(demand.classId).get(slotIndex)) {
                continue;
            }
            if (!subjectFitsDay(demand, ts.dayOfWeek(), 1, subjectDailyCount)) {
                continue;
            }
            Teacher bestTeacher = bestTeacherForSlot(demand.subjectId, teachers, teacherLoad, teacherBusy, slotIndex, random);
            if (bestTeacher == null) {
                continue;
            }
            markBusy(bestTeacher.id(), demand.classId, slotIndex, teacherBusy, classBusy, teacherLoad);
            markSubjectDay(demand, ts.dayOfWeek(), 1, subjectDailyCount);
            assignments.add(new Assignment(demand.classId, demand.subjectId, bestTeacher.id(), ts.id(), false, null));
            return true;
        }
        return false;
    }

    private boolean placeLabBlock(
            LectureDemand demand,
            List<Teacher> teachers,
            List<Timeslot> timeslots,
            Map<String, BitSet> teacherBusy,
            Map<String, BitSet> classBusy,
            Map<String, Integer> teacherLoad,
            Map<String, Integer> subjectDailyCount,
            List<Assignment> assignments,
            Random random
    ) {
        int block = demand.continuousSlots;
        List<Integer> starts = new ArrayList<>();
        for (int i = 0; i <= timeslots.size() - block; i++) {
            starts.add(i);
        }
        java.util.Collections.shuffle(starts, random);

        for (int start : starts) {
            if (!isContinuous(timeslots, start, block) || !classBlockFree(classBusy.get(demand.classId), start, block)) {
                continue;
            }
            int day = timeslots.get(start).dayOfWeek();
            if (!subjectFitsDay(demand, day, block, subjectDailyCount)) {
                continue;
            }

            Teacher teacher = bestTeacherForBlock(demand.subjectId, teachers, teacherLoad, teacherBusy, start, block, random);
            if (teacher == null) {
                continue;
            }

            String blockId = UUID.randomUUID().toString();
            for (int offset = 0; offset < block; offset++) {
                int slotIndex = start + offset;
                markBusy(teacher.id(), demand.classId, slotIndex, teacherBusy, classBusy, teacherLoad);
                assignments.add(new Assignment(demand.classId, demand.subjectId, teacher.id(), timeslots.get(slotIndex).id(), true, blockId));
            }
            markSubjectDay(demand, day, block, subjectDailyCount);
            return true;
        }
        return false;
    }

    private boolean classBlockFree(BitSet classBusy, int start, int block) {
        for (int offset = 0; offset < block; offset++) {
            if (classBusy.get(start + offset)) {
                return false;
            }
        }
        return true;
    }

    private Teacher bestTeacherForSlot(
            String subjectId,
            List<Teacher> teachers,
            Map<String, Integer> teacherLoad,
            Map<String, BitSet> teacherBusy,
            int slotIndex,
            Random random
    ) {
        PriorityQueue<TeacherRank> pq = new PriorityQueue<>(Comparator
                .comparingInt((TeacherRank r) -> r.skill).reversed()
                .thenComparingInt(r -> r.load)
                .thenComparingInt(r -> r.tieBreaker));

        for (Teacher t : teachers) {
            Integer skill = t.subjectSkill().get(subjectId);
            int load = teacherLoad.getOrDefault(t.id(), 0);
            if (skill != null && load < t.maxWeeklyLoad() && !teacherBusy.get(t.id()).get(slotIndex)) {
                pq.add(new TeacherRank(t, skill, load, random.nextInt(1000)));
            }
        }
        return pq.isEmpty() ? null : pq.poll().teacher;
    }

    private Teacher bestTeacherForBlock(
            String subjectId,
            List<Teacher> teachers,
            Map<String, Integer> teacherLoad,
            Map<String, BitSet> teacherBusy,
            int start,
            int block,
            Random random
    ) {
        PriorityQueue<TeacherRank> pq = new PriorityQueue<>(Comparator
                .comparingInt((TeacherRank r) -> r.skill).reversed()
                .thenComparingInt(r -> r.load)
                .thenComparingInt(r -> r.tieBreaker));

        for (Teacher t : teachers) {
            Integer skill = t.subjectSkill().get(subjectId);
            int load = teacherLoad.getOrDefault(t.id(), 0);
            if (skill == null || load + block > t.maxWeeklyLoad()) {
                continue;
            }
            boolean free = true;
            for (int offset = 0; offset < block; offset++) {
                if (teacherBusy.get(t.id()).get(start + offset)) {
                    free = false;
                    break;
                }
            }
            if (free) {
                pq.add(new TeacherRank(t, skill, load, random.nextInt(1000)));
            }
        }
        return pq.isEmpty() ? null : pq.poll().teacher;
    }

    private void optimizeBySwapping(
            List<Assignment> assignments,
            Map<String, Teacher> teacherMap,
            Map<String, Integer> slotToIndex,
            Map<String, BitSet> teacherBusy,
            Random random
    ) {
        int attempts = Math.min(1000, assignments.size() * 8);
        for (int i = 0; i < attempts; i++) {
            int a = random.nextInt(assignments.size());
            int b = random.nextInt(assignments.size());
            if (a == b) {
                continue;
            }
            Assignment left = assignments.get(a);
            Assignment right = assignments.get(b);
            if (!left.subjectId().equals(right.subjectId()) || left.teacherId().equals(right.teacherId())) {
                continue;
            }
            Teacher leftTeacher = teacherMap.get(left.teacherId());
            Teacher rightTeacher = teacherMap.get(right.teacherId());
            Integer li = slotToIndex.get(left.timeslotId());
            Integer ri = slotToIndex.get(right.timeslotId());
            if (leftTeacher == null || rightTeacher == null || li == null || ri == null) {
                continue;
            }
            if (teacherBusy.get(left.teacherId()).get(ri) || teacherBusy.get(right.teacherId()).get(li)) {
                continue;
            }

            int oldScore = leftTeacher.subjectSkill().getOrDefault(left.subjectId(), 0)
                    + rightTeacher.subjectSkill().getOrDefault(right.subjectId(), 0);
            int newScore = rightTeacher.subjectSkill().getOrDefault(left.subjectId(), 0)
                    + leftTeacher.subjectSkill().getOrDefault(right.subjectId(), 0);
            if (newScore < oldScore) {
                continue;
            }

            assignments.set(a, new Assignment(left.classId(), left.subjectId(), right.teacherId(), left.timeslotId(), left.lab(), left.blockId()));
            assignments.set(b, new Assignment(right.classId(), right.subjectId(), left.teacherId(), right.timeslotId(), right.lab(), right.blockId()));
            teacherBusy.get(left.teacherId()).clear(li);
            teacherBusy.get(right.teacherId()).clear(ri);
            teacherBusy.get(left.teacherId()).set(ri);
            teacherBusy.get(right.teacherId()).set(li);
        }
    }

    private boolean isContinuous(List<Timeslot> slots, int start, int block) {
        int day = slots.get(start).dayOfWeek();
        for (int i = 1; i < block; i++) {
            Timeslot prev = slots.get(start + i - 1);
            Timeslot current = slots.get(start + i);
            if (current.dayOfWeek() != day || current.indexInDay() != prev.indexInDay() + 1) {
                return false;
            }
        }
        return true;
    }

    private void markBusy(
            String teacherId,
            String classId,
            int slotIndex,
            Map<String, BitSet> teacherBusy,
            Map<String, BitSet> classBusy,
            Map<String, Integer> teacherLoad
    ) {
        teacherBusy.get(teacherId).set(slotIndex);
        classBusy.get(classId).set(slotIndex);
        teacherLoad.merge(teacherId, 1, Integer::sum);
    }

    private boolean subjectFitsDay(
            LectureDemand demand,
            int dayOfWeek,
            int slotsToAdd,
            Map<String, Integer> subjectDailyCount
    ) {
        String key = subjectDayKey(demand.classId, demand.subjectId, dayOfWeek);
        return subjectDailyCount.getOrDefault(key, 0) + slotsToAdd <= demand.maxPerDay;
    }

    private void markSubjectDay(
            LectureDemand demand,
            int dayOfWeek,
            int slotsToAdd,
            Map<String, Integer> subjectDailyCount
    ) {
        subjectDailyCount.merge(subjectDayKey(demand.classId, demand.subjectId, dayOfWeek), slotsToAdd, Integer::sum);
    }

    private String subjectDayKey(String classId, String subjectId, int dayOfWeek) {
        return classId + "::" + subjectId + "::" + dayOfWeek;
    }

    private double score(List<Assignment> assignments, Map<String, Teacher> teacherMap, Map<String, Integer> teacherLoad, int unscheduled) {
        double ratingFit = assignments.stream()
                .mapToInt(a -> teacherMap.get(a.teacherId()).subjectSkill().getOrDefault(a.subjectId(), 0))
                .sum();
        int totalLoad = teacherLoad.values().stream().mapToInt(Integer::intValue).sum();
        double avgLoad = teacherLoad.isEmpty() ? 0 : (double) totalLoad / teacherLoad.size();
        double imbalance = teacherLoad.values().stream().mapToDouble(load -> Math.abs(load - avgLoad)).sum();
        return (ratingFit * 8) - (imbalance * 5) + (assignments.size() * 2.5) - (unscheduled * 100);
    }

    private record LectureDemand(int nodeId, String classId, String subjectId, boolean lab, int continuousSlots, int maxPerDay) {
    }

    private record TeacherRank(Teacher teacher, int skill, int load, int tieBreaker) {
    }
}
