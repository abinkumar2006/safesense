package com.safesense.dto;

import com.safesense.model.Notification;

import java.time.Instant;
import java.util.List;

public final class NotificationDtos {

    private NotificationDtos() { }

    public record NotificationDto(Long id, String type, String title, String message, String link, boolean read,
                                  Instant createdAt) {
        public static NotificationDto of(Notification n) {
            return new NotificationDto(n.getId(), n.getType().name(), n.getTitle(), n.getMessage(), n.getLink(),
                    n.isReadFlag(), n.getCreatedAt());
        }
    }

    public record NotificationListResponse(List<NotificationDto> content, int page, int size, long totalElements,
                                           int totalPages, long unreadCount) { }
}
