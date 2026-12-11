package com.safesense.service;

import com.safesense.dto.NotificationDtos.NotificationDto;
import com.safesense.dto.NotificationDtos.NotificationListResponse;
import com.safesense.exception.ApiException;
import com.safesense.model.Notification;
import com.safesense.repository.NotificationRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Reads and updates a user's in-app notification feed. */
@Service
public class NotificationFeedService {

    private final NotificationRepository notifications;

    public NotificationFeedService(NotificationRepository notifications) {
        this.notifications = notifications;
    }

    @Transactional(readOnly = true)
    public NotificationListResponse list(Long userId, int page, int size) {
        Page<Notification> p = notifications.findByRecipientIdOrderByCreatedAtDesc(userId,
                PageRequest.of(Math.max(0, page), Math.max(1, Math.min(100, size))));
        return new NotificationListResponse(p.getContent().stream().map(NotificationDto::of).toList(),
                p.getNumber(), p.getSize(), p.getTotalElements(), p.getTotalPages(),
                notifications.countByRecipientIdAndReadFlagFalse(userId));
    }

    @Transactional
    public NotificationDto markRead(Long userId, Long id) {
        Notification n = notifications.findByIdAndRecipientId(id, userId)
                .orElseThrow(() -> ApiException.notFound("Notification"));
        n.setReadFlag(true);
        return NotificationDto.of(n);
    }

    @Transactional
    public int markAllRead(Long userId) {
        return notifications.markAllRead(userId);
    }
}
