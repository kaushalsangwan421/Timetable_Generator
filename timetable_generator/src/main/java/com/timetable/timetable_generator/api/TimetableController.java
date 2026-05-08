package com.timetable.timetable_generator.api;

import com.timetable.timetable_generator.model.CandidateTimetable;
import com.timetable.timetable_generator.service.DemoDataService;
import com.timetable.timetable_generator.service.PayrollService;
import com.timetable.timetable_generator.service.RatingService;
import com.timetable.timetable_generator.service.SubstitutionService;
import com.timetable.timetable_generator.service.TimetableService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class TimetableController {
    private final TimetableService timetableService;
    private final SubstitutionService substitutionService;
    private final RatingService ratingService;
    private final PayrollService payrollService;
    private final DemoDataService demoDataService;

    public TimetableController(
            TimetableService timetableService,
            SubstitutionService substitutionService,
            RatingService ratingService,
            PayrollService payrollService,
            DemoDataService demoDataService
    ) {
        this.timetableService = timetableService;
        this.substitutionService = substitutionService;
        this.ratingService = ratingService;
        this.payrollService = payrollService;
        this.demoDataService = demoDataService;
    }

    @PostMapping("/timetables/generate")
    public GenerateResponse generate(@Valid @RequestBody GenerateRequest request) {
        return new GenerateResponse(timetableService.generateCandidates(request));
    }

    @GetMapping("/timetables/{id}")
    public CandidateTimetable get(@PathVariable String id) {
        return timetableService.get(id);
    }

    @PostMapping("/substitutions/absent")
    public SubstitutionResult absent(@Valid @RequestBody AbsentSubstitutionRequest request) {
        return substitutionService.substitute(request.timetableId(), request.absentTeacherId(), request.absentTeacherIds(), request.teachers());
    }

    @PostMapping("/ratings/lecture")
    public String submitRatings(@Valid @RequestBody RatingRequest request) {
        ratingService.saveRatings(request.ratings());
        return "ok";
    }

    @GetMapping("/ratings/monthly")
    public MonthlyRatingResponse monthlyRatings(@RequestParam String monthKey) {
        return ratingService.monthly(monthKey);
    }

    @GetMapping("/payroll/monthly")
    public PayrollResponse monthlyPayroll(@RequestParam String monthKey) {
        return payrollService.calculate(monthKey, ratingService.monthly(monthKey));
    }

    @GetMapping("/health")
    public String health() {
        return "up";
    }

    @GetMapping("/demo/btech-cse")
    public GenerateRequest btechCseDemo() {
        return demoDataService.btechCse();
    }
}
