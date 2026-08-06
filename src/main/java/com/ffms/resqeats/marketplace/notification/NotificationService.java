package com.ffms.resqeats.marketplace.notification;

import com.ffms.resqeats.marketplace.notification.dto.NotificationDto;
import com.ffms.resqeats.marketplace.notification.entity.Notification;
import com.ffms.resqeats.marketplace.notification.enums.NotificationType;
import com.ffms.resqeats.marketplace.notification.repository.MktNotificationRepository;
import com.ffms.resqeats.marketplace.realtime.RealtimeService;
import com.ffms.resqeats.marketplace.web.ApiException;
import com.ffms.resqeats.marketplace.web.dto.PageEnvelope;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Notifications per BACKEND_SPEC.md §4.8 / §12. Notifications are persisted (so a
 * client that missed a live WebSocket event still sees them) and emitted live via
 * {@code notification:new}.
 */
@Service("marketplaceNotificationService")
@RequiredArgsConstructor
public class NotificationService {

    private final MktNotificationRepository notificationRepository;
    private final NotificationMapper notificationMapper;
    private final RealtimeService realtimeService;

    /** Persist a notification and emit {@code notification:new} to the recipient. */
    @Transactional
    public Notification createAndEmit(Long userId, NotificationType type, String title,
                                      String message, Long orderId) {
        Notification notification = Notification.builder()
                .userId(userId)
                .type(type)
                .title(title)
                .message(message)
                .orderId(orderId)
                .read(false)
                .build();
        notification = notificationRepository.save(notification);
        realtimeService.toUser(userId, "notification:new", notificationMapper.toDto(notification));
        return notification;
    }

    @Transactional(readOnly = true)
    public NotificationListResponse list(Long userId, boolean unreadOnly, int page, int pageSize) {
        Pageable pageable = PageRequest.of(page - 1, pageSize);
        Page<Notification> results = unreadOnly
                ? notificationRepository.findByUserIdAndReadFalseOrderByCreatedAtDesc(userId, pageable)
                : notificationRepository.findByUserIdOrderByCreatedAtDesc(userId, pageable);
        long unreadCount = notificationRepository.countByUserIdAndReadFalse(userId);
        PageEnvelope<NotificationDto> envelope = PageEnvelope.from(results, notificationMapper::toDto);
        return new NotificationListResponse(envelope.getData(), unreadCount, envelope.getPagination());
    }

    @Transactional
    public NotificationDto markRead(Long userId, Long notificationId) {
        Notification notification = notificationRepository.findById(notificationId)
                .orElseThrow(() -> ApiException.notFound("NOTIFICATION_NOT_FOUND", "Notification not found."));
        if (!notification.getUserId().equals(userId)) {
            throw ApiException.notResourceOwner();
        }
        if (!notification.isRead()) {
            notification.setRead(true);
            notification = notificationRepository.save(notification);
        }
        return notificationMapper.toDto(notification);
    }

    @Transactional
    public void markAllRead(Long userId) {
        notificationRepository.markAllRead(userId);
    }

    /**
     * List response per §12: {@code { data, unreadCount, pagination }}.
     */
    public record NotificationListResponse(
            java.util.List<NotificationDto> data,
            long unreadCount,
            PageEnvelope.Pagination pagination) {
    }
}
