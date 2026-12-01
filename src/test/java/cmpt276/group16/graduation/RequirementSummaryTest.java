package cmpt276.group16.graduation;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.EnumSet;
import java.util.List;

import org.junit.jupiter.api.Test;

import cmpt276.group16.models.Designation;
import cmpt276.group16.models.GraduationRequirement;
import cmpt276.group16.models.Program;
import cmpt276.group16.models.RequirementCourse;
import cmpt276.group16.models.RequirementCourse.Use;
import cmpt276.group16.models.RequirementKind;
import cmpt276.group16.models.RequirementSet;

// The IT manager's requirements page shows each rule in words instead of its JSON
class RequirementSummaryTest {

    private final RequirementSet set = new RequirementSet(Program.COMPUTING_SCIENCE, 2024, null);

    private GraduationRequirement rule(RequirementKind kind) {
        return new GraduationRequirement(set, 0, "Required courses", kind);
    }

    private RequirementCourse course(GraduationRequirement requirement, String code, Use use) {
        String[] parts = code.split(" ");
        return new RequirementCourse(requirement, parts[0], parts[1], use);
    }

    @Test
    void oneCourse() {
        GraduationRequirement r = rule(RequirementKind.COURSE);
        assertThat(RequirementSummary.describe(r, List.of(course(r, "CMPT 225", Use.LISTED))))
                .isEqualTo("Complete CMPT 225");
        assertThat(RequirementSummary.kindName(r)).isEqualTo("Course");
    }

    @Test
    void choiceListsTheCoursesWithOrBeforeTheLast() {
        GraduationRequirement r = rule(RequirementKind.CHOOSE);
        r.setCourseCount(1);
        assertThat(RequirementSummary.describe(r, List.of(course(r, "MATH 150", Use.LISTED),
                course(r, "MATH 151", Use.LISTED), course(r, "MATH 154", Use.LISTED))))
                .isEqualTo("Take 1 of MATH 150, MATH 151 or MATH 154");
    }

    @Test
    void unitsFromARangeWithExclusionsAndALimitBelow() {
        GraduationRequirement r = rule(RequirementKind.UNITS_FROM);
        r.setUnits(new BigDecimal("15.00"));
        r.setSubject("CMPT");
        r.setMinNumber(300);
        r.setLimitBelow(1, 400);
        assertThat(RequirementSummary.describe(r, List.of(course(r, "MACM 401", Use.LISTED),
                course(r, "CMPT 415", Use.EXCLUDED))))
                .isEqualTo("15 units from CMPT 300 and above or MACM 401, not CMPT 415, at most 1 course below 400");
    }

    @Test
    void areasListEachAreaAndTheRequiredCourse() {
        GraduationRequirement r = rule(RequirementKind.AREAS);
        r.setCourseCount(3);
        RequirementCourse systems = course(r, "CMPT 300", Use.LISTED);
        systems.setArea("Systems");
        RequirementCourse theory = course(r, "CMPT 307", Use.REQUIRED);
        theory.setArea("Theory");
        assertThat(RequirementSummary.describe(r, List.of(systems, theory)))
                .isEqualTo("3 courses, each from a different area: Systems (CMPT 300); Theory (CMPT 307). "
                        + "Must include CMPT 307");
    }

    @Test
    void designationWithAMinimumGradeAndOutsideTheMajor() {
        GraduationRequirement r = rule(RequirementKind.DESIGNATION);
        r.setUnits(new BigDecimal("6"));
        r.setDesignations(EnumSet.of(Designation.B_HUM, Designation.B_SOC));
        r.setOutsideSubject("CMPT");
        r.setMinGrade("C-");
        assertThat(RequirementSummary.describe(r, List.of())).isEqualTo("6 units of B-Soc or B-Hum courses, outside CMPT");
        assertThat(RequirementSummary.notes(r)).containsExactly("C- or better");
        assertThat(RequirementSummary.kindName(r)).isEqualTo("WQB");
    }

    @Test
    void totalUnitsOverallAndUpperDivision() {
        GraduationRequirement total = rule(RequirementKind.TOTAL_UNITS);
        total.setUnits(new BigDecimal("120"));
        assertThat(RequirementSummary.describe(total, List.of())).isEqualTo("120 units in total");

        GraduationRequirement upper = rule(RequirementKind.TOTAL_UNITS);
        upper.setUnits(new BigDecimal("45"));
        upper.setMinNumber(300);
        assertThat(RequirementSummary.describe(upper, List.of())).isEqualTo("45 units of courses numbered 300 and above");
    }

    @Test
    void noteIsItsText() {
        GraduationRequirement r = rule(RequirementKind.NOTE);
        r.setText("A CGPA of at least 2.00.");
        assertThat(RequirementSummary.describe(r, List.of())).isEqualTo("A CGPA of at least 2.00.");
    }

    @Test
    void exclusiveRuleSaysSo() {
        GraduationRequirement r = rule(RequirementKind.UNITS_FROM);
        r.setExclusive(true);
        assertThat(RequirementSummary.notes(r))
                .containsExactly("A course used here can't count toward another requirement like this one");
    }
}
