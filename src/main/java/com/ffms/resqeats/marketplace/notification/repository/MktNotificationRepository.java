package com.ffms.resqeats.marketplace.notification.repository;

import com.ffms.resqeats.marketplace.notification.entity.Notification;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/**
 * Repository for the spec Notification. Named {@code MktNotificationRepository} to
 * avoid a bean-name collision with the legacy {@code notification.repository.NotificationRepository}.
 */
@Repository
public interface MktNotificationRepository extends JpaRepository<Notification, Long> {

    /**
     * A user's notifications, newest first. Pass {@code unreadOnly = true} to
     * drop the ones already read.
     */
    @Query("""
            SELECT n FROM MktNotification n
            WHERE n.userId = :userId
              AND (:unreadOnly = FALSE OR n.read = FALSE)
            ORDER BY n.createdAt DESC
            """)
    Page<Notification> findForUser(@Param("userId") Long userId,
                                   @Param("unreadOnly") boolean unreadOnly,
                                   Pageable pageable);

    long countByUserIdAndReadFalse(Long userId);

    @Modifying
    @Query("UPDATE MktNotification n SET n.read = true WHERE n.userId = :userId AND n.read = false")
    int markAllRead(@Param("userId") Long userId);
}
