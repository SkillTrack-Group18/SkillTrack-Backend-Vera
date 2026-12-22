package SkillTrack.dev;

import SkillTrack.notification.ReminderRunResult;
import SkillTrack.notification.ReminderService;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * DEV PROFILE ONLY: run the reminder rules now instead of waiting for the hourly timer.
 *
 *   POST /api/dev/reminders/run   ->  { "deadlineReminders": 1, "overdueReminders": 1, ... }
 *
 * Never active in production. Can be kept after auth is merged (it stays dev-only).
 */
@RestController
@Profile("dev")
public class DevReminderController {

    private final ReminderService reminderService;

    public DevReminderController(ReminderService reminderService) {
        this.reminderService = reminderService;
    }

    @PostMapping("/api/dev/reminders/run")
    public ReminderRunResult runReminders() {
        return reminderService.createDueReminders();
    }
}
