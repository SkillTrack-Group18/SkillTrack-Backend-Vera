package SkillTrack.course;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/**
 * Body of PUT .../lessons/order: every lesson id of the course, in the new order.
 * Example: { "lessonIds": [12, 10, 11] } makes lesson 12 first, 10 second, 11 third.
 */
public record LessonOrderRequest(

        @NotEmpty(message = "lessonIds must contain the course's lesson ids")
        List<@NotNull(message = "lessonIds must not contain null") Long> lessonIds
) {
}
