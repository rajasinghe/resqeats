package com.ffms.resqeats.marketplace.notification;

import com.ffms.resqeats.marketplace.notification.NotificationService.NotificationListResponse;
import com.ffms.resqeats.marketplace.notification.dto.NotificationDto;
import com.ffms.resqeats.marketplace.web.PageParams;
import com.ffms.resqeats.security.CurrentUser;
import com.ffms.resqeats.security.CustomUserDetails;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Notification endpoints per BACKEND_SPEC.md §12. Replaces the legacy NotificationController.
 */
@RestController
@RequestMapping("/notifications")
@RequiredArgsConstructor
@PreAuthorize("isAuthenticated()")
@Tag(name = "Notifications (spec)", description = "Persisted notifications")
public class NotificationController {

    private final NotificationService notificationService;

    @GetMapping
    @Operation(summary = "List notifications (newest first) with unreadCount")
    public ResponseEntity<NotificationListResponse> list(
            @CurrentUser CustomUserDetails currentUser,
            @RequestParam(required = false, defaultValue = "false") boolean unread,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer pageSize) {
        return ResponseEntity.ok(notificationService.list(
                currentUser.getId(), unread, PageParams.page(page), PageParams.pageSize(pageSize)));
    }

    @PatchMapping("/{id}/read")
    @Operation(summary = "Mark one notification read")
    public ResponseEntity<NotificationDto> markRead(
            @CurrentUser CustomUserDetails currentUser,
            @PathVariable Long id) {
        return ResponseEntity.ok(notificationService.markRead(currentUser.getId(), id));
    }

    @PostMapping("/read-all")
    @Operation(summary = "Mark all notifications read")
    public ResponseEntity<Void> markAllRead(@CurrentUser CustomUserDetails currentUser) {
        notificationService.markAllRead(currentUser.getId());
        return ResponseEntity.noContent().build();
    }
}
