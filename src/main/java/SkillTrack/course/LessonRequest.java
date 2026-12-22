package SkillTrack.course;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * What the client sends to create or update a lesson.
 *
 * No sortOrder: new lessons always go to the end (the database trigger decides the number),
 * and positions are changed only through the reorder endpoint.
 * No completed: completion has its own endpoint (PATCH .../completion).
 */
public record LessonRequest(

        @NotBlank(message = "title is required")
        @Size(max = 150, message = "title must be at most 150 characters")
        String title,

        String notes,

        // Database: estimated_minutes IS NULL OR estimated_minutes > 0
        @Positive(message = "estimatedMinutes must be greater than 0")
        Integer estimatedMinutes
) {
}
