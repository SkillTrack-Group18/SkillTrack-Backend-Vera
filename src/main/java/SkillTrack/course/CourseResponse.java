package SkillTrack.course;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * What the API sends back for a course: its fields plus progress
 * calculated by the database view v_course_progress.
 */
public record CourseResponse(
        Long id,
        Long goalId,
        String title,
        String description,
        String provider,
        String courseUrl,
        CourseStatus status,
        LocalDate startDate,
        LocalDate targetEndDate,
        int totalLessons,
        int completedLessons,
        BigDecimal completionPercent,
        boolean completed,
        long studySeconds,
        Instant createdAt,
        Instant updatedAt
) {

    /** Builds the response from the entity and its progress row (null = no progress row yet). */
    static CourseResponse from(Course course, CourseProgress progress) {
        return new CourseResponse(
                course.getId(),
                course.getGoalId(),
                course.getTitle(),
                course.getDescription(),
                course.getProvider(),
                course.getCourseUrl(),
                course.getStatus(),
                course.getStartDate(),
                course.getTargetEndDate(),
                progress == null ? 0 : progress.getTotalLessons(),
                progress == null ? 0 : progress.getCompletedLessons(),
                progress == null ? BigDecimal.ZERO : progress.getCompletionPercent(),
                progress != null && Boolean.TRUE.equals(progress.getCompleted()),
                progress == null ? 0L : progress.getStudySeconds(),
                course.getCreatedAt(),
                course.getUpdatedAt()
        );
    }
}
