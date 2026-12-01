package cmpt276.group16.graduation;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import cmpt276.group16.models.Designation;
import cmpt276.group16.models.GraduationRequirement;
import cmpt276.group16.models.RequirementCourse;
import cmpt276.group16.services.UnitText;

// A saved requirement in plain words, for the IT manager's requirements page, so the rules can be read
// without the JSON. For example "12 units from CMPT 400 and above, not CMPT 415"
public final class RequirementSummary {

    private RequirementSummary() {}

    // The kind, the way the page labels it
    public static String kindName(GraduationRequirement requirement) {
        return switch (requirement.getKind()) {
            case COURSE -> "Course";
            case CHOOSE -> "Choose";
            case UNITS_FROM -> "Units from";
            case AREAS -> "Areas";
            case DESIGNATION -> "WQB";
            case TOTAL_UNITS -> "Total units";
            case NOTE -> "Note";
        };
    }

    // The rule as a sentence
    public static String describe(GraduationRequirement requirement, List<RequirementCourse> courses) {
        return switch (requirement.getKind()) {
            case COURSE -> {
                List<String> listed = codes(courses, RequirementCourse.Use.LISTED);
                yield listed.isEmpty() ? "A required course" : "Complete " + String.join(" or ", listed);
            }
            case CHOOSE -> "Take " + count(requirement) + " of " + list(codes(courses, RequirementCourse.Use.LISTED));
            case UNITS_FROM -> unitsFrom(requirement, courses);
            case AREAS -> areas(requirement, courses);
            case DESIGNATION -> designation(requirement);
            case TOTAL_UNITS -> requirement.getMinNumber() == null
                    ? UnitText.units(requirement.getUnits()) + " in total"
                    : UnitText.units(requirement.getUnits()) + " of courses numbered "
                            + requirement.getMinNumber() + " and above";
            case NOTE -> requirement.getText() == null ? "" : requirement.getText();
        };
    }

    // Small notes under the sentence: the minimum grade, and whether a course can count elsewhere too
    public static List<String> notes(GraduationRequirement requirement) {
        List<String> notes = new ArrayList<>();
        if (requirement.getMinGrade() != null) {
            notes.add(requirement.getMinGrade() + " or better");
        }
        if (requirement.isExclusive()) {
            notes.add("A course used here can't count toward another requirement like this one");
        }
        return notes;
    }

    // For example "12 units from CMPT 400 and above or MACM 401, not CMPT 415, at most 1 course below 400"
    private static String unitsFrom(GraduationRequirement requirement, List<RequirementCourse> courses) {
        List<String> from = new ArrayList<>();
        if (requirement.getSubject() != null) {
            from.add(requirement.getSubject() + " " + requirement.getMinNumber() + " and above");
        }
        from.addAll(codes(courses, RequirementCourse.Use.LISTED));
        StringBuilder text = new StringBuilder(UnitText.units(requirement.getUnits()));
        if (!from.isEmpty()) {
            text.append(" from ").append(list(from));
        }
        List<String> excluded = codes(courses, RequirementCourse.Use.EXCLUDED);
        if (!excluded.isEmpty()) {
            text.append(", not ").append(String.join(", ", excluded));
        }
        if (requirement.getMaxCoursesBelow() != null) {
            int below = requirement.getMaxCoursesBelow();
            text.append(", at most ").append(below).append(below == 1 ? " course" : " courses")
                    .append(" below ").append(requirement.getBelowNumber());
        }
        return text.toString();
    }

    // For example "3 courses from different areas: Systems (CMPT 300 or CMPT 303); Theory (CMPT 307). Must
    // include CMPT 307"
    private static String areas(GraduationRequirement requirement, List<RequirementCourse> courses) {
        Map<String, List<String>> byArea = new LinkedHashMap<>();
        for (RequirementCourse course : courses) {
            byArea.computeIfAbsent(course.getArea(), area -> new ArrayList<>()).add(course.getCode());
        }
        String areas = byArea.entrySet().stream()
                .map(area -> area.getKey() + " (" + String.join(", ", area.getValue()) + ")")
                .collect(Collectors.joining("; "));
        StringBuilder text = new StringBuilder(count(requirement) + " courses, each from a different area");
        if (!areas.isEmpty()) {
            text.append(": ").append(areas);
        }
        List<String> required = codes(courses, RequirementCourse.Use.REQUIRED);
        if (!required.isEmpty()) {
            text.append(". Must include ").append(String.join(", ", required));
        }
        return text.toString();
    }

    // For example "6 units of W courses" or "6 units of B-Sci courses, outside CMPT"
    private static String designation(GraduationRequirement requirement) {
        String designations = requirement.getDesignations().stream().sorted().map(RequirementSummary::designationName)
                .collect(Collectors.joining(" or "));
        String text = UnitText.units(requirement.getUnits()) + " of " + designations + " courses";
        return requirement.getOutsideSubject() == null ? text : text + ", outside " + requirement.getOutsideSubject();
    }

    private static String designationName(Designation designation) {
        return switch (designation) {
            case W -> "W";
            case Q -> "Q";
            case B_SCI -> "B-Sci";
            case B_SOC -> "B-Soc";
            case B_HUM -> "B-Hum";
        };
    }

    private static int count(GraduationRequirement requirement) {
        return requirement.getCourseCount() == null ? 1 : requirement.getCourseCount();
    }

    private static List<String> codes(List<RequirementCourse> courses, RequirementCourse.Use use) {
        return courses.stream().filter(course -> course.getUse() == use).map(RequirementCourse::getCode).toList();
    }

    // "A", "A or B", "A, B or C"
    private static String list(List<String> items) {
        if (items.size() <= 1) {
            return String.join("", items);
        }
        return String.join(", ", items.subList(0, items.size() - 1)) + " or " + items.get(items.size() - 1);
    }
}
