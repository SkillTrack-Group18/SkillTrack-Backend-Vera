package SkillTrack.course;

import jakarta.validation.constraints.NotNull;

/** Body of PATCH .../lessons/{lessonId}/completion, e.g. { "completed": true } */
public record LessonCompletionRequest(

        @NotNull(message = "completed is required (true or false)")
        Boolean completed
) {
}
