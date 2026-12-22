package SkillTrack.notification;

/**
 * What a notification is about (optional).
 * Must match the CHECK constraint chk_notifications_related_type in the notifications table.
 */
public enum RelatedType {
    GOAL,
    COURSE,
    LESSON,
    PROJECT,
    STUDY_SESSION,
    PLANNED_ACTIVITY
}
