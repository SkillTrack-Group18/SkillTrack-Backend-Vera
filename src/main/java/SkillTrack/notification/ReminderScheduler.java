package SkillTrack.notification;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Runs the reminder rules on a timer (default: every hour, on the hour).
 *
 * Settings (optional, e.g. in application-dev.yml):
 *   skilltrack.reminders.enabled: false        -> switch the timer off (the tests do this)
 *   skilltrack.reminders.cron: "0 0/15 * * * *"  -> e.g. every 15 minutes
 * Cron format: second minute hour day-of-month month day-of-week.
 */
@Component
@EnableScheduling
@ConditionalOnProperty(name = "skilltrack.reminders.enabled", havingValue = "true", matchIfMissing = true)
public class ReminderScheduler {

    private final ReminderService reminderService;

    public ReminderScheduler(ReminderService reminderService) {
        this.reminderService = reminderService;
    }

    @Scheduled(cron = "${skilltrack.reminders.cron:0 0 * * * *}")
    public void createDueReminders() {
        reminderService.createDueReminders();
    }
}
