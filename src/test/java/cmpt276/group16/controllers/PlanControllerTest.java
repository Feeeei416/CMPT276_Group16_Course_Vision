package cmpt276.group16.controllers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import cmpt276.group16.models.*;
import cmpt276.group16.models.UserRepository;
import cmpt276.group16.services.PlanListService;
import cmpt276.group16.services.PlanService;
import cmpt276.group16.services.PlanService.TermPlan;

// Uses the whole app, so AuthInterceptor and the real database are part of every test.
// addFilters = false: Spring Session's filter would swap the test's session for a database one.
// No demo password, so DataSeeder's demo courses never clash with the courses these tests save
@SpringBootTest(properties = "app.demo-password=")
@AutoConfigureMockMvc(addFilters = false)
@Transactional
class PlanControllerTest {

    // Replaces the real clock, so next semester is always 2027 Spring in these tests
    @TestConfiguration
    static class FixedClock {
        @Bean
        @Primary
        Clock fixedClock() {
            return Clock.fixed(Instant.parse("2026-11-09T20:00:00Z"), ZoneId.of("America/Vancouver"));
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private StudentProfileRepository studentProfileRepository;

    @Autowired
    private CourseRepository courseRepository;

    @Autowired
    private PlanService planService;

    @Autowired
    private RequisiteRuleRepository requisiteRuleRepository;

    @Autowired
    private PlanListService planListService;

    @Autowired
    private TermRepository termRepository;

    @Autowired
    private CourseOfferingRepository courseOfferingRepository;

    private StudentProfile priya;
    private StudentProfile marcus;

    @BeforeEach
    void setUp() {
        priya = saveStudent("priya@example.com");
        marcus = saveStudent("marcus@example.com");
        // The courses the tests plan; anything else isn't in the course list
        for (String number : List.of("225", "276", "295")) {
            courseRepository.save(new Course("CMPT", number, "Title of CMPT " + number, new BigDecimal("3.00"),
                    null, null, null));
        }
    }

    private StudentProfile saveStudent(String email) {
        User user = userRepository.save(new User(email, "hash", "Student", Role.STUDENT));
        return studentProfileRepository.save(new StudentProfile(user, Program.COMPUTING_SCIENCE, 2024));
    }

    private MockHttpSession sessionFor(User user) {
        MockHttpSession session = new MockHttpSession();
        SessionUser.signIn(session, user);
        return session;
    }

    private MockHttpSession sessionFor(StudentProfile student) {
        return sessionFor(student.getUser());
    }

    private Long termId(StudentProfile student, String termName) {
        return planService.termPlans(student).stream()
                .map(TermPlan::term)
                .filter(term -> term.getName().equals(termName))
                .map(PlanTerm::getId)
                .findFirst().orElseThrow();
    }

    private Long courseId(StudentProfile student, String code) {
        return planService.termPlans(student).stream()
                .flatMap(termPlan -> termPlan.courses().stream())
                .filter(course -> course.getCode().equals(code))
                .map(PlannedCourse::getId)
                .findFirst().orElseThrow();
    }

    private List<String> termNames(StudentProfile student) {
        return planService.termPlans(student).stream().map(termPlan -> termPlan.term().getName()).toList();
    }

    private List<String> courseCodes(StudentProfile student) {
        return planService.termPlans(student).stream()
                .flatMap(termPlan -> termPlan.courses().stream())
                .map(PlannedCourse::getCode)
                .toList();
    }

    // Records that CMPT <number> ran in a term, or is offered in a loaded term
    private void ranIn(String number, int year, Season season) {
        Course course = courseRepository.findBySubjectAndNumber("CMPT", number).orElseThrow();
        Term term = termRepository.findByTermYearAndSeason(year, season)
                .orElseGet(() -> termRepository.save(new Term(year, season)));
        courseOfferingRepository.save(new CourseOffering(course, term, true));
    }

    // -- Who can open the page --

    @Test
    void signedOutVisitorGoesToLogin() throws Exception {
        mockMvc.perform(get("/student/plan"))
               .andExpect(redirectedUrl("/login"));
    }

    // AuthInterceptor sends other roles to their own home page, because the address starts with /student/
    @ParameterizedTest
    @EnumSource(value = Role.class, names = "STUDENT", mode = EnumSource.Mode.EXCLUDE)
    void otherRolesAreSentHome(Role role) throws Exception {
        User user = userRepository.save(new User("staff@example.com", "hash", "Staff", role));

        mockMvc.perform(get("/student/plan").session(sessionFor(user)))
               .andExpect(redirectedUrl(LoginController.homePath(role)));
    }

    // -- Showing the plan --

    @Test
    void emptyPlanExplainsHowToStart() throws Exception {
        mockMvc.perform(get("/student/plan").session(sessionFor(priya)))
               .andExpect(status().isOk())
               .andExpect(view().name("student/plan"))
               .andExpect(content().string(containsString("No terms yet")))
               .andExpect(content().string(containsString("2027 Spring")))
               .andExpect(content().string(containsString("<option value=\"2027\">2027</option>")))
               .andExpect(content().string(containsString("<option value=\"2033\">2033</option>")))
               .andExpect(content().string(containsString("<option value=\"FALL\">Fall</option>")));
    }

    // Each term shows its courses with their titles, and the term's total units
    @Test
    void showsTermsCoursesAndUnits() throws Exception {
        planService.addTerm(priya, 2027, "FALL");
        planService.addCourse(priya, termId(priya, "2027 Fall"), "CMPT 276");
        planService.addCourse(priya, termId(priya, "2027 Fall"), "CMPT 295");

        mockMvc.perform(get("/student/plan").session(sessionFor(priya)))
               .andExpect(content().string(containsString("2027 Fall")))
               .andExpect(content().string(containsString("CMPT 276")))
               .andExpect(content().string(containsString("Title of CMPT 276")))
               .andExpect(content().string(containsString("6 units")))
               .andExpect(content().string(not(containsString("No terms yet"))));
    }

    // Remove term asks in a dialog on the page, naming the courses that go with it, not in a browser pop-up
    @Test
    void removeTermAsksFirstInADialog() throws Exception {
        planService.addTerm(priya, 2027, "FALL");
        planService.addCourse(priya, termId(priya, "2027 Fall"), "CMPT 276");
        planService.addCourse(priya, termId(priya, "2027 Fall"), "CMPT 295");

        mockMvc.perform(get("/student/plan").session(sessionFor(priya)))
               .andExpect(content().string(containsString("<dialog")))
               .andExpect(content().string(containsString("Remove 2027 Fall?")))
               .andExpect(content().string(containsString("This also removes CMPT 276, CMPT 295 from your plan.")))
               .andExpect(content().string(not(containsString("confirm("))));
    }

    // Each student only sees their own plan
    @Test
    void doesntShowAnotherStudentsPlan() throws Exception {
        planService.addTerm(priya, 2027, "FALL");
        planService.addCourse(priya, termId(priya, "2027 Fall"), "CMPT 276");

        mockMvc.perform(get("/student/plan").session(sessionFor(marcus)))
               .andExpect(content().string(containsString("No terms yet")))
               .andExpect(content().string(not(containsString("CMPT 276"))));
    }

    // Add a term is above the terms, so it's easy to find however many terms there are
    @Test
    void addATermComesBeforeTheTerms() throws Exception {
        planService.addTerm(priya, 2027, "SUMMER");
        planService.addTerm(priya, 2027, "FALL");

        String page = mockMvc.perform(get("/student/plan").session(sessionFor(priya)))
               .andReturn().getResponse().getContentAsString();

        assertThat(page.indexOf("Add a term")).isPositive().isLessThan(page.indexOf("class=\"plan-term\""));
    }

    // A change inside a term shows its message in that term's box, not at the top of the page
    @Test
    void messageShowsInsideTheTermThatChanged() throws Exception {
        planService.addTerm(priya, 2027, "SUMMER");
        planService.addTerm(priya, 2027, "FALL");
        Long fall = termId(priya, "2027 Fall");

        String page = mockMvc.perform(get("/student/plan").session(sessionFor(priya))
                        .flashAttr("message", "Added CMPT 225 to 2027 Fall.")
                        .flashAttr("changedTermId", fall))
               .andReturn().getResponse().getContentAsString();

        assertThat(page).containsOnlyOnce("Added CMPT 225 to 2027 Fall.");
        assertThat(page.indexOf("Added CMPT 225 to 2027 Fall.")).isGreaterThan(page.indexOf("id=\"term-" + fall + "\""));
    }

    // Removing a whole term leaves no box to show the message in, so it goes at the top
    @Test
    void messageWithoutATermShowsAtTheTop() throws Exception {
        planService.addTerm(priya, 2027, "SUMMER");

        String page = mockMvc.perform(get("/student/plan").session(sessionFor(priya))
                        .flashAttr("message", "Removed 2027 Fall."))
               .andReturn().getResponse().getContentAsString();

        assertThat(page).containsOnlyOnce("Removed 2027 Fall.");
        assertThat(page.indexOf("Removed 2027 Fall.")).isLessThan(page.indexOf("class=\"plan-term\""));
    }

    // Errors from a change arrive as a flash attribute after the redirect
    @Test
    void showsErrorsFromTheLastChange() throws Exception {
        mockMvc.perform(get("/student/plan").session(sessionFor(priya))
                        .flashAttr("errors", List.of("Choose a year.")))
               .andExpect(content().string(containsString("Choose a year.")));
    }

    // The plan is saved in the database, not the session, so a new login still sees it
    @Test
    void planIsStillThereAfterLoggingInAgain() throws Exception {
        mockMvc.perform(post("/student/plan/terms").session(sessionFor(priya))
                        .param("year", "2027").param("season", "FALL"));

        mockMvc.perform(get("/student/plan").session(sessionFor(priya)))
               .andExpect(content().string(containsString("2027 Fall")));
    }

    // -- Terms --

    // Goes back to the new term, with the message shown in it
    @Test
    void addsATerm() throws Exception {
        MvcResult result = mockMvc.perform(post("/student/plan/terms").session(sessionFor(priya))
                        .param("year", "2027").param("season", "FALL"))
               .andExpect(flash().attribute("message", "Added 2027 Fall to your plan."))
               .andReturn();

        assertThat(termNames(priya)).containsExactly("2027 Fall");
        Long fall = termId(priya, "2027 Fall");
        assertThat(result.getResponse().getRedirectedUrl()).isEqualTo("/student/plan#term-" + fall);
        assertThat(result.getFlashMap().get("changedTermId")).isEqualTo(fall);
    }

    @Test
    void termTheRulesDontAllowShowsAnError() throws Exception {
        mockMvc.perform(post("/student/plan/terms").session(sessionFor(priya))
                        .param("year", "2027").param("season", "SPRING"))
               .andExpect(redirectedUrl("/student/plan"))
               .andExpect(flash().attribute("errors", contains("Choose a term after next semester (2027 Spring).")));

        assertThat(termNames(priya)).isEmpty();
    }

    // The year dropdown only sends numbers, but the request can be edited
    @Test
    void yearThatIsntANumberShowsAnError() throws Exception {
        mockMvc.perform(post("/student/plan/terms").session(sessionFor(priya))
                        .param("year", "next year").param("season", "FALL"))
               .andExpect(flash().attribute("errors", contains("Choose a year.")));

        assertThat(termNames(priya)).isEmpty();
    }

    // The message names the courses that were removed with the term
    @Test
    void removesATerm() throws Exception {
        planService.addTerm(priya, 2027, "FALL");
        planService.addCourse(priya, termId(priya, "2027 Fall"), "CMPT 225");
        planService.addCourse(priya, termId(priya, "2027 Fall"), "CMPT 276");

        mockMvc.perform(post("/student/plan/terms/{id}/remove", termId(priya, "2027 Fall")).session(sessionFor(priya)))
               .andExpect(redirectedUrl("/student/plan"))
               .andExpect(flash().attribute("message", "Removed 2027 Fall and CMPT 225, CMPT 276."));

        assertThat(termNames(priya)).isEmpty();
    }

    // -- Courses --

    @Test
    void addsACourse() throws Exception {
        planService.addTerm(priya, 2027, "FALL");
        Long fall = termId(priya, "2027 Fall");

        mockMvc.perform(post("/student/plan/terms/{id}/courses", fall).session(sessionFor(priya))
                        .param("code", "cmpt 225"))
               .andExpect(redirectedUrl("/student/plan#term-" + fall))
               .andExpect(flash().attribute("changedTermId", fall))
               .andExpect(flash().attribute("message", "Added CMPT 225 to 2027 Fall."));

        assertThat(courseCodes(priya)).containsExactly("CMPT 225");
    }

    // The error goes back to the term the student was typing in
    @Test
    void textThatIsntACourseCodeShowsAnError() throws Exception {
        planService.addTerm(priya, 2027, "FALL");
        Long fall = termId(priya, "2027 Fall");

        mockMvc.perform(post("/student/plan/terms/{id}/courses", fall).session(sessionFor(priya))
                        .param("code", "data structures"))
               .andExpect(redirectedUrl("/student/plan#term-" + fall))
               .andExpect(flash().attribute("errors", contains("Enter a course code like CMPT 225.")))
               .andExpect(flash().attribute("typedCode", "data structures"));

        assertThat(courseCodes(priya)).isEmpty();
    }

    // After a failed add, the term's box starts with what was typed, so one wrong digit is quick to fix
    @Test
    void typedCodeComesBackIntoTheTermsBoxAfterAnError() throws Exception {
        planService.addTerm(priya, 2027, "SUMMER");
        planService.addTerm(priya, 2027, "FALL");
        Long fall = termId(priya, "2027 Fall");

        String page = mockMvc.perform(get("/student/plan").session(sessionFor(priya))
                        .flashAttr("errors", List.of("CMPT 999 isn't in the course list."))
                        .flashAttr("changedTermId", fall)
                        .flashAttr("typedCode", "cmpt 999"))
               .andReturn().getResponse().getContentAsString();

        // Only Fall's box gets it, not Summer's
        assertThat(page).containsOnlyOnce("value=\"cmpt 999\"");
        assertThat(page.indexOf("value=\"cmpt 999\"")).isGreaterThan(page.indexOf("id=\"term-" + fall + "\""));
    }

    // A successful add leaves the box empty, ready for the next course
    @Test
    void savedCourseLeavesTheBoxEmpty() throws Exception {
        planService.addTerm(priya, 2027, "FALL");

        mockMvc.perform(post("/student/plan/terms/{id}/courses", termId(priya, "2027 Fall")).session(sessionFor(priya))
                        .param("code", "CMPT 225"))
               .andExpect(flash().attributeCount(2));
    }

    // #44: a course planned before its prerequisite says what's missing, and the flag goes once it's planned earlier
    @Test
    void coursePlannedBeforeItsPrerequisiteIsFlagged() throws Exception {
        Course cmpt276 = courseRepository.findBySubjectAndNumber("CMPT", "276").orElseThrow();
        RequisiteRule rule = new RequisiteRule(cmpt276, null, RuleKind.PREREQUISITE, NodeType.COURSE);
        rule.setRequiredSubjectAndNumber("CMPT", "225");
        rule.setMinGrade("C-");
        requisiteRuleRepository.save(rule);
        planService.addTerm(priya, 2027, "SUMMER");
        planService.addTerm(priya, 2027, "FALL");
        planService.addCourse(priya, termId(priya, "2027 Fall"), "CMPT 276");

        mockMvc.perform(get("/student/plan").session(sessionFor(priya)))
               .andExpect(content().string(containsString("Needs CMPT 225 with C- or better.")));

        planService.addCourse(priya, termId(priya, "2027 Summer"), "CMPT 225");

        mockMvc.perform(get("/student/plan").session(sessionFor(priya)))
               .andExpect(content().string(not(containsString("Needs CMPT 225"))));
    }

    @Test
    void removesACourse() throws Exception {
        planService.addTerm(priya, 2027, "FALL");
        planService.addCourse(priya, termId(priya, "2027 Fall"), "CMPT 225");

        mockMvc.perform(post("/student/plan/courses/{id}/remove", courseId(priya, "CMPT 225")).session(sessionFor(priya)))
               .andExpect(redirectedUrl("/student/plan#term-" + termId(priya, "2027 Fall")))
               .andExpect(flash().attribute("message", "Removed CMPT 225 from 2027 Fall."));

        assertThat(courseCodes(priya)).isEmpty();
    }

    // -- Another student's ids --

    // Marcus changes the ids in the request to Priya's; nothing of hers changes
    @Test
    void anotherStudentsIdsAreRejected() throws Exception {
        planService.addTerm(priya, 2027, "FALL");
        planService.addCourse(priya, termId(priya, "2027 Fall"), "CMPT 225");
        Long priyasTerm = termId(priya, "2027 Fall");
        Long priyasCourse = courseId(priya, "CMPT 225");

        mockMvc.perform(post("/student/plan/terms/{id}/courses", priyasTerm).session(sessionFor(marcus))
                        .param("code", "CMPT 276"))
               .andExpect(flash().attribute("errors", contains("That term isn't in your plan.")));
        mockMvc.perform(post("/student/plan/courses/{id}/remove", priyasCourse).session(sessionFor(marcus)))
               .andExpect(flash().attribute("errors", contains("That course isn't in your plan.")));
        mockMvc.perform(post("/student/plan/terms/{id}/remove", priyasTerm).session(sessionFor(marcus)))
               .andExpect(flash().attribute("errors", contains("That term isn't in your plan.")));

        assertThat(termNames(priya)).containsExactly("2027 Fall");
        assertThat(courseCodes(priya)).containsExactly("CMPT 225");
    }

    // -- Other plans (#43) --

    private Plan otherPlan(StudentProfile student, String name) {
        planListService.create(student, name, null);
        return planListService.plans(student).stream().map(summary -> summary.plan())
                .filter(plan -> plan.getName().equals(name)).findFirst().orElseThrow();
    }

    private List<String> termNames(Plan plan) {
        return planService.termPlans(plan).stream().map(termPlan -> termPlan.term().getName()).toList();
    }

    @Test
    void mainPlanShowsItsNameAndBadge() throws Exception {
        planService.addTerm(priya, 2027, "FALL");

        mockMvc.perform(get("/student/plan").session(sessionFor(priya)))
               .andExpect(content().string(containsString("Main plan")))
               .andExpect(content().string(not(containsString("This isn't your main plan"))))
               .andExpect(content().string(not(containsString("name=\"planId\""))));
    }

    @Test
    void opensAnotherPlanWithItsOwnTerms() throws Exception {
        planService.addTerm(priya, 2027, "FALL");
        Plan coop = otherPlan(priya, "Co-op plan");
        planService.addTerm(priya, coop.getId(), 2028, "SPRING");

        String page = mockMvc.perform(get("/student/plans/{id}", coop.getId()).session(sessionFor(priya)))
                .andExpect(status().isOk())
                .andExpect(view().name("student/plan"))
                .andReturn().getResponse().getContentAsString();

        assertThat(page).contains("Co-op plan", "This isn't your main plan", "2028 Spring")
                .doesNotContain("2027 Fall");
        // Every form sends the plan back, so changes stay in this plan
        assertThat(page).contains("name=\"planId\" value=\"" + coop.getId() + "\"");
    }

    @Test
    void cantOpenAnotherStudentsPlan() throws Exception {
        Plan marcusPlan = otherPlan(marcus, "Marcus's plan");

        mockMvc.perform(get("/student/plans/{id}", marcusPlan.getId()).session(sessionFor(priya)))
               .andExpect(redirectedUrl("/student/plans"))
               .andExpect(flash().attribute("errors", contains("That plan isn't one of yours.")));
    }

    @Test
    void signedOutVisitorCantOpenAPlan() throws Exception {
        mockMvc.perform(get("/student/plans/{id}", 1))
               .andExpect(redirectedUrl("/login"));
    }

    // Each change made on another plan's page goes into that plan and comes back to that page
    @Test
    void changesFromAnotherPlansPageStayInThatPlan() throws Exception {
        planService.addTerm(priya, 2027, "FALL");
        Plan coop = otherPlan(priya, "Co-op plan");
        String coopId = coop.getId().toString();
        String back = "/student/plans/" + coopId;

        MvcResult added = mockMvc.perform(post("/student/plan/terms").session(sessionFor(priya))
                        .param("year", "2028").param("season", "SPRING").param("planId", coopId))
                .andReturn();
        Long spring = planService.termPlans(coop).get(0).term().getId();
        assertThat(added.getResponse().getRedirectedUrl()).isEqualTo(back + "#term-" + spring);

        mockMvc.perform(post("/student/plan/terms/{id}/courses", spring).session(sessionFor(priya))
                        .param("code", "CMPT 225").param("planId", coopId))
               .andExpect(redirectedUrl(back + "#term-" + spring));
        Long course = planService.termPlans(coop).get(0).courses().get(0).getId();
        mockMvc.perform(post("/student/plan/courses/{id}/remove", course).session(sessionFor(priya))
                        .param("planId", coopId))
               .andExpect(redirectedUrl(back + "#term-" + spring));
        mockMvc.perform(post("/student/plan/terms/{id}/remove", spring).session(sessionFor(priya))
                        .param("planId", coopId))
               .andExpect(redirectedUrl(back));

        assertThat(termNames(priya)).containsExactly("2027 Fall");
        assertThat(termNames(coop)).isEmpty();
    }

    // Changing the plan id in the form to Marcus's adds nothing to his plan or hers
    @Test
    void cantAddATermToAnotherStudentsPlan() throws Exception {
        Plan marcusPlan = otherPlan(marcus, "Marcus's plan");

        mockMvc.perform(post("/student/plan/terms").session(sessionFor(priya))
                        .param("year", "2027").param("season", "FALL").param("planId", marcusPlan.getId().toString()))
               .andExpect(flash().attribute("errors", contains("That plan isn't one of yours.")));

        assertThat(termNames(marcusPlan)).isEmpty();
        assertThat(termNames(priya)).isEmpty();
    }

    @Test
    void planIdThatIsntANumberIsRejected() throws Exception {
        mockMvc.perform(post("/student/plan/terms").session(sessionFor(priya))
                        .param("year", "2027").param("season", "FALL").param("planId", "abc"))
               .andExpect(flash().attribute("errors", contains("That plan isn't one of yours.")));

        assertThat(termNames(priya)).isEmpty();
    }

    @Test
    void myPlansHasAnOpenLinkForEachPlan() throws Exception {
        planService.addTerm(priya, 2027, "FALL");
        Plan coop = otherPlan(priya, "Co-op plan");
        Long main = planService.mainPlan(priya).orElseThrow().getId();

        mockMvc.perform(get("/student/plans").session(sessionFor(priya)))
               .andExpect(content().string(containsString("href=\"/student/plans/" + main + "\"")))
               .andExpect(content().string(containsString("href=\"/student/plans/" + coop.getId() + "\"")));
    }

    // -- Co-op and gap terms (#43) --

    @Test
    void addTermOffersStudyCoopAndGap() throws Exception {
        mockMvc.perform(get("/student/plan").session(sessionFor(priya)))
               .andExpect(content().string(containsString("<option value=\"STUDY\">Study term</option>")))
               .andExpect(content().string(containsString("<option value=\"COOP\">Co-op term</option>")))
               .andExpect(content().string(containsString("<option value=\"GAP\">Gap term</option>")));
    }

    @Test
    void addingACoopTermFromTheForm() throws Exception {
        mockMvc.perform(post("/student/plan/terms").session(sessionFor(priya))
                        .param("year", "2028").param("season", "SUMMER").param("kind", "COOP"))
               .andExpect(flash().attribute("message", "Added 2028 Summer to your plan as a co-op term."));

        assertThat(planService.termPlans(priya).get(0).term().getKind()).isEqualTo(TermKind.COOP);
    }

    // A gap term has no Add course box or units. A co-op term keeps Add course, asking for its work term course
    @Test
    void gapTermHasNoAddCourseAndCoopTermAsksForItsCourse() throws Exception {
        planService.addTerm(priya, null, 2028, "SUMMER", "COOP");
        planService.addTerm(priya, null, 2028, "FALL", "GAP");
        Long summer = termId(priya, "2028 Summer");
        Long fall = termId(priya, "2028 Fall");

        String page = mockMvc.perform(get("/student/plan").session(sessionFor(priya)))
                .andReturn().getResponse().getContentAsString();

        assertThat(page).contains("Gap term. No courses are planned for it.")
                .doesNotContain("/student/plan/terms/" + fall + "/courses")
                .contains("/student/plan/terms/" + summer + "/courses")
                .contains("Co-op term. Add its work term")
                .contains("placeholder=\"Co-op course, e.g. CMPT 426\"");
    }

        // -- Courses offered in only one season (#102) --

    // CMPT 276 only ran in Fall, so planning it for a Fall says it's the once-a-year chance
    @Test
    void courseInItsOnlySeasonGetsABadge() throws Exception {
        ranIn("276", 2024, Season.FALL);
        ranIn("276", 2025, Season.FALL);
        planService.addTerm(priya, 2027, "FALL");
        planService.addCourse(priya, termId(priya, "2027 Fall"), "CMPT 276");

        mockMvc.perform(get("/student/plan").session(sessionFor(priya)))
               .andExpect(content().string(containsString("Fall only")))
               .andExpect(content().string(not(containsString("usually runs only"))));
    }

    @Test
    void courseInAnotherSeasonIsWarnedAbout() throws Exception {
        ranIn("276", 2024, Season.FALL);
        ranIn("276", 2025, Season.FALL);
        planService.addTerm(priya, 2027, "SUMMER");
        planService.addCourse(priya, termId(priya, "2027 Summer"), "CMPT 276");

        mockMvc.perform(get("/student/plan").session(sessionFor(priya)))
               .andExpect(content().string(containsString(
                       "CMPT 276 usually runs only in Fall, so it may not be offered in 2027 Summer.")))
               .andExpect(content().string(not(containsString("Fall only"))));
    }

    // 2027 Summer's course data is loaded and has CMPT 276, so the pattern doesn't matter anymore
    @Test
    void courseAlreadyOfferedInThatTermIsntWarnedAbout() throws Exception {
        ranIn("276", 2024, Season.FALL);
        ranIn("276", 2025, Season.FALL);
        planService.addTerm(priya, 2027, "SUMMER");
        ranIn("276", 2027, Season.SUMMER);
        planService.addCourse(priya, termId(priya, "2027 Summer"), "CMPT 276");

        mockMvc.perform(get("/student/plan").session(sessionFor(priya)))
               .andExpect(content().string(containsString("CMPT 276")))
               .andExpect(content().string(not(containsString("usually runs only"))))
               .andExpect(content().string(not(containsString("Fall only"))));
    }

    @Test
    void courseThatRunsInMoreThanOneSeasonIsntFlagged() throws Exception {
        ranIn("225", 2025, Season.SPRING);
        ranIn("225", 2025, Season.FALL);
        planService.addTerm(priya, 2027, "FALL");
        planService.addCourse(priya, termId(priya, "2027 Fall"), "CMPT 225");

        mockMvc.perform(get("/student/plan").session(sessionFor(priya)))
               .andExpect(content().string(containsString("CMPT 225")))
               .andExpect(content().string(not(containsString("Fall only"))))
               .andExpect(content().string(not(containsString("usually runs only"))));
    }
}
