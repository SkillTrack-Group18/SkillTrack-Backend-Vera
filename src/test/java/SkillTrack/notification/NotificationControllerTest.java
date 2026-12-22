package SkillTrack.notification;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Full-stack HTTP tests for /api/notifications (rolled back after each test).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@Transactional
@TestPropertySource(properties = "skilltrack.dev.current-user-email=notification-test@test.local")
class NotificationControllerTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private NotificationService notificationService;

    private Long firstId;
    private Long othersNotificationId;

    @BeforeEach
    void setUp() {
        Long me = jdbcTemplate.queryForObject("INSERT INTO users (full_name, email, password_hash) "
                + "VALUES ('Notification Test', 'notification-test@test.local', 'test-hash') RETURNING id", Long.class);
        Long other = jdbcTemplate.queryForObject("INSERT INTO users (full_name, email, password_hash) "
                + "VALUES ('Other', 'notification-other@test.local', 'test-hash') RETURNING id", Long.class);

        notificationService.createIfAbsent(new NewNotification(me, NotificationType.DEADLINE_REMINDER,
                "Goal due in 2 days", "Learn PostgreSQL is due soon.", RelatedType.GOAL, 7L, "TEST:1", null));
        notificationService.createIfAbsent(new NewNotification(me, NotificationType.MILESTONE,
                "5-day streak!", "Keep going!", null, null, "TEST:2", null));
        notificationService.createIfAbsent(new NewNotification(other, NotificationType.SYSTEM,
                "Not yours", "Private", null, null, null, null));

        firstId = jdbcTemplate.queryForObject(
                "SELECT id FROM notifications WHERE user_id = ? AND dedupe_key = 'TEST:1'", Long.class, me);
        othersNotificationId = jdbcTemplate.queryForObject(
                "SELECT id FROM notifications WHERE user_id = ?", Long.class, other);
    }

    @Test
    void list_showsOnlyMyNotifications() throws Exception {
        mockMvc.perform(get("/api/notifications"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[?(@.title == 'Goal due in 2 days')].relatedType").value("GOAL"))
                .andExpect(jsonPath("$[0].read").value(false))
                .andExpect(jsonPath("$[0].dedupeKey").doesNotExist());   // internal field is not exposed
    }

    @Test
    void unreadCount_and_markOneRead() throws Exception {
        mockMvc.perform(get("/api/notifications/unread-count"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(2));

        mockMvc.perform(patch("/api/notifications/" + firstId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"read\": true }"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.read").value(true))
                .andExpect(jsonPath("$.readAt").isNotEmpty());

        mockMvc.perform(get("/api/notifications/unread-count"))
                .andExpect(jsonPath("$.count").value(1));

        mockMvc.perform(get("/api/notifications").param("unreadOnly", "true"))
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].title").value("5-day streak!"));
    }

    @Test
    void markAllRead_returns204_andCountBecomesZero() throws Exception {
        mockMvc.perform(patch("/api/notifications/read-all"))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/notifications/unread-count"))
                .andExpect(jsonPath("$.count").value(0));
    }

    @Test
    void delete_returns204() throws Exception {
        mockMvc.perform(delete("/api/notifications/" + firstId))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/notifications"))
                .andExpect(jsonPath("$", hasSize(1)));
    }

    @Test
    void patchWithoutReadValue_returns400() throws Exception {
        mockMvc.perform(patch("/api/notifications/" + firstId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ }"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.read").value("read is required (true or false)"));
    }

    @Test
    void anotherUsersNotification_is404() throws Exception {
        mockMvc.perform(patch("/api/notifications/" + othersNotificationId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"read\": true }"))
                .andExpect(status().isNotFound());

        mockMvc.perform(delete("/api/notifications/" + othersNotificationId))
                .andExpect(status().isNotFound());
    }
}
