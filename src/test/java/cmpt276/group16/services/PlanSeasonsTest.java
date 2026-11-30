package cmpt276.group16.services;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import cmpt276.group16.models.Season;

// The rest of PlanSeasons reads saved offerings and plans, so PlanControllerTest covers it on the My plan page
class PlanSeasonsTest {
    
    @Test 
    void warningNamesTheCourseItsSeasonAndTheTerm() {
        assertThat(PlanSeasons.warning("CMPT 383", Season.FALL, "2027 Summer"))
                .isEqualTo("CMPT 383 usually runs only in Fall, so it may not be offered in 2027 Summer.");
    }
}
