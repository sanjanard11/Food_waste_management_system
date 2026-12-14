
package com.foodwaste.foodwaste.controller;

import com.foodwaste.foodwaste.model.FoodNotification;
import com.foodwaste.foodwaste.service.AuthTokenService;
import com.foodwaste.foodwaste.service.FoodNotificationService;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/notifications")
@CrossOrigin(origins = "*")
public class FoodNotificationController {

    private final FoodNotificationService service;
    private final AuthTokenService authTokenService;

    public FoodNotificationController(
            FoodNotificationService service,
            AuthTokenService authTokenService) {
        this.service = service;
        this.authTokenService = authTokenService;
    }

    private void requireAdmin(String authHeader) {
        AuthTokenService.AuthenticatedUser actor = authTokenService.requireAuth(authHeader);
        if (!"ADMIN".equals(actor.role())) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Only admins can access admin notifications.");
        }
    }

    // ==========================================
    // NGO NOTIFICATION ENDPOINTS
    // ==========================================

    @GetMapping("/ngo/{ngoId}")
    public List<FoodNotification> getNotifications(
            @PathVariable Long ngoId) {
        return service.getNotifications(ngoId);
    }

    @GetMapping("/ngo/{ngoId}/unread-count")
    public Map<String, Long> getUnreadCount(
            @PathVariable Long ngoId) {
        return Map.of(
                "unreadCount",
                service.getUnreadCount(ngoId)
        );
    }

    @PutMapping("/ngo/{ngoId}/read/{notificationId}")
    public Map<String, String> markAsRead(
            @PathVariable Long ngoId,
            @PathVariable Long notificationId) {

        service.markAsRead(ngoId, notificationId);

        return Map.of("message", "Notification marked as read");
    }

    @PutMapping("/ngo/{ngoId}/read-all")
    public Map<String, String> markAllAsRead(
            @PathVariable Long ngoId) {

        service.markAllAsRead(ngoId);

        return Map.of("message", "All notifications marked as read");
    }

    // ==========================================
    // DONOR NOTIFICATION ENDPOINTS
    // ==========================================

    @GetMapping("/donor")
    public List<FoodNotification> getDonorNotifications(
            @RequestParam String email) {

        return service.getDonorNotifications(email);
    }

    @GetMapping("/donor/unread-count")
    public Map<String, Long> getDonorUnreadCount(
            @RequestParam String email) {

        return Map.of(
                "unreadCount",
                service.getDonorUnreadCount(email)
        );
    }

    @PutMapping("/donor/read/{notificationId}")
    public Map<String, String> markDonorAsRead(
            @RequestParam String email,
            @PathVariable Long notificationId) {

        service.markDonorAsRead(email, notificationId);

        return Map.of("message", "Notification marked as read");
    }

    @PutMapping("/donor/read-all")
    public Map<String, String> markAllDonorAsRead(
            @RequestParam String email) {

        service.markAllDonorAsRead(email);

        return Map.of("message", "All donor notifications marked as read");
    }

    // ==========================================
    // ADMIN NOTIFICATION ENDPOINTS
    // ==========================================

    @GetMapping("/admin")
    public List<FoodNotification> getAdminNotifications(
            @RequestHeader(value = "Authorization", required = false) String authHeader) {
        requireAdmin(authHeader);
        return service.getAdminNotifications();
    }

    @GetMapping("/admin/unread-count")
    public Map<String, Long> getAdminUnreadCount(
            @RequestHeader(value = "Authorization", required = false) String authHeader) {
        requireAdmin(authHeader);
        return Map.of("unreadCount", service.getAdminUnreadCount());
    }

    @PutMapping("/admin/read/{notificationId}")
    public Map<String, String> markAdminAsRead(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @PathVariable Long notificationId) {
        requireAdmin(authHeader);
        service.markAdminAsRead(notificationId);
        return Map.of("message", "Notification marked as read");
    }

    @PutMapping("/admin/read-all")
    public Map<String, String> markAllAdminAsRead(
            @RequestHeader(value = "Authorization", required = false) String authHeader) {
        requireAdmin(authHeader);
        service.markAllAdminAsRead();
        return Map.of("message", "All admin notifications marked as read");
    }
}
