package SkillTrack.notification;

import java.time.Instant;

/**
 * What OTHER CODE (reminder job, goals, projects, streak modules) passes to
 * NotificationService.createIfAbsent(...) to create a notification.
 * Not an API request: users never create notifications themselves.
 *
 * @param userId      who receives it (required)
 * @param type        required
 * @param title       required, max 150 characters
 * @param message     required, max 500 characters
 * @param relatedType optional; must be given together with relatedId
 * @param relatedId   optional; must be given together with relatedType
 * @param dedupeKey   optional, max 120 characters. Same user + same key = created only once.
 *                    Agreed format, e.g. "GOAL_DEADLINE:12:2027-01-31" or "MILESTONE:COURSE:5:100"
 * @param notifyAt    optional; when it becomes visible. null = now
 */
public record NewNotification(
        Long userId,
        NotificationType type,
        String title,
        String message,
        RelatedType relatedType,
        Long relatedId,
        String dedupeKey,
        Instant notifyAt
) {
}
