package SkillTrack.course;

import java.math.BigDecimal;

/**
 * Progress of one course, read from the database VIEW v_course_progress
 * (migration V20261124_1035__create_progress_views.sql).
 *
 * This is a PROJECTION (just the values from a query), not an entity.
 * Why: Hibernate caches entities for the whole transaction, so a progress entity
 * read before lessons changed would be handed back stale. Projections are never
 * cached, so every read gets the current numbers from PostgreSQL.
 *
 * Spring Data fills these getters from the query's column aliases
 * (see CourseRepository.PROGRESS_COLUMNS).
 */
public interface CourseProgress {

    Long getCourseId();

    Integer getTotalLessons();

    Integer getCompletedLessons();

    /** Rounded to 2 decimals by the view, e.g. 33.33 */
    BigDecimal getCompletionPercent();

    /** True only when the course has lessons and all are completed. */
    Boolean getCompleted();

    /** Total time of finished study sessions linked to this course. */
    Long getStudySeconds();
}
