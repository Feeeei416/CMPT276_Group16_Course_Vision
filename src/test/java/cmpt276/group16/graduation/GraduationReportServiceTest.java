package cmpt276.group16.graduation;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.api.Test;

import cmpt276.group16.models.TranscriptCourse;

// #100: which attempt counts when a course was taken more than once. Only attempts that earned credit are passed in,
// the same as coursesOf does. GraduationReportControllerTest covers the rest of the report with the real database
class GraduationReportServiceTest {

    // The student isn't needed to choose an attempt, so it's left null
    private static TranscriptCourse took(String term, String grade) {
        return new TranscriptCourse(null, term, "CMPT", "225", "Title", new BigDecimal("3.00"), grade);
    }

    private static TranscriptCourse best(TranscriptCourse... attempts) {
        return GraduationReportService.best(List.of(attempts)).orElseThrow();
    }

    @Test
    void higherGradeCountsEvenWhenItWasEarlier() {
        TranscriptCourse b = took("2024 Fall", "B");

        assertThat(best(b, took("2025 Spring", "D"))).isSameAs(b);
    }

    @Test
    void sameGradeCountsTheMostRecentAttempt() {
        TranscriptCourse later = took("2025 Spring", "B");

        assertThat(best(took("2024 Fall", "B"), later)).isSameAs(later);
        assertThat(best(later, took("2024 Fall", "B"))).isSameAs(later);
    }

    // Transfer credit and a pass meet any minimum grade, and a D might not
    @Test
    void transferCreditOrAPassCountsOverALaterD() {
        TranscriptCourse transfer = took("2023 Fall", "TR");
        TranscriptCourse pass = took("2024 Fall", "P");

        assertThat(best(transfer, took("2025 Spring", "D"))).isSameAs(transfer);
        assertThat(best(pass, took("2025 Spring", "D"))).isSameAs(pass);
    }

    // A real grade of C- or better counts over a grade without a letter
    @Test
    void letterGradeOfCMinusOrBetterCountsOverAPass() {
        TranscriptCourse cMinus = took("2025 Spring", "C-");

        assertThat(best(took("2024 Fall", "P"), cMinus)).isSameAs(cMinus);
        assertThat(best(cMinus, took("2025 Fall", "TR"))).isSameAs(cMinus);
    }

    // P, CR, CC, AE and transfer credit can't be compared with each other, so the most recent counts
    @Test
    void gradesWithoutALetterCountTheMostRecent() {
        TranscriptCourse later = took("2025 Spring", "CR");

        assertThat(best(took("2024 Fall", "P"), later)).isSameAs(later);
    }
}
