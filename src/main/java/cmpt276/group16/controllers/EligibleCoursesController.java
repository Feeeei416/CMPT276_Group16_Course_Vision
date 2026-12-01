package cmpt276.group16.controllers;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Optional;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import cmpt276.group16.models.Season;
import cmpt276.group16.models.StudentProfile;
import cmpt276.group16.models.YearAndSeason;
import cmpt276.group16.services.EligibilityService;
import cmpt276.group16.services.PastOfferings;
import cmpt276.group16.services.EligibilityService.Eligibility;
import jakarta.servlet.http.HttpSession;

// Eligible courses: what a student can take next semester (#38), and why they can't take the rest (#39).
// The student always comes from the session, so they only ever see results for their own record
@Controller
public class EligibleCoursesController {

    private final CurrentStudent currentStudent;
    private final EligibilityService eligibilityService;
    private final PastOfferings pastOfferings;
    private final Clock clock;

    public EligibleCoursesController(CurrentStudent currentStudent, EligibilityService eligibilityService, PastOfferings pastOfferings, Clock clock) {
        this.currentStudent = currentStudent;
        this.eligibilityService = eligibilityService;
        this.pastOfferings = pastOfferings;
        this.clock = clock;
    }

    @GetMapping("/student/eligible")
    public String eligibleCourses(HttpSession session, Model model) {
        Optional<StudentProfile> student = currentStudent.find(session);
        if (student.isEmpty()) {
            return "redirect:/login";
        }

        LocalDate today = LocalDate.now(clock);
        Eligibility eligibility = eligibilityService.forNextSemester(student.get());
        Season season = YearAndSeason.of(today).next().season();
        model.addAttribute("eligibility", eligibility);
        model.addAttribute("onlyThisSeason", pastOfferings.onlyIn(season, eligibility.courseIds(), today));
        model.addAttribute("season", season);
        return "student/eligible";
    }
}