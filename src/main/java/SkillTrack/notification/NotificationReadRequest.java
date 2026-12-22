package SkillTrack.notification;

import jakarta.validation.constraints.NotNull;

/** Body of PATCH /api/notifications/{id}, e.g. { "read": true } */
public record NotificationReadRequest(

        @NotNull(message = "read is required (true or false)")
        Boolean read
) {
}
