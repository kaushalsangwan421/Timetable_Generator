package com.timetable.timetable_generator.service;

import com.timetable.timetable_generator.api.GenerateRequest;
import com.timetable.timetable_generator.model.ClassGroup;
import com.timetable.timetable_generator.model.ClassRequirement;
import com.timetable.timetable_generator.model.Teacher;
import com.timetable.timetable_generator.model.Timeslot;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

@Service
public class DemoDataService {

    private static final String[] SECTIONS = {"A", "B", "C"};
    private static final String[] FIRST_NAMES = {
            "Aarav", "Aditi", "Aisha", "Akash", "Ananya", "Arjun", "Dev", "Diya", "Ishaan", "Kavya",
            "Krishna", "Meera", "Neha", "Nikhil", "Priya", "Rahul", "Riya", "Rohan", "Saanvi", "Sara",
            "Tanvi", "Varun", "Vihaan", "Zara", "Kabir", "Ira", "Yash", "Parth", "Lavanya", "Reyansh"
    };
    private static final String[] LAST_NAMES = {
            "Rao", "Sharma", "Iyer", "Nair", "Khan", "Mehta", "Patel", "Verma", "Das", "Menon",
            "Gupta", "Bose", "Chopra", "Joshi", "Pillai", "Reddy", "Singh", "Kapoor", "Shah", "Mishra",
            "Bhatia", "Saxena", "Arora", "Malhotra", "Kaul", "Yadav"
    };

    public GenerateRequest btechCse() {
        List<SemesterPlan> semesters = semesterPlans();
        List<String> subjects = semesters.stream()
                .flatMap(semester -> semester.requirements().stream())
                .map(SubjectPlan::subjectId)
                .distinct()
                .sorted()
                .toList();


        return new GenerateRequest(
                teachers(subjects),
                classes(semesters),
                timeslots(5, 6)
        );
    }

    private List<Teacher> teachers(List<String> subjects) {
        Random random = new Random(42);
        List<Teacher> teachers = new ArrayList<>();
        Map<String, List<Integer>> coverage = new LinkedHashMap<>();
        subjects.forEach(subject -> coverage.put(subject, new ArrayList<>()));

        for (int i = 0; i < 84; i++) {
            Map<String, Integer> skill = new LinkedHashMap<>();
            String primary = subjects.get(i % subjects.size());
            addSkill(skill, primary, randomRating(random, 8, 10));
            coverage.get(primary).add(i);

            int skillCount = 6 + random.nextInt(3);
            while (skill.size() < skillCount) {
                String subject = subjects.get(random.nextInt(subjects.size()));
                addSkill(skill, subject, randomRating(random, 5, 9));
                coverage.get(subject).add(i);
            }

            String name = "Dr. " + FIRST_NAMES[i % FIRST_NAMES.length] + " " + LAST_NAMES[(i * 5) % LAST_NAMES.length];
            teachers.add(new Teacher("t" + (i + 1), name, skill, 28));
        }

        for (String subject : subjects) {
            List<Integer> assigned = coverage.get(subject);
            for (int i = assigned.size(); i < 10; i++) {
                int teacherIndex = Math.floorMod(subject.hashCode() + i * 13, teachers.size());
                Teacher teacher = teachers.get(teacherIndex);
                Map<String, Integer> skill = new LinkedHashMap<>(teacher.subjectSkill());
                addSkill(skill, subject, randomRating(random, 7, 10));
                teachers.set(teacherIndex, new Teacher(teacher.id(), teacher.name(), skill, teacher.maxWeeklyLoad()));
            }
        }

        return teachers;
    }

    private void addSkill(Map<String, Integer> skill, String subject, int rating) {
        skill.merge(subject, rating, Math::max);
    }

    private int randomRating(Random random, int min, int max) {
        return min + random.nextInt(max - min + 1);
    }

    private List<ClassGroup> classes(List<SemesterPlan> semesters) {
        List<ClassGroup> classes = new ArrayList<>();
        for (SemesterPlan semester : semesters) {
            for (String section : SECTIONS) {
                List<ClassRequirement> requirements = semester.requirements().stream()
                        .map(subject -> new ClassRequirement(
                                subject.subjectId(),
                                subject.classesPerWeek(),
                                subject.lab(),
                                subject.continuousSlots(),
                                subject.maxPerDay()
                        ))
                        .toList();
                String id = "sem" + semester.semester() + "_sec_" + section.toLowerCase();
                classes.add(new ClassGroup(id, "IGU BTech CSE Sem " + semester.semester() + " Section " + section, requirements, 0));
            }
        }
        return classes;
    }

    private List<Timeslot> timeslots(int days, int periodsPerDay) {
        List<Timeslot> slots = new ArrayList<>();
        for (int day = 1; day <= days; day++) {
            for (int period = 1; period <= periodsPerDay; period++) {
                slots.add(new Timeslot("d" + day + "s" + period, day, period));
            }
        }
        return slots;
    }

    private List<SemesterPlan> semesterPlans() {
        List<SemesterPlan> plans = List.of(
                semester(3,
                        theory("database_management_systems", 3, 1),
                        theory("data_structures_algorithms", 3, 1),
                        theory("digital_electronics", 3, 1),
                        theory("python_programming", 3, 1),
                        theory("mathematics_iii", 3, 1),
                        theory("economics_for_engineers", 3, 1),
                        lab("dbms_lab", 2, 2),
                        lab("digital_electronics_lab", 2, 2),
                        lab("dsa_lab_using_c", 2, 2),
                        lab("python_lab", 1, 2)
                ),
                semester(4,
                        theory("discrete_mathematics", 4, 2),
                        theory("computer_organization_architecture", 3, 1),
                        theory("operating_system", 3, 1),
                        theory("object_oriented_programming", 3, 1),
                        theory("organizational_behaviour", 3, 1),
                        theory("environmental_sciences", 2, 1),
                        theory("web_technologies", 2, 1),
                        lab("operating_system_lab", 2, 2),
                        lab("oop_lab_using_cpp", 2, 2),
                        lab("web_technologies_lab", 1, 2)
                ),
                semester(5,
                        theory("microprocessor", 3, 1),
                        theory("computer_networks", 3, 1),
                        theory("formal_languages_automata", 3, 1),
                        theory("design_analysis_of_algorithms", 3, 1),
                        theory("programming_in_java", 3, 1),
                        theory("software_engineering", 3, 1),
                        lab("microprocessor_lab", 1, 2),
                        lab("computer_networks_lab", 1, 3),
                        lab("daa_lab_using_cpp", 1, 3),
                        lab("java_lab", 1, 3)
                ),
                semester(6,
                        theory("compiler_design", 3, 1),
                        theory("artificial_intelligence", 3, 1),
                        theory("advanced_java", 3, 1),
                        theory("data_science", 3, 1),
                        theory("mobile_application_development", 3, 1),
                        theory("distributed_systems", 3, 1),
                        theory("constitution_of_india", 2, 1),
                        lab("project_i", 1, 2),
                        lab("compiler_design_lab", 1, 3),
                        lab("ai_lab_using_python", 1, 3),
                        lab("advanced_java_lab", 1, 2)
                )
        );
        return plans.stream().sorted(Comparator.comparingInt(SemesterPlan::semester)).toList();
    }

    private SemesterPlan semester(int semester, SubjectPlan... requirements) {
        return new SemesterPlan(semester, List.of(requirements));
    }

    private SubjectPlan theory(String subjectId, int classesPerWeek, int maxPerDay) {
        return new SubjectPlan(subjectId, classesPerWeek, false, 1, Math.max(2, maxPerDay));
    }

    private SubjectPlan lab(String subjectId, int classesPerWeek, int continuousSlots) {
        return new SubjectPlan(subjectId, classesPerWeek, true, continuousSlots, continuousSlots);
    }

    private record SemesterPlan(int semester, List<SubjectPlan> requirements) {
    }

    private record SubjectPlan(String subjectId, int classesPerWeek, boolean lab, int continuousSlots, int maxPerDay) {
    }
}
