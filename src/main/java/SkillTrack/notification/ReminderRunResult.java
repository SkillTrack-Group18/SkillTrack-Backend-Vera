package SkillTrack.notification;

/** How many NEW notifications one reminder run created, per rule (duplicates are not counted). */
public record ReminderRunResult(
        int deadlineReminders,
        int overdueReminders,
        int plannedActivityReminders,
        int milestones
) {

    public int total() {
        return deadlineReminders + overdueReminders + plannedActivityReminders + milestones;
    }
}
