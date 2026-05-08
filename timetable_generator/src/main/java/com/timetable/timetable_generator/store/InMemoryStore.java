package com.timetable.timetable_generator.store;

import com.timetable.timetable_generator.model.CandidateTimetable;
import com.timetable.timetable_generator.model.RatingEvent;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class InMemoryStore {
    private final Map<String, CandidateTimetable> timetables = new ConcurrentHashMap<>();
    private final List<RatingEvent> ratingEvents = new ArrayList<>();
    private final Map<String, Integer> extraLecturesByTeacherMonth = new ConcurrentHashMap<>();

    public Map<String, CandidateTimetable> timetables() {
        return timetables;
    }

    public synchronized void addRatings(List<RatingEvent> ratings) {
        ratingEvents.addAll(ratings);
    }

    public synchronized List<RatingEvent> ratings() {
        return new ArrayList<>(ratingEvents);
    }

    public void incrementExtraLecture(String teacherId, String monthKey) {
        extraLecturesByTeacherMonth.merge(teacherId + "::" + monthKey, 1, Integer::sum);
    }

    public Map<String, Integer> extraLecturesByTeacherMonth() {
        return extraLecturesByTeacherMonth;
    }
}
