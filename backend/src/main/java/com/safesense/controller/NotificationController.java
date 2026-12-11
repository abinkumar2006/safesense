package com.safesense.controller;

import com.safesense.dto.CommonDtos.MessageResponse;
import com.safesense.dto.NotificationDtos.NotificationDto;
import com.safesense.dto.NotificationDtos.NotificationListResponse;
import com.safesense.security.UserPrincipal;
import com.safesense.service.NotificationFeedService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/notifications")
@Tag(name = "Notifications", description = "In-app notification feed")
public class NotificationController {

    private final NotificationFeedService feed;

    public NotificationController(NotificationFeedService feed) {
        this.feed = feed;
    }

    @GetMapping
    @Operation(summary = "My notifications (newest first) with unread count")
    public NotificationListResponse list(@AuthenticationPrincipal UserPrincipal p,
                                         @RequestParam(defaultValue = "0") int page,
                                         @RequestParam(defaultValue = "20") int size) {
        return feed.list(p.getId(), page, size);
    }

    @PatchMapping("/{id}/read")
    @Operation(summary = "Mark one notification as read")
    public NotificationDto read(@AuthenticationPrincipal UserPrincipal p, @PathVariable Long id) {
        return feed.markRead(p.getId(), id);
    }

    @PatchMapping("/read-all")
    @Operation(summary = "Mark all notifications as read")
    public MessageResponse readAll(@AuthenticationPrincipal UserPrincipal p) {
        int n = feed.markAllRead(p.getId());
        return new MessageResponse(n + " notification" + (n == 1 ? "" : "s") + " marked as read");
    }
}
