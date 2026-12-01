package cmpt276.group16.controllers;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import org.springframework.transaction.annotation.Transactional;

import cmpt276.group16.models.Program;
import cmpt276.group16.models.Role;
import cmpt276.group16.models.StudentProfile;
import cmpt276.group16.models.StudentProfileRepository;
import cmpt276.group16.models.User;
import cmpt276.group16.models.UserRepository;
import cmpt276.group16.transcript.ParsedCourse;
import cmpt276.group16.transcript.TranscriptService;

// Filters are off so the test's MockHttpSession is used instead of the database-backed session.
// @Transactional undoes each test's database changes when it finishes
@SpringBootTest
@AutoConfigureMockMvc(addFilters = false)
@Transactional
class StudentHomeControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private StudentProfileRepository studentProfileRepository;

    @Autowired
    private TranscriptService transcriptService;

    private MockHttpSession sessionFor(User user) {
        MockHttpSession session = new MockHttpSession();
        SessionUser.signIn(session, user);
        return session;
    }

    private StudentProfile saveStudent() {
        User user = userRepository.save(new User("priya@example.com", "hash", "Priya", Role.STUDENT));
        return studentProfileRepository.save(new StudentProfile(user, Program.COMPUTING_SCIENCE, 2024));
    }

    @Test
    void homeNeedsALogin() throws Exception {
        mockMvc.perform(get("/student/home")).andExpect(redirectedUrl("/login"));
    }

    @Test
    void advisorsCantSeeTheStudentHome() throws Exception {
        // Not advisor@example.com, which DataSeeder creates when DEMO_PASSWORD is set
        User advisor = userRepository.save(new User("test.advisor@example.com", "hash", "Advisor", Role.ADVISOR));

        mockMvc.perform(get("/student/home").session(sessionFor(advisor)))
                .andExpect(redirectedUrl("/advisor/home"));
    }

    // Redirecting to /login here would loop, since /login sends a logged-in student back to /student/home
    @Test
    void studentWithoutAProfileGetsAnErrorInsteadOfARedirect() throws Exception {
        User student = userRepository.save(new User("no.profile@example.com", "hash", "Sam", Role.STUDENT));

        mockMvc.perform(get("/student/home").session(sessionFor(student)))
                .andExpect(status().isForbidden());
    }

    // Acceptance criterion: the student home page links to the upload page
    @Test
    void homeGreetsTheStudentAndLinksToTheUploadPage() throws Exception {
        StudentProfile student = saveStudent();

        mockMvc.perform(get("/student/home").session(sessionFor(student.getUser())))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Welcome, Priya")))
                .andExpect(content().string(containsString("href=\"/student/transcript\"")))
                .andExpect(content().string(containsString("No courses yet")));
    }

    // #76: Course Vision in the header goes home from every page, and the button uses the page's own name
    @Test
    void headerLinksHomeAndTheCoursesButtonIsCalledMyCourses() throws Exception {
        StudentProfile student = saveStudent();

        mockMvc.perform(get("/student/home").session(sessionFor(student.getUser())))
                .andExpect(content().string(containsString("<a href=\"/\" class=\"site-title\">Course Vision</a>")))
                .andExpect(content().string(containsString(">My courses</a>")))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("View My Courses"))));
    }

    // Acceptance criterion (#42): the student home page links to My plan
    @Test
    void homeLinksToMyPlan() throws Exception {
        StudentProfile student = saveStudent();

        mockMvc.perform(get("/student/home").session(sessionFor(student.getUser())))
                .andExpect(content().string(containsString("href=\"/student/plan\"")));
    }

    //Acceptance criterion (#40): the student home page links to My Schedule
    @Test
    void homeLinksToMySchedule() throws Exception {
            StudentProfile student = saveStudent();
            mockMvc.perform(get("/student/home").session(sessionFor(student.getUser())))
                            .andExpect(content().string(containsString("href=\"/student/schedule/next-semester\"")));
   }

    // The course list is on My courses only, so home links there instead of repeating the table
    @Test
    void homeLinksToMyCoursesWithoutListingThem() throws Exception {
        StudentProfile student = saveStudent();
        transcriptService.replaceCourses(student, List.of(
                new ParsedCourse("2025 Fall", "CMPT", "120", "Intro.Cmpt.Sci/Programming I", new BigDecimal("3.00"),
                        "A-")));

        String page = mockMvc.perform(get("/student/home").session(sessionFor(student.getUser())))
                .andReturn().getResponse().getContentAsString();

        assertThat(CourseTableRows.tableRows(page)).isEmpty();
        assertThat(page).doesNotContain("Intro.Cmpt.Sci/Programming I")
                .doesNotContain("No courses yet")
                .contains("See your courses and GPA")
                .contains("href=\"/student/courses\"");
    }
}
