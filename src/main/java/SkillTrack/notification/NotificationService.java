package SkillTrack.notification;

import SkillTrack.common.CurrentUserProvider;
import SkillTrack.common.ResourceNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

/**
 * Notifications: the user's inbox (list, read/unread, delete) and
 * createIfAbsent(...) for other code to create notifications without duplicates.
 */
@Service
@Transactional(readOnly = true)
public class NotificationService {

    private final NotificationRepository notificationRepository;
    private final CurrentUserProvider currentUserProvider;

    public NotificationService(NotificationRepository notificationRepository,
                               CurrentUserProvider currentUserProvider) {
        this.notificationRepository = notificationRepository;
        this.currentUserProvider = currentUserProvider;
    }

    // ---- Inbox (always the current user's notifications) ----

    /** My notifications whose time has come, newest first. */
    public List<NotificationResponse> getMyNotifications(boolean unreadOnly) {
        Long userId = currentUserProvider.getCurrentUserId();
        Instant now = Instant.now();
        List<Notification> notifications = unreadOnly
                ? notificationRepository.findAllByUserIdAndReadFalseAndNotifyAtLessThanEqualOrderByNotifyAtDescIdDesc(userId, now)
                : notificationRepository.findAllByUserIdAndNotifyAtLessThanEqualOrderByNotifyAtDescIdDesc(userId, now);
        return notifications.stream().map(NotificationResponse::from).toList();
    }

    public UnreadCountResponse getMyUnreadCount() {
        Long userId = currentUserProvider.getCurrentUserId();
        return new UnreadCountResponse(
                notificationRepository.countByUserIdAndReadFalseAndNotifyAtLessThanEqual(userId, Instant.now()));
    }

    /** Marks one of my notifications read or unread. The database trigger fills or clears read_at. */
    @Transactional
    public NotificationResponse setRead(Long notificationId, boolean read) {
        Notification notification = findMine(notificationId);
        notification.setRead(read);
        return NotificationResponse.from(notificationRepository.saveAndFlush(notification));
    }

    /** Marks all my due notifications read. Returns how many changed. */
    @Transactional
    public int markAllRead() {
        Long userId = currentUserProvider.getCurrentUserId();
        return notificationRepository.markAllReadForUser(userId, Instant.now());
    }

    @Transactional
    public void delete(Long notificationId) {
        notificationRepository.delete(findMine(notificationId));
    }

    // ---- For other code: create without duplicates ----

    /**
     * Creates a notification for any user, unless one with the same userId + dedupeKey exists.
     * Safe to call repeatedly (e.g. a reminder job running every hour).
     *
     * @return true if created, false if it already existed
     * @throws IllegalArgumentException if the data breaks the table's rules (a bug in the caller)
     */
    @Transactional
    public boolean createIfAbsent(NewNotification n) {
        validate(n);
        int inserted = notificationRepository.insertIfAbsent(
                n.userId(),
                n.type().name(),
                n.title().trim(),
                n.message().trim(),
                n.relatedType() == null ? null : n.relatedType().name(),
                n.relatedId(),
                n.dedupeKey(),
                n.notifyAt() == null ? Instant.now() : n.notifyAt());
        return inserted == 1;
    }

    // ---- helpers ----

    private Notification findMine(Long notificationId) {
        Long userId = currentUserProvider.getCurrentUserId();
        return notificationRepository.findByIdAndUserId(notificationId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Notification " + notificationId + " not found"));
    }

    /** Same rules as the notifications table, checked early with clear messages. */
    private void validate(NewNotification n) {
        require(n.userId() != null, "userId is required");
        require(n.type() != null, "type is required");
        require(n.title() != null && !n.title().isBlank(), "title is required");
        require(n.title().trim().length() <= 150, "title must be at most 150 characters");
        require(n.message() != null && !n.message().isBlank(), "message is required");
        require(n.message().trim().length() <= 500, "message must be at most 500 characters");
        require((n.relatedType() == null) == (n.relatedId() == null),
                "relatedType and relatedId must be given together");
        require(n.dedupeKey() == null || (!n.dedupeKey().isBlank() && n.dedupeKey().length() <= 120),
                "dedupeKey must be 1-120 characters");
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new IllegalArgumentException(message);
        }
    }
}
