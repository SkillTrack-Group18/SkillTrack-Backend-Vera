package SkillTrack.notification;

/** Must match the CHECK constraint chk_notifications_type in the notifications table. */
public enum NotificationType {
    DEADLINE_REMINDER,
    PENDING_GOAL,
    PLANNED_ACTIVITY,
    MILESTONE,
    SYSTEM
}
