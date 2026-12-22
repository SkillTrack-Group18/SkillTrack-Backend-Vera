package SkillTrack.notification;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

/**
 * Creates the reminders and milestone notifications described in the SkillTrack proposal:
 * "reminders for upcoming deadlines, pending goals and planned learning activities,
 * as well as milestone notifications".
 *
 * It only READS the other modules' tables/views (goals, projects, planned_activities,
 * v_upcoming_deadlines, v_course_progress, get_learning_streak) and creates notifications
 * through NotificationService.createIfAbsent(...). Every notification has a dedupe_key,
 * so running this any number of times never creates duplicates.
 *
 * Called every hour by ReminderScheduler (and on demand in dev by DevReminderController).
 */
@Service
public class ReminderService {

    private static final Logger log = LoggerFactory.getLogger(ReminderService.class);

    /** Remind about goal/project deadlines this many days ahead (0 = due today). */
    static final int DEADLINE_WINDOW_DAYS = 3;

    /** Remind about planned activities starting within this many hours. */
    static final int PLANNED_ACTIVITY_WINDOW_HOURS = 24;

    /** Streak lengths (days) that earn a milestone notification. */
    static final int[] STREAK_MILESTONES = {3, 7, 14, 30, 60, 100, 200, 365};

    /** Completed goals younger than this get a milestone (older ones are not announced on a first run). */
    static final int COMPLETED_GOAL_LOOKBACK_DAYS = 7;

    private static final DateTimeFormatter ACTIVITY_TIME = DateTimeFormatter.ofPattern("EEE d MMM 'at' HH:mm", Locale.ENGLISH);

    private final JdbcTemplate jdbc;
    private final NotificationService notificationService;

    public ReminderService(JdbcTemplate jdbc, NotificationService notificationService) {
        this.jdbc = jdbc;
        this.notificationService = notificationService;
    }

    /** Runs every rule. A failing rule is logged and does not stop the others. */
    public ReminderRunResult createDueReminders() {
        ReminderRunResult result = new ReminderRunResult(
                safely("deadline reminders", this::createDeadlineReminders),
                safely("overdue reminders", this::createOverdueReminders),
                safely("planned activity reminders", this::createPlannedActivityReminders),
                safely("milestones", this::createMilestones));
        log.info("Reminder run created {} notification(s): {}", result.total(), result);
        return result;
    }

    // ---- Upcoming deadlines: goals and projects due within DEADLINE_WINDOW_DAYS ----

    int createDeadlineReminders() {
        // v_upcoming_deadlines only contains OPEN goals/projects; days are counted in the user's time zone.
        List<DeadlineRow> rows = jdbc.query("""
                        SELECT item_type, item_id, user_id, title, deadline, days_remaining
                        FROM v_upcoming_deadlines
                        WHERE days_remaining BETWEEN 0 AND ?
                        """,
                (rs, i) -> new DeadlineRow(rs.getString("item_type"), rs.getLong("item_id"), rs.getLong("user_id"),
                        rs.getString("title"), rs.getObject("deadline", LocalDate.class), rs.getInt("days_remaining")),
                DEADLINE_WINDOW_DAYS);

        int created = 0;
        for (DeadlineRow row : rows) {
            String what = row.isGoal() ? "Goal" : "Project";
            String when = switch (row.daysRemaining()) {
                case 0 -> "today";
                case 1 -> "tomorrow";
                default -> "in " + row.daysRemaining() + " days";
            };
            created += create(new NewNotification(
                    row.userId(),
                    NotificationType.DEADLINE_REMINDER,
                    what + " due " + when,
                    "\"" + row.title() + "\" is due " + when + " (" + row.deadline() + ").",
                    row.isGoal() ? RelatedType.GOAL : RelatedType.PROJECT,
                    row.itemId(),
                    row.itemType() + "_DEADLINE:" + row.itemId() + ":" + row.deadline(),
                    null));
        }
        return created;
    }

    // ---- Pending goals (and overdue projects): open items past their deadline ----

    int createOverdueReminders() {
        List<DeadlineRow> rows = jdbc.query("""
                        SELECT item_type, item_id, user_id, title, deadline, days_remaining
                        FROM v_upcoming_deadlines
                        WHERE days_remaining < 0
                        """,
                (rs, i) -> new DeadlineRow(rs.getString("item_type"), rs.getLong("item_id"), rs.getLong("user_id"),
                        rs.getString("title"), rs.getObject("deadline", LocalDate.class), rs.getInt("days_remaining")));

        int created = 0;
        for (DeadlineRow row : rows) {
            created += create(new NewNotification(
                    row.userId(),
                    row.isGoal() ? NotificationType.PENDING_GOAL : NotificationType.DEADLINE_REMINDER,
                    row.isGoal() ? "Goal is overdue" : "Project is overdue",
                    "\"" + row.title() + "\" was due on " + row.deadline() + " and is not completed yet.",
                    row.isGoal() ? RelatedType.GOAL : RelatedType.PROJECT,
                    row.itemId(),
                    row.itemType() + "_OVERDUE:" + row.itemId() + ":" + row.deadline(),
                    null));
        }
        return created;
    }

    // ---- Planned learning activities starting soon ----

    int createPlannedActivityReminders() {
        List<PlannedActivityRow> rows = jdbc.query("""
                        SELECT pa.id, pa.user_id, pa.title, pa.planned_start, pa.planned_minutes, u.timezone
                        FROM planned_activities pa
                        JOIN users u ON u.id = pa.user_id
                        WHERE pa.status = 'PLANNED'
                          AND pa.planned_start > now()
                          AND pa.planned_start <= now() + make_interval(hours => ?)
                        """,
                (rs, i) -> new PlannedActivityRow(rs.getLong("id"), rs.getLong("user_id"), rs.getString("title"),
                        rs.getTimestamp("planned_start").toInstant(), rs.getInt("planned_minutes"),
                        rs.getString("timezone")),
                PLANNED_ACTIVITY_WINDOW_HOURS);

        int created = 0;
        for (PlannedActivityRow row : rows) {
            // Show the start time in the user's own time zone, e.g. "Wed 23 Dec at 18:00".
            String start = ACTIVITY_TIME.format(row.plannedStart().atZone(ZoneId.of(row.timezone())));
            created += create(new NewNotification(
                    row.userId(),
                    NotificationType.PLANNED_ACTIVITY,
                    "Planned learning activity coming up",
                    "\"" + row.title() + "\" starts " + start + " (" + row.plannedMinutes() + " min).",
                    RelatedType.PLANNED_ACTIVITY,
                    row.id(),
                    // The start time is part of the key: if the activity is rescheduled, a new reminder is sent.
                    "PLANNED_ACTIVITY:" + row.id() + ":" + row.plannedStart().getEpochSecond(),
                    null));
        }
        return created;
    }

    // ---- Milestones: completed courses, recently completed goals, learning streaks ----

    int createMilestones() {
        return createCourseCompletedMilestones() + createGoalCompletedMilestones() + createStreakMilestones();
    }

    private int createCourseCompletedMilestones() {
        List<ItemRow> rows = jdbc.query(
                "SELECT course_id AS id, user_id, title FROM v_course_progress WHERE is_completed",
                (rs, i) -> new ItemRow(rs.getLong("id"), rs.getLong("user_id"), rs.getString("title")));

        int created = 0;
        for (ItemRow row : rows) {
            created += create(new NewNotification(row.userId(), NotificationType.MILESTONE,
                    "Course completed",
                    "You completed every lesson of \"" + row.title() + "\". Well done!",
                    RelatedType.COURSE, row.id(),
                    "MILESTONE:COURSE:" + row.id() + ":100",
                    null));
        }
        return created;
    }

    private int createGoalCompletedMilestones() {
        List<ItemRow> rows = jdbc.query("""
                        SELECT id, user_id, title FROM goals
                        WHERE status = 'COMPLETED' AND completed_at >= now() - make_interval(days => ?)
                        """,
                (rs, i) -> new ItemRow(rs.getLong("id"), rs.getLong("user_id"), rs.getString("title")),
                COMPLETED_GOAL_LOOKBACK_DAYS);

        int created = 0;
        for (ItemRow row : rows) {
            created += create(new NewNotification(row.userId(), NotificationType.MILESTONE,
                    "Goal achieved",
                    "You completed your goal \"" + row.title() + "\". Congratulations!",
                    RelatedType.GOAL, row.id(),
                    "MILESTONE:GOAL:" + row.id(),
                    null));
        }
        return created;
    }

    private int createStreakMilestones() {
        // get_learning_streak is the database team's function (counts days in the user's time zone).
        List<StreakRow> rows = jdbc.query("""
                        SELECT u.id AS user_id, s.current_streak, s.last_study_date
                        FROM users u
                        CROSS JOIN LATERAL get_learning_streak(u.id) s
                        WHERE s.current_streak >= ?
                        """,
                (rs, i) -> new StreakRow(rs.getLong("user_id"), rs.getInt("current_streak"),
                        rs.getObject("last_study_date", LocalDate.class)),
                STREAK_MILESTONES[0]);

        int created = 0;
        for (StreakRow row : rows) {
            int milestone = highestMilestoneReached(row.currentStreak());
            // The streak's first day is part of the key, so a NEW streak can earn the same milestone again.
            LocalDate streakStart = row.lastStudyDate().minusDays(row.currentStreak() - 1L);
            created += create(new NewNotification(row.userId(), NotificationType.MILESTONE,
                    milestone + "-day learning streak!",
                    "You have studied " + row.currentStreak() + " days in a row. Keep it going!",
                    null, null,
                    "MILESTONE:STREAK:" + milestone + ":" + streakStart,
                    null));
        }
        return created;
    }

    static int highestMilestoneReached(int streak) {
        int reached = 0;
        for (int milestone : STREAK_MILESTONES) {
            if (streak >= milestone) {
                reached = milestone;
            }
        }
        return reached;
    }

    // ---- helpers ----

    private int create(NewNotification notification) {
        return notificationService.createIfAbsent(notification) ? 1 : 0;
    }

    private int safely(String ruleName, Supplier<Integer> rule) {
        try {
            return rule.get();
        } catch (RuntimeException ex) {
            log.error("Reminder rule '{}' failed; the other rules still run", ruleName, ex);
            return 0;
        }
    }

    private record DeadlineRow(String itemType, long itemId, long userId, String title,
                               LocalDate deadline, int daysRemaining) {
        boolean isGoal() {
            return "GOAL".equals(itemType);
        }
    }

    private record PlannedActivityRow(long id, long userId, String title, Instant plannedStart,
                                      int plannedMinutes, String timezone) {
    }

    private record ItemRow(long id, long userId, String title) {
    }

    private record StreakRow(long userId, int currentStreak, LocalDate lastStudyDate) {
    }
}
