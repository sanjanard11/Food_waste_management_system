
package com.foodwaste.foodwaste.service;

import com.foodwaste.foodwaste.model.Delivery;
import com.foodwaste.foodwaste.model.FoodNotification;
import com.foodwaste.foodwaste.model.FoodDonation;
import com.foodwaste.foodwaste.model.FoodRequest;
import com.foodwaste.foodwaste.model.NGO;
import com.foodwaste.foodwaste.repository.FoodNotificationRepository;
import com.foodwaste.foodwaste.repository.NGORepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
public class FoodNotificationService {

    private final FoodNotificationRepository notificationRepository;
    private final NGORepository ngoRepository;

    public FoodNotificationService(
            FoodNotificationRepository notificationRepository,
            NGORepository ngoRepository) {

        this.notificationRepository = notificationRepository;
        this.ngoRepository = ngoRepository;
    }

    // ==========================================
    // NGO NOTIFICATIONS
    // ==========================================

    // Notify all verified NGOs when new food is available
    @Transactional
    public void notifyNGOs(FoodDonation donation) {

        List<NGO> verifiedNGOs = ngoRepository.findByVerifiedTrue();

        for (NGO ngo : verifiedNGOs) {

            FoodNotification notification = new FoodNotification();

            notification.setNgoId(ngo.getId());
            notification.setRecipientRole("NGO");
            notification.setDonationId(donation.getId());
            notification.setTitle("New Food Available!");

            notification.setMessage(
                    donation.getFoodName()
                    + " - "
                    + donation.getRemainingQuantity()
                    + " available. Location: "
                    + donation.getLocation()
            );

            notificationRepository.save(notification);
        }
    }

    // Create notification for a specific NGO using email
    @Transactional
    public void createNotification(
            String email,
            String title,
            String message,
            String type) {

        NGO ngo = ngoRepository.findByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException(
                        "NGO not found: " + email));

        if (!ngo.isVerified()) {
            return;
        }

        FoodNotification notification = new FoodNotification();

        notification.setNgoId(ngo.getId());
        notification.setRecipientRole("NGO");
        notification.setTitle(title);
        notification.setMessage(message + " (" + type + ")");

        notificationRepository.save(notification);
    }

    // Get all notifications for an NGO
    public List<FoodNotification> getNotifications(Long ngoId) {

        return notificationRepository
                .findByNgoIdOrderByCreatedAtDesc(ngoId);
    }

    // Get unread notification count for an NGO
    public long getUnreadCount(Long ngoId) {

        return notificationRepository
                .countByNgoIdAndReadFalse(ngoId);
    }

    // Mark one NGO notification as read
    @Transactional
    public void markAsRead(Long ngoId, Long notificationId) {

        FoodNotification notification =
                notificationRepository
                .findByIdAndNgoId(notificationId, ngoId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Notification not found"));

        notification.setRead(true);

        notificationRepository.save(notification);
    }

    // Mark all NGO notifications as read
    @Transactional
    public void markAllAsRead(Long ngoId) {

        List<FoodNotification> notifications =
                notificationRepository.findByNgoIdAndReadFalse(ngoId);

        for (FoodNotification notification : notifications) {
            notification.setRead(true);
        }

        notificationRepository.saveAll(notifications);
    }

    // ==========================================
    // DONOR NOTIFICATIONS
    // ==========================================

    // Create notification when an NGO requests food
    @Transactional
    public void createDonorNotification(
            String donorEmail,
            Long donationId,
            String title,
            String message) {

        if (donorEmail == null || donorEmail.isBlank()) {
            throw new IllegalArgumentException(
                    "Donor email is required");
        }

        FoodNotification notification = new FoodNotification();

        notification.setDonorEmail(donorEmail.trim());
        notification.setRecipientRole("DONOR");
        notification.setDonationId(donationId);
        notification.setTitle(title);
        notification.setMessage(message);

        notificationRepository.save(notification);
    }

    // Get all notifications for a donor
    public List<FoodNotification> getDonorNotifications(
            String donorEmail) {

        if (donorEmail == null || donorEmail.isBlank()) {
            return List.of();
        }
        return notificationRepository
                .findByDonorEmailIgnoreCaseOrderByCreatedAtDesc(donorEmail.trim());
    }

    // Get unread notification count for a donor
    public long getDonorUnreadCount(String donorEmail) {

        if (donorEmail == null || donorEmail.isBlank()) {
            return 0;
        }
        return notificationRepository
                .countByDonorEmailIgnoreCaseAndReadFalse(donorEmail.trim());
    }

    // Mark one donor notification as read
    @Transactional
    public void markDonorAsRead(
            String donorEmail,
            Long notificationId) {

        FoodNotification notification =
                notificationRepository
                .findByIdAndDonorEmailIgnoreCase(notificationId, donorEmail.trim())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Donor notification not found"));

        notification.setRead(true);

        notificationRepository.save(notification);
    }

    // Mark all donor notifications as read
    @Transactional
    public void markAllDonorAsRead(String donorEmail) {

        if (donorEmail == null || donorEmail.isBlank()) {
            return;
        }
        List<FoodNotification> notifications =
                notificationRepository
                .findByDonorEmailIgnoreCaseAndReadFalse(donorEmail.trim());

        for (FoodNotification notification : notifications) {
            notification.setRead(true);
        }

        notificationRepository.saveAll(notifications);
    }

    // ==========================================
    // ADMIN NOTIFICATIONS
    // ==========================================

    public List<FoodNotification> getAdminNotifications() {
        return notificationRepository
                .findByRecipientRoleOrderByCreatedAtDesc("ADMIN");
    }

    public long getAdminUnreadCount() {
        return notificationRepository
                .countByRecipientRoleAndReadFalse("ADMIN");
    }

    @Transactional
    public void markAdminAsRead(Long notificationId) {
        FoodNotification notification = notificationRepository
                .findByIdAndRecipientRole(notificationId, "ADMIN")
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Admin notification not found"));
        notification.setRead(true);
        notificationRepository.save(notification);
    }

    @Transactional
    public void markAllAdminAsRead() {
        List<FoodNotification> notifications =
                notificationRepository.findByRecipientRoleAndReadFalse("ADMIN");
        for (FoodNotification notification : notifications) {
            notification.setRead(true);
        }
        notificationRepository.saveAll(notifications);
    }

    // ==========================================
    // DELIVERY COMPLETION NOTIFICATIONS
    // ==========================================

    @Transactional
    public void notifyDeliveryCompleted(
            Delivery delivery,
            FoodDonation donation,
            FoodRequest foodRequest) {

        if (delivery == null || delivery.getId() == null
                || delivery.getStatus() == null
                || !delivery.getStatus().isDelivered()) {
            return;
        }

        String foodName = (donation != null && donation.getFoodName() != null && !donation.getFoodName().isBlank())
                ? donation.getFoodName().trim() : "Food Donation";

        String ngoName;
        if (foodRequest != null && foodRequest.getNgoName() != null && !foodRequest.getNgoName().isBlank()) {
            ngoName = foodRequest.getNgoName().trim();
        } else if (delivery.getNgo() != null && delivery.getNgo().getNgoName() != null
                && !delivery.getNgo().getNgoName().isBlank()) {
            ngoName = delivery.getNgo().getNgoName().trim();
        } else if (delivery.getNgoEmail() != null && !delivery.getNgoEmail().isBlank()) {
            ngoName = delivery.getNgoEmail().trim();
        } else {
            ngoName = "NGO Receiver";
        }

        String agentName = (delivery.getAgentName() != null && !delivery.getAgentName().isBlank())
                ? delivery.getAgentName().trim() : "Delivery Agent";

        int deliveredQty = (foodRequest != null && foodRequest.getApprovedQuantity() != null)
                ? foodRequest.getApprovedQuantity()
                : (donation != null && donation.getQuantity() != null ? donation.getQuantity() : 0);

        String adminKey = "DELIVERY:" + delivery.getId() + ":ADMIN";
        if (!notificationRepository.existsByDedupeKey(adminKey)) {
            FoodNotification adminNotification = new FoodNotification();
            adminNotification.setRecipientRole("ADMIN");
            adminNotification.setDeliveryId(delivery.getId());
            adminNotification.setDonationId(donation != null ? donation.getId() : null);
            adminNotification.setDedupeKey(adminKey);
            adminNotification.setTitle("Delivery Successful!");
            adminNotification.setMessage(
                    "Delivery Successful! " + foodName + " has been successfully delivered to " + ngoName
                            + ". Delivered by: " + agentName
                            + ". Quantity delivered: " + deliveredQty + " units."
            );
            notificationRepository.save(adminNotification);
        }

        String donorEmail = (donation != null && donation.getDonorEmail() != null && !donation.getDonorEmail().isBlank())
                ? donation.getDonorEmail().trim()
                : (delivery.getDonorEmail() != null ? delivery.getDonorEmail().trim() : null);

        String donorKey = "DELIVERY:" + delivery.getId() + ":DONOR";
        if (donorEmail != null && !donorEmail.isBlank() && !notificationRepository.existsByDedupeKey(donorKey)) {
            FoodNotification donorNotification = new FoodNotification();
            donorNotification.setRecipientRole("DONOR");
            donorNotification.setDonorEmail(donorEmail);
            donorNotification.setDeliveryId(delivery.getId());
            donorNotification.setDonationId(donation != null ? donation.getId() : null);
            donorNotification.setDedupeKey(donorKey);
            donorNotification.setTitle("Food Delivery Successful!");
            donorNotification.setMessage(
                    "Your donated food " + foodName + " has been successfully delivered to " + ngoName
                            + ". Thank you for helping reduce food waste! Quantity delivered: "
                            + deliveredQty + " units. Status: DELIVERED."
            );
            notificationRepository.save(donorNotification);
        }
    }
}
