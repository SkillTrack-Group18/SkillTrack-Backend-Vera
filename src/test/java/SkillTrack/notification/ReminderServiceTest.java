package SkillTrack.notification;

import SkillTrack.common.SwitchableCurrentUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests the reminder rules against the real local PostgreSQL (rolled back after each test).
 * Test data is created with SQL using the database's own clock (now()), in the UTC time zone,
 * so "due in 2 days" means exactly what the v_upcoming_deadlines view calculates.
 *
 * Other users in the database (e.g. the seed demo user) may also receive notifications
 * during a run; the assertions therefore only look at this test's user.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("dev")
@Import({ReminderService.class, NotificationService.class, SwitchableCurrentUser.Config.class})
class ReminderServiceTest {

    @Autowired private ReminderService reminderService;
    @Autowired private JdbcTemplate jdbc;

    private Long userId;

    @BeforeEach
    void createUser() {
        userId = jdbc.queryForObject("INSERT INTO users (full_name, email, password_hash, timezone) "
                + "VALUES ('Reminder Test', ?, 'test-hash', 'UTC') RETURNING id", Long.class,
                UUID.randomUUID() + "@test.local");
    }

    // ---- upcoming deadlines ----

    @Test
    void goalDueIn2Days_getsOneDeadlineReminder_evenWhenTheJobRunsTwice() {
        Long goalId = insertGoal("Learn SQL", "IN_PROGRESS", 2);

        reminderService.createDueReminders();
        reminderService.createDueReminders();   // second run must not duplicate

        assertThat(notifications()).containsExactly(
                "DEADLINE_REMINDER|Goal due in 2 days|GOAL|" + goalId);
    }

    @Test
    void projectDueToday_getsAReminder_butAGoalDueIn10DaysDoesNot() {
        Long projectId = insertProject("Portfolio", "IN_PROGRESS", 0);
        insertGoal("Far away", "NOT_STARTED", 10);

        reminderService.createDueReminders();

        assertThat(notifications()).containsExactly(
                "DEADLINE_REMINDER|Project due today|PROJECT|" + projectId);
    }

    @Test
    void changingTheDeadline_createsANewReminderForTheNewDate() {
        Long goalId = insertGoal("Moving target", "IN_PROGRESS", 3);
        reminderService.createDueReminders();

        jdbc.update("UPDATE goals SET deadline = (now() AT TIME ZONE 'UTC')::date + 1 WHERE id = ?", goalId);
        reminderService.createDueReminders();

        assertThat(notifications()).containsExactlyInAnyOrder(
                "DEADLINE_REMINDER|Goal due in 3 days|GOAL|" + goalId,
                "DEADLINE_REMINDER|Goal due tomorrow|GOAL|" + goalId);
    }

    // ---- pending (overdue) goals and overdue projects ----

    @Test
    void overdueGoal_isAPendingGoal_overdueProjectIsADeadlineReminder_completedItemsAreIgnored() {
        Long goalId = insertGoal("Late goal", "NOT_STARTED", -2);
        Long projectId = insertProject("Late project", "ON_HOLD", -1);
        insertGoal("Done goal", "COMPLETED", -5);   // completed: no "overdue" reminder

        reminderService.createDueReminders();

        assertThat(notifications()).contains(
                "PENDING_GOAL|Goal is overdue|GOAL|" + goalId,
                "DEADLINE_REMINDER|Project is overdue|PROJECT|" + projectId);
        assertThat(notifications()).noneMatch(n -> n.startsWith("PENDING_GOAL") && !n.endsWith("|" + goalId));
    }

    // ---- planned learning activities ----

    @Test
    void plannedActivityStartingSoon_getsAReminder_laterOrFinishedOnesDoNot() {
        Long soon = insertPlannedActivity("Read chapter 3", "PLANNED", "5 hours");
        insertPlannedActivity("Next week", "PLANNED", "3 days");
        insertPlannedActivity("Already done", "DONE", "2 hours");

        reminderService.createDueReminders();

        assertThat(notifications()).containsExactly(
                "PLANNED_ACTIVITY|Planned learning activity coming up|PLANNED_ACTIVITY|" + soon);
    }

    // ---- milestones ----

    @Test
    void completedCourse_getsAMilestone_unfinishedCourseDoesNot() {
        Long doneCourse = insertCourseWithLessons("Finished course", true, true);
        insertCourseWithLessons("Half done", true, false);

        reminderService.createDueReminders();
        reminderService.createDueReminders();

        assertThat(notifications()).containsExactly("MILESTONE|Course completed|COURSE|" + doneCourse);
    }

    @Test
    void recentlyCompletedGoal_getsAMilestone() {
        Long goalId = insertGoal("Achieved", "COMPLETED", null);

        reminderService.createDueReminders();

        assertThat(notifications()).containsExactly("MILESTONE|Goal achieved|GOAL|" + goalId);
    }

    @Test
    void threeDayStudyStreak_getsAStreakMilestone_once() {
        for (int daysAgo = 0; daysAgo < 3; daysAgo++) {
            jdbc.update("INSERT INTO study_sessions (user_id, subject, started_at, ended_at) "
                    + "VALUES (?, 'Practice', now() - make_interval(days => ?, mins => 90), "
                    + "now() - make_interval(days => ?, mins => 30))", userId, daysAgo, daysAgo);
        }

        reminderService.createDueReminders();
        reminderService.createDueReminders();

        assertThat(notifications()).containsExactly("MILESTONE|3-day learning streak!|null|null");
    }

    @Test
    void highestMilestoneReached_picksTheLargestLevelNotAboveTheStreak() {
        assertThat(ReminderService.highestMilestoneReached(3)).isEqualTo(3);
        assertThat(ReminderService.highestMilestoneReached(10)).isEqualTo(7);
        assertThat(ReminderService.highestMilestoneReached(400)).isEqualTo(365);
    }

    // ---- helpers ----

    /** This user's notifications as "TYPE|title|relatedType|relatedId". */
    private List<String> notifications() {
        return jdbc.query("SELECT type, title, related_type, related_id FROM notifications WHERE user_id = ? ORDER BY id",
                (rs, i) -> rs.getString("type") + "|" + rs.getString("title") + "|"
                        + rs.getString("related_type") + "|" + rs.getObject("related_id"),
                userId);
    }

    /** daysFromToday: 2 = due in 2 days, -1 = was due yesterday, null = no deadline. */
    private Long insertGoal(String title, String status, Integer daysFromToday) {
        return jdbc.queryForObject("INSERT INTO goals (user_id, title, status, deadline) VALUES (?, ?, ?, "
                        + "CASE WHEN ?::int IS NULL THEN NULL ELSE (now() AT TIME ZONE 'UTC')::date + ?::int END) RETURNING id",
                Long.class, userId, title, status, daysFromToday, daysFromToday);
    }

    private Long insertProject(String title, String status, int daysFromToday) {
        return jdbc.queryForObject("INSERT INTO projects (user_id, title, status, deadline) "
                        + "VALUES (?, ?, ?, (now() AT TIME ZONE 'UTC')::date + ?) RETURNING id",
                Long.class, userId, title, status, daysFromToday);
    }

    /** startsIn: a PostgreSQL interval, e.g. "5 hours". */
    private Long insertPlannedActivity(String title, String status, String startsIn) {
        return jdbc.queryForObject("INSERT INTO planned_activities (user_id, title, status, planned_start) "
                        + "VALUES (?, ?, ?, now() + ?::interval) RETURNING id",
                Long.class, userId, title, status, startsIn);
    }

    private Long insertCourseWithLessons(String title, boolean firstCompleted, boolean secondCompleted) {
        Long courseId = jdbc.queryForObject("INSERT INTO courses (user_id, title) VALUES (?, ?) RETURNING id",
                Long.class, userId, title);
        jdbc.update("INSERT INTO lessons (course_id, title, completed) VALUES (?, 'One', ?), (?, 'Two', ?)",
                courseId, firstCompleted, courseId, secondCompleted);
        return courseId;
    }
}
