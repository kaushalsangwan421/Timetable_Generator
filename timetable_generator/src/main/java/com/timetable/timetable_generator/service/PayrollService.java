package com.timetable.timetable_generator.service;

import com.timetable.timetable_generator.api.MonthlyRatingResponse;
import com.timetable.timetable_generator.api.PayrollResponse;
import com.timetable.timetable_generator.store.InMemoryStore;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.Map;

@Service
public class PayrollService {
    private final InMemoryStore store;

    public PayrollService(InMemoryStore store) {
        this.store = store;
    }

    public PayrollResponse calculate(String monthKey, MonthlyRatingResponse ratings) {
        Map<String, Double> baseIncrements = new HashMap<>();
        Map<String, Integer> extraLectures = new HashMap<>();
        Map<String, Double> extraLectureIncrements = new HashMap<>();
        Map<String, Double> totalIncrements = new HashMap<>();
        ratings.teacherOverall().forEach((teacherId, overall) -> {
            double base = overall >= 9.0 ? 6000 : overall >= 8.0 ? 3500 : overall >= 7.0 ? 1500 : 0;
            int extra = store.extraLecturesByTeacherMonth().getOrDefault(teacherId + "::" + monthKey, 0);
            double extraBonus = extra * 150.0;
            baseIncrements.put(teacherId, base);
            extraLectures.put(teacherId, extra);
            extraLectureIncrements.put(teacherId, extraBonus);
            totalIncrements.put(teacherId, base + extraBonus);
        });
        return new PayrollResponse(monthKey, baseIncrements, extraLectures, extraLectureIncrements, totalIncrements);
    }
}
