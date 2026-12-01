package cmpt276.group16.services;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.AdditionalAnswers.delegatesTo;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;

import cmpt276.group16.models.Course;
import cmpt276.group16.models.CourseOffering;
import cmpt276.group16.models.CourseOfferingRepository;
import cmpt276.group16.models.CourseRepository;
import cmpt276.group16.models.Season;
import cmpt276.group16.models.Term;
import cmpt276.group16.models.TermRepository;
import cmpt276.group16.models.YearAndSeason;

// Uses the test database (H2) for termsOffered, since it reads saved offerings
@DataJpaTest 
class PastOfferingsTest {
    // In 2026 Fall, so the recent terms are 2024 Fall to 2026 Summer
    private static final LocalDate TODAY = LocalDate.of(2026, 11, 26);

    @Autowired
    private CourseOfferingRepository offeringRepository;

    @Autowired
    private CourseRepository courseRepository;

    @Autowired
    private TermRepository termRepository;

    private PastOfferings pastOfferings;

    @BeforeEach 
    void setUp() {
        pastOfferings = new PastOfferings(offeringRepository);
    }

    private Course saveCourse(String number) {
        return courseRepository.save(new Course("CMPT", number, "Test course", new BigDecimal("3"), null, null, null));
    }

    // Saves the term the first time it's needed, so two courses can share it
    private Term term(int year, Season season) {
        return termRepository.findByTermYearAndSeason(year, season)
                .orElseGet(() -> termRepository.save(new Term(year, season)));
    }

    private void saveOffering(Course course, int year, Season season, boolean offered) {
        offeringRepository.save(new CourseOffering(course, term(year, season), offered));
    }

    // -- recentTerms --

    // The 6 terms before this one, going back across years
    @Test
    void recentTermsAreTheSixBeforeThisOne() {
        assertThat(PastOfferings.recentTerms(TODAY)).containsExactly(
                new YearAndSeason(2024, Season.FALL), new YearAndSeason(2025, Season.SPRING), 
                new YearAndSeason(2025, Season.SUMMER), new YearAndSeason(2025, Season.FALL), 
                new YearAndSeason(2026, Season.SPRING), new YearAndSeason(2026, Season.SUMMER));
    }

    // On the first day of a term, that term is this term, so it isn't in the list yet
    @Test
    void recentTermsOnTheFirstDayOfATerm() {
        LocalDate date = LocalDate.of(2027, 1, 1);
        assertThat(PastOfferings.recentTerms(date)).containsExactly(
                new YearAndSeason(2025, Season.SPRING), new YearAndSeason(2025, Season.SUMMER), 
                new YearAndSeason(2025, Season.FALL), new YearAndSeason(2026, Season.SPRING), 
                new YearAndSeason(2026, Season.SUMMER), new YearAndSeason(2026, Season.FALL));

    }

    // -- termsOffered --

    // Only terms the course ran in that are among the recent terms count
    @Test
    void onlyRecentTermsItRanInCount() {
        Course course = saveCourse("225");
        saveOffering(course, 2023, Season.FALL, true);
        saveOffering(course, 2025, Season.FALL, true);
        saveOffering(course, 2026, Season.SPRING, false);
        saveOffering(course, 2026, Season.FALL, true);
        saveOffering(course, 2027, Season.SPRING, true);
       
        assertThat(pastOfferings.termsOffered(course.getId(), TODAY)).containsExactly(
                new YearAndSeason(2025,  Season.FALL));
    }

    // The result goes oldest first, whatever order the offerings were saved in
    @Test
    void termsComeOldestFirst() {
        Course course = saveCourse("225");
        saveOffering(course, 2026, Season.SUMMER, true);
        saveOffering(course, 2025, Season.SPRING, true);
        saveOffering(course, 2025, Season.FALL, true);

        assertThat(pastOfferings.termsOffered(course.getId(), TODAY)).containsExactly(
                new YearAndSeason(2025, Season.SPRING),
                new YearAndSeason(2025, Season.FALL),
                new YearAndSeason(2026, Season.SUMMER));
    }

    // Another course's offerings don't count
    @Test
    void onlyThisCoursesOfferingsCount() {
        Course course = saveCourse("225");
        Course other = saveCourse("276");
        saveOffering(course, 2025, Season.FALL, true);
        saveOffering(other, 2026, Season.SPRING, true);

        assertThat(pastOfferings.termsOffered(course.getId(), TODAY)).containsExactly(
                new YearAndSeason(2025,  Season.FALL));
    }

    @Test
    void courseWithNoOfferingsWasOfferedInNone() {
        Course course = saveCourse("225");

        assertThat(pastOfferings.termsOffered(course.getId(), TODAY)).isEmpty();
    }

    // -- Offered in only one season (#102) --

    private static List<YearAndSeason> terms(YearAndSeason... terms) {
        return List.of(terms);
    }

    // Ran every Fall it's been offered, so it's a Fall course
    @Test
    void twoFallsIsAFallCourse() {
        assertThat(PastOfferings.onlySeason(terms(
                new YearAndSeason(2024, Season.FALL), new YearAndSeason(2025, Season.FALL))))
                .contains(Season.FALL);
    }

    @Test
    void threeSummersIsASummerCourse() {
        assertThat(PastOfferings.onlySeason(terms(
                new YearAndSeason(2024, Season.SUMMER), new YearAndSeason(2025, Season.SUMMER),
                new YearAndSeason(2026, Season.SUMMER))))
                .contains(Season.SUMMER);
    }

    @Test
    void twoSeasonsIsntFlagged() {
        assertThat(PastOfferings.onlySeason(terms(
                new YearAndSeason(2025, Season.SPRING), new YearAndSeason(2025, Season.FALL))))
                .isEmpty();
    }

    // Once isn't enough to tell it only runs then
    @Test
    void ranOnceIsntFlagged() {
        assertThat(PastOfferings.onlySeason(terms(new YearAndSeason(2025, Season.FALL)))).isEmpty();
    }

    // No past offerings, for example before past terms are imported
    @Test
    void neverRanIsntFlagged() {
        assertThat(PastOfferings.onlySeason(List.of())).isEmpty();
    }

    // Only the courses offered in one season come back, each with that season
    @Test
    void onlySeasonsFlagsOnlyCoursesThatRanInOneSeason() {
        Course fallOnly = saveCourse("383");
        saveOffering(fallOnly, 2024, Season.FALL, true);
        saveOffering(fallOnly, 2025, Season.FALL, true);
        Course twoSeasons = saveCourse("225");
        saveOffering(twoSeasons, 2025, Season.SPRING, true);
        saveOffering(twoSeasons, 2025, Season.FALL, true);
        Course once = saveCourse("419");
        saveOffering(once, 2025, Season.FALL, true);
        Course never = saveCourse("999");

        Map<Long, Season> seasons = pastOfferings.onlySeasons(
                List.of(fallOnly.getId(), twoSeasons.getId(), once.getId(), never.getId()), TODAY);

        assertThat(seasons).containsExactly(Map.entry(fallOnly.getId(), Season.FALL));
    }

    // Too long ago, this term, a future term, or a term it wasn't offered in don't count
    @Test
    void onlySeasonsCountsOnlyRecentTermsItRanIn() {
        // Two Falls, but 2023 Fall is before the recent terms, so only one counts
        Course oldFall = saveCourse("383");
        saveOffering(oldFall, 2023, Season.FALL, true);
        saveOffering(oldFall, 2025, Season.FALL, true);
        // Still a Fall course: this term (2026 Fall), a future Spring and a Spring it wasn't offered in are left out
        Course fallCourse = saveCourse("307");
        saveOffering(fallCourse, 2024, Season.FALL, true);
        saveOffering(fallCourse, 2025, Season.FALL, true);
        saveOffering(fallCourse, 2026, Season.FALL, true);
        saveOffering(fallCourse, 2027, Season.SPRING, true);
        saveOffering(fallCourse, 2026, Season.SPRING, false);

        Map<Long, Season> seasons = pastOfferings.onlySeasons(List.of(oldFall.getId(), fallCourse.getId()), TODAY);

        assertThat(seasons).containsExactly(Map.entry(fallCourse.getId(), Season.FALL));
    }

    // No courses means no query at all
    @Test
    void noCoursesGivesNoSeasonsWithoutAQuery() {
        CourseOfferingRepository repository = mock(CourseOfferingRepository.class);

        assertThat(new PastOfferings(repository).onlySeasons(List.of(), TODAY)).isEmpty();
        verifyNoInteractions(repository);
    }

    // However many courses there are, it's one query
    @Test
    void onlySeasonsUsesOneQueryForAllTheCourses() {
        Course first = saveCourse("383");
        saveOffering(first, 2024, Season.FALL, true);
        saveOffering(first, 2025, Season.FALL, true);
        Course second = saveCourse("307");
        saveOffering(second, 2025, Season.SPRING, true);
        // Passes every call on to the real repository, and keeps count of them
        CourseOfferingRepository counting = mock(CourseOfferingRepository.class, delegatesTo(offeringRepository));

        Map<Long, Season> seasons = new PastOfferings(counting).onlySeasons(
                List.of(first.getId(), second.getId()), TODAY);

        assertThat(seasons).containsOnlyKeys(first.getId());
        verify(counting, times(1)).findByCourseIdInAndOfferedTrue(anyCollection());
        verifyNoMoreInteractions(counting);
    }

    // -- Only in one season, for a page about one term --

    // Eligible courses marks a course only when its one season is next term's
    @Test
    void onlyInKeepsCoursesThatRunOnlyInThatSeason() {
        Course springOnly = saveCourse("383");
        saveOffering(springOnly, 2025, Season.SPRING, true);
        saveOffering(springOnly, 2026, Season.SPRING, true);
        Course fallOnly = saveCourse("307");
        saveOffering(fallOnly, 2024, Season.FALL, true);
        saveOffering(fallOnly, 2025, Season.FALL, true);
        Course twoSeasons = saveCourse("225");
        saveOffering(twoSeasons, 2025, Season.SPRING, true);
        saveOffering(twoSeasons, 2025, Season.FALL, true);

        assertThat(pastOfferings.onlyIn(Season.SPRING,
                List.of(springOnly.getId(), fallOnly.getId(), twoSeasons.getId()), TODAY))
                .containsExactly(springOnly.getId());
    }

    @Test
    void onlyInWithNoCoursesIsEmpty() {
        assertThat(pastOfferings.onlyIn(Season.SPRING, List.of(), TODAY)).isEmpty();
    }

    // A course that ran in Spring twice but is running now in 2026 Fall doesn't run only in Spring anymore
    @Test
    void courseRunningThisTermInAnotherSeasonIsntFlagged() {
        Course course = saveCourse("383");
        saveOffering(course, 2025, Season.SPRING, true);
        saveOffering(course, 2026, Season.SPRING, true);
        saveOffering(course, 2026, Season.FALL, true);

        assertThat(pastOfferings.onlySeasons(List.of(course.getId()), TODAY)).isEmpty();
    }

    // Listed this term but not offered doesn't rule it out
    @Test
    void courseNotOfferedThisTermIsStillFlagged() {
        Course course = saveCourse("383");
        saveOffering(course, 2025, Season.SPRING, true);
        saveOffering(course, 2026, Season.SPRING, true);
        saveOffering(course, 2026, Season.FALL, false);

        assertThat(pastOfferings.onlySeasons(List.of(course.getId()), TODAY))
                .containsExactly(Map.entry(course.getId(), Season.SPRING));
    }
}
