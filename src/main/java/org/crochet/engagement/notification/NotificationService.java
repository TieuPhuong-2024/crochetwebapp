package org.crochet.engagement.notification;

import org.crochet.common.dto.PaginationResponse;

public interface NotificationService {
    
    NotificationResponse createNotification(NotificationRequest notificationRequest);
    
    PaginationResponse<NotificationResponse> getUserNotifications(String receiverId, int page, int size);
    
    NotificationResponse markAsRead(String notificationId);
    
    long countUnreadNotifications(String receiverId);
    
    void markAllAsRead(String receiverId);
    
    void deleteNotification(String notificationId);
    
    void deleteAllUserNotifications(String receiverId);
} 