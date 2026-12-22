package SkillTrack.notification;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Database access for notifications. Every user-facing query filters by userId.
 * "Due" means notify_at <= now: future reminders stay hidden until their time comes.
 */
@Repository
public interface NotificationRepository extends JpaRepository<Notification, Long> {

    // My due notifications, newest first.
    List<Notification> findAllByUserIdAndNotifyAtLessThanEqualOrderByNotifyAtDescIdDesc(Long userId, Instant now);

    // My due UNREAD notifications, newest first.
    List<Notification> findAllByUserIdAndReadFalseAndNotifyAtLessThanEqualOrderByNotifyAtDescIdDesc(Long userId, Instant now);

    // SELECT count(*) ... WHERE user_id = ? AND is_read = false AND notify_at <= ?
    long countByUserIdAndReadFalseAndNotifyAtLessThanEqual(Long userId, Instant now);

    Optional<Notification> findByIdAndUserId(Long id, Long userId);

    /**
     * Marks all my due unread notifications as read in ONE UPDATE statement.
     * The database trigger fills read_at for every changed row.
     * clearAutomatically: forget cached Notification objects afterwards (they would be stale).
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE Notification n SET n.read = true "
            + "WHERE n.userId = :userId AND n.read = false AND n.notifyAt <= :now")
    int markAllReadForUser(@Param("userId") Long userId, @Param("now") Instant now);

    /**
     * Inserts a notification unless the same (user_id, dedupe_key) already exists.
     * Uses the partial unique index uq_notifications_dedupe from the migration.
     * Returns 1 if a row was inserted, 0 if it was a duplicate.
     * (A notification without dedupe_key is always inserted.)
     */
    @Modifying
    @Query(value = """
            INSERT INTO notifications (user_id, type, title, message, related_type, related_id, dedupe_key, notify_at)
            VALUES (:userId, :type, :title, :message, :relatedType, :relatedId, :dedupeKey, :notifyAt)
            ON CONFLICT (user_id, dedupe_key) WHERE dedupe_key IS NOT NULL DO NOTHING
            """, nativeQuery = true)
    int insertIfAbsent(@Param("userId") Long userId,
                       @Param("type") String type,
                       @Param("title") String title,
                       @Param("message") String message,
                       @Param("relatedType") String relatedType,
                       @Param("relatedId") Long relatedId,
                       @Param("dedupeKey") String dedupeKey,
                       @Param("notifyAt") Instant notifyAt);
}
