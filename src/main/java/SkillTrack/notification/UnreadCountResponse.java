package SkillTrack.notification;

/** Body of GET /api/notifications/unread-count, e.g. { "count": 3 } */
public record UnreadCountResponse(long count) {
}
