package com.wrinklewars.controllers;

import com.wrinklewars.dto.NotificationResponse;
import com.wrinklewars.security.SessionIdentityService;
import com.wrinklewars.services.NotificationService;
import jakarta.servlet.http.HttpServletRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

/** Account-scoped persistent inbox. CSRF protection applies to all writes. */
@RestController
@Tag(name="Notifications",description="Authenticated persistent inbox and read state")
@RequestMapping("/api/notifications")
public class NotificationController {
    private final NotificationService notifications;
    private final SessionIdentityService identity;
    public NotificationController(NotificationService notifications,SessionIdentityService identity) { this.notifications=notifications;this.identity=identity; }
    @Operation(summary="List the current account notifications, newest first")
    @GetMapping
    public NotificationResponse.InboxPage list(@RequestParam(defaultValue="0") int page,
        @RequestParam(defaultValue="20") int size,@RequestParam(defaultValue="false") boolean unreadOnly,HttpServletRequest request) {
        return notifications.list(identity.require(request).getId(),page,size,unreadOnly);
    }
    @Operation(summary="Count unread notifications for the current account")
    @GetMapping("/unread-count")
    public NotificationResponse.UnreadCount unreadCount(HttpServletRequest request) { return notifications.unreadCount(identity.require(request).getId()); }
    @Operation(summary="Mark an owned notification as read")
    @PatchMapping("/{id}/read") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void read(@PathVariable Long id,HttpServletRequest request) { notifications.setRead(identity.require(request).getId(),id,true); }
    @Operation(summary="Mark an owned notification as unread")
    @PatchMapping("/{id}/unread") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unread(@PathVariable Long id,HttpServletRequest request) { notifications.setRead(identity.require(request).getId(),id,false); }
    @Operation(summary="Mark all current account notifications as read")
    @PatchMapping("/read-all")
    public NotificationResponse.ReadAllResult readAll(HttpServletRequest request) { return notifications.readAll(identity.require(request).getId()); }
}
