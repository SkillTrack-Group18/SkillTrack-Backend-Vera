package SkillTrack.notification;

import java.time.Instant;

/** What the API sends back for a notification. (dedupeKey is internal and not exposed.) */
public record NotificationResponse(
        Long id,
        NotificationType type,
        String title,
        String message,
        RelatedType relatedType,
        Long relatedId,
        boolean read,
        Instant readAt,
        Instant notifyAt,
        Instant createdAt
) {

    static NotificationResponse from(Notification n) {
        return new NotificationResponse(
                n.getId(),
                n.getType(),
                n.getTitle(),
                n.getMessage(),
                n.getRelatedType(),
                n.getRelatedId(),
                n.isRead(),
                n.getReadAt(),
                n.getNotifyAt(),
                n.getCreatedAt()
        );
    }
}
