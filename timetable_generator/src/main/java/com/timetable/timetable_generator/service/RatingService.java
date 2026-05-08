package com.timetable.timetable_generator.service;

import com.timetable.timetable_generator.api.MonthlyRatingResponse;
import com.timetable.timetable_generator.model.RatingEvent;
import com.timetable.timetable_generator.store.InMemoryStore;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class RatingService {
    private final InMemoryStore store;

    public RatingService(InMemoryStore store) {
        this.store = store;
    }

    public void saveRatings(List<RatingEvent> events) {
        store.addRatings(events);
    }

    public MonthlyRatingResponse monthly(String monthKey) {
        List<RatingEvent> filtered = store.ratings().stream()
                .filter(r -> r.lectureDate().toString().startsWith(monthKey))
                .toList();

        Map<String, Double> teacherOverall = filtered.stream().collect(Collectors.groupingBy(
                RatingEvent::teacherId,
                Collectors.averagingDouble(RatingEvent::rating)
        ));

        Map<String, Map<String, Double>> teacherSubject = new HashMap<>();
        filtered.stream()
                .collect(Collectors.groupingBy(r -> r.teacherId() + "::" + r.subjectId()))
                .forEach((key, values) -> {
                    String[] parts = key.split("::", 2);
                    teacherSubject.computeIfAbsent(parts[0], ignored -> new HashMap<>())
                            .put(parts[1], values.stream().mapToDouble(RatingEvent::rating).average().orElse(0));
                });

        return new MonthlyRatingResponse(monthKey, teacherOverall, teacherSubject);
    }
}
