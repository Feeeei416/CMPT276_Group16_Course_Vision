package cmpt276.group16.controllers;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import cmpt276.group16.graduation.GraduationReportService;
import cmpt276.group16.models.ScheduledCourse;
import cmpt276.group16.models.StudentProfile;
import cmpt276.group16.models.TranscriptCourse;
import cmpt276.group16.models.TranscriptCourseRepository;
import cmpt276.group16.services.AdvisorCommentService;
import cmpt276.group16.services.EligibilityService;
import cmpt276.group16.services.EligibilityService.CourseResult;
import cmpt276.group16.services.EligibilityService.Eligibility;
import cmpt276.group16.services.NextSemesterScheduleService;
import cmpt276.group16.services.PlanPrerequisites;
import cmpt276.group16.services.PlanService;
import cmpt276.group16.services.PlanService.TermPlan;
import cmpt276.group16.services.PrerequisiteCheck;
import cmpt276.group16.services.UnitTotals;
import cmpt276.group16.transcript.Terms;
import jakarta.servlet.http.HttpSession;

// #71: an advisor's read-only view of one assigned student, to prepare for an advising appointment:
// their course record, eligible courses, next semester's schedule, main plan and Graduation Report (#100).
// The plan links open the student's plans for editing (#73). Prerequisite notes are written to the student
// ("you have D"), so here they say "they" instead.
// The advisor's comments on the student's report are listed here too, and posted to AdvisorCommentController (#72).
// AuthInterceptor only lets advisors reach /advisor/**, so students and IT managers never get here
@Controller
public class AdvisorStudentController {

    private final AssignedStudent assignedStudent;
    private final TranscriptCourseRepository transcriptCourseRepository;
    private final EligibilityService eligibilityService;
    private final NextSemesterScheduleService scheduleService;
    private final PlanService planService;
    private final PlanPrerequisites planPrerequisites;
    private final AdvisorCommentService commentService;
    private final GraduationReportService reportService;

    public AdvisorStudentController(AssignedStudent assignedStudent,
            TranscriptCourseRepository transcriptCourseRepository, EligibilityService eligibilityService,
            NextSemesterScheduleService scheduleService, PlanService planService,
            PlanPrerequisites planPrerequisites, AdvisorCommentService commentService,
            GraduationReportService reportService) {
        this.assignedStudent = assignedStudent;
        this.transcriptCourseRepository = transcriptCourseRepository;
        this.eligibilityService = eligibilityService;
        this.scheduleService = scheduleService;
        this.planService = planService;
        this.planPrerequisites = planPrerequisites;
        this.commentService = commentService;
        this.reportService = reportService;
    }

    /** GET /advisor/students/5 : the overview of student 5, if they're assigned to the logged-in advisor. */
    @GetMapping("/advisor/students/{studentId}")
    public String showStudent(@PathVariable Long studentId, HttpSession session, Model model) {
        // A 403 unless the student is assigned to this advisor, before anything about them is loaded
        StudentProfile student = assignedStudent.find(session, studentId);

        // The same course record My courses shows: terms oldest first, courses in the order they were saved
        List<TranscriptCourse> courses = transcriptCourseRepository.findByStudentOrderByIdAsc(student);
        Map<String, List<TranscriptCourse>> coursesByTerm = courses.stream().collect(Collectors.groupingBy(
                TranscriptCourse::getTerm, () -> new TreeMap<>(Terms.OLDEST_FIRST), Collectors.toList()));

        List<ScheduledCourse> scheduledCourses = scheduleService.coursesFor(student);
        List<TermPlan> termPlans = planService.termPlans(student);

        model.addAttribute("student", student);
        model.addAttribute("coursesByTerm", coursesByTerm);
        model.addAttribute("units", UnitTotals.of(courses));
        model.addAttribute("eligibility", forAdvisor(eligibilityService.forNextSemester(student)));
        model.addAttribute("scheduledCourses", scheduledCourses);
        model.addAttribute("scheduleUnits", scheduleService.totalUnits(scheduledCourses));
        model.addAttribute("unitLimit", scheduleService.unitLimitFor(student));
        model.addAttribute("conflicts", scheduleService.conflicts(scheduledCourses));
        model.addAttribute("termPlans", termPlans);
        model.addAttribute("missing", missingForAdvisor(planPrerequisites.missingFor(student, termPlans)));
        model.addAttribute("unchecked", PlanPrerequisites.uncheckedFor(termPlans));
        // Null when their program and entry year have no requirements yet; the page says so
        model.addAttribute("report", reportService.forStudent(student).orElse(null));
        // The advisor's own comments get a Delete button
        model.addAttribute("comments", commentService.rowsFor(student, SessionUser.id(session).orElse(null)));
        return "advisor/student";
    }

    // The notes on eligible and blocked courses. Courses that couldn't be checked show the Calendar's own text,
    // which is left as it is
    private static Eligibility forAdvisor(Eligibility eligibility) {
        return new Eligibility(eligibility.term(), eligibility.termKnown(), resultsForAdvisor(eligibility.eligible()),
                resultsForAdvisor(eligibility.notEligible()), eligibility.unchecked());
    }

    private static List<CourseResult> resultsForAdvisor(List<CourseResult> results) {
        return results.stream()
                .map(result -> new CourseResult(result.course(), notesForAdvisor(result.notes())))
                .toList();
    }

    private static Map<Long, List<String>> missingForAdvisor(Map<Long, List<String>> missing) {
        Map<Long, List<String>> reworded = new HashMap<>();
        missing.forEach((id, notes) -> reworded.put(id, notesForAdvisor(notes)));
        return reworded;
    }

    private static List<String> notesForAdvisor(List<String> notes) {
        return notes.stream().map(PrerequisiteCheck::forAdvisor).toList();
    }
}