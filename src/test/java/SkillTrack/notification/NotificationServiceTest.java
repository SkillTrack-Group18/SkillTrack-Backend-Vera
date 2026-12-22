package SkillTrack.notification;

import SkillTrack.common.ResourceNotFoundException;
import SkillTrack.common.SwitchableCurrentUser;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Tests NotificationService against the real local PostgreSQL (rolled back after each test).
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("dev")
@Import({NotificationService.class, SwitchableCurrentUser.Config.class})
class NotificationServiceTest {

    @Autowired private NotificationService notificationService;
    @Autowired private NotificationRepository notificationRepository;
    @Autowired private SwitchableCurrentUser currentUser;
    @Autowired private EntityManager entityManager;

    private Long aliceId;
    private Long bobId;

    @BeforeEach
    void setUp() {
        aliceId = insertUser("Alice Test");
        bobId = insertUser("Bob Test");
        currentUser.userId = aliceId;
    }

    // ---- createIfAbsent: no duplicates ----

    @Test
    void sameDedupeKeyForTheSameUser_isCreatedOnlyOnce() {
        NewNotification reminder = reminder(aliceId, "GOAL_DEADLINE:1:2027-01-31", null);

        assertThat(notificationService.createIfAbsent(reminder)).isTrue();
        assertThat(notificationService.createIfAbsent(reminder)).isFalse();   // e.g. the job ran twice

        assertThat(notificationService.getMyNotifications(false)).hasSize(1);
    }

    @Test
    void sameDedupeKeyForDifferentUsers_isCreatedForEach() {
        assertThat(notificationService.createIfAbsent(reminder(aliceId, "SYSTEM:WELCOME", null))).isTrue();
        assertThat(notificationService.createIfAbsent(reminder(bobId, "SYSTEM:WELCOME", null))).isTrue();
    }

    @Test
    void withoutDedupeKey_everyCallCreatesANotification() {
        notificationService.createIfAbsent(reminder(aliceId, null, null));
        notificationService.createIfAbsent(reminder(aliceId, null, null));

        assertThat(notificationService.getMyNotifications(false)).hasSize(2);
    }

    @Test
    void invalidData_isRejectedWithAClearMessage() {
        NewNotification relatedTypeWithoutId = new NewNotification(aliceId, NotificationType.DEADLINE_REMINDER,
                "Title", "Message", RelatedType.GOAL, null, null, null);

        assertThatThrownBy(() -> notificationService.createIfAbsent(relatedTypeWithoutId))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("relatedType and relatedId");

        NewNotification blankTitle = new NewNotification(aliceId, NotificationType.SYSTEM,
                " ", "Message", null, null, null, null);
        assertThatThrownBy(() -> notificationService.createIfAbsent(blankTitle))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("title");
    }

    // ---- inbox ----

    @Test
    void inboxShowsOnlyMyDueNotifications_newestFirst() {
        Instant now = Instant.now();
        notificationService.createIfAbsent(titled(aliceId, "Older", now.minus(Duration.ofHours(2))));
        notificationService.createIfAbsent(titled(aliceId, "Newer", now.minus(Duration.ofHours(1))));
        notificationService.createIfAbsent(titled(aliceId, "Future", now.plus(Duration.ofDays(1))));   // not due yet
        notificationService.createIfAbsent(titled(bobId, "Bob's", now.minus(Duration.ofHours(1))));

        assertThat(notificationService.getMyNotifications(false))
                .extracting(NotificationResponse::title)
                .containsExactly("Newer", "Older");
        assertThat(notificationService.getMyUnreadCount().count()).isEqualTo(2);
    }

    @Test
    void markingReadFillsReadAt_markingUnreadClearsIt_andUnreadFilterFollows() {
        notificationService.createIfAbsent(titled(aliceId, "A", null));
        notificationService.createIfAbsent(titled(aliceId, "B", null));
        Long idOfA = idByTitle("A");

        NotificationResponse read = notificationService.setRead(idOfA, true);
        assertThat(read.read()).isTrue();
        assertThat(read.readAt()).isNotNull();   // filled by trg_notifications_sync_read

        assertThat(notificationService.getMyNotifications(true)).extracting(NotificationResponse::title)
                .containsExactly("B");
        assertThat(notificationService.getMyUnreadCount().count()).isEqualTo(1);

        NotificationResponse unread = notificationService.setRead(idOfA, false);
        assertThat(unread.read()).isFalse();
        assertThat(unread.readAt()).isNull();
    }

    @Test
    void markAllRead_changesOnlyMyDueNotifications() {
        notificationService.createIfAbsent(titled(aliceId, "A", null));
        notificationService.createIfAbsent(titled(aliceId, "B", null));
        notificationService.createIfAbsent(titled(aliceId, "Future", Instant.now().plus(Duration.ofDays(1))));
        notificationService.createIfAbsent(titled(bobId, "Bob's", null));

        assertThat(notificationService.markAllRead()).isEqualTo(2);
        assertThat(notificationService.getMyUnreadCount().count()).isZero();
        assertThat(notificationService.getMyNotifications(false))
                .allSatisfy(n -> assertThat(n.readAt()).isNotNull());

        currentUser.userId = bobId;
        assertThat(notificationService.getMyUnreadCount().count()).isEqualTo(1);   // Bob's untouched
    }

    @Test
    void deleteRemovesMyNotification() {
        notificationService.createIfAbsent(titled(aliceId, "A", null));
        Long id = idByTitle("A");

        notificationService.delete(id);

        assertThat(notificationService.getMyNotifications(false)).isEmpty();
    }

    @Test
    void anotherUsersNotification_cannotBeReadOrDeleted() {
        notificationService.createIfAbsent(titled(aliceId, "Private", null));
        Long id = idByTitle("Private");

        currentUser.userId = bobId;
        assertThat(notificationService.getMyNotifications(false)).isEmpty();
        assertThatThrownBy(() -> notificationService.setRead(id, true)).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> notificationService.delete(id)).isInstanceOf(ResourceNotFoundException.class);
    }

    // ---- helpers ----

    private NewNotification reminder(Long userId, String dedupeKey, Instant notifyAt) {
        return new NewNotification(userId, NotificationType.DEADLINE_REMINDER, "Goal due soon",
                "Your goal is due in 3 days.", RelatedType.GOAL, 1L, dedupeKey, notifyAt);
    }

    private NewNotification titled(Long userId, String title, Instant notifyAt) {
        return new NewNotification(userId, NotificationType.SYSTEM, title, "Message", null, null, null, notifyAt);
    }

    private Long idByTitle(String title) {
        List<NotificationResponse> mine = notificationService.getMyNotifications(false);
        return mine.stream().filter(n -> n.title().equals(title)).findFirst().orElseThrow().id();
    }

    private Long insertUser(String fullName) {
        Number id = (Number) entityManager.createNativeQuery(
                        "INSERT INTO users (full_name, email, password_hash) "
                                + "VALUES (:name, :email, 'test-hash') RETURNING id")
                .setParameter("name", fullName)
                .setParameter("email", UUID.randomUUID() + "@test.local")
                .getSingleResult();
        return id.longValue();
    }
}
