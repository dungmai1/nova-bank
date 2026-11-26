package com.novabank.notification.web;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.novabank.notification.security.GatewayGuardFilter;
import com.novabank.notification.service.NotificationService;
import com.novabank.notification.web.dto.NotificationDtos.NotificationListResponse;

@RestController
@RequestMapping("/api/v1/notifications")
public class NotificationController {

    private final NotificationService notifications;

    public NotificationController(NotificationService notifications) {
        this.notifications = notifications;
    }

    @GetMapping
    public NotificationListResponse list(
            @RequestAttribute(GatewayGuardFilter.ATTR_USER_ID) UUID userId,
            @RequestParam(defaultValue = "50") int limit) {
        return notifications.list(userId, limit);
    }

    @PostMapping("/{id}/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void markRead(
            @RequestAttribute(GatewayGuardFilter.ATTR_USER_ID) UUID userId,
            @PathVariable UUID id) {
        notifications.markRead(userId, id);
    }

    @PostMapping("/read-all")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void markAllRead(@RequestAttribute(GatewayGuardFilter.ATTR_USER_ID) UUID userId) {
        notifications.markAllRead(userId);
    }
}
