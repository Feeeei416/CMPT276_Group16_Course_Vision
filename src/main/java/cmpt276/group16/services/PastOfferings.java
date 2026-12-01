package cmpt276.group16.services;

import java.time.LocalDate;
import java.util.*;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import cmpt276.group16.models.CourseOffering;
import cmpt276.group16.models.CourseOfferingRepository;
import cmpt276.group16.models.Season;
import cmpt276.group16.models.YearAndSeason;

// Which recent terms a course ran in, from the past terms' offerings (#57).
// "Recent" is the 6 terms before this one, about two years, enough to tell a course that runs every term from one
// that runs once a year
@Service 
public class PastOfferings {
    public static final int PAST_TERMS = 6;

    private final CourseOfferingRepository offeringRepository;

    public PastOfferings(CourseOfferingRepository offeringRepository) {
        this.offeringRepository = offeringRepository;
    }

    // The 6 terms before this one, oldest first, for example 2024 Fall to 2026 Summer in November 2026
    public static List<YearAndSeason> recentTerms(LocalDate today) {
        YearAndSeason thisTerm = YearAndSeason.of(today);
        List<YearAndSeason> options = new ArrayList<>();
        for (int i = PAST_TERMS; i > 0; i--) {
            YearAndSeason term = thisTerm.plus(-i);
            options.add(term);
        }
        return options;
    }

    // Which of recentTerms(today) the course was offered in, oldest first
    @Transactional(readOnly = true)
    public List<YearAndSeason> termsOffered(Long courseId, LocalDate today) {
        // Every term the course ran in, in no particular order
        Set<YearAndSeason> ran = new HashSet<>();
        for (CourseOffering offering : offeringRepository.findByCourseIdAndOfferedTrue(courseId)) {
            ran.add(new YearAndSeason(offering.getTerm().getTermYear(), offering.getTerm().getSeason()));
        }

        // Going through recentTerms keeps them oldest first
        List<YearAndSeason> offered = new ArrayList<>();
        for (YearAndSeason term: recentTerms(today)) {
            if (ran.contains(term)) {
                offered.add(term);
            }
        }
        return offered;
    }

    // The season a course is offered in when it ran only in that season: 
    // at least twice in the recent terms,and always in the same season. 
    // Empty when it ran in more than one season, only once, or not at all, 
    // since once isn't enough to call it a pattern
    static Optional<Season> onlySeason(List<YearAndSeason> ran) {
        if (ran.size() < 2) {
            return Optional.empty();
        }
        Set<Season> seasons = new HashSet<>();
        for (YearAndSeason term : ran) {
            seasons.add(term.season());
        }
        if (seasons.size() == 1) {
            Season season = seasons.iterator().next();
            return Optional.of(season);
        }
        return Optional.empty();
    }

    // For each of these courses that's offered in only one season, that season, for example CMPT 383 -> FALL.
    // Courses that aren't are left out. One query for all of them, so a page of courses doesn't query each one
    @Transactional(readOnly = true)
    public Map<Long, Season> onlySeasons(Collection<Long> courseIds, LocalDate today) {
        if (courseIds.isEmpty()) {
            return Map.of();
        }
        return onlySeasonsFrom(offeringRepository.findByCourseIdInAndOfferedTrue(courseIds), today);
    }

    // The same, from offerings already fetched with findByCourseIdInAndOfferedTrue, for a page that needs them for
    // something else too, like My plan.
    // This term only rules a course out: one running now in another season isn't flagged, since this term's data
    // is usually loaded and shows the course doesn't run only in that season anymore
    static Map<Long, Season> onlySeasonsFrom(List<CourseOffering> offerings, LocalDate today) {
        Set<YearAndSeason> recent = new HashSet<>(recentTerms(today));
        Map<Long, List<YearAndSeason>> ran = new HashMap<>();
        Set<Long> runningNow = new HashSet<>();
        YearAndSeason thisTerm = YearAndSeason.of(today);
        for (CourseOffering offering : offerings) {
            YearAndSeason term = new YearAndSeason(offering.getTerm().getTermYear(), offering.getTerm().getSeason());
            if (recent.contains(term)) {
                ran.computeIfAbsent(offering.getCourse().getId(), id -> new ArrayList<>()).add(term);
            }
            if (term.equals(thisTerm)){
                runningNow.add(offering.getCourse().getId());
            }
        }

        Map<Long, Season> result = new HashMap<>();
        for (Map.Entry<Long, List<YearAndSeason>> entry : ran.entrySet()) {
            Long courseId = entry.getKey();
            List<YearAndSeason> courseList = entry.getValue();
            Optional<Season> only = onlySeason(courseList);
            if (only.isPresent()) {
                boolean runsNowInAnotherSeason = runningNow.contains(courseId) && only.get() != thisTerm.season();
                if (!runsNowInAnotherSeason) {
                    result.put(courseId, only.get());
                }
            }
        }
        return result;
    }

    // The courses that run only in this season, for a page about one term like Eligible courses, where a badge
    // means "once a year, so the next chance after this is a year later". 
    // A course whose only season is another one is left out too:
    // it's on a page for this season, so it doesn't run only then anymore
    public Set<Long> onlyIn(Season season, Collection<Long> courseIds, LocalDate today) {
        Set<Long> courseId = new HashSet<>();
        for (Map.Entry<Long, Season> entry : onlySeasons(courseIds, today).entrySet()) {
            if (entry.getValue() == season) {
                courseId.add(entry.getKey());
            }
        }
        return courseId;
    }
}
