package cmpt276.group16.services;

import java.time.Clock;
import java.time.LocalDate;
import java.util.*;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import cmpt276.group16.models.*;
import cmpt276.group16.services.PlanService.TermPlan;

// My plan: which planned courses run only once a year. One planned in its season gets a badge, and one
// planned in another season gets a warning, since it may not run then. A term whose course data is already loaded
// and has the course isn't warned about: what's actually offered beats the pattern
@Service
public class PlanSeasons {
    // badges: PlannedCourse id -> the one season the course runs in, for courses planned in that season.
    // warnings: PlannedCourse id -> a sentence, for courses planned in another season.
    // Keyed by PlannedCourse id like PlanPrerequisites.missingFor, so the page looks both up the same way
    public record Flags(Map<Long, Season> badges, Map<Long, String> warnings) {
    }

    private final PastOfferings pastOfferings;
    private final CourseOfferingRepository offeringRepository;
    private final Clock clock;

    public PlanSeasons(PastOfferings pastOfferings, CourseOfferingRepository offeringRepository, Clock clock) {
        this.pastOfferings = pastOfferings;
        this.offeringRepository = offeringRepository;
        this.clock = clock;
    }

    // termPlans as PlanService.termPlans returns them
    @Transactional(readOnly = true)
    public Flags flagsFor(List<TermPlan> termPlans) {
        List<Long> ids = new ArrayList<>();
        for (TermPlan plan : termPlans) {
            for (PlannedCourse planned : plan.courses()) {
                Long id = planned.getCourse().getId();
                ids.add(id);
            }
        }
        if (ids.isEmpty()) {
            return new Flags(Map.of(), Map.of());
        }

        Map<Long, Season> onlySeasons = pastOfferings.onlySeasons(ids, LocalDate.now(clock));
        Map<Long, Set<YearAndSeason>> offered = new HashMap<>(); 
        for (CourseOffering offering : offeringRepository.findByCourseIdInAndOfferedTrue(ids)){
            YearAndSeason term = new YearAndSeason(offering.getTerm().getTermYear(), offering.getTerm().getSeason());
            offered.computeIfAbsent(offering.getCourse().getId(), id -> new HashSet<>()).add(term);
        }

        Map<Long, Season> badges = new HashMap<>();
        Map<Long, String> warnings = new HashMap<>();
        for (TermPlan plan : termPlans) {
            for (PlannedCourse planned : plan.courses()) {
                Season only = onlySeasons.get(planned.getCourse().getId());
                if (only == null) {
                    continue;
                }
                
                YearAndSeason term = new YearAndSeason(plan.term().getTerm().getTermYear(), plan.term().getTerm().getSeason());
                if (only == term.season()) {
                    badges.put(planned.getId(), only);
                } else {
                    Set<YearAndSeason> runsIn = offered.getOrDefault(planned.getCourse().getId(), Set.of());
                    if (!runsIn.contains(term)) {
                        warnings.put(planned.getId(), warning(planned.getCode(), only, plan.term().getName()));
                    }
                }
            }
        }
        return new Flags(badges, warnings);
    }

    // For example "CMPT 383 usually runs only in Fall, so it may not be offered in 2027 Summer."
    static String warning(String code, Season onlySeason, String termName) {
        return code + " usually runs only in " + onlySeason.getShowName() + ", so it may not be offered in " 
            + termName + ".";
    }
}
