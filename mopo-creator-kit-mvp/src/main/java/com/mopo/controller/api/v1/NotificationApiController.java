package com.mopo.controller.api.v1;

import com.mopo.dto.api.ApiResponse;
import com.mopo.dto.api.NotificationDto;
import com.mopo.entity.Notification;
import com.mopo.entity.User;
import com.mopo.repository.UserRepository;
import com.mopo.service.NotificationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/notifications")
@Tag(name = "Notifications", description = "User notification management")
public class NotificationApiController {

    private final NotificationService notificationService;
    private final UserRepository userRepository;

    public NotificationApiController(NotificationService notificationService,
                                     UserRepository userRepository) {
        this.notificationService = notificationService;
        this.userRepository = userRepository;
    }

    @GetMapping
    @Operation(summary = "Get recent notifications")
    public ResponseEntity<ApiResponse<List<NotificationDto>>> getNotifications(Authentication authentication) {
        try {
            if (authentication == null) {
                return ResponseEntity.ok(ApiResponse.ok(List.of()));
            }
            User user = getRequiredUser(authentication);

            List<NotificationDto> notifications = notificationService.getRecentNotifications(user.getId())
                    .stream()
                    .map(NotificationDto::from)
                    .toList();

            return ResponseEntity.ok(ApiResponse.ok(notifications));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("Failed to get notifications: " + e.getMessage()));
        }
    }

    @GetMapping("/count")
    @Operation(summary = "Get unread notification count")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getUnreadCount(Authentication authentication) {
        try {
            if (authentication == null) {
                return ResponseEntity.ok(ApiResponse.ok(Map.of("unreadCount", 0L)));
            }
            User user = getRequiredUser(authentication);
            long unreadCount = notificationService.getUnreadCount(user.getId());
            return ResponseEntity.ok(ApiResponse.ok(Map.of("unreadCount", unreadCount)));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("Failed to get unread count: " + e.getMessage()));
        }
    }

    @PostMapping("/{id}/read")
    @Operation(summary = "Mark a single notification as read")
    public ResponseEntity<ApiResponse<Map<String, Object>>> markAsRead(
            @PathVariable Long id, Authentication authentication) {
        try {
            User user = getRequiredUser(authentication);
            notificationService.markAsRead(id, user.getId());
            return ResponseEntity.ok(ApiResponse.ok(Map.of("marked", true)));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("Failed to mark notification: " + e.getMessage()));
        }
    }

    @PostMapping("/read-all")
    @Operation(summary = "Mark all notifications as read")
    public ResponseEntity<ApiResponse<Map<String, Object>>> markAllAsRead(Authentication authentication) {
        try {
            User user = getRequiredUser(authentication);
            int count = notificationService.markAllAsRead(user.getId());

            Map<String, Object> data = new LinkedHashMap<>();
            data.put("markedCount", count);

            return ResponseEntity.ok(ApiResponse.ok(data, "All notifications marked as read"));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("Failed to mark all as read: " + e.getMessage()));
        }
    }

    private User getRequiredUser(Authentication authentication) {
        if (authentication == null) {
            throw new IllegalStateException("Not authenticated");
        }
        return userRepository.findByEmail(authentication.getName())
                .orElseThrow(() -> new IllegalStateException("User not found"));
    }
}
