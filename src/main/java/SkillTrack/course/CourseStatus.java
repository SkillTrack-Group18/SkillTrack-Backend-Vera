package SkillTrack.course;

/**
 * Lifecycle of a course in the user's workspace.
 * Must match the CHECK constraint chk_courses_status in the courses table.
 * Note: this is NOT completion. Completion is derived from lessons (v_course_progress).
 */
public enum CourseStatus {
    ACTIVE,
    PAUSED,
    ARCHIVED
}
