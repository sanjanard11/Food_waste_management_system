
package com.foodwaste.foodwaste.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "food_notifications")
public class FoodNotification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long ngoId;
    private Long donationId;

    // Identifies donor notification recipient
    @Column(name = "donor_email")
    private String donorEmail;

    @Column(name = "recipient_role", length = 20)
    private String recipientRole;

    @Column(name = "delivery_id")
    private Long deliveryId;

    @Column(name = "dedupe_key", length = 120, unique = true)
    private String dedupeKey;

    private String title;

    @Column(length = 1000)
    private String message;

    @Column(name = "is_read", nullable = false,
            columnDefinition = "bit default b'0'")
    private boolean read = false;

    private LocalDateTime createdAt = LocalDateTime.now();

    public FoodNotification() {
    }

    public Long getId() {
        return id;
    }

    public Long getNgoId() {
        return ngoId;
    }

    public void setNgoId(Long ngoId) {
        this.ngoId = ngoId;
    }

    public Long getDonationId() {
        return donationId;
    }

    public void setDonationId(Long donationId) {
        this.donationId = donationId;
    }

    public String getDonorEmail() {
        return donorEmail;
    }

    public void setDonorEmail(String donorEmail) {
        this.donorEmail = donorEmail;
    }

    public String getRecipientRole() {
        return recipientRole;
    }

    public void setRecipientRole(String recipientRole) {
        this.recipientRole = recipientRole;
    }

    public Long getDeliveryId() {
        return deliveryId;
    }

    public void setDeliveryId(Long deliveryId) {
        this.deliveryId = deliveryId;
    }

    public String getDedupeKey() {
        return dedupeKey;
    }

    public void setDedupeKey(String dedupeKey) {
        this.dedupeKey = dedupeKey;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public boolean isRead() {
        return read;
    }

    public void setRead(boolean read) {
        this.read = read;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
