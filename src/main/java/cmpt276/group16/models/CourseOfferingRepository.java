package cmpt276.group16.models;

import java.util.*;

import org.springframework.data.jpa.repository.JpaRepository;

public interface CourseOfferingRepository extends JpaRepository<CourseOffering, Long> {

    // True if this course already has an offering row for this term
    boolean existsByCourseIdAndTermId(Long courseId, Long termId);

    // Used when re-fetching, to update the existing row instead of adding a duplicate
    Optional<CourseOffering> findByCourseIdAndTermId(Long courseId, Long termId);

    // Every offering in one term, sorted by course code, for example to list what runs in 2025 Spring
    List<CourseOffering> findByTermIdOrderByCourseSubjectAscCourseNumberAsc(Long termId);

    // One course's offering in a term, for example CMPT 225 in 2027 Spring
    Optional<CourseOffering> findByTermIdAndCourseSubjectAndCourseNumber(Long termId, String subject, String number);

    // Every term this course ran in, for working out which recent terms it was offered in
    List<CourseOffering> findByCourseIdAndOfferedTrue(Long courseId);

    // Every term these courses ran in, in one query, for pages that show many courses at once
    List<CourseOffering> findByCourseIdInAndOfferedTrue(Collection<Long> courseId);
}