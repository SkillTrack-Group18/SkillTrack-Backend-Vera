package SkillTrack.notification;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * The current user's notification inbox.
 *
 *   GET    /api/notifications                  my due notifications, newest first
 *   GET    /api/notifications?unreadOnly=true  only unread ones
 *   GET    /api/notifications/unread-count     { "count": 3 }
 *   PATCH  /api/notifications/read-all         mark all read            -> 204
 *   PATCH  /api/notifications/{id}             { "read": true | false }
 *   DELETE /api/notifications/{id}             delete                   -> 204
 *
 * Users cannot create notifications through the API: they are created by the system.
 */
@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @GetMapping
    public List<NotificationResponse> getMyNotifications(
            @RequestParam(defaultValue = "false") boolean unreadOnly) {
        return notificationService.getMyNotifications(unreadOnly);
    }

    @GetMapping("/unread-count")
    public UnreadCountResponse getUnreadCount() {
        return notificationService.getMyUnreadCount();
    }

    // The literal path "/read-all" wins over the pattern "/{id}".
    @PatchMapping("/read-all")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void markAllRead() {
        notificationService.markAllRead();
    }

    @PatchMapping("/{id}")
    public NotificationResponse setRead(@PathVariable Long id, @Valid @RequestBody NotificationReadRequest request) {
        return notificationService.setRead(id, request.read());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        notificationService.delete(id);
    }
}
