package cmpt276.group16.services;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;

import org.junit.jupiter.api.Test;

import cmpt276.group16.models.Course;
import cmpt276.group16.models.CourseOfferingRepository;
import cmpt276.group16.models.PlanTerm;
import cmpt276.group16.models.PlannedCourse;
import cmpt276.group16.models.Season;
import cmpt276.group16.models.Term;
import cmpt276.group16.services.PlanService.TermPlan;

// The rest of PlanSeasons reads saved offerings and plans, so PlanControllerTest covers it on the My plan page
class PlanSeasonsTest {
    
    // In 2026 Fall, so the recent terms are 2024 Fall to 2026 Summer
    private static final Clock NOV_9_2026 =
            Clock.fixed(Instant.parse("2026-11-09T20:00:00Z"), ZoneId.of("America/Vancouver"));

    @Test 
    void warningNamesTheCourseItsSeasonAndTheTerm() {
        assertThat(PlanSeasons.warning("CMPT 383", Season.FALL, "2027 Summer"))
                .isEqualTo("CMPT 383 usually runs only in Fall, so it may not be offered in 2027 Summer.");
    }

    // The same course planned in two terms is still one query, shared by the flags and the "offered then" check
    @Test
    void myPlanLooksUpOfferingsOnce() {
        CourseOfferingRepository repository = mock(CourseOfferingRepository.class);
        Course course = new Course("CMPT", "383", "Comparative Programming Languages", new BigDecimal("3.00"),
                null, null, null);
        PlanTerm fall = new PlanTerm(null, new Term(2027, Season.FALL));
        PlanTerm summer = new PlanTerm(null, new Term(2027, Season.SUMMER));
        List<TermPlan> termPlans = List.of(
                new TermPlan(summer, List.of(new PlannedCourse(summer, course))),
                new TermPlan(fall, List.of(new PlannedCourse(fall, course))));

        new PlanSeasons(repository, NOV_9_2026).flagsFor(termPlans);

        verify(repository, times(1)).findByCourseIdInAndOfferedTrue(anyCollection());
        verifyNoMoreInteractions(repository);
    }
}
