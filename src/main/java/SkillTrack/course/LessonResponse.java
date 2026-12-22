package SkillTrack.course;

import java.time.Instant;

/** What the API sends back for a lesson. */
public record LessonResponse(
        Long id,
        Long courseId,
        String title,
        String notes,
        Integer sortOrder,
        Integer estimatedMinutes,
        boolean completed,
        Instant completedAt,
        Instant createdAt,
        Instant updatedAt
) {

    static LessonResponse from(Lesson lesson) {
        return new LessonResponse(
                lesson.getId(),
                lesson.getCourse().getId(),   // reading only the id does not load the whole course
                lesson.getTitle(),
                lesson.getNotes(),
                lesson.getSortOrder(),
                lesson.getEstimatedMinutes(),
                lesson.isCompleted(),
                lesson.getCompletedAt(),
                lesson.getCreatedAt(),
                lesson.getUpdatedAt()
        );
    }
}
